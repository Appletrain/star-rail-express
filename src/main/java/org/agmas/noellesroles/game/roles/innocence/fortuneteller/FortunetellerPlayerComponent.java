// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fortuneteller;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.UUID;
public class FortunetellerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<FortunetellerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "fortuneteller"), FortunetellerPlayerComponent.class, FortunetellerPlayerComponent::new);
    private final Player player;
    public ArrayList<ProtectedInfo> protectedPlayers = new ArrayList<>();
    public static final int MAX_PROTECT_TIME = 120 * 20;
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.protectedPlayers.clear();
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public FortunetellerPlayerComponent(Player player) { this.player = player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public void sync() { KEY.sync(this.player); }
    public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.FORTUNETELLER)) {
            return;
        }
        for (var ppi : protectedPlayers) {
            if (ppi.time > 1)
                ppi.time--;
        }
    }
    public void protectPlayer(Player target) { tryProtectPlayer(target, 0); }
    public boolean tryBuyProtection(Player target) { return tryProtectPlayer(target, 200); }
    private boolean tryProtectPlayer(Player target, int cost) {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.FORTUNETELLER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (target == null || target == serverPlayer || target.level() != serverPlayer.level()
                || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return false;
        }
        if (cost > 0) {
            var shop = SREPlayerShopComponent.KEY.get(serverPlayer);
            if (shop.balance < cost) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds")
                        .withStyle(ChatFormatting.RED), true);
                return false;
            }
            shop.award(-cost, LedgerCategory.MODIFIER_EFFECT);
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        UUID puid = target.getUUID();
        protectedPlayers.removeIf(p -> puid.equals(p.player));
        protectedPlayers.add(new ProtectedInfo(puid, MAX_PROTECT_TIME));
        player.displayClientMessage(Component.translatable("message.fortuneteller.protected", target.getDisplayName())
                .withStyle(ChatFormatting.GOLD), true);
        target.displayClientMessage(Component.translatable("message.fortuneteller.been_protected", player.getDisplayName())
                        .withStyle(ChatFormatting.GOLD), true);
        this.sync();
        return true;
    }
    public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRole(player, ModRoles.FORTUNETELLER)) { return; }
        if (!gameWorld.isRunning()) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        boolean shouldSync = false;
        boolean shouldDelete = false;
        if (!protectedPlayers.isEmpty() && player.level().getGameTime() % 200 == 0)
            shouldSync = true;
        for (var ppi : protectedPlayers) {
            ppi.time--;
            if (ppi.time <= 0) {
                shouldDelete = true;
                shouldSync = true;
            }
        }
        if (player.level().getGameTime() % 40 == 0 || shouldDelete) {
            int beforeSize = protectedPlayers.size();
            protectedPlayers.removeIf((ppi) -> {
                if (ppi.player == null) { return true; }
                Player tp = this.player.level().getPlayerByUUID(ppi.player);
                if (tp == null || tp.level() != this.player.level() || !GameUtils.isPlayerAliveAndSurvival(tp)) {
                    return true;
                }
                return ppi.time <= 0;
            });
            if (protectedPlayers.size() != beforeSize) {
                shouldSync = true;
            }
        }
        if (shouldSync)
            this.sync();
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag targetListTag = new ListTag();
        for (ProtectedInfo targetInfo : protectedPlayers) {
            CompoundTag targetTag = new CompoundTag();
            if (targetInfo.player != null) { targetTag.putUUID("player", targetInfo.player); }
            if (targetInfo.time >= 0) { targetTag.putInt("time", targetInfo.time); }
            targetListTag.add(targetTag);
        }
        tag.put("targetList", targetListTag);
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        protectedPlayers.clear();
        if (tag.contains("targetList")) {
            ListTag targetListTag = tag.getList("targetList", Tag.TAG_COMPOUND);
            for (int i = 0; i < targetListTag.size(); i++) {
                CompoundTag targetTag = targetListTag.getCompound(i);
                UUID targetPlayer = targetTag.hasUUID("player") ? targetTag.getUUID("player") : null;
                int time = targetTag.contains("time") ? targetTag.getInt("time") : 0;
                if (targetPlayer != null) {
                    protectedPlayers.add(new ProtectedInfo(targetPlayer, time));
                }
            }
        }
    }
    public static class ProtectedInfo {
        public UUID player;
        public int time;
        public ProtectedInfo(UUID player, int time) {
            this.player = player;
            this.time = time;
        }
    }
    public boolean hasProtected(Player player2) {
        if (player2 == null) { return false; }
        return this.protectedPlayers.stream().anyMatch((p) -> p.time > 0 && player2.getUUID().equals(p.player));
    }
    public boolean triggerProtect(Player player2) {
        if (player2 == null || this.player == null || player2.level() != this.player.level()) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(this.player, ModRoles.FORTUNETELLER)) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(this.player) || !GameUtils.isPlayerAliveAndSurvival(player2)) {
            return false;
        }
        if (hasProtected(player2)) {
            this.protectedPlayers.removeIf((p) -> player2.getUUID().equals(p.player));
            double x = player.getX();
            double y = player.getY();
            double z = player.getZ();
            player2.displayClientMessage(Component.translatable("message.fortuneteller.protection_active_self")
                    .withStyle(ChatFormatting.AQUA), true);
            player.displayClientMessage(
                    Component.translatable("message.fortuneteller.protection_active_role", player2.getDisplayName())
                            .withStyle(ChatFormatting.AQUA), true);
            if (player2 instanceof ServerPlayer targetSp && this.player.level() instanceof ServerLevel targetLevel) {
                targetSp.fallDistance = 0.0F;
                targetSp.setDeltaMovement(Vec3.ZERO);
                targetSp.teleportTo(targetLevel, x, y, z, targetSp.getYRot(), targetSp.getXRot());
            } else {
                player2.fallDistance = 0.0F;
                player2.teleportTo(x, y, z);
            }
            this.sync();
            return true;
        }
        return false;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
