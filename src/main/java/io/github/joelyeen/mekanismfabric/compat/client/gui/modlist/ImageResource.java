package io.github.joelyeen.mekanismfabric.compat.client.gui.modlist;

import java.util.Objects;
import net.minecraft.resources.Identifier;

/** Pack-relative image asset reference. */
public record ImageResource(Identifier location) {

    public ImageResource {
        Objects.requireNonNull(location, "location");
    }

    public static ImageResource packAsset(Identifier location) {
        return new ImageResource(location);
    }
}
