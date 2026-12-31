package io.github.joelyeen.mekanismfabric.compat.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** Draws an extra decoration over an item stack icon. */
public interface IItemDecorator {

    /** Returns {@code true} if any pixels were drawn. */
    boolean render(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int xOffset, int yOffset);
}
