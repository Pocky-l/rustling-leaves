package com.pockyl.rustling_leaves.fabric;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;

import com.pockyl.rustling_leaves.client.render.backend.LeafPipelines;
import com.pockyl.rustling_leaves.network.RakePayload;
import com.pockyl.rustling_leaves.platform.ClientPlatform;

/** {@code SpriteContents.originalImage} is opened by the access widener. */
public final class FabricClientPlatform implements ClientPlatform {
    @Override
    public RenderPipeline.Builder cutoutBlockPipeline() {
        // The block pipeline of the cutout variant, which vanilla builds just like this.
        return LeafPipelines.blockPipeline().withShaderDefine("ALPHA_CUTOUT", 0.5F)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withDepthStencilState(DepthStencilState.DEFAULT);
    }

    @Override
    public int pixelABGR(TextureAtlasSprite sprite, int x, int y) {
        return ARGB.toABGR(sprite.contents().originalImage.getPixel(x, y));
    }

    @Override
    public boolean serverHasRake() {
        return FabricNetwork.serverHasRake();
    }

    @Override
    public void sendRakeToServer(RakePayload payload) {
        FabricNetwork.sendToServer(payload);
    }
}
