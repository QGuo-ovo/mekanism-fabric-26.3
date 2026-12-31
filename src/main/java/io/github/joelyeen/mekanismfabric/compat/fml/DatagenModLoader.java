package io.github.joelyeen.mekanismfabric.compat.fml;

/** Detects whether the game is running a data generation launch. */
public final class DatagenModLoader {

    private DatagenModLoader() {
    }

    public static boolean isRunningDataGen() {
        return Boolean.getBoolean("fabric-api.datagen")
                || Boolean.getBoolean("mekanism.datagen")
                || Boolean.getBoolean("fabric.datagen");
    }
}
