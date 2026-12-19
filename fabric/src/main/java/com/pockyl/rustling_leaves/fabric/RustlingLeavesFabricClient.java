package com.pockyl.rustling_leaves.fabric;

import fuzs.forgeconfigapiport.fabric.api.v6.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.v6.ModConfigEvents;
import fuzs.forgeconfigapiport.fabric.api.v6.client.ConfigScreenFactoryRegistry;
import fuzs.forgeconfigapiport.fabric.fml.config.ModConfig;
import fuzs.forgeconfigapiport.fabric.neoforge.client.gui.ConfigurationScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;

import com.pockyl.rustling_leaves.Config;
import com.pockyl.rustling_leaves.RustlingLeaves;
import com.pockyl.rustling_leaves.client.LeafCommands;
import com.pockyl.rustling_leaves.client.LeafSettingsScreen;
import com.pockyl.rustling_leaves.client.LeafManager;
import com.pockyl.rustling_leaves.client.render.backend.LevelRenderHook;

/**
 * Hooks the client part into Fabric. The use key, the start of a frame, the debug screen entry and the compiling of
 * the render pipelines have no Fabric events: see the mixins in {@code fabric.mixin}. The config runs on Forge Config API Port: the same
 * file and, with Mod Menu, the same config screen as on NeoForge.
 */
public final class RustlingLeavesFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Forge Config API Port loads a client config right when it is registered, so the listeners come first.
        ModConfigEvents.loading(RustlingLeaves.MOD_ID).register(RustlingLeavesFabricClient::onConfig);
        ModConfigEvents.reloading(RustlingLeaves.MOD_ID).register(RustlingLeavesFabricClient::onConfig);
        ConfigRegistry.INSTANCE.register(RustlingLeaves.MOD_ID, ModConfig.Type.CLIENT, Config.SPEC);
        // The config button opens a choice: the options of the mod, or the settings of single trees.
        ConfigScreenFactoryRegistry.INSTANCE.register(RustlingLeaves.MOD_ID,
                (container, parent) -> new LeafSettingsScreen(parent, screen -> new ConfigurationScreen(container, screen)));
        FabricNetwork.registerClient();
        ModelLoadingPlugin.register(LitterModels::register);
        FabricPipelines.register();
        LeafDebugEntry.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> LeafManager.onClientTick());
        LevelExtractionEvents.END_EXTRACTION.register(context -> LevelRenderHook.extract(context.camera(),
                context.camera().getCullFrustum(), context.deltaTracker().getGameTimeDeltaPartialTick(false)));
        // Uploading and drawing the leaves: see mixin.LevelRendererMixin.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                LeafCommands.command(FabricClientCommandSource::sendFeedback)));
    }

    private static void onConfig(ModConfig config) {
        if (config.getSpec() == Config.SPEC) {
            LeafManager.onConfigChanged();
        }
    }
}
