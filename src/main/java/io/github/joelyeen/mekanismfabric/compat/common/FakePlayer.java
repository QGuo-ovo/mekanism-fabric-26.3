package io.github.joelyeen.mekanismfabric.compat.common;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.GameType;

/**
 * A server player that is not backed by a connection, like NeoForge's {@code FakePlayer}.
 * Must only be constructed and used on the owning server's main thread.
 */
public class FakePlayer extends ServerPlayer {

    public FakePlayer(ServerLevel level, GameProfile profile) {
        super(checkMainThread(level).getServer(), checkMainThread(level), profile, ClientInformation.createDefault());
        this.setGameMode(GameType.SURVIVAL);
    }

    private static ServerLevel checkMainThread(ServerLevel level) {
        if (level == null || level.getServer() == null) {
            throw new IllegalStateException("FakePlayer requires a running server level");
        }
        if (!level.getServer().isSameThread()) {
            throw new IllegalStateException("FakePlayer must be created on the server main thread, not " + Thread.currentThread().getName());
        }
        return level;
    }

    @Override
    public boolean isFakePlayer() {
        return true;
    }

    @Override
    public boolean canUseGameMasterBlocks() {
        return true;
    }

    @Override
    public PermissionSet permissions() {
        return PermissionSet.ALL_PERMISSIONS;
    }

    @Override
    public void tick() {
        //Fake players do not tick
    }
}
