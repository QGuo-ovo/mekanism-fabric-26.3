package io.github.joelyeen.mekanismfabric.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.WeighedSoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Last line of defense for subtitle list concurrency: never run sound listeners (which mutate
 * {@code SubtitleOverlay.Subtitle#playedAt}) off the client main thread.
 *
 * <p>Render-state extraction ({@code SubtitleOverlay#extractRenderState}) iterates that list on the render thread.
 * Keeping all writes on that exact same thread eliminates ConcurrentModificationException by construction.</p>
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineSubtitleGuardMixin {

    @Inject(method = "notifyListeners", at = @At("HEAD"), cancellable = true)
    private void mekanism$guardListenersOnMainThread(SoundInstance sound, WeighedSoundEvents soundEvent, float range, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && !mc.isSameThread()) {
            ci.cancel();
        }
    }
}
