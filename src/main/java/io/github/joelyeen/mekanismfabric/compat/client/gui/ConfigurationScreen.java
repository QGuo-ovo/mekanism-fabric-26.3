package io.github.joelyeen.mekanismfabric.compat.client.gui;

import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base configuration screen for a mod container, with Done navigation back to the parent screen. */
public class ConfigurationScreen extends Screen {

    protected final ModContainer container;
    private final Screen parent;

    public ConfigurationScreen(ModContainer container, Screen parent) {
        super(Component.literal(FabricLoader.getInstance().getModContainer(container.getModId())
              .map(mod -> mod.getMetadata().getName())
              .orElse(container.getModId())));
        this.container = container;
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
              .bounds(width / 2 - 100, height - 38, 200, 20)
              .build());
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 20, 0xFFFFFFFF);
    }
}
