// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
public class SREWeakArmorPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREWeakArmorPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("weak_armor"), SREWeakArmorPlayerComponent.class);
    private final Player player;
    private SREGameWorldComponent gameWorldComponent = null;
    public int weakArmor = 0;
    public int weakArmorTicks = -1;
    public Set<ResourceLocation> blockedDeathReasons = new HashSet<>();
    public boolean blockAllDeathReasons = false;
    public static final int DEFAULT_WEAK_ARMOR_DURATION = GameConstants.getInTicks(1, 0);
    public static final int VIAL_WEAK_ARMOR_DURATION = GameConstants.getInTicks(0, 20);
    public SREWeakArmorPlayerComponent(Player player) {
        this.player = player;
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
    }
    public int getWeakArmor() { return weakArmor; }
    public void giveWeakArmor(int durationTicks, Set<ResourceLocation> blockedReasons) {
        giveWeakArmor(durationTicks, blockedReasons, false);
    }
    public void giveWeakArmor(int durationTicks, Set<ResourceLocation> blockedReasons, boolean blockAll) {
        this.weakArmor += 1;
        if (this.weakArmor == 1) {
            this.weakArmorTicks = durationTicks;
            this.blockAllDeathReasons = blockAll;
            this.blockedDeathReasons = new HashSet<>(blockedReasons);
        } else {
            if (!blockAll) { this.blockedDeathReasons.addAll(blockedReasons); }
        }
        this.sync();
    }
    public void setWeakArmor(int layers, int durationTicks, Set<ResourceLocation> blockedReasons, boolean blockAll) {
        this.weakArmor = Math.max(0, layers);
        this.blockAllDeathReasons = blockAll;
        if (this.weakArmor > 0) {
            this.weakArmorTicks = durationTicks;
            this.blockedDeathReasons = new HashSet<>(blockedReasons);
        } else {
            this.weakArmorTicks = -1;
            this.blockedDeathReasons.clear();
        }
        this.sync();
    }
    public void giveWeakArmor() {
        Set<ResourceLocation> defaultBlocked = new HashSet<>();
        defaultBlocked.add(GameConstants.DeathReasons.KNIFE);
        giveWeakArmor(DEFAULT_WEAK_ARMOR_DURATION, defaultBlocked);
    }
    public boolean canBlockDeathReason(ResourceLocation deathReason) {
        if (this.weakArmor <= 0)
            return false;
        if (this.blockAllDeathReasons)
            return true;
        return blockedDeathReasons.contains(deathReason);
    }
    public void consumeWeakArmor() {
        this.weakArmor = Math.max(0, this.weakArmor - 1);
        if (this.weakArmor == 0) {
            this.weakArmorTicks = -1;
            this.blockedDeathReasons.clear();
            this.blockAllDeathReasons = false;
        }
        this.sync();
    }
    public void removeWeakArmor() { consumeWeakArmor(); }
    public void increaseWeakArmor(int layers) {
        if (this.weakArmor <= 0 || layers <= 0)
            return;
        this.weakArmor += layers;
        this.sync();
    }
    public void decreaseWeakArmor(int layers) {
        if (layers <= 0)
            return;
        this.weakArmor = Math.max(0, this.weakArmor - layers);
        if (this.weakArmor == 0) {
            this.weakArmorTicks = -1;
            this.blockedDeathReasons.clear();
            this.blockAllDeathReasons = false;
        }
        this.sync();
    }
    public void removeWeakArmor(int amount) { decreaseWeakArmor(amount); }
    @Override public boolean shouldSyncWith(ServerPlayer target) {
        if (target == this.player)
            return true;
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        if (gameWorldComponent != null) {
            var selfRole = gameWorldComponent.getRole(player);
            var targetRole = gameWorldComponent.getRole(target);
            if (targetRole != null && selfRole != null) {
                for (var t : SREArmorPlayerComponent.canSynced) {
                    if (t.test(Map.entry(targetRole, selfRole))) { return true; }
                }
            }
        }
        return false;
    }
    @Override public Player getPlayer() { return player; }
    public void sync() { KEY.sync(this.player); }
    public boolean checkIsGameRunning() {
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        return gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE);
    }
    @Override public void clientTick() {
        if (!checkIsGameRunning()) {
            this.weakArmor = 0;
            this.weakArmorTicks = -1;
            this.blockAllDeathReasons = false;
            return;
        }
    }
    @Override public void serverTick() {
        if (!checkIsGameRunning()) {
            this.weakArmor = 0;
            this.weakArmorTicks = -1;
            this.blockAllDeathReasons = false;
            return;
        }
        if (this.weakArmorTicks > 0) {
            this.weakArmorTicks--;
            if (this.weakArmorTicks <= 0) { this.removeWeakArmor(); }
        }
    }
    @Override public void init() {
        this.weakArmor = 0;
        this.weakArmorTicks = -1;
        this.blockedDeathReasons.clear();
        this.blockAllDeathReasons = false;
        this.sync();
    }
    @Override public void clear() {
        this.weakArmor = 0;
        this.weakArmorTicks = -1;
        this.blockedDeathReasons.clear();
        this.blockAllDeathReasons = false;
        this.sync();
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.weakArmor > 0) { tag.putInt("weakArmor", this.weakArmor); }
        if (this.weakArmorTicks >= 0) { tag.putInt("weakArmorTicks", this.weakArmorTicks); }
        tag.putBoolean("blockAllDeathReasons", this.blockAllDeathReasons);
        if (!this.blockedDeathReasons.isEmpty()) {
            ListTag list = new ListTag();
            for (ResourceLocation rl : this.blockedDeathReasons) { list.add(StringTag.valueOf(rl.toString())); }
            tag.put("blockedDeathReasons", list);
        }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.weakArmor = tag.contains("weakArmor") ? tag.getInt("weakArmor") : 0;
        this.weakArmorTicks = tag.contains("weakArmorTicks") ? tag.getInt("weakArmorTicks") : -1;
        this.blockAllDeathReasons = tag.contains("blockAllDeathReasons") && tag.getBoolean("blockAllDeathReasons");
        this.blockedDeathReasons.clear();
        if (tag.contains("blockedDeathReasons")) {
            ListTag list = tag.getList("blockedDeathReasons", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation rl = ResourceLocation.tryParse(list.getString(i));
                if (rl != null) { this.blockedDeathReasons.add(rl); }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
