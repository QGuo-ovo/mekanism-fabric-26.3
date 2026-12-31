package io.github.joelyeen.mekanismfabric.compat.entity;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** Entities that serialize extra spawn data into their spawn packet payload. */
public interface IEntityWithComplexSpawn {

    void writeSpawnData(RegistryFriendlyByteBuf buffer);

    void readSpawnData(RegistryFriendlyByteBuf additionalData);
}
