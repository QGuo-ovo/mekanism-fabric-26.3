package io.github.joelyeen.mekanismfabric.compat.util;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reads biome downfall, which is stored in a private climate settings record in 26.3. */
public final class BiomeHelper {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/BiomeHelper");
    @Nullable
    private static final MethodHandle CLIMATE_SETTINGS_GETTER;
    @Nullable
    private static final MethodHandle DOWNFALL_GETTER;

    static {
        MethodHandle settingsGetter = null;
        MethodHandle downfallGetter = null;
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(Biome.class, MethodHandles.lookup());
            Class<?> settingsClass = Class.forName("net.minecraft.world.level.biome.Biome$ClimateSettings");
            settingsGetter = lookup.findGetter(Biome.class, "climateSettings", settingsClass)
                  .asType(MethodType.methodType(Object.class, Biome.class));
            MethodHandle rawDownfall = MethodHandles.privateLookupIn(settingsClass, MethodHandles.lookup())
                  .findVirtual(settingsClass, "downfall", MethodType.methodType(float.class));
            downfallGetter = rawDownfall.asType(MethodType.methodType(float.class, Object.class));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.debug("Climate settings lookup unavailable, using precipitation fallback: {}", e.toString());
            settingsGetter = null;
            downfallGetter = null;
        }
        CLIMATE_SETTINGS_GETTER = settingsGetter;
        DOWNFALL_GETTER = downfallGetter;
    }

    private BiomeHelper() {
    }

    public static float downfall(Biome biome) {
        if (CLIMATE_SETTINGS_GETTER != null && DOWNFALL_GETTER != null) {
            try {
                Object settings = CLIMATE_SETTINGS_GETTER.invokeExact(biome);
                if (settings != null) {
                    return (float) DOWNFALL_GETTER.invokeExact(settings);
                }
            } catch (Throwable t) {
                LOGGER.debug("Unable to read biome downfall: {}", t.toString());
            }
        }
        return biome.hasPrecipitation() ? 0.5F : 0.0F;
    }
}
