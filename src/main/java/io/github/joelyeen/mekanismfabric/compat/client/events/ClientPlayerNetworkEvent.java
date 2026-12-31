package io.github.joelyeen.mekanismfabric.compat.client.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;

public abstract class ClientPlayerNetworkEvent extends Event {

    public static class Clone extends ClientPlayerNetworkEvent {

        private final LocalPlayer oldPlayer;
        private final LocalPlayer newPlayer;

        public Clone(LocalPlayer oldPlayer, LocalPlayer newPlayer) {
            this.oldPlayer = oldPlayer;
            this.newPlayer = newPlayer;
        }

        public LocalPlayer getOldPlayer() {
            return oldPlayer;
        }

        public LocalPlayer getNewPlayer() {
            return newPlayer;
        }
    }

    public static class LoggingIn extends ClientPlayerNetworkEvent {

        private final Connection connection;

        public LoggingIn(Connection connection) {
            this.connection = connection;
        }

        public Connection getConnection() {
            return connection;
        }
    }

    public static class LoggingOut extends ClientPlayerNetworkEvent {

        private final Connection connection;

        public LoggingOut(Connection connection) {
            this.connection = connection;
        }

        public Connection getConnection() {
            return connection;
        }
    }
}
