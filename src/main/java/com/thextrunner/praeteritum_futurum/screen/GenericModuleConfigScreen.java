package com.thextrunner.praeteritum_futurum.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Generic base screen for module configuration menus.
 * Module-specific screens can extend this class to add their own controls while
 * inheriting the standard back button and background rendering.
 */
public class GenericModuleConfigScreen<M extends GenericModuleConfigMenu> extends BaseModuleConfigScreen<M> {
    public GenericModuleConfigScreen(M menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, menu.getBlockPos());
    }
}