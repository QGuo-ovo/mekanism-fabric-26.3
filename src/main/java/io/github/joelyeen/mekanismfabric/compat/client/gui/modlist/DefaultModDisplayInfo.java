package io.github.joelyeen.mekanismfabric.compat.client.gui.modlist;

import io.github.joelyeen.mekanismfabric.compat.config.ModContainer;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public class DefaultModDisplayInfo implements ModDisplayInfo {

    private final ModContainer container;

    public DefaultModDisplayInfo(ModContainer container) {
        this.container = container;
    }

    @Override
    public Component displayName() {
        return FabricLoader.getInstance().getModContainer(container.getModId())
              .map(mod -> Component.literal(mod.getMetadata().getName()))
              .orElseGet(() -> Component.literal(container.getModId()));
    }

    @Override
    @Nullable
    public ImageResource icon() {
        Optional<String> path = FabricLoader.getInstance().getModContainer(container.getModId())
              .flatMap(mod -> mod.getMetadata().getIconPath(64));
        return path.map(p -> ImageResource.packAsset(Identifier.fromNamespaceAndPath(container.getModId(), p))).orElse(null);
    }
}
