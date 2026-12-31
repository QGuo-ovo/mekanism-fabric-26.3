package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** Mod bus event fired for each creative tab as its display and search lists are built. */
public class BuildCreativeModeTabContentsEvent extends Event implements CreativeModeTab.Output, IModBusEvent {

    private final CreativeModeTab tab;
    private final ResourceKey<CreativeModeTab> tabKey;
    private final CreativeModeTab.ItemDisplayParameters parameters;

    public BuildCreativeModeTabContentsEvent(CreativeModeTab tab, ResourceKey<CreativeModeTab> tabKey,
          CreativeModeTab.ItemDisplayParameters parameters) {
        this.tab = tab;
        this.tabKey = tabKey;
        this.parameters = parameters;
    }

    public CreativeModeTab getTab() {
        return tab;
    }

    public ResourceKey<CreativeModeTab> getTabKey() {
        return tabKey;
    }

    public CreativeModeTab.ItemDisplayParameters getParameters() {
        return parameters;
    }

    @Override
    public void accept(ItemStack stack, CreativeModeTab.TabVisibility visibility) {
        if (visibility != CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY) {
            tab.getDisplayItems().add(stack);
        }
        if (visibility != CreativeModeTab.TabVisibility.PARENT_TAB_ONLY) {
            tab.getSearchTabDisplayItems().add(stack);
        }
    }
}
