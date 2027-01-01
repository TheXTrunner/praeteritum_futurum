package com.thextrunner.praeteritum_futurum.screen;

import com.thextrunner.praeteritum_futurum.PraeteritumFuturumMod;
import com.thextrunner.praeteritum_futurum.api.module.ICustomScreenProvider;
import com.thextrunner.praeteritum_futurum.api.module.client.ModuleConfigScreenRegistry;
import com.thextrunner.praeteritum_futurum.item.custom.FilterModuleItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

/**
 * Registers all GUI Menu Types and their corresponding screen renderers.
 * <p>
 * In NeoForge, a Menu (server-side) defines the inventory logic and slot layout,
 * while a Screen (client-side) defines how the GUI is drawn. They're paired together
 * here: each MenuType is registered with its Screen class.
 * <p>
 * Flow: Player right-clicks a block → server opens a Menu → client receives the Menu
 * and creates the matching Screen to display it.
 */
public class ModMenuTypes {
    /** Creates the menu type registration holder. */
    public ModMenuTypes() {
    }

    // DeferredRegister for menu types, tied to our mod ID
    /** Deferred registry containing the mod's menu types. */
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(BuiltInRegistries.MENU, PraeteritumFuturumMod.MODID);

    /**
     * Machine Config Menu — the main machine interface where players manage modules,
     * view inventory, and configure IO faces. Opened by right-clicking a Machine Framework.
     */
    public static final Supplier<MenuType<MachineConfigMenu>> MACHINE_CONFIG_MENU =
            MENUS.register("machine_config_menu", () ->
                    IMenuTypeExtension.create(MachineConfigMenu::new)
            );

    /**
     * Machine Info Menu — a simpler info screen showing machine status details.
     */
    public static final Supplier<MenuType<MachineInfoMenu>> MACHINE_INFO_MENU =
            MENUS.register("machine_info_menu", () ->
                    IMenuTypeExtension.create(MachineInfoMenu::new)
            );

    /**
     * Generic Module Config Menu — used for configuring individual modules
     * (e.g., setting filter items, toggling modes). Shared across module types.
     * Third-party modules can use this menu type for their custom module screens.
     */
    public static final DeferredHolder<MenuType<?>, MenuType<GenericModuleConfigMenu>> GENERIC_MODULE_CONFIG_MENU =
            MENUS.register("generic_module_config_menu", () ->
                    IMenuTypeExtension.create(GenericModuleConfigMenu::new));


    /**
     * Redstone Module Config Menu — the 6×9 circuit editor for the Redstone Module.
     * Players place vanilla redstone components to build custom logic circuits.
     */
    public static final DeferredHolder<MenuType<?>, MenuType<RedstoneConfigMenu>> REDSTONE_MODULE_CONFIG_MENU =
            MENUS.register("redstone_module_config_menu", () ->
                    IMenuTypeExtension.create(RedstoneConfigMenu::new));

    /**
     * Text Input Module Menu — a simple menu for modules that need text input
     * (e.g., naming items in the Anvil module). Used with TextInputModuleScreen.
     */
    public static final DeferredHolder<MenuType<?>, MenuType<TextInputModuleMenu>> TEXT_INPUT_MODULE_MENU =
            MENUS.register("text_input_module_menu", () ->
                    IMenuTypeExtension.create(TextInputModuleMenu::new));

    /**
     * Registers the menu types with the mod event bus.
     * Called from PraeteritumFuturumMod's constructor.
     *
     * @param eventBus mod event bus receiving the menu type registrations
     */
    public static void register(IEventBus eventBus) {
        MENUS.register(eventBus);
    }

    /**
     * Registers the client-side screen renderers for each menu type.
     * Called from ClientModSetup on the client only. This links each MenuType
     * to its visual Screen class so the GUI renders correctly.
     *
     * @param event client event used to register menu screen factories
     */
    @OnlyIn(Dist.CLIENT)
    public static void registerScreens(RegisterMenuScreensEvent event) {
        ModuleConfigScreenRegistry.register(FilterModuleItem.CONFIG_SCREEN_ID,
                (menu, inventory, title) -> {
                    if (menu instanceof GenericModuleConfigMenu configMenu) {
                        return new FilterModuleConfigScreen(configMenu, inventory, title);
                    }
                    throw new IllegalArgumentException("Filter config screen requires GenericModuleConfigMenu");
                });
        event.register(MACHINE_CONFIG_MENU.get(), MachineConfigScreen::new);
        event.register(MACHINE_INFO_MENU.get(), MachineInfoScreen::new);
        event.<GenericModuleConfigMenu, AbstractContainerScreen<GenericModuleConfigMenu>>register(
                GENERIC_MODULE_CONFIG_MENU.get(),
                (menu, inventory, title) -> createModuleConfigScreen(menu, inventory, title));
        event.register(REDSTONE_MODULE_CONFIG_MENU.get(), RedstoneConfigScreen::new);
        event.register(TEXT_INPUT_MODULE_MENU.get(), TextInputModuleScreen::new);
    }

    /** Creates the configured module's custom screen or falls back to the shared configuration screen.
     *
     * @param <M> generic module configuration menu type
     * @param menu module configuration menu
     * @param playerInventory inventory displayed by the screen
     * @param title screen title
     * @return screen bound to the supplied menu
     */
    @OnlyIn(Dist.CLIENT)
    private static <M extends GenericModuleConfigMenu> AbstractContainerScreen<M> createModuleConfigScreen(
            M menu, Inventory playerInventory, Component title) {
        if (menu.getModuleStack().getItem() instanceof ICustomScreenProvider screenProvider) {
            return castModuleScreen(ModuleConfigScreenRegistry.createScreen(screenProvider.getConfigScreenId(),
                    menu, playerInventory, title,
                    () -> new GenericModuleConfigScreen<>(menu, playerInventory, title)));
        }
        return new GenericModuleConfigScreen<>(menu, playerInventory, title);
    }

    /** Casts a registered screen after its factory has been checked against the configured menu type.
     *
     * @param <M> generic module configuration menu type
     * @param screen screen created for the configured menu
     * @return screen typed to the supplied menu type
     */
    @OnlyIn(Dist.CLIENT)
    @SuppressWarnings("unchecked")
    private static <M extends GenericModuleConfigMenu> AbstractContainerScreen<M> castModuleScreen(
            AbstractContainerScreen<?> screen) {
        return (AbstractContainerScreen<M>) screen;
    }
}