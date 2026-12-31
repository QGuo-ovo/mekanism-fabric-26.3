package mekanism.client.sound;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import mekanism.client.sound.PlayerSound.SoundType;
import mekanism.common.config.MekanismConfig;
import mekanism.common.lib.radiation.RadiationScale;
import mekanism.common.registration.impl.SoundEventRegistryObject;
import mekanism.common.tile.interfaces.ITileSound;
import mekanism.common.tile.interfaces.IUpgradeTile;
import mekanism.common.util.MekanismUtils;
import mekanism.common.util.WorldUtils;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.NullUnmarked;
import org.jspecify.annotations.Nullable;

/**
 * Central sound manager for Mekanism client sounds.
 *
 * <p>Rewritten for native Fabric: plays and stops sounds exclusively through vanilla's public {@link SoundManager} API on the
 * client thread, tracks tile sounds directly in {@link #soundMap} (no event-bus interception or replay of SoundEngine.play),
 * and never reads private SoundEngine collections such as instanceToChannel or listeners.</p>
 */
public class SoundHandler {

    private SoundHandler() {
    }

    private static final Map<UUID, PlayerSound> jetpackSounds = new Object2ObjectOpenHashMap<>();
    private static final Map<UUID, PlayerSound> scubaMaskSounds = new Object2ObjectOpenHashMap<>();
    private static final Map<UUID, PlayerSound[]> flamethrowerSounds = new Object2ObjectOpenHashMap<>();
    private static final Map<UUID, PlayerSound> gravitationalModulationSounds = new Object2ObjectOpenHashMap<>();
    public static final Map<RadiationScale, GeigerSound> radiationSoundMap = new EnumMap<>(RadiationScale.class);

    private static final Long2ObjectMap<SoundInstance> soundMap = new Long2ObjectOpenHashMap<>();
    private static boolean hadPlayerSounds;

    /** Always resolve the engine from vanilla's SoundManager on the client thread; never hold a stale engine across reloads. */
    private static SoundEngine engine() {
        return Minecraft.getInstance().getSoundManager().soundEngine;
    }

