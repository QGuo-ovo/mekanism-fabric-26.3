package io.github.joelyeen.mekanismfabric.compat.capabilities;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import java.util.Objects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Mod-bus event dispatched once after registries are populated for registering capability providers. */
public class RegisterCapabilitiesEvent extends Event {

    public <T, C> void registerBlock(BlockCapability<T, C> capability, IBlockCapabilityProvider<T, C> provider, Block... blocks) {
        Objects.requireNonNull(capability, "capability");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(blocks, "blocks");
        if (blocks.length == 0) {
            throw new IllegalArgumentException("At least one block must be given");
        }
        for (Block block : blocks) {
            CapabilityRegistry.addBlock(capability, provider, Objects.requireNonNull(block, "block"));
        }
    }

    public <T, C, BE extends BlockEntity> void registerBlockEntity(BlockCapability<T, C> capability, BlockEntityType<BE> type,
          ICapabilityProvider<? super BE, C, T> provider) {
        Objects.requireNonNull(capability, "capability");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(provider, "provider");
        CapabilityRegistry.addBlockEntity(capability, provider, type);
    }

    public <T, C> void registerItem(ItemCapability<T, C> capability, ICapabilityProvider<ItemStack, C, T> provider, ItemLike... items) {
        Objects.requireNonNull(capability, "capability");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(items, "items");
        if (items.length == 0) {
            throw new IllegalArgumentException("At least one item must be given");
        }
        for (ItemLike item : items) {
            CapabilityRegistry.addItem(capability, provider, Objects.requireNonNull(item, "item"));
        }
    }

    @SuppressWarnings("unchecked")
    public <T, C, E extends Entity> void registerEntity(EntityCapability<T, C> capability, EntityType<E> type, ICapabilityProvider<? super E, C, T> provider) {
        Objects.requireNonNull(capability, "capability");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(provider, "provider");
        CapabilityRegistry.addEntity(capability, (ICapabilityProvider<Entity, C, T>) provider, type);
    }

    public void setProxyable(BlockCapability<?, ?> capability) {
        CapabilityRegistry.markProxyable(Objects.requireNonNull(capability, "capability"));
    }
}
