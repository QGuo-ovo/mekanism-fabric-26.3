package io.github.joelyeen.mekanismfabric.compat.client.gui;

import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

/** NeoForge-named vanilla HUD layer ids and their mapping to Fabric HUD element ids. */
public final class VanillaGuiLayers {

    public static final Identifier CAMERA_OVERLAYS = id("camera_overlays");
    public static final Identifier CROSSHAIR = id("crosshair");
    public static final Identifier HOTBAR = id("hotbar");
    public static final Identifier ARMOR_LEVEL = id("armor_level");
    public static final Identifier SELECTED_ITEM_NAME = id("selected_item_name");
    public static final Identifier SUBTITLE_OVERLAY = id("subtitle_overlay");
    public static final Identifier RECORD_OVERLAY = id("record_overlay");

    private VanillaGuiLayers() {
    }

    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    public static Identifier fabricId(Identifier layer) {
        if (!"minecraft".equals(layer.getNamespace())) {
            return layer;
        }
        return switch (layer.getPath()) {
            case "armor_level" -> VanillaHudElements.ARMOR_BAR;
            case "selected_item_name" -> VanillaHudElements.HELD_ITEM_TOOLTIP;
            case "subtitle_overlay" -> VanillaHudElements.SUBTITLES;
            case "record_overlay" -> VanillaHudElements.OVERLAY_MESSAGE;
            case "crosshair" -> VanillaHudElements.CROSSHAIR;
            case "hotbar" -> VanillaHudElements.HOTBAR;
            default -> layer;
        };
    }
}
