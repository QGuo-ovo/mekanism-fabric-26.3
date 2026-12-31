package io.github.joelyeen.mekanismfabric.compat.util;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class SavedDataTypes {

    private SavedDataTypes() {
    }

    /** Creates a vanilla {@link SavedDataType} for codec-backed Mekanism saved data without a dedicated data fixer. */
    public static <T extends SavedData> SavedDataType<T> create(Identifier id, Supplier<T> constructor, Codec<T> codec) {
        return new SavedDataType<>(id, constructor, codec, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    }
}
