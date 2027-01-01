package com.thextrunner.praeteritum_futurum.api.module;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.Optional;

/**
 * A typed, module-owned value that can be read, validated, encoded, and updated through the shared settings packet.
 * The module remains responsible for its setting's default, validation rules, and persistence behavior.
 *
 * @param <T> type of the setting value
 */
public final class ModuleSetting<T> {
    private static final String VALUE_KEY = "value";

    /** Reads one module setting value without mutating its stack.
     *
     * @param <T> setting value type handled by the reader
     */
    @FunctionalInterface
    public interface Reader<T> {
        /**
         * Reads the module-owned setting value. Implementations should not mutate the stack.
         *
         * @param moduleStack module whose value is read
         * @param context setting target context
         * @return current value, including the module's default when unset
         */
        T read(ItemStack moduleStack, ModuleSettingContext context);
    }

    /** Validates one decoded setting value before the module stores it.
     *
     * @param <T> setting value type handled by the validator
     */
    @FunctionalInterface
    public interface Validator<T> {
        /**
         * Enforces module-specific rules after the shared codec has decoded a client value.
         *
         * @param moduleStack module being updated
         * @param value decoded candidate value
         * @param context setting target context
         * @return whether the candidate is valid for this module
         */
        boolean isValid(ItemStack moduleStack, T value, ModuleSettingContext context);
    }

    /** Persists a setting value after successful decoding and validation.
     *
     * @param <T> setting value type handled by the writer
     */
    @FunctionalInterface
    public interface Writer<T> {
        /**
         * Persists an already decoded and validated value to the module stack.
         *
         * @param moduleStack module being updated
         * @param value validated setting value
         * @param context setting target context
         */
        void write(ItemStack moduleStack, T value, ModuleSettingContext context);
    }

    private final ResourceLocation id;
    private final Codec<T> codec;
    private final Reader<T> reader;
    private final Validator<T> validator;
    private final Writer<T> writer;

    /**
     * Creates a module-owned setting descriptor.
     *
     * @param id stable mod-namespaced identity used by the update packet
     * @param codec registry-aware wire codec for the setting value
     * @param reader reads the current value and its module-defined default
     * @param validator applies module-specific validation on the server
     * @param writer persists a value only after decoding and validation succeed
     */
    public ModuleSetting(
            ResourceLocation id,
            Codec<T> codec,
            Reader<T> reader,
            Validator<T> validator,
            Writer<T> writer) {
        this.id = Objects.requireNonNull(id);
        this.codec = Objects.requireNonNull(codec);
        this.reader = Objects.requireNonNull(reader);
        this.validator = Objects.requireNonNull(validator);
        this.writer = Objects.requireNonNull(writer);
    }

    /** Returns this setting's stable identity.
     *
     * @return setting ID
     */
    public ResourceLocation id() {
        return id;
    }

    /**
     * Reads this setting using its module-provided reader.
     *
     * @param moduleStack module whose value is read
     * @param context setting target context
     * @return current setting value
     */
    public T read(ItemStack moduleStack, ModuleSettingContext context) {
        return reader.read(moduleStack, context);
    }

    /**
     * Encodes the typed value as registry-aware NBT for the generic module-setting packet.
     *
     * @param value setting value to encode
     * @param registries registry access for registry-aware values
     * @return encoded packet payload
     */
    public CompoundTag encodeValue(T value, HolderLookup.Provider registries) {
        DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        Tag encoded = codec.encodeStart(ops, value)
                .result()
                .orElseThrow(() -> new IllegalArgumentException("Unable to encode module setting " + id));
        CompoundTag payload = new CompoundTag();
        payload.put(VALUE_KEY, encoded.copy());
        return payload;
    }

    /**
     * Decodes a value without applying it, returning empty for malformed or incompatible data.
     *
     * @param payload encoded setting payload
     * @param registries registry access for registry-aware values
     * @return decoded value, or empty when decoding fails
     */
    public Optional<T> decodeValue(CompoundTag payload, HolderLookup.Provider registries) {
        if (payload.getAllKeys().size() != 1) {
            return Optional.empty();
        }
        Tag encoded = payload.get(VALUE_KEY);
        if (encoded == null) {
            return Optional.empty();
        }

        try {
            DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
            return codec.parse(ops, encoded).result();
        } catch (RuntimeException exception) {
            PraeteritumFuturumMod.LOGGER.debug("Could not decode module setting {}", id, exception);
            return Optional.empty();
        }
    }

    /**
     * Decodes, validates, then applies the value. No writer is called for invalid data.
     *
     * @param moduleStack module being updated
     * @param payload encoded setting payload
     * @param context setting target context
     * @return whether the value was decoded, validated, and applied
     */
    public boolean applyEncodedValue(
            ItemStack moduleStack, CompoundTag payload, ModuleSettingContext context) {
        Optional<T> decoded = decodeValue(payload, context.registries());
        if (decoded.isEmpty()) {
            return false;
        }

        T value = decoded.get();
        if (!validator.isValid(moduleStack, value, context)) {
            return false;
        }
        writer.write(moduleStack, value, context);
        return true;
    }
}