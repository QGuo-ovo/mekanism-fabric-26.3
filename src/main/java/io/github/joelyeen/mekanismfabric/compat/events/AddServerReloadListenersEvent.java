package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import java.util.Objects;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/**
 * Collects server data reload listeners and registers them directly with Fabric's {@link ResourceLoader}
 * for {@link PackType#SERVER_DATA}. Posted once on the game bus from {@code CompatBootstrap.fireRegistration()}.
 */
public class AddServerReloadListenersEvent extends Event {

    public void addListener(Identifier id, PreparableReloadListener listener) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(listener, "listener");
        ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(id, listener);
    }
}
