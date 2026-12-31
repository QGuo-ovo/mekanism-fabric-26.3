package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** Entry points for viewing living entity equipment slots as item handlers. */
public final class LivingEntityEquipmentWrapper {

    private LivingEntityEquipmentWrapper() {
    }

    public static ResourceHandler<ItemResource> of(LivingEntity entity, EquipmentSlot.Type type) {
        List<SlotItemAccess> slots = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == type) {
                slots.add(new EquipmentSlotItemAccess(entity, slot));
            }
        }
        return new SlotsResourceHandler(slots);
    }

    public static ResourceHandler<ItemResource> of(LivingEntity entity, EquipmentSlot slot) {
        return new SlotsResourceHandler(List.of(new EquipmentSlotItemAccess(entity, slot)));
    }
}
