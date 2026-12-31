package io.github.joelyeen.mekanismfabric.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.WeighedSoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Invokes vanilla's own {@code SoundEngine#notifyListeners} on the render thread.
 * <p>
 * Used solely by Mekanism's long-lived player sounds (jetpack, scuba, etc.) to refresh their subtitle position periodically.
 * Because it delegates to vanilla's listener loop instead of manually iterating SoundEngine internals, and asserts the render
 * thread at the call site, it never touches subtitle lists from another thread.
 */
@Mixin(SoundEngine.class)
public interface SoundEngineInvoker {

    @Invoker("notifyListeners")
    void mekanism$notifyListeners(SoundInstance sound, WeighedSoundEvents soundEvent, float range);
}
