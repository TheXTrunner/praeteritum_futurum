package com.thextrunner.praeteritum_futurum;

import com.mojang.logging.LogUtils;
import com.thextrunner.praeteritum_futurum.block.ModBlocks;
import com.thextrunner.praeteritum_futurum.block.entity.MachineFrameworkBlockEntity;
import com.thextrunner.praeteritum_futurum.block.entity.ModBlockEntities;
import com.thextrunner.praeteritum_futurum.entity.ModEntities;
import com.thextrunner.praeteritum_futurum.api.module.ModulePanelRegistry;
import com.thextrunner.praeteritum_futurum.fluid.VanillaFluidContainerAdapter;
import com.thextrunner.praeteritum_futurum.gametest.blueprint.BlueprintItemGameTests;
import com.thextrunner.praeteritum_futurum.gametest.machine.MachineFrameworkBlockEntityGameTests;
import com.thextrunner.praeteritum_futurum.gametest.machine.ModuleMenuProviderGameTests;
import com.thextrunner.praeteritum_futurum.gametest.machine.ModuleSummaryTooltipGameTests;
import com.thextrunner.praeteritum_futurum.gametest.machine.StandaloneModuleLifecycleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.machine.YoolMachinePickupGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator.BlockManipulatorGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator.BlockManipulatorEdgeCaseGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator.BlockManipulatorSpecialPlacementGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.blockmanipulator.BlockManipulatorPulseGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.EjectionModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.EjectionInventoryRoutingGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.ApiaryModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.ExperienceSiphonGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.FishingModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.TankModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.CatcherModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.ForesterModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.FeederModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.GrinderModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.IoEntityInventoryGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.CrafterModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.CartographyModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.LogisticsFilterGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.ModuleFlowIndicatorGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.ProcessingModuleGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.SpawnerItemPlacementGameTests;
import com.thextrunner.praeteritum_futurum.gametest.piston.BlockManipulatorPistonGameTests;
import com.thextrunner.praeteritum_futurum.gametest.piston.PistonChunkUnloadGameTests;
import com.thextrunner.praeteritum_futurum.gametest.piston.PistonUnloadedDestinationGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneCircuitGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneBlockDetectorGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneComparatorIntegrationGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneModuleAnalogOutputGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneBoundaryInputSmokeTest;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneMachineClockGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneMachineIntegrationGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneModuleControlGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstoneModuleObserverGameTests;
import com.thextrunner.praeteritum_futurum.gametest.modules.redstone.RedstonePistonGameTests;
import com.thextrunner.praeteritum_futurum.item.ModItems;
import com.thextrunner.praeteritum_futurum.fluid.ModFluids;
import com.thextrunner.praeteritum_futurum.item.custom.GrinderModuleItem;
import com.thextrunner.praeteritum_futurum.loot.ModLootModifiers;
import com.thextrunner.praeteritum_futurum.network.*;
import com.thextrunner.praeteritum_futurum.recipe.DataCleaningRecipe;
import com.thextrunner.praeteritum_futurum.recipe.ModRecipeSerializers;
import com.thextrunner.praeteritum_futurum.screen.CrafterModulePanel;
import com.thextrunner.praeteritum_futurum.screen.CatcherModulePanel;
import com.thextrunner.praeteritum_futurum.screen.FeederModulePanel;
import com.thextrunner.praeteritum_futurum.screen.GrinderModulePanel;
import com.thextrunner.praeteritum_futurum.screen.ModMenuTypes;
import com.thextrunner.praeteritum_futurum.worldgen.ModStructurePlacements;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;

/**
 * Main mod entry point for Praeteritum Futurum.
 * <p>
 * The @Mod annotation tells NeoForge this is the main class for the mod with the given ID.
 * When the game loads, NeoForge instantiates this class and passes the mod's event bus,
 * which we use to register all our content (blocks, items, block entities, etc.).
 * <p>
 * Registration flow:
 * 1. DeferredRegister objects (in ModBlocks, ModItems, etc.) hold lazy definitions
 * 2. We call .register(modEventBus) to attach them to NeoForge's lifecycle
 * 3. NeoForge creates the actual objects at the right time during startup
 */
@Mod(PraeteritumFuturumMod.MODID)
public class PraeteritumFuturumMod {
    /** Mod namespace used for registries and resource locations. */
    public static final String MODID = "praeteritum_futurum";
    /** Reserved development string retained for the decompiler easter egg. */
    @SuppressWarnings("unused")
    public static final String DECOMPILER_EASTER_EGG = "Hey, the repo is public, just google it bro";
    /** Logger shared by mod initialization and runtime systems. */
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Mod constructor — called by NeoForge during mod loading.
     * <p>
     * NeoForge injects both parameters:
     * - modEventBus: used to register content and listen for mod lifecycle events
     * - modContainer: provides mod metadata and config handling (kept for lifecycle management)
     *
     * @param modEventBus mod lifecycle event bus
     * @param modContainer metadata and configuration access for this mod
     */
    public PraeteritumFuturumMod(IEventBus modEventBus, ModContainer modContainer) {
        VanillaFluidContainerAdapter.register();
        ModulePanelRegistry.register(CrafterModulePanel.INSTANCE);
        ModulePanelRegistry.register(CatcherModulePanel.INSTANCE);
        ModulePanelRegistry.register(FeederModulePanel.INSTANCE);
        ModulePanelRegistry.register(GrinderModulePanel.INSTANCE);

        // Register the mod's config system — this tells NeoForge to create the TOML
        // config file and load any user-edited values. The config spec is defined
        // in Config.java with defaults and validation ranges.
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);

