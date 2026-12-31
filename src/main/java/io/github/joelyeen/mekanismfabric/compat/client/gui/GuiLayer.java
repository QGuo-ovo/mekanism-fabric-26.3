package io.github.joelyeen.mekanismfabric.compat.client.gui;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Renders one custom HUD layer. */
@FunctionalInterface
public interface GuiLayer {

    void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker);
}
