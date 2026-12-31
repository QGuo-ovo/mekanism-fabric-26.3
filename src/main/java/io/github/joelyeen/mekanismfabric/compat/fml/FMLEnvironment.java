package io.github.joelyeen.mekanismfabric.compat.fml;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/** Physical environment of this process (dedicated server vs client), backed by FabricLoader. */
public final class FMLEnvironment {

    private static final Dist DIST = FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT
            ? Dist.CLIENT : Dist.DEDICATED_SERVER;

    private FMLEnvironment() {
    }

    public static Dist getDist() {
        return DIST;
    }

    public static boolean isProduction() {
        return !FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    public static boolean isClient() {
        return DIST.isClient();
    }

    public static boolean isDedicatedServer() {
        return DIST.isDedicatedServer();
    }
}
