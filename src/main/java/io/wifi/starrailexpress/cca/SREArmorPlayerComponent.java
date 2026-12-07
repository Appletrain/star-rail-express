// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.Map;
import java.util.function.Predicate;
public class SREArmorPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREArmorPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "armor"), SREArmorPlayerComponent.class);
    private final Player player;
    private SREGameWorldComponent gameWorldComponent = null;
    public static ArrayList<Predicate<Map.Entry<SRERole, SRERole>>> canSynced = new ArrayList<>();
    public int armor = 0;
    public int timedArmorTicks = 0;
    public int getArmor() { return armor; }
    public void setArmor(int count) {
        this.armor = count;
        if (this.armor < 0)
            this.armor = 0;
        this.sync();
    }
    public void addArmor(int count) {
        this.armor += count;
        if (this.armor < 0)
            this.armor = 0;
        this.sync();
    }
    public void addArmor() {
        ++this.armor;
        this.sync();
    }
    public void addTimedArmor(int layers, int ticks, boolean stackArmor) {
        if (stackArmor) {
            this.armor += Math.max(0, layers);
        } else if (this.armor < 1) { this.armor = 1; }
        this.timedArmorTicks = ticks;
        this.sync();
    }
    public void setTimedArmor(int layers, int ticks) {
        this.armor = Math.max(0, layers);
        this.timedArmorTicks = this.armor > 0 ? ticks : 0;
        this.sync();
    }
    public void removeArmor() {
        --this.armor;
        this.sync();
    }
    public void removeArmor(int amount) {
        this.armor -= amount;
        this.sync();
    }
    public void init() {
        boolean dirty = this.armor != 0 || this.timedArmorTicks != 0;
        this.armor = 0;
        this.timedArmorTicks = 0;
        if (dirty) {
            this.sync();
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer target) {
        if (target == this.player)
            return true;
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        if (gameWorldComponent != null) {
            var selfRole = gameWorldComponent.getRole(player);
            var targetRole = gameWorldComponent.getRole(target);
            if (targetRole != null && selfRole != null) {
                for (var t : canSynced) {
                    if (t.test(Map.entry(targetRole, selfRole))) { return true; }
                }
            }
        }
        return false;
    }
    @Override public Player getPlayer() { return player; }
    public SREArmorPlayerComponent(Player player) {
        this.player = player;
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
    }
    public void sync() { KEY.sync(this.player); }
    public boolean checkIsGameRunning() {
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        return gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE);
    }
    public void clientTick() {
        if (!checkIsGameRunning()) {
            this.armor = 0;
            this.timedArmorTicks = 0;
            return;
        }
    }
    public static int tick_ = 0;
    public void serverTick() {
        if (!checkIsGameRunning()) {
            if (this.timedArmorTicks > 0) {
                this.timedArmorTicks = 0;
                this.armor = 0;
            }
            return;
        }
        if (this.timedArmorTicks > 0) {
            this.timedArmorTicks--;
            if (this.timedArmorTicks == 0 && this.armor > 0) {
                this.armor = 0;
                this.sync();
            }
        }
    }
    public boolean giveArmor() {
        if (this.armor < 1)
            armor = 1;
        this.sync();
        return true;
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.armor > 0)
            tag.putInt("armor", this.armor);
        if (this.timedArmorTicks > 0)
            tag.putInt("timedArmorTicks", this.timedArmorTicks);
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.armor = tag.contains("armor") ? tag.getInt("armor") : 0;
        this.timedArmorTicks = tag.contains("timedArmorTicks") ? tag.getInt("timedArmorTicks") : 0;
    }
    @Override public void clear() {
        this.armor = 0;
        this.timedArmorTicks = 0;
        this.sync();
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
