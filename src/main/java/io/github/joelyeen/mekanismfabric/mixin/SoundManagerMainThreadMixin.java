package io.github.joelyeen.mekanismfabric.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Confines SoundManager playback, ticking-sound queues and stopping to the client main thread.
 *
 * <p>Network handlers and third-party flight/elytra integrations can trigger sound state changes off the render thread.
 * Executing them on the client thread via {@code mc.execute} (never blocking the caller) prevents races on SoundEngine's
 * channel maps, ticking-sound lists and SubtitleOverlay's subtitle entries.</p>
 */
@Mixin(SoundManager.class)
public abstract class SoundManagerMainThreadMixin {

    private static boolean mekanism$offMainThread() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && !mc.isSameThread();
    }

    private static void mekanism$runOnMain(Runnable work) {
        Minecraft.getInstance().execute(work);
    }

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;", at = @At("HEAD"), cancellable = true)
    private void mekanism$ensureMainThreadPlayback(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (mekanism$offMainThread()) {
            SoundManager self = (SoundManager) (Object) this;
            mekanism$runOnMain(() -> self.play(sound));
            cir.setReturnValue(SoundEngine.PlayResult.STARTED);
        }
    }

    @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
    private void mekanism$ensureMainThreadPlayDelayed(SoundInstance sound, int delay, CallbackInfo ci) {
        if (mekanism$offMainThread()) {
            SoundManager self = (SoundManager) (Object) this;
            mekanism$runOnMain(() -> self.playDelayed(sound, delay));
            ci.cancel();
        }
    }

    @Inject(method = "queueTickingSound", at = @At("HEAD"), cancellable = true)
    private void mekanism$ensureMainThreadQueueTicking(TickableSoundInstance sound, CallbackInfo ci) {
        if (mekanism$offMainThread()) {
            SoundManager self = (SoundManager) (Object) this;
            mekanism$runOnMain(() -> self.queueTickingSound(sound));
            ci.cancel();
        }
    }

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"), cancellable = true)
    private void mekanism$ensureMainThreadStop(SoundInstance sound, CallbackInfo ci) {
        if (mekanism$offMainThread()) {
            SoundManager self = (SoundManager) (Object) this;
            mekanism$runOnMain(() -> self.stop(sound));
            ci.cancel();
        }
    }
}
