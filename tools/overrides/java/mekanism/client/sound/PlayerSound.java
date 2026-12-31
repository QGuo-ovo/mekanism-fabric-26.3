package mekanism.client.sound;

import io.github.joelyeen.mekanismfabric.mixin.SoundEngineInvoker;
import java.lang.ref.WeakReference;
import mekanism.common.config.MekanismConfig;
import mekanism.common.registration.impl.SoundEventRegistryObject;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Long-lived player item sound (jetpack, scuba tank, gravitational modulator, flamethrower).
 *
 * <p>Rewritten for the Fabric native port: this class is ticked by vanilla {@code SoundEngine.tick} on the render thread.
 * Periodic subtitle refresh delegates to vanilla's own {@code notifyListeners} through a Mixin invoker, and is hard-guarded by
 * {@link Minecraft#isSameThread()} so subtitle lists are only ever mutated on the render thread.</p>
 */
public abstract class PlayerSound extends AbstractTickableSoundInstance {

    private final WeakReference<Player> playerReference;
    private final int subtitleFrequency;
    private float lastX;
    private float lastY;
    private float lastZ;

    private float fadeUpStep = 0.1F;
    private float fadeDownStep = 0.1F;
    private int consecutiveTicks;

    public PlayerSound(Player player, SoundEventRegistryObject<?> sound) {
        this(player, sound.get(), 3 * SharedConstants.TICKS_PER_SECOND);
    }

    public PlayerSound(Player player, SoundEvent sound, int subtitleFrequency) {
        super(sound, SoundSource.PLAYERS, player.level().getRandom());
        this.playerReference = new WeakReference<>(player);
        this.subtitleFrequency = Math.max(20, subtitleFrequency);
        this.lastX = (float) player.getX();
        this.lastY = (float) player.getY();
        this.lastZ = (float) player.getZ();
        this.looping = true;
        this.delay = 0;
        this.volume = 0;
    }

    @Nullable
    private Player getPlayer() {
        return playerReference.get();
    }

    protected void setFade(float fadeUpStep, float fadeDownStep) {
        this.fadeUpStep = fadeUpStep;
        this.fadeDownStep = fadeDownStep;
    }

    @Override
    public double getX() {
        Player player = getPlayer();
        if (player != null) {
            this.lastX = (float) player.getX();
        }
        return this.lastX;
    }

    @Override
    public double getY() {
        Player player = getPlayer();
        if (player != null) {
            this.lastY = (float) player.getY();
        }
        return this.lastY;
    }

    @Override
    public double getZ() {
        Player player = getPlayer();
        if (player != null) {
            this.lastZ = (float) player.getZ();
        }
        return this.lastZ;
    }

    @Override
    public void tick() {
        Player player = getPlayer();
        if (player == null || !player.isAlive()) {
            stop();
            volume = 0.0F;
            consecutiveTicks = 0;
            return;
        }

        if (shouldPlaySound(player) && sound != null && player.level().tickRateManager().runsNormally()) {
            if (volume < 1.0F) {
                volume = Math.min(1.0F, volume + fadeUpStep);
            }
            if (consecutiveTicks >= subtitleFrequency) {
                consecutiveTicks = 0;
                refreshSubtitleSafely();
            } else {
                consecutiveTicks++;
            }
        } else if (volume > 0.0F) {
            consecutiveTicks = 0;
            volume = Math.max(0.0F, volume - fadeDownStep);
        } else {
            volume = 0.0F;
        }
    }

    /**
     * Refreshes the subtitle through vanilla's own listener pipeline on the render thread only.
     * Never called from network threads, never manually iterates private listener collections.
     */
    private void refreshSubtitleSafely() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            //Hard guard: never touch subtitle state off the render thread.
            return;
        }
        SoundManager soundManager = mc.getSoundManager();
        if (soundManager == null || soundManager.soundEngine == null) {
            return;
        }
        WeighedSoundEvents weighed = getOrResolve(soundManager);
        if (weighed == null || weighed.getSubtitle() == null) {
            return;
        }
        float scaledVolume = Math.max(volume, 1.0F) * sound.getAttenuationDistance();
        float range = !relative && attenuation != SoundInstance.Attenuation.NONE ? scaledVolume : Float.POSITIVE_INFINITY;
        ((SoundEngineInvoker) soundManager.soundEngine).mekanism$notifyListeners(this, weighed, range);
    }

    public abstract boolean shouldPlaySound(Player player);

    @Override
    public float getVolume() {
        return super.getVolume() * MekanismConfig.client.baseSoundVolume.get();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public boolean canPlaySound() {
        Player player = getPlayer();
        if (player == null) {
            return super.canPlaySound();
        }
        return !player.isSilent();
    }

    public enum SoundType {
        JETPACK,
        SCUBA_MASK,
        GRAVITATIONAL_MODULATOR
    }
}
