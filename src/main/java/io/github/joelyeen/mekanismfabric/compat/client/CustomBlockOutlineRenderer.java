package io.github.joelyeen.mekanismfabric.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;

/** Draws a custom block outline during level feature submission. */
public interface CustomBlockOutlineRenderer {

    /** Returns {@code true} when vanilla's outline should be suppressed. */
    boolean render(BlockOutlineRenderState state, SubmitNodeCollector nodeCollector, PoseStack poseStack, LevelRenderState levelRenderState);
}