    /** Runs work on the client main thread (inline if already there). Sound maps are non-thread-safe and only touched there. */
    private static void runOnMainThread(Runnable work) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            work.run();
        } else {
            mc.execute(work);
        }
    }

    public static void clearPlayerSounds() {
        runOnMainThread(() -> {
            jetpackSounds.clear();
            scubaMaskSounds.clear();
            flamethrowerSounds.clear();
            gravitationalModulationSounds.clear();
        });
    }

    public static void clearPlayerSounds(UUID uuid) {
        runOnMainThread(() -> {
            jetpackSounds.remove(uuid);
            scubaMaskSounds.remove(uuid);
            flamethrowerSounds.remove(uuid);
            gravitationalModulationSounds.remove(uuid);
        });
    }

    public static void startSound(LevelAccessor world, UUID uuid, SoundType soundType) {
        if (world == null) {
            return;
        }
        runOnMainThread(() -> {
            switch (soundType) {
                case JETPACK -> startSound(world, uuid, jetpackSounds, JetpackSound::new);
                case SCUBA_MASK -> startSound(world, uuid, scubaMaskSounds, ScubaMaskSound::new);
                case GRAVITATIONAL_MODULATOR -> startSound(world, uuid, gravitationalModulationSounds, GravitationalModulationSound::new);
            }
        });
    }

    public static void startFlamethrowerSound(Player player) {
        if (player == null) {
            return;
        }
        runOnMainThread(() -> startSounds(player, flamethrowerSounds, FlamethrowerSoundActive::new, FlamethrowerSoundIdle::new));
    }

    private static void startSound(LevelAccessor world, UUID uuid, Map<UUID, PlayerSound> knownSounds, Function<Player, PlayerSound> soundCreator) {
        if (knownSounds.containsKey(uuid)) {
            if (playerSoundsEnabled()) {
                restartSounds(knownSounds.get(uuid));
            }
        } else if (playerSoundsEnabled()) {
            Player player = world.getPlayerByUUID(uuid);
            if (player != null) {
                PlayerSound sound = soundCreator.apply(player);
                playSound(sound);
                knownSounds.put(uuid, sound);
            }
        }
    }

    @SafeVarargs
    private static void startSounds(Player player, Map<UUID, PlayerSound[]> knownSounds, Function<Player, PlayerSound>... soundCreators) {
        UUID uuid = player.getUUID();
        if (knownSounds.containsKey(uuid)) {
            if (playerSoundsEnabled()) {
                restartSounds(knownSounds.get(uuid));
            }
        } else if (playerSoundsEnabled()) {
            PlayerSound[] sounds = new PlayerSound[soundCreators.length];
            for (int i = 0; i < soundCreators.length; i++) {
                playSound(sounds[i] = soundCreators[i].apply(player));
            }
            knownSounds.put(uuid, sounds);
        }
    }

    public static void restartSounds() {
        runOnMainThread(() -> {
            boolean hasPlayerSounds = playerSoundsEnabled();
            if (hasPlayerSounds != hadPlayerSounds) {
                hadPlayerSounds = hasPlayerSounds;
                if (hasPlayerSounds) {
                    jetpackSounds.values().forEach(SoundHandler::restartSounds);
                    scubaMaskSounds.values().forEach(SoundHandler::restartSounds);
                    flamethrowerSounds.values().forEach(SoundHandler::restartSounds);
                    gravitationalModulationSounds.values().forEach(SoundHandler::restartSounds);
                    radiationSoundMap.values().forEach(SoundHandler::restartSounds);
                }
            }
        });
    }

    private static void restartSounds(PlayerSound... sounds) {
        net.minecraft.client.sounds.SoundManager manager = Minecraft.getInstance().getSoundManager();
        for (PlayerSound sound : sounds) {
            //isActive checks vanilla's live channel/instance state without reading private fields.
            if (!sound.isStopped() && !manager.isActive(sound)) {
                playSound(sound);
            }
        }
    }

    private static boolean playerSoundsEnabled() {
        return getVolume(SoundSource.MASTER) > 0 && getVolume(SoundSource.PLAYERS) > 0;
    }

    private static float getVolume(SoundSource category) {
        return Minecraft.getInstance().options.getSoundSourceVolume(category);
    }

    public static void playSound(SoundEventRegistryObject<?> soundEventRO) {
        playSound(soundEventRO.get());
    }

    public static void playSound(SoundEvent sound) {
        playSound(SimpleSoundInstance.forUI(sound, 1, MekanismConfig.client.baseSoundVolume.get()));
    }

    public static void playSound(SoundInstance sound) {
        if (sound == null) {
            return;
        }
        runOnMainThread(() -> Minecraft.getInstance().getSoundManager().play(sound));
    }

    public static SoundInstance startTileSound(SoundEvent soundEvent, SoundSource category, float volume, RandomSource random, BlockPos pos) {
        return startTileSound(soundEvent, category, volume, random, pos, true);
    }

    @NullUnmarked
    private static SoundInstance getSound(long posKey) {
        return soundMap.get(posKey);
    }

    @Nullable
    public static SoundInstance startTileSound(SoundEvent soundEvent, SoundSource category, float volume, RandomSource random, BlockPos pos, boolean looping) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            runOnMainThread(() -> startTileSound(soundEvent, category, volume, random, pos, looping));
            return null;
        }
        long key = pos.asLong();
        SoundInstance s = getSound(key);
        net.minecraft.client.sounds.SoundManager manager = mc.getSoundManager();
        if (s == null || !manager.isActive(s)) {
            TileTickableSound tileSound = new TileTickableSound(soundEvent, category, random, pos, volume, looping);
            if (!isClientPlayerInRange(tileSound)) {
                return null;
            }
            playSound(tileSound);
            //Track directly: no dependency on any PlaySoundEvent interception handler.
            soundMap.put(key, tileSound);
            return tileSound;
        }
        return s;
    }

    public static void stopTileSound(BlockPos pos) {
        runOnMainThread(() -> {
            long posKey = pos.asLong();
            SoundInstance s = soundMap.remove(posKey);
            if (s != null) {
                Minecraft.getInstance().getSoundManager().stop(s);
            }
        });
    }

    private static boolean isClientPlayerInRange(SoundInstance sound) {
        if (sound.isRelative() || sound.getAttenuation() == SoundInstance.Attenuation.NONE) {
            return true;
        }
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        Sound s = sound.getSound();
        if (s == null) {
            sound.getOrResolve(Minecraft.getInstance().getSoundManager());
            s = sound.getSound();
        }
        if (s == null) {
            return false;
        }
        int attenuationDistance = s.getAttenuationDistance();
        float scaledDistance = Math.max(sound.getVolume(), 1) * attenuationDistance;
        return player.position().distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < scaledDistance * scaledDistance;
    }

    /**
     * Kept for API compatibility with existing subscribers/mixins; the sound handler resolves the engine directly from SoundManager.
     */
    public static void onSoundEngineSetup(io.github.joelyeen.mekanismfabric.compat.client.event.sound.SoundEngineLoadEvent event) {
        //No-op: sound engine is resolved live through Minecraft.getInstance().getSoundManager().soundEngine.
    }

    /**
     * Kept for compatibility with ClientRegistration's listener registration; soundMap is now maintained directly in startTileSound.
     */
    public static void onTilePlaySound(io.github.joelyeen.mekanismfabric.compat.client.event.sound.PlaySoundEvent event) {
        //Intentionally side-effect free. PlaySoundEvent is no longer posted by the sound hook.
    }

    private static class TileTickableSound extends AbstractTickableSoundInstance {

        private final float originalVolume;
        private final BlockPos tilePos;
        private final int checkInterval = SharedConstants.TICKS_PER_SECOND + ThreadLocalRandom.current().nextInt(SharedConstants.TICKS_PER_SECOND);

        TileTickableSound(SoundEvent soundEvent, SoundSource category, RandomSource random, BlockPos pos, float volume, boolean looping) {
            super(soundEvent, category, random);
            this.originalVolume = volume * MekanismConfig.client.baseSoundVolume.get();
            this.tilePos = pos;
            this.x = pos.getX() + 0.5F;
            this.y = pos.getY() + 0.5F;
            this.z = pos.getZ() + 0.5F;
            this.volume = this.originalVolume * getTileVolumeFactor();
            this.looping = looping;
            this.delay = 0;
        }

        @Override
        public void tick() {
            Level level = Minecraft.getInstance().level;
            if (level == null) {
                stop();
                soundMap.remove(tilePos.asLong());
                return;
            }
            if (!MekanismUtils.isTickingNormally(level)) {
                volume = 0;
            } else if (level.getGameTime() % checkInterval == 0) {
                if (!isClientPlayerInRange(this)) {
                    stop();
                    return;
                }
                //Compute target volume directly from tile muffling/sound upgrades: no recursive event bus re-dispatch.
                volume = originalVolume * getTileVolumeFactor();
            }
        }

        private float getTileVolumeFactor() {
            BlockEntity tile = WorldUtils.getTileEntity(Minecraft.getInstance().level, BlockPos.containing(getX(), getY(), getZ()));
            float retVolume = tile instanceof IUpgradeTile upgradeTile ? upgradeTile.getVolumeFactor() : 1.0F;
            if (tile instanceof ITileSound tileSound) {
                retVolume *= tileSound.getVolume();
            }
            return retVolume;
        }

        @Override
        public float getVolume() {
            if (this.sound == null) {
                this.getOrResolve(Minecraft.getInstance().getSoundManager());
            }
            return super.getVolume();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

}
