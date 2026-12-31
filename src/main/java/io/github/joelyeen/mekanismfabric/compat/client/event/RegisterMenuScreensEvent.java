package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

public class RegisterMenuScreensEvent extends Event implements IModBusEvent {

    public record Entry<M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>>(MenuType<M> type,
          MenuScreens.ScreenConstructor<M, U> constructor) {
    }

    private final List<Entry<?, ?>> entries = new ArrayList<>();

    @SuppressWarnings("unchecked")
    public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(MenuType<? extends M> type,
          MenuScreens.ScreenConstructor<M, U> constructor) {
        entries.add(new Entry<>((MenuType<M>) type, constructor));
    }

    public List<Entry<?, ?>> entries() {
        return entries;
    }
}
