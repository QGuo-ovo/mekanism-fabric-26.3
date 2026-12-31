package io.github.joelyeen.mekanismfabric.compat.client.event.sound;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.jspecify.annotations.Nullable;

/** Kept for signature compatibility; native sound playback no longer posts it. */
public class PlaySoundEvent extends Event {

    private final SoundEngine engine;
    private final SoundInstance original;
    @Nullable
    private SoundInstance sound;

    public PlaySoundEvent(SoundEngine engine, SoundInstance sound) {
        this.engine = engine;
        this.original = sound;
        this.sound = sound;
    }

    public String getName() {
        return original.getIdentifier().getPath();
    }

    public SoundEngine getEngine() {
        return engine;
    }

    public SoundInstance getOriginalSound() {
        return original;
    }

    @Nullable
    public SoundInstance getSound() {
        return sound;
    }

    public void setSound(@Nullable SoundInstance sound) {
        this.sound = sound;
    }
}
