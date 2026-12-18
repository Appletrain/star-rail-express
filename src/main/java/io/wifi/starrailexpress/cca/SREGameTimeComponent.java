// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.internal.BuiltinRoleClientHooks;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.CommonTickingComponent;
public class SREGameTimeComponent implements AutoSyncedComponent, CommonTickingComponent {
    public static final ComponentKey<SREGameTimeComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("time"),
            SREGameTimeComponent.class);
    public final Level world;
    public int resetTime = 0;
    public int time = 0;
    public long startWorldTick = 0;
    public boolean timeFrozen = false;
    public boolean levelGameTimeFrozen = false;
    public SREGameTimeComponent(Level world) { this.world = world; }
    public void sync() { KEY.sync(this.world); }
    public void reset() {
        this.startWorldTick = this.world.getGameTime();
        this.timeFrozen = false;
        this.setServerFrozen(false);
        this.setTime(this.resetTime);
        this.levelGameTimeFrozen = false;
    }
    public int getResetTime() { return this.resetTime; }
    public long getStartWorldTick() { return this.startWorldTick; }
    public void setLevelGameTimeFrozen(boolean frozen) { setLevelGameTimeFrozen(frozen, true); }
    public void setLevelGameTimeFrozen(boolean frozen, boolean sync) {
        levelGameTimeFrozen = frozen;
        if (sync)
            sync();
    }
    public void setServerFrozen(boolean frozen) { world.tickRateManager().setFrozen(frozen); }
    public void setTimeFrozen(boolean frozen) { setTimeFrozen(frozen, true); }
    public void setTimeFrozen(boolean frozen, boolean sync) {
        this.timeFrozen = frozen;
        if (sync)
            sync();
    }
    public boolean isTimeFrozen() { return this.timeFrozen || levelGameTimeFrozen || world.tickRateManager().isFrozen(); }
    @Override public void tick() {
        if (isTimeFrozen()) { return; }
        if (!SREGameWorldComponent.KEY.get(this.world).isRunning())
            return;
        if (this.time <= 0)
            return;
        this.time--;
        if (this.time % 600 == 0)
            this.sync();
    }
    public boolean hasTime() { return this.time > 0; }
    public int getTime() {
        return world.isClientSide ? BuiltinRoleClientHooks.get().displayTime(time) : time;
    }
    public void addTime(int time) { this.setTime(this.time + time); }
    public void setResetTime(int time) { this.resetTime = time; }
    public void setTime(int time) {
        this.time = time;
        this.sync();
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("frozen", this.timeFrozen);
        tag.putBoolean("lt_frozen", this.levelGameTimeFrozen);
        tag.putInt("resetTime", this.resetTime);
        tag.putInt("time", this.time);
        tag.putLong("startWorldTick", this.startWorldTick);
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.timeFrozen = tag.contains("frozen") && tag.getBoolean("frozen");
        this.levelGameTimeFrozen = tag.contains("lt_frozen") && tag.getBoolean("lt_frozen");
        this.resetTime = tag.contains("resetTime") ? tag.getInt("resetTime") : 0;
        this.time = tag.contains("time") ? tag.getInt("time") : 0;
        this.startWorldTick = tag.contains("startWorldTick") ? tag.getLong("startWorldTick") : 0L;
    }
}
