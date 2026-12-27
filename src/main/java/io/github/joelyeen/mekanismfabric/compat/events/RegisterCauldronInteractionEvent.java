package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.cauldron.CauldronInteractions;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * Lets mods add cauldron interactions, like NeoForge's event of the same name. Posted on the mod bus from
 * {@code CompatBootstrap} after vanilla bootstrapped the cauldron dispatchers, so registrations land in the same maps
 * vanilla blocks look up at interaction time.
 */
public class RegisterCauldronInteractionEvent extends Event {

    public static class Interaction extends RegisterCauldronInteractionEvent {

        /** Registers the interaction for every item in the tag on all built-in cauldrons (empty, water, lava and powder snow). */
        public void registerToAll(TagKey<Item> items, CauldronInteraction interaction) {
            register(CauldronInteractions.EMPTY, items, interaction);
            register(CauldronInteractions.WATER, items, interaction);
            register(CauldronInteractions.LAVA, items, interaction);
            register(CauldronInteractions.POWDER_SNOW, items, interaction);
        }

        /** Registers the interaction for every item in the tag on a single cauldron dispatcher. */
        public void register(CauldronInteraction.Dispatcher dispatcher, TagKey<Item> items, CauldronInteraction interaction) {
            dispatcher.put(items, interaction);
        }

        /** Registers the interaction for a single item on all built-in cauldrons (empty, water, lava and powder snow). */
        public void registerToAll(Item item, CauldronInteraction interaction) {
            register(CauldronInteractions.EMPTY, item, interaction);
            register(CauldronInteractions.WATER, item, interaction);
            register(CauldronInteractions.LAVA, item, interaction);
            register(CauldronInteractions.POWDER_SNOW, item, interaction);
        }

        /** Registers the interaction for a single item on a single cauldron dispatcher. */
        public void register(CauldronInteraction.Dispatcher dispatcher, Item item, CauldronInteraction interaction) {
            dispatcher.put(item, interaction);
        }
    }
}
