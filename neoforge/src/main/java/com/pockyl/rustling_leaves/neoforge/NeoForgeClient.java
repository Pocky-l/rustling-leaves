package com.pockyl.rustling_leaves.neoforge;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.gui.components.debug.DebugScreenProfile;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.ResourceKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.AppendDebugScreenProfilesEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.PrepareRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;

import com.pockyl.rustling_leaves.Config;
import com.pockyl.rustling_leaves.RustlingLeaves;
import com.pockyl.rustling_leaves.client.LeafCommands;
import com.pockyl.rustling_leaves.client.LeafSettingsScreen;
import com.pockyl.rustling_leaves.client.LeafManager;
import com.pockyl.rustling_leaves.client.compat.PackWeather;
import com.pockyl.rustling_leaves.client.render.backend.LeafPipelines;
import com.pockyl.rustling_leaves.client.render.backend.LevelRenderHook;

/** Hooks the client part into NeoForge; only constructed on clients. */
@Mod(value = RustlingLeaves.MOD_ID, dist = Dist.CLIENT)
public final class NeoForgeClient {
    private static final ResourceKey<DebugScreenEntry> DEBUG_ENTRY =
            ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, RustlingLeaves.id("leaves"));

    public NeoForgeClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // The config button opens a choice: the options of the mod, or the settings of single trees.
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (modContainer, parent) -> new LeafSettingsScreen(parent, screen -> new ConfigurationScreen(modContainer, screen)));
        modBus.addListener(ModConfigEvent.Loading.class, event -> onConfig(event.getConfig()));
        modBus.addListener(ModConfigEvent.Reloading.class, event -> onConfig(event.getConfig()));
        modBus.addListener(RegisterClientPayloadHandlersEvent.class, NeoForgeNetwork::registerClient);
        modBus.addListener(ModelEvent.ModifyBakingResult.class, LitterModels::wrap);
        modBus.addListener(RegisterRenderPipelinesEvent.class, event -> LeafPipelines.register(
                pipeline -> event.registerStaticPipeline(pipeline, RenderPassLayouts.COLOR_DEPTH)));
        // The leaf counts on the debug screen: an entry of their own, shown with the overlay by default.
        modBus.addListener(RegisterEvent.class, event -> event.register(ClientRegistries.DEBUG_SCREEN_ENTRY,
                helper -> helper.register(DEBUG_ENTRY, (displayer, level, clientChunk, serverChunk) -> LeafManager.debugText(displayer))));
        modBus.addListener(AppendDebugScreenProfilesEvent.class,
                event -> event.includeInProfile(DEBUG_ENTRY, DebugScreenProfile.DEFAULT, DebugScreenEntryStatus.IN_OVERLAY));

        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(ClientTickEvent.Post.class, event -> LeafManager.onClientTick());
        bus.addListener(RenderFrameEvent.Pre.class, event ->
                PackWeather.onFrameStart(event.getPartialTick().getGameTimeDeltaPartialTick(false)));
        bus.addListener(ExtractLevelRenderStateEvent.class, event -> LevelRenderHook.extract(event.getCamera(), event.getFrustum(),
                event.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        // 26.3 draws the level in one open render pass: the leaves are uploaded before it opens and drawn into it.
        bus.addListener(PrepareRenderBuffersEvent.class, event ->
                LevelRenderHook.prepare(event.getLevelRenderState().cameraRenderState.viewRotationMatrix));
        bus.addListener(RenderLevelStageEvent.AfterOpaqueBlocks.class, event -> LevelRenderHook.draw(event.getRenderPass()));
        bus.addListener(InputEvent.InteractionKeyMappingTriggered.class, event -> {
            if (event.isUseItem() && LeafManager.onUseKey(event.getHand())) {
                event.setCanceled(true);
                event.setSwingHand(true);
            }
        });
        bus.addListener(RegisterClientCommandsEvent.class, event -> event.getDispatcher().register(
                LeafCommands.command((source, message) -> source.sendSuccess(() -> message, false))));
    }

    private static void onConfig(ModConfig config) {
        if (config.getSpec() == Config.SPEC) {
            LeafManager.onConfigChanged();
        }
    }
}
