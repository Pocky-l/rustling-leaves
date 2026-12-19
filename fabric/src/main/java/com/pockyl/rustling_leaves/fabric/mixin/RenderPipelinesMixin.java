package com.pockyl.rustling_leaves.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.PipelineCache;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.pockyl.rustling_leaves.fabric.FabricPipelines;

import java.util.stream.Stream;

/**
 * The leaves' render pipelines are compiled with vanilla's static ones whenever the shaders are (re)loaded, like the
 * pipelines registered to NeoForge, instead of on their first frame.
 */
@Mixin(RenderPipelines.class)
abstract class RenderPipelinesMixin {
    @ModifyReturnValue(method = "staticPipelinesToPrecompile", at = @At("RETURN"))
    private static Stream<PipelineCache.Key> rustling_leaves$leafPipelines(Stream<PipelineCache.Key> vanilla) {
        return FabricPipelines.withVanilla(vanilla);
    }
}
