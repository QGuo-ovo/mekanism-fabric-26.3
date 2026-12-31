package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.Objects;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

/** Mod bus event that lets listeners modify items' default components through Fabric's {@link DefaultItemComponentEvents}. */
public class ModifyDefaultComponentsEvent extends Event implements IModBusEvent {

    @FunctionalInterface
    public interface Modifier {

        void modify(DataComponentMap.Builder components, HolderLookup.Provider registries, Item item);
    }

    private final DefaultItemComponentEvents.ModifyContext context;

    public ModifyDefaultComponentsEvent(DefaultItemComponentEvents.ModifyContext context) {
        this.context = context;
    }

    public void modify(ItemLike item, Modifier modifier) {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(modifier, "modifier");
        Item target = item.asItem();
        context.modify(target, (builder, registries, modifiedItem) -> modifier.modify(builder, registries, modifiedItem));
    }
}
