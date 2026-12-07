// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.skincrawler;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.packet.SkincrawlerSkinS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class SkincrawlerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SkincrawlerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "skincrawler"), SkincrawlerPlayerComponent.class, SkincrawlerPlayerComponent::new);
    public static final int STEAL_COOLDOWN = 60 * 20;
    public static final int MAX_BLOCK_CHARGES = 1;
    private final Player player;
    public int stealCooldown;
    public UUID stolenSkin;
    public int blockCharges = MAX_BLOCK_CHARGES;
    public SkincrawlerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        broadcastClearSkin();
        stealCooldown = 0;
        stolenSkin = null;
        blockCharges = MAX_BLOCK_CHARGES;
        sync();
    }
    @Override public void clear() { init(); }
    private void broadcastClearSkin() {
        if (this.stolenSkin != null && player instanceof ServerPlayer sp && sp.getServer() != null) {
            for (ServerPlayer other : sp.getServer().getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(other, new SkincrawlerSkinS2CPacket(sp.getUUID(), null));
            }
        }
    }
    public void sync() { KEY.sync(player); }
    public boolean isActive() {
        if (player == null || player.level().isClientSide()) return false;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        return gw != null && gw.isRunning() && gw.isRole(player, ModRoles.SKINCRAWLER);
    }
    @Override public void serverTick() {
        if (!isActive() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (stealCooldown != 0 || stolenSkin != null) {
                broadcastClearSkin();
                stealCooldown = 0;
                stolenSkin = null;
                sync();
            }
            return;
        }
        if (stealCooldown > 0) {
            stealCooldown--;
            if (stealCooldown == 0 || stealCooldown % 200 == 0) { sync(); }
        }
    }
    @Override public void clientTick() {
        if (stealCooldown > 0) { stealCooldown--; }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("stealCooldown", stealCooldown);
        tag.putInt("blockCharges", blockCharges);
        if (stolenSkin != null) tag.putUUID("stolenSkin", stolenSkin);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        stealCooldown = tag.getInt("stealCooldown");
        blockCharges = tag.contains("blockCharges") ? tag.getInt("blockCharges") : MAX_BLOCK_CHARGES;
        stolenSkin = tag.hasUUID("stolenSkin") ? tag.getUUID("stolenSkin") : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
