package io.github.joelyeen.mekanismfabric.compat.fluids;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Describes physical properties of a kind of fluid (shared by source and flowing variants), stand-in for NeoForge's {@code FluidType}.
 */
public class FluidType {

    /** The amount of a fluid in a bucket, in millibuckets. */
    public static final int BUCKET_VOLUME = 1000;

    private final String descriptionId;
    private final double motionScale;
    private final int lightLevel;
    private final int density;
    private final int temperature;
    private final int viscosity;
    private final Map<SoundAction, SoundEvent> sounds;

    public FluidType(Properties properties) {
        this.descriptionId = properties.descriptionId;
        this.motionScale = properties.motionScale;
        this.lightLevel = properties.lightLevel;
        this.density = properties.density;
        this.temperature = properties.temperature;
        this.viscosity = properties.viscosity;
        this.sounds = Map.copyOf(properties.sounds);
    }

    public String getDescriptionId() {
        return descriptionId;
    }

    public String getDescriptionId(FluidStack stack) {
        return getDescriptionId();
    }

    public Component getDescription() {
        return Component.translatable(getDescriptionId());
    }

    public Component getDescription(FluidStack stack) {
        return Component.translatable(getDescriptionId(stack));
    }

    public double motionScale() {
        return motionScale;
    }

    public int getLightLevel() {
        return lightLevel;
    }

    public int getDensity() {
        return density;
    }

    public int getTemperature() {
        return temperature;
    }

    public int getViscosity() {
        return viscosity;
    }

    public boolean isLighterThanAir() {
        return density < 0;
    }

    public SoundEvent getSound(@Nullable Player player, BlockGetter level, BlockPos pos, SoundAction action) {
        return getSound(action);
    }

    public SoundEvent getSound(SoundAction action) {
        return sounds.get(action);
    }

    public ItemStack getBucket(FluidStack stack) {
        return new ItemStack(stack.getFluid().getBucket());
    }

    /** Applies viscosity-scaled damping and buoyancy to an item floating in this fluid. */
    public void setItemMovement(ItemEntity entity) {
        Vec3 velocity = entity.getDeltaMovement();
        double viscosityRatio = 1000.0 / Math.max(100, viscosity);
        double retention = Math.max(0.5, Math.min(0.99, 0.98 * viscosityRatio));
        double buoyancy = isLighterThanAir() ? 0.03 : (density < 1000 ? 0.01 : -0.002);
        entity.setDeltaMovement(velocity.x * retention, velocity.y * retention + buoyancy, velocity.z * retention);
    }

    /**
     * Moves a living entity inside this fluid. Returns {@code false} to delegate to vanilla water-like travel physics, and {@code true}
     * when custom movement was applied (for example for negative-density fluids that float upward or non-standard viscosity).
     */
    public boolean move(LivingEntity entity, Vec3 input, double gravity) {
        if (viscosity == 1000 && density >= 0) {
            return false;
        }
        double viscosityScale = 1000.0 / Math.max(100, viscosity);
        float moveSpeed = (float) Math.max(0.002, motionScale * 1.4 * viscosityScale * FluidPhysics.swimSpeed(entity));
        entity.moveRelative(moveSpeed, input);
        entity.move(MoverType.SELF, entity.getDeltaMovement());
        Vec3 velocity = entity.getDeltaMovement();
        double retention = Math.max(0.5, Math.min(0.9, 0.8 * viscosityScale));
        double sinkRate = gravity * (density >= 0 ? Math.min(1.5, density / 1000.0) : -0.5);
        double vertical = isLighterThanAir() ? Math.min(0.25, Math.max(0.04, velocity.y + 0.03)) : velocity.y - sinkRate;
        entity.setDeltaMovement(velocity.x * retention, vertical * retention, velocity.z * retention);
        entity.resetFallDistance();
        return true;
    }

    public boolean canSwim(LivingEntity entity) {
        return true;
    }

    public boolean isVaporizedOnPlacement(Level level, BlockPos pos, FluidStack stack) {
        //Vaporize when placed into fire or onto lava-adjacent hot blocks in Nether, matching high-temperature fluid behaviour
        if (temperature < 373) {
            return false;
        }
        return level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos).getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
    }

    public void onVaporize(@Nullable Player player, Level level, BlockPos pos, FluidStack stack) {
        level.levelEvent(player, 1504, pos, 0);
    }

    public int getTemperature(FluidState state, BlockGetter level, BlockPos pos) {
        return getTemperature();
    }

    public boolean canBePlacedInLevel(Level level, BlockPos pos, FluidStack stack) {
        return level.getBlockState(pos).canBeReplaced(stack.getFluid());
    }

    public static final class Properties {

        private String descriptionId = "";
        private double motionScale = 0.014;
        private int lightLevel;
        private int density = 1000;
        private int temperature = 300;
        private int viscosity = 1000;
        private final Map<SoundAction, SoundEvent> sounds = new HashMap<>();

        private Properties() {
        }

        public static Properties create() {
            return new Properties();
        }

        public Properties descriptionId(String descriptionId) {
            this.descriptionId = descriptionId;
            return this;
        }

        public Properties motionScale(double motionScale) {
            this.motionScale = motionScale;
            return this;
        }

        public Properties lightLevel(int lightLevel) {
            this.lightLevel = lightLevel;
            return this;
        }

        public Properties density(int density) {
            this.density = density;
            return this;
        }

        public Properties temperature(int temperature) {
            this.temperature = temperature;
            return this;
        }

        public Properties viscosity(int viscosity) {
            this.viscosity = viscosity;
            return this;
        }

        public Properties sound(SoundAction action, SoundEvent sound) {
            this.sounds.put(action, sound);
            return this;
        }
    }
}
