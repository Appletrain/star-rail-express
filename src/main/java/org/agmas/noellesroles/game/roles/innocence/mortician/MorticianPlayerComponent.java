// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.mortician;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
public class MorticianPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public int morticianItemsTaken = 0;
    public boolean morticianLooting = false;
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MorticianPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "mortician"), MorticianPlayerComponent.class, MorticianPlayerComponent::new);
    public static final int ABILITY_COOLDOWN = 120 * 20;
    public static final double SEE_RANGE = 10.0;
    public static final double SEE_RANGE_Y = 3.0;
    private final Player player;
    public int cooldown = 0;
    public Set<UUID> openedCorpses = new HashSet<>();
    public MorticianPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.morticianItemsTaken = 0;
        this.morticianLooting = false;
        this.cooldown = 0;
        this.openedCorpses.clear();
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean canOpenCorpse(UUID corpseUuid) {
        if (cooldown > 0) { return false; }
        return !openedCorpses.contains(corpseUuid);
    }
    public void onCorpseOpened(UUID corpseUuid) {
        if (corpseUuid == null || (player != null && player.level().isClientSide()) || this.morticianItemsTaken <= 0) {
            return;
        }
        openedCorpses.add(corpseUuid);
        cooldown = ABILITY_COOLDOWN;
        this.sync();
    }
    public int getRemainingCooldown() { return (cooldown + 19) / 20; }
    public boolean hasOpenedCorpse(UUID corpseUuid) { return openedCorpses.contains(corpseUuid); }
    public boolean isCooldownReady() { return cooldown <= 0; }
    public void sync() { KEY.sync(this.player); }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void clientTick() {
        if (cooldown > 1) { cooldown--; }
    }
    public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.MORTICIAN)) { return; }
        if (!gameWorld.isRunning()) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        if (cooldown > 0) {
            cooldown--;
            if (cooldown % 200 == 0 || cooldown == 0) { sync(); }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        ListTag corpseList = new ListTag();
        for (UUID uuid : openedCorpses) {
            CompoundTag uuidTag = new CompoundTag();
            uuidTag.putUUID("uuid", uuid);
            corpseList.add(uuidTag);
        }
        tag.put("openedCorpses", corpseList);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.getInt("cooldown");
        this.openedCorpses.clear();
        if (tag.contains("openedCorpses", Tag.TAG_LIST)) {
            ListTag corpseList = tag.getList("openedCorpses", Tag.TAG_COMPOUND);
            for (int i = 0; i < corpseList.size(); i++) {
                CompoundTag uuidTag = corpseList.getCompound(i);
                UUID uuid = uuidTag.getUUID("uuid");
                this.openedCorpses.add(uuid);
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
