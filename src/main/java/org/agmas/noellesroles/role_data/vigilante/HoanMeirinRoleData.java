// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role_data.vigilante;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
public class HoanMeirinRoleData extends SimpleRoleData {
    public HoanMeirinRoleData(RoleDataContext context) { super(context); }
    public int cooldown = 0;
    public int loneyTime = 0;
    public boolean ownArmorGranted = false;
    @Override public void init() {
        this.cooldown = 0;
        this.loneyTime = 0;
        this.ownArmorGranted = false;
        if (player != null && !player.level().isClientSide()) {
            SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
            armor.addArmor(1);
            this.ownArmorGranted = true;
            this.sync();
        }
    }
    @Override public void clear() {
        this.cooldown = 0;
        this.loneyTime = 0;
        if (player != null && !player.level().isClientSide()) {
            if (this.ownArmorGranted) {
                SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
                if (armor.getArmor() > 0) {
                    armor.addArmor(-1);
                }
                this.ownArmorGranted = false;
            }
            this.sync();
        }
    }
    public void setCooldown(int ticks) {
        this.cooldown = ticks;
        this.sync();
    }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, RedHouseRoles.HOAN_MEIRIN)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        boolean shouldSync = false;
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 400 == 0 || this.cooldown == 0) { shouldSync = true; }
        }
        int nearByPlayerCount = 0;
        for (var p : serverPlayer.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (p.getUUID().equals(serverPlayer.getUUID()))
                continue;
            if (p.distanceToSqr(serverPlayer) <= 25.0D) {
                nearByPlayerCount++;
                break;
            }
        }
        if (nearByPlayerCount <= 0) {
            this.loneyTime++;
            if (this.loneyTime % 200 == 0) { shouldSync = true; }
        } else if (this.loneyTime > 0) {
            this.loneyTime = 0;
            shouldSync = true;
        }
        if (this.loneyTime == 45 * 20) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.hoan_meirin.tip_for_loney").withStyle(ChatFormatting.YELLOW), true);
        }
        if (this.loneyTime >= 60 * 20) {
            killPlayerBecauseLonely();
            return;
        }
        if (shouldSync)
            this.sync();
    }
    public void killPlayerBecauseLonely() {
        this.loneyTime = 0;
        GameUtils.killPlayer(player, true, null, Noellesroles.id("hoan_meirin_lonely"));
        this.sync();
    }
    @Override public void clientTick() {
        if (player == null || !player.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, RedHouseRoles.HOAN_MEIRIN)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (this.cooldown > 1) { this.cooldown--; }
        int nearByPlayerCount = 0;
        for (var p : this.player.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (player.getUUID().equals(p.getUUID()))
                continue;
            if (p.distanceToSqr(player) <= 25.0D) {
                nearByPlayerCount++;
                break;
            }
        }
        if (nearByPlayerCount <= 0) {
            this.loneyTime++;
        } else { this.loneyTime = 0; }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("loneyTime", this.loneyTime);
        tag.putBoolean("ownArmorGranted", this.ownArmorGranted);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.loneyTime = tag.contains("loneyTime") ? tag.getInt("loneyTime") : 0;
        this.ownArmorGranted = tag.getBoolean("ownArmorGranted");
    }
}
