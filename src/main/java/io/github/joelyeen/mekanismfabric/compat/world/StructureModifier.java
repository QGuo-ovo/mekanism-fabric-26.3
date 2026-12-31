package io.github.joelyeen.mekanismfabric.compat.world;

import com.mojang.serialization.MapCodec;

/** Base contract for serializable NeoForge-style structure modifiers. */
public interface StructureModifier {

    MapCodec<? extends StructureModifier> codec();
}
