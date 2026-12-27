package io.github.joelyeen.mekanismfabric.mixin;

import io.github.joelyeen.mekanismfabric.compat.registry.DeferredHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Resolves a {@link DeferredHolder} passed to the holder based {@link ItemStackTemplate} constructor to the registry's real reference holder,
 * see {@link ItemStackHolderMixin}.
 */
@Mixin(ItemStackTemplate.class)
public abstract class ItemStackTemplateHolderMixin {

    @ModifyVariable(
          method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V",
          at = @At("HEAD"),
          argsOnly = true
    )
    private static Holder<Item> mekanism$resolveDeferredHolder(Holder<Item> holder) {
        return DeferredHolder.registryHolder(holder);
    }
}
