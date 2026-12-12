// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.mirror;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;
public class MirrorPlayerCopy extends RemotePlayer {
    private final UUID sourceId;
    public MirrorPlayerCopy(ClientLevel level, GameProfile profile, UUID sourceId) {
        super(level, profile);
        this.sourceId = sourceId;
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setSilent(true);
    }
    public UUID getSourceId() { return this.sourceId; }
    @Override public @Nullable PlayerInfo getPlayerInfo() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.getPlayerInfo(this.sourceId);
    }
    @Override public void tick() {
    }
    @Override public void aiStep() {
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean shouldShowName() { return false; }
    @Override public boolean isSpectator() { return false; }
    @Override public boolean isCreative() { return false; }
}
