package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.cauldron.CauldronInteractions;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Mod bus event for registering cauldron interactions into vanilla's cauldron dispatchers. */
public class RegisterCauldronInteractionEvent extends Event implements IModBusEvent {

    public static class Interaction extends RegisterCauldronInteractionEvent {

        public void registerToAll(TagKey<Item> items, CauldronInteraction interaction) {
            register(CauldronInteractions.EMPTY, items, interaction);
            register(CauldronInteractions.WATER, items, interaction);
            register(CauldronInteractions.LAVA, items, interaction);
            register(CauldronInteractions.POWDER_SNOW, items, interaction);
        }

        public void register(CauldronInteraction.Dispatcher dispatcher, TagKey<Item> items, CauldronInteraction interaction) {
            dispatcher.put(items, interaction);
        }

        public void registerToAll(Item item, CauldronInteraction interaction) {
            register(CauldronInteractions.EMPTY, item, interaction);
            register(CauldronInteractions.WATER, item, interaction);
            register(CauldronInteractions.LAVA, item, interaction);
            register(CauldronInteractions.POWDER_SNOW, item, interaction);
        }

        public void register(CauldronInteraction.Dispatcher dispatcher, Item item, CauldronInteraction interaction) {
            dispatcher.put(item, interaction);
        }
    }
}
