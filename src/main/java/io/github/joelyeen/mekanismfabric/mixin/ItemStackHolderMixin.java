package io.github.joelyeen.mekanismfabric.mixin;

import io.github.joelyeen.mekanismfabric.compat.registry.DeferredHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Resolves a {@link DeferredHolder} passed to the holder based {@link ItemStack} constructor to the registry's real reference holder.
 * <p>
 * Mekanism's registry objects implement {@link Holder} as well as {@code ItemLike}, so overload resolution picks the holder constructor
 * whenever one is passed alongside components (modules, upgrades, mob equipment, catalyst slot displays, ...). A deferred holder cannot be
 * serialized by vanilla's item stack codec ("Unregistered holder"), which breaks JEI history, entity equipment saving and item saving.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackHolderMixin {

    @ModifyVariable(
          method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/PatchedDataComponentMap;)V",
          at = @At("HEAD"),
          argsOnly = true
    )
    private static Holder<Item> mekanism$resolveDeferredHolder(Holder<Item> holder) {
        return DeferredHolder.registryHolder(holder);
    }
}