        // Register all deferred content with the mod event bus.
        // Each of these attaches the DeferredRegister to NeoForge's lifecycle so blocks,
        // items, etc. are created and registered at the correct startup phase.
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModEntities.register(modEventBus);
        ModFluids.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModMenuTypes.register(modEventBus);
        ModRecipeSerializers.register(modEventBus);

        // Register network payload handlers — these define how packets are encoded,
        // decoded, and processed when sent between client and server.
        modEventBus.addListener(this::registerPayloads);

        // Register capabilities — this tells NeoForge how block entities expose
        // their functionality (e.g., item handler for pipe compatibility).
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::registerGameTests);
        NeoForge.EVENT_BUS.addListener(DataCleaningRecipe::returnRedstoneComponents);
        NeoForge.EVENT_BUS.addListener(GrinderModuleItem::captureDrops);

        // Register the custom structure placement type so it can be referenced
        // in structure_set JSON files. This allows the config-driven spawn rate
        // to control how frequently structures appear in the world.
        ModStructurePlacements.register(modEventBus);

        // Register loot modifier serializers — these define how custom loot modifiers
        // are serialized/deserialized from JSON loot modifier files.
        ModLootModifiers.GLOBAL_LOOT_MODIFIER_SERIALIZERS.register(modEventBus);
    }

    /**
     * Registers all network packets for client-server communication.
     * <p>
     * Each packet is registered with:
     * - A unique TYPE identifier (ResourceLocation + packet class)
     * - A STREAM_CODEC that knows how to serialize/deserialize the packet data
     * - A handler method that processes the packet on the receiving side
     * <p>
     * All packets here are playToServer, meaning they're sent from the client
     * when the player interacts with the machine UI, and handled on the server.
     */
    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        // The registrar is created with a protocol version string. If the client and
        // server versions don't match, the connection is rejected.
        // IMPORTANT: Increment this version whenever packet structure changes are made
        // (adding/removing fields, changing field types, or adding/removing packets).
        // Current version "4" — includes generic module-panel state and Crafter filter packets.
        final PayloadRegistrar registrar = event.registrar("4");

        // Toggle which face of the machine is set as input/output
        registrar.playToServer(
                ServerboundToggleIoFacePacket.TYPE,
                ServerboundToggleIoFacePacket.STREAM_CODEC,
                ServerboundToggleIoFacePacket::handle
        );

        // Return from a module's config screen to the main machine menu
        registrar.playToServer(
                ServerboundReturnToMachineMenuPacket.TYPE,
                ServerboundReturnToMachineMenuPacket.STREAM_CODEC,
                ServerboundReturnToMachineMenuPacket::handle
        );

        // Change the direction a module is facing (up/down/left/right)
        registrar.playToServer(
                ServerboundToggleModuleDirectionPacket.TYPE,
                ServerboundToggleModuleDirectionPacket.STREAM_CODEC,
                ServerboundToggleModuleDirectionPacket::handle
        );

        // Open the configuration screen for a specific module
        registrar.playToServer(
                ServerboundOpenModuleConfigPacket.TYPE,
                ServerboundOpenModuleConfigPacket.STREAM_CODEC,
                ServerboundOpenModuleConfigPacket::handle
        );

        // Set the filter/config item for a module (e.g., which item to filter)
        registrar.playToServer(
                ServerboundSetModuleConfigItemPacket.TYPE,
                ServerboundSetModuleConfigItemPacket.STREAM_CODEC,
                ServerboundSetModuleConfigItemPacket::handle
        );

        registrar.playToServer(
                ServerboundSetModuleSettingPacket.TYPE,
                ServerboundSetModuleSettingPacket.STREAM_CODEC,
                ServerboundSetModuleSettingPacket::handle
        );

        registrar.playToServer(
                ServerboundSetModuleSettingTargetPacket.TYPE,
                ServerboundSetModuleSettingTargetPacket.STREAM_CODEC,
                ServerboundSetModuleSettingTargetPacket::handle
        );

        registrar.playToServer(
                ServerboundSetModulePanelStatePacket.TYPE,
                ServerboundSetModulePanelStatePacket.STREAM_CODEC,
                ServerboundSetModulePanelStatePacket::handle
        );

        registrar.playToServer(
                ServerboundTankModuleActionPacket.TYPE,
                ServerboundTankModuleActionPacket.STREAM_CODEC,
                ServerboundTankModuleActionPacket::handle
        );

        registrar.playToServer(
                ServerboundSetCrafterRecipeFilterPacket.TYPE,
                ServerboundSetCrafterRecipeFilterPacket.STREAM_CODEC,
                ServerboundSetCrafterRecipeFilterPacket::handle
        );

        registrar.playToServer(
                ServerboundToggleRedstoneControlSourcePacket.TYPE,
                ServerboundToggleRedstoneControlSourcePacket.STREAM_CODEC,
                ServerboundToggleRedstoneControlSourcePacket::handle
        );

        // Set text on a module implementing ITextInputModule (generic, used by Anvil and others)
        registrar.playToServer(
                ServerboundSetModuleTextPacket.TYPE,
                ServerboundSetModuleTextPacket.STREAM_CODEC,
                ServerboundSetModuleTextPacket::handle
        );

        // Toggle the public/private lock on a Machine Framework
        registrar.playToServer(
                ServerboundToggleMachinePublicPacket.TYPE,
                ServerboundToggleMachinePublicPacket.STREAM_CODEC,
                ServerboundToggleMachinePublicPacket::handle
        );

        // Reset a module's direction config when the adjacent module is no longer valid
        registrar.playToServer(
                ServerboundResetModuleDirectionPacket.TYPE,
                ServerboundResetModuleDirectionPacket.STREAM_CODEC,
                ServerboundResetModuleDirectionPacket::handle
        );

        // Send computed redstone circuit state from server to client for rendering
        registrar.playToClient(
                ClientboundRedstoneCircuitStatePacket.TYPE,
                ClientboundRedstoneCircuitStatePacket.STREAM_CODEC,
                ClientboundRedstoneCircuitStatePacket::handle
        );

        // Configure redstone components through the screen's Config Mode or held configure key
        registrar.playToServer(
                ServerboundRedstoneConfigPacket.TYPE,
                ServerboundRedstoneConfigPacket.STREAM_CODEC,
                ServerboundRedstoneConfigPacket::handle
        );
    }

    /** Registers the mod's GameTest suites with NeoForge's test runner.
     *
     * @param event registration event that receives test classes
     */
    private void registerGameTests(RegisterGameTestsEvent event) {
        event.register(BlueprintItemGameTests.class);

        event.register(MachineFrameworkBlockEntityGameTests.class);
        event.register(ModuleMenuProviderGameTests.class);
        event.register(ModuleSummaryTooltipGameTests.class);
        event.register(StandaloneModuleLifecycleGameTests.class);
        event.register(YoolMachinePickupGameTests.class);

        event.register(ApiaryModuleGameTests.class);
        event.register(CrafterModuleGameTests.class);
        event.register(CartographyModuleGameTests.class);
        event.register(EjectionModuleGameTests.class);
        event.register(EjectionInventoryRoutingGameTests.class);
        event.register(ExperienceSiphonGameTests.class);
        event.register(FeederModuleGameTests.class);
        event.register(FishingModuleGameTests.class);
        event.register(TankModuleGameTests.class);
        event.register(CatcherModuleGameTests.class);
        event.register(ForesterModuleGameTests.class);
        event.register(GrinderModuleGameTests.class);
        event.register(IoEntityInventoryGameTests.class);
        event.register(LogisticsFilterGameTests.class);
        event.register(ModuleFlowIndicatorGameTests.class);
        event.register(ProcessingModuleGameTests.class);
        event.register(SpawnerItemPlacementGameTests.class);

        event.register(BlockManipulatorGameTests.class);
        event.register(BlockManipulatorEdgeCaseGameTests.class);
        event.register(BlockManipulatorSpecialPlacementGameTests.class);
        event.register(BlockManipulatorPulseGameTests.class);

        event.register(RedstoneCircuitGameTests.class);
        event.register(RedstoneBoundaryInputSmokeTest.class);
        event.register(RedstoneBlockDetectorGameTests.class);
        event.register(RedstoneComparatorIntegrationGameTests.class);
        event.register(RedstoneModuleAnalogOutputGameTests.class);
        event.register(RedstoneMachineClockGameTests.class);
        event.register(RedstoneMachineIntegrationGameTests.class);
        event.register(RedstoneModuleControlGameTests.class);
        event.register(RedstoneModuleObserverGameTests.class);
        event.register(RedstonePistonGameTests.class);

        event.register(BlockManipulatorPistonGameTests.class);
        event.register(PistonChunkUnloadGameTests.class);
        event.register(PistonUnloadedDestinationGameTests.class);
    }

    /**
     * Registers block entity capabilities for integration with other mods.
     * <p>
     * This exposes the Machine Framework's item handler to the NeoForge capability system,
     * allowing other mods (like pipes or hoppers) to interact with the machine's inventory
     * through the standard ItemHandler API.
     */
    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,           // The capability type: item handler on block faces
                ModBlockEntities.MACHINE_FRAMEWORK_BE.get(), // The block entity class to apply it to
                MachineFrameworkBlockEntity::getItemHandlerForSide // Method that returns the item handler for a given face
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                ModBlockEntities.MACHINE_FRAMEWORK_BE.get(),
                MachineFrameworkBlockEntity::getFluidHandlerForSide
        );
    }

}
