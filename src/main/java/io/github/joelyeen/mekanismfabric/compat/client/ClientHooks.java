package io.github.joelyeen.mekanismfabric.compat.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.jspecify.annotations.Nullable;

public final class ClientHooks {

    private ClientHooks() {
    }

    /** Returns the original sound untouched: vanilla plays it directly without re-entering the sound hook. */
    public static @Nullable SoundInstance playSound(SoundEngine engine, SoundInstance sound) {
        return sound;
    }
}
