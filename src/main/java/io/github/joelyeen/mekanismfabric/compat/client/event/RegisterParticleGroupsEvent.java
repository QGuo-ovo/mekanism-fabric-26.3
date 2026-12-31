package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.particle.ParticleEngine;

public class RegisterParticleGroupsEvent extends Event implements IModBusEvent {

    public record Entry(Object type, Function<ParticleEngine, ?> factory) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public void register(Object type, Function<ParticleEngine, ?> factory) {
        entries.add(new Entry(type, factory));
    }

    public List<Entry> entries() {
        return entries;
    }
}
