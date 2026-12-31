package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.model.sprite.AtlasManager;

public class RegisterTextureAtlasesEvent extends Event implements IModBusEvent {

    private final List<AtlasManager.AtlasConfig> atlases = new ArrayList<>();

    public void register(AtlasManager.AtlasConfig atlas) {
        atlases.add(atlas);
    }

    public List<AtlasManager.AtlasConfig> atlases() {
        return atlases;
    }
}
