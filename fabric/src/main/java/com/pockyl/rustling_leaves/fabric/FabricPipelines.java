package com.pockyl.rustling_leaves.fabric;

import com.mojang.blaze3d.pipeline.PipelineCache;
import net.minecraft.client.renderer.RenderPassLayouts;

import com.pockyl.rustling_leaves.client.render.backend.LeafPipelines;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The leaves' render pipelines, compiled with vanilla's whenever the shaders are loaded (see
 * {@code mixin.RenderPipelinesMixin}), as NeoForge does with the pipelines registered to it. They are drawn into the
 * level's main pass, whose layout is colour + depth.
 */
public final class FabricPipelines {
    private static final List<PipelineCache.Key> PIPELINES = new ArrayList<>();

    private FabricPipelines() {
    }

    static void register() {
        LeafPipelines.register(pipeline -> PIPELINES.add(new PipelineCache.Key(pipeline, RenderPassLayouts.COLOR_DEPTH.subpass(0))));
    }

    /** Vanilla's pipelines and the mod's. */
    public static Stream<PipelineCache.Key> withVanilla(Stream<PipelineCache.Key> vanilla) {
        return Stream.concat(vanilla, PIPELINES.stream());
    }
}
