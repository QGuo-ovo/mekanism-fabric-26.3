package io.github.joelyeen.mekanismfabric.compat.client.gui.modlist;

import net.minecraft.network.chat.Component;

/** Mod metadata shown in a mod list screen. */
public interface ModDisplayInfo {

    Component displayName();

    ImageResource icon();
}
