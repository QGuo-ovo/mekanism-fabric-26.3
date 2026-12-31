package io.github.joelyeen.mekanismfabric.compat.client.gui;

import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import net.minecraft.client.gui.screens.Screen;

/** Creates a configuration screen for a mod container. */
public interface IConfigScreenFactory {

    Screen createScreen(ModContainer container, Screen parent);
}
