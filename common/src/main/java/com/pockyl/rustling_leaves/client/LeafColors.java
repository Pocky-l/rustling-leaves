package com.pockyl.rustling_leaves.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.rustling_leaves.platform.ClientPlatform;
import com.pockyl.rustling_leaves.sim.LeafPalette;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Colors of leaves: the block's biome tint (as on the tree itself) times the average color of its texture, so leaves
 * match their tree in every biome and for modded trees. Per-leaf variation comes from {@link LeafPalette#vary}.
 */
final class LeafColors {
    private static final Direction[] FACES = {
            Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};

    private final Map<Block, Integer> textureAverage = new IdentityHashMap<>();

    /** The tree color of a leaves block at a position (the client level tints by biome). */
    int base(BlockState state, Level level, BlockPos pos) {
        BlockTintSource source = Minecraft.getInstance().getBlockColors().getTintSource(state, 0);
        int tint = source == null ? -1
                : level instanceof BlockAndTintGetter tinted ? source.colorInWorld(state, tinted, pos) : source.color(state);
        return LeafPalette.multiply(tint == -1 ? 0xFFFFFF : tint, textureAverage(state));
    }

    void clear() {
        textureAverage.clear();
    }

    private int textureAverage(BlockState state) {
        return textureAverage.computeIfAbsent(state.getBlock(), block -> {
            try {
                BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
                // The faces first: packs that hide block break particles give leaves a blank particle texture.
                for (TextureAtlasSprite sprite : sprites(model)) {
                    int average = average(sprite);
                    if (average != -1) {
                        return average;
                    }
                }
            } catch (RuntimeException e) {
                // A broken modded model: fall through to the neutral color.
            }
            return 0x8A8A8A;
        });
    }

    /** The sprites of the model's faces (top first), then its particle sprite. */
    private static List<TextureAtlasSprite> sprites(BlockStateModel model) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(42L), parts);
        List<TextureAtlasSprite> sprites = new ArrayList<>();
        for (Direction side : FACES) {
            for (BlockStateModelPart part : parts) {
                for (BakedQuad quad : part.getQuads(side)) {
                    TextureAtlasSprite sprite = quad.materialInfo().sprite();
                    if (!sprites.contains(sprite)) {
                        sprites.add(sprite);
                    }
                }
            }
        }
        sprites.add(model.particleMaterial().sprite());
        return sprites;
    }

    /** The average color of the sprite's opaque pixels, brightened a little; -1 if it has none. */
    private static int average(TextureAtlasSprite sprite) {
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        long r = 0;
        long g = 0;
        long b = 0;
        int n = 0;
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                int abgr = ClientPlatform.INSTANCE.pixelABGR(sprite, x, y);
                if ((abgr >>> 24) > 127) {
                    r += abgr & 0xFF;
                    g += abgr >> 8 & 0xFF;
                    b += abgr >> 16 & 0xFF;
                    n++;
                }
            }
        }
        if (n == 0) {
            return -1;
        }
        // The leaf sprites are light, so the texture average is brightened a bit to land near the tree's look.
        return LeafPalette.scale((int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n), 1.15F);
    }
}
