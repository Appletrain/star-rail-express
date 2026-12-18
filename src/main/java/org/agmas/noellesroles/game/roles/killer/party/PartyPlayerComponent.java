// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.party;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
public class PartyPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PartyPlayerComponent> KEY = ModComponents.PARTY;
    private final Player player;
    public Set<UUID> affectedTargets = new HashSet<>();
    public int pendingPartySoundTicks = 0;
    private BlockPos pendingPartySoundPos;
    private int threshold = 3;
    private int initialPlayerCount = 0;
    private boolean thresholdInitialized = false;
    public PartyPlayerComponent(Player player) { this.player = player; }
    public Player getPlayer() { return player; }
    public void sync() { KEY.sync(this.player); }
    public void initThreshold(int initialPlayerCount) {
        if (this.thresholdInitialized) { return; }
        this.initialPlayerCount = initialPlayerCount;
        this.threshold = Math.max(3, initialPlayerCount / 5);
        this.thresholdInitialized = true;
        sync();
    }
    public int getThreshold() {
        if (!thresholdInitialized || initialPlayerCount == 0) { return threshold; }
        return threshold;
    }
    public void resetThresholdInitialization() {
        this.thresholdInitialized = false;
        this.initialPlayerCount = 0;
    }
    @Override public void init() {
        affectedTargets.clear();
        pendingPartySoundTicks = 0;
        pendingPartySoundPos = null;
        threshold = 3;
        initialPlayerCount = 0;
        thresholdInitialized = false;
        sync();
    }
    @Override public void clear() { init(); }
    public void schedulePartySound(int delayTicks) {
        this.pendingPartySoundTicks = delayTicks;
        this.pendingPartySoundPos = player.blockPosition();
        sync();
    }
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(sp, ModRoles.PARTY_KILLER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (pendingPartySoundTicks > 0 || pendingPartySoundPos != null) {
                pendingPartySoundTicks = 0;
                pendingPartySoundPos = null;
                sync();
            }
            return;
        }
        if (pendingPartySoundTicks > 0) {
            pendingPartySoundTicks--;
            if (pendingPartySoundTicks == 0) {
                if (pendingPartySoundPos != null) {
                    ServerLevel level = (ServerLevel) sp.level();
                    level.playSound(null, pendingPartySoundPos, NRSounds.PARTY_SKILL, SoundSource.PLAYERS, 1.2F, 1.0F);
                    pendingPartySoundPos = null;
                }
                sync();
            }
        }
    }
    public boolean addAffectedTarget(UUID target) {
        if (target == null) return false;
        boolean added = affectedTargets.add(target);
        if (added) sync();
        return added;
    }
    public int getCount() { return affectedTargets.size(); }
    @Deprecated
    public void setThreshold(int threshold) {
        this.threshold = threshold;
        sync();
    }
    public static void triggerPartyTime(ServerLevel level, ServerPlayer initiator) {
        if (level == null || initiator == null) return;
        var server = level.getServer();
        if (server == null) return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        if (gw == null || !gw.isRunning() || !gw.isRole(initiator, ModRoles.PARTY_KILLER)
                || !GameUtils.isPlayerAliveAndSurvival(initiator)) return;
        var players = server.getPlayerList().getPlayers();
        for (Player p : players) {
            if (!(p instanceof ServerPlayer sp)) continue;
            if (sp.level() != level || !GameUtils.isPlayerAliveAndSurvival(sp)) continue;
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            net.minecraft.world.entity.projectile.FireworkRocketEntity fre = new net.minecraft.world.entity.projectile.FireworkRocketEntity(level, sp.getX(), sp.getY() + 1.0D, sp.getZ(), rocket);
            level.addFreshEntity(fre);
            var role = gw.getRole(sp);
            boolean isKiller = role != null && role.canUseKiller();
            if (isKiller || sp.equals(initiator)) {
                HashSet<Item> copy = new HashSet<>(sp.getCooldowns().cooldowns.keySet());
                for (Item item : copy) { sp.getCooldowns().removeCooldown(item); }
            }
            if (isKiller) {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
                if (gw.isRole(sp, ModRoles.PARTY_KILLER)) {
                    shop.award(125, LedgerCategory.MODIFIER_EFFECT);
                } else { shop.award(60, LedgerCategory.MODIFIER_EFFECT); }
                shop.sync();
            }
        }
        for (Player p : players) {
            if (p.level() == level) {
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noellesroles.party.party_time_started"), true);
            }
        }
    }
    public void clearCount() {
        this.affectedTargets.clear();
        sync();
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("pendingPartySoundTicks", this.pendingPartySoundTicks);
        if (this.pendingPartySoundPos != null) {
            tag.putIntArray("pendingPartySoundPos", java.util.List.of(this.pendingPartySoundPos.getX(),
                this.pendingPartySoundPos.getY(), this.pendingPartySoundPos.getZ()
            ));
        }
        tag.putInt("threshold", this.threshold);
        tag.putInt("initialPlayerCount", this.initialPlayerCount);
        tag.putBoolean("thresholdInitialized", this.thresholdInitialized);
        CompoundTag targetsTag = new CompoundTag();
        int i = 0;
        for (UUID u : this.affectedTargets) {
            targetsTag.putUUID("t_" + i, u);
            i++;
        }
        targetsTag.putInt("size", i);
        tag.put("affectedTargets", targetsTag);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.pendingPartySoundTicks = tag.contains("pendingPartySoundTicks") ? tag.getInt("pendingPartySoundTicks") : 0;
        if (tag.contains("pendingPartySoundPos")) {
            int[] pos = tag.getIntArray("pendingPartySoundPos");
            if (pos.length == 3) { this.pendingPartySoundPos = new BlockPos(pos[0], pos[1], pos[2]); }
        } else { this.pendingPartySoundPos = null; }
        this.threshold = tag.contains("threshold") ? tag.getInt("threshold") : 3;
        this.initialPlayerCount = tag.contains("initialPlayerCount") ? tag.getInt("initialPlayerCount") : 0;
        this.thresholdInitialized = tag.contains("thresholdInitialized") ? tag.getBoolean("thresholdInitialized") : false;
        this.affectedTargets.clear();
        if (tag.contains("affectedTargets")) {
            CompoundTag targetsTag = tag.getCompound("affectedTargets");
            int size = targetsTag.contains("size") ? targetsTag.getInt("size") : 0;
            for (int i = 0; i < size; i++) {
                String key = "t_" + i;
                if (targetsTag.hasUUID(key)) { this.affectedTargets.add(targetsTag.getUUID(key)); }
            }
        }
    }
    @Override public void readFromNbt(CompoundTag tag, Provider registryLookup) {}
    @Override public void writeToNbt(CompoundTag tag, Provider registryLookup) {}
}
