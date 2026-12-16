package com.thextrunner.praeteritum_futurum.api.module;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Interface for modules that configure their behavior through text input.
 * <p>
 * This interface defines the text value and its shared {@link ModuleSetting}; it does not by itself
 * open a menu or provide a screen. The built-in machine-screen editor is available to modules that
 * participate in the {@code BaseModuleItem} inline-overlay path and expose the center configuration
 * control. Other modules can provide their own menu and client UI, using a menu that implements
 * {@link IModuleSettingMenu} to authorize updates.
 * <p>
 * The built-in text input panel appears as a sub-panel on top of the machine config
 * screen; it does not replace the entire screen. The player can close that panel by
 * clicking outside it or by saving/clearing the text.
 * <p>
 * This interface is designed for third-party modders who want to create modules
 * that accept text configuration, such as:
 * <ul>
 *   <li>Anvil modules that rename items to a custom name</li>
 *   <li>Cartography modules that set map names</li>
 *   <li>Custom modules that accept string parameters</li>
 * </ul>
 * <p>
 * For the built-in {@code ProcessingModuleItem} configuration control, also return {@code true}
 * from {@code hasConfigSlot()}. Regardless of the UI path, read and write the value on the module
 * stack, provide any required localization, and rely on the shared setting update path to perform
 * server-side codec, authorization, and validation checks.
 * <p>
 * Example usage:
 * <pre>
 * public class MyModuleItem extends ProcessingModuleItem implements ITextInputModule {
 *     &#64;Override
 *     public boolean hasConfigSlot() { return true; }
 *
 *     &#64;Override
 *     public Component getTextInputLabel() {
 *         return Component.translatable("module.my_mod.text_input.label");
 *     }
 *
 *     &#64;Override
 *     public String getExistingText(ItemStack stack) {
 *         // Read stored text from module NBT
 *         return "";
 *     }
 *
 *     &#64;Override
 *     public void setText(ItemStack stack, String text) {
 *         // Store text in module NBT
 *     }
 * }
 * </pre>
 */
public interface ITextInputModule extends IModuleSettingProvider {
    /** Stable setting identity used for the text value exposed by this interface. */
    ResourceLocation TEXT_SETTING_ID = ResourceLocation.fromNamespaceAndPath("praeteritum_futurum", "text_input");

    /**
     * Creates the typed setting descriptor used by the shared serverbound update path.
     * Override this when the module needs a different setting identity or validation rule.
     *
     * @return the module's text setting descriptor
     */
    default ModuleSetting<String> getTextInputSetting() {
        return new ModuleSetting<>(TEXT_SETTING_ID, Codec.STRING,
                (stack, context) -> getExistingText(stack),
                (stack, value, context) -> value.length() <= getMaxTextLength(),
                (stack, value, context) -> setText(stack, value));
    }

    /**
     * Exposes this interface's text descriptor to the generic module-setting handler.
     *
     * @param id namespaced setting identity requested by the update
     * @return the text setting for {@link #TEXT_SETTING_ID}, or {@code null} for other IDs
     */
    @Override
    default ModuleSetting<?> getModuleSetting(ResourceLocation id) {
        return TEXT_SETTING_ID.equals(id) ? getTextInputSetting() : null;
    }

    /**
     * Returns the label displayed above the text input field.
     * <p>
     * This is typically a translatable component, e.g., "Set Item Name" or "Enter Pattern".
     *
     * @return The label component shown in the text input screen
     */
    Component getTextInputLabel();

    /**
     * Returns the hint text displayed in the text input field when empty.
     * <p>
     * Override this to provide placeholder text, e.g., "Enter name..." or "Type here...".
     *
     * @return The hint component, or null to use no hint
     */
    @Nullable
    default Component getTextInputHint() {
        return null;
    }

    /**
     * Returns the maximum length of text allowed in the input field.
     *
     * @return The maximum text length (default: 50)
     */
    default int getMaxTextLength() {
        return 50;
    }

    /**
     * Returns the currently stored text value for this module.
     * <p>
     * Called when opening the text input screen to pre-fill the text field.
     *
     * @param stack The module item stack
     * @return The existing text value, or empty string if none is set
     */
    String getExistingText(ItemStack stack);

    /**
     * Stores the new text value in the module's NBT data.
     * <p>
     * Called when the player saves the text input. The implementation should
     * persist the text in the module stack's CustomData component.
     * <p>
     * If the text is empty, the implementation should clear any previously stored value.
     *
     * @param stack The module item stack
     * @param text  The new text value (may be empty string to clear)
     */
    void setText(ItemStack stack, String text);
}
