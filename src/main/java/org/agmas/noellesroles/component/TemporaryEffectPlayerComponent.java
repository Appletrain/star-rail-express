// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.component;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class TemporaryEffectPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<TemporaryEffectPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "temporary_effect"), TemporaryEffectPlayerComponent.class, TemporaryEffectPlayerComponent::new);
    private final Player player;
    private float staminaBoost = 0f;
    private int dogskinPlasterProtectionEnd = 0;
    private int heliumEndTick = 0;
    public TemporaryEffectPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public void sync() { KEY.sync(player); }
    @Override public boolean shouldSyncWith(net.minecraft.server.level.ServerPlayer player) { return player == this.player; }
    @Override public void init() {
        boolean dirty = this.staminaBoost != 0f || this.dogskinPlasterProtectionEnd != 0 || this.heliumEndTick != 0;
        this.staminaBoost = 0f;
        this.dogskinPlasterProtectionEnd = 0;
        this.heliumEndTick = 0;
        if (dirty) {
            this.sync();
        }
    }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        if (dogskinPlasterProtectionEnd > 0 && player.level().getGameTime() >= dogskinPlasterProtectionEnd) {
            dogskinPlasterProtectionEnd = 0;
            this.sync();
        }
        if (hasDogskinPlasterProtection()) {
            io.wifi.starrailexpress.cca.SREPlayerMoodComponent mood =
                io.wifi.starrailexpress.cca.SREPlayerMoodComponent.KEY.get(player);
            mood.setMood(mood.getMood() + io.wifi.starrailexpress.game.GameConstants.MOOD_DRAIN);
        }
        if (heliumEndTick > 0 && player.level().getGameTime() >= heliumEndTick) {
            heliumEndTick = 0;
            this.sync();
        }
    }
    public void addStaminaBoost(float boostInTicks) {
        this.staminaBoost += boostInTicks;
        this.sync();
    }
    public float getStaminaBoost() { return staminaBoost; }
    public void setDogskinPlasterProtection(int duration) {
        this.dogskinPlasterProtectionEnd = (int) player.level().getGameTime() + duration * 20;
        this.sync();
    }
    public void setHeliumEffect(int durationSeconds) {
        this.heliumEndTick = (int) player.level().getGameTime() + durationSeconds * 20;
        this.sync();
    }
    public boolean hasHeliumEffect() { return heliumEndTick > 0 && player.level().getGameTime() < heliumEndTick; }
    public int getRemainingHeliumTicks() {
        if (heliumEndTick <= 0) { return 0; }
        long remaining = heliumEndTick - player.level().getGameTime();
        return remaining > 0 ? (int) remaining : 0;
    }
    public boolean hasDogskinPlasterProtection() {
        return dogskinPlasterProtectionEnd > 0 && player.level().getGameTime() < dogskinPlasterProtectionEnd;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        tag.putFloat("stamina_boost", staminaBoost);
        tag.putInt("dogskin_plaster_protection", dogskinPlasterProtectionEnd);
        tag.putInt("helium_end_tick", heliumEndTick);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        this.staminaBoost = tag.contains("stamina_boost") ? tag.getFloat("stamina_boost") : 0f;
        this.dogskinPlasterProtectionEnd = tag.contains("dogskin_plaster_protection") ? tag.getInt("dogskin_plaster_protection") : 0;
        this.heliumEndTick = tag.contains("helium_end_tick") ? tag.getInt("helium_end_tick") : 0;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
