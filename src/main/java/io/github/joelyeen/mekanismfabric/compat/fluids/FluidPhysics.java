package io.github.joelyeen.mekanismfabric.compat.fluids;

import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridges modded fluid physics onto vanilla's per-fluid {@code EntityFluidInteraction} trackers. Reflection failures
 * (including linkage errors during accessor initialization) fall back to inspecting block fluid states rather than
 * crashing entity movement or swimming code.
 */
public final class FluidPhysics {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/fluid-physics");
    private static volatile boolean failed;

    private FluidPhysics() {
    }

    public static boolean matches(Holder<?> holder, TagKey<?> tag) {
        if (holder == null || tag == null) {
            return false;
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        boolean is = holder.is((TagKey) tag);
        return is || (tag == FluidTags.WATER && holder.value() instanceof BaseFlowingFluid);
    }

    public static @Nullable FluidType getModdedFluidType(Entity entity) {
        Fluid fluid = deepestFluid(entity, null, new double[1]);
        return fluid instanceof BaseFlowingFluid base ? base.getFluidType() : null;
    }

    public static double getHeight(Entity entity, FluidType type) {
        double[] height = new double[1];
        deepestFluid(entity, fluid -> fluid.getFluidType() == type, height);
        return height[0];
    }

    private static @Nullable Fluid deepestFluid(Entity entity, @Nullable Predicate<Fluid> filter, double[] heightOut) {
        heightOut[0] = 0;
        if (!failed) {
            try {
                List<?> trackers = Accessors.trackerList(entity);
                Fluid best = null;
                double bestHeight = 0;
                for (Object tracker : trackers) {
                    double height = Accessors.height(tracker);
                    if (height <= bestHeight) {
                        continue;
                    }
                    Object holderObj = Accessors.fluidHolder(tracker);
                    if (holderObj instanceof Holder<?> holder && holder.value() instanceof Fluid fluid && (filter == null || filter.test(fluid))) {
                        best = fluid;
                        bestHeight = height;
                    }
                }
                heightOut[0] = bestHeight;
                if (best != null) {
                    return best;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                failed = true;
                LOGGER.warn("Could not read entity fluid interaction trackers, falling back to block fluid lookup", e);
            }
        }
        Fluid best = null;
        double bestHeight = 0;
        BlockPos feet = BlockPos.containing(entity.getX(), entity.getY(), entity.getZ());
        for (int dy = 0; dy < 3; dy++) {
            FluidState state = entity.level().getFluidState(feet.above(dy));
            if (!state.isEmpty()) {
                Fluid fluid = state.getType();
                double approxHeight = Math.max(0.0, Math.min(1.0, state.getHeight(entity.level(), feet.above(dy))));
                if (filter == null || filter.test(fluid)) {
                    best = fluid;
                    bestHeight = approxHeight;
                    break;
                }
            }
        }
        heightOut[0] = bestHeight;
        return best;
    }

    public static double swimSpeed(LivingEntity entity) {
        AttributeInstance attribute = entity.getAttribute(io.github.joelyeen.mekanismfabric.compat.common.NeoForgeMod.SWIM_SPEED);
        return attribute == null ? 1 : attribute.getValue();
    }

    private static final class Accessors {

        private static final Field INTERACTION;
        private static final Field TRACKERS;
        private static final Field TRACKER_FLUID;
        private static final Field TRACKER_HEIGHT;

        static {
            try {
                INTERACTION = field(Entity.class, "fluidInteraction");
                TRACKERS = field(INTERACTION.getType(), "fluidTrackers");
                Class<?> trackerClass = Class.forName("net.minecraft.world.entity.EntityFluidInteraction$Tracker");
                TRACKER_FLUID = field(trackerClass, "fluidType");
                TRACKER_HEIGHT = field(trackerClass, "height");
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Failed to initialize fluid tracker accessors", e);
            }
        }

        private static Field field(Class<?> type, String name) throws NoSuchFieldException {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }

        static List<?> trackerList(Entity entity) throws IllegalAccessException {
            Object interaction = INTERACTION.get(entity);
            return interaction == null ? List.of() : (List<?>) TRACKERS.get(interaction);
        }

        static double height(Object tracker) throws IllegalAccessException {
            return TRACKER_HEIGHT.getDouble(tracker);
        }

        static Object fluidHolder(Object tracker) throws IllegalAccessException {
            return TRACKER_FLUID.get(tracker);
        }
    }
}
