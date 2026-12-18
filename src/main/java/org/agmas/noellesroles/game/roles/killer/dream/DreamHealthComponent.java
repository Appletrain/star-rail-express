// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.dream;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
public class DreamHealthComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DreamHealthComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "dream_health"), DreamHealthComponent.class, DreamHealthComponent::new);
    static {
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> {
            for (ServerPlayer p : serverLevel.getServer().getPlayerList().getPlayers()) {
                DreamHealthComponent comp = KEY.getNullable(p);
                if (comp != null) { comp.initWhenNecessary(); }
            }
        });
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            if (serverLevel.getServer() == null) return;
            for (ServerPlayer p : serverLevel.getServer().getPlayerList().getPlayers()) {
                DreamHealthComponent comp = KEY.getNullable(p);
                if (comp != null) { comp.initWhenNecessary(); }
            }
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim != null && !victim.level().isClientSide()) {
                DreamHealthComponent comp = KEY.getNullable(victim);
                if (comp != null) { comp.initWhenNecessary(); }
            }
        });
    }
    private final Player player;
    public int baseHealth;
    public long lastHurtGameTime;
    public DreamHealthComponent(Player player) {
        this.player = player;
        this.baseHealth = maxHealth();
    }
    public void initWhenNecessary() {
        if (this.baseHealth == maxHealth() && lastHurtGameTime == 0) { return; }
        init();
    }
    public static int maxHealth() { return Math.max(1, NoellesRolesConfig.HANDLER.instance().dreamMaxHealth); }
    private static int regenDelayTicks() { return NoellesRolesConfig.HANDLER.instance().dreamHealthRegenDelaySeconds * 20; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return true; }
    public void sync() { KEY.sync(player); }
    public void init(boolean sync) {
        int max = maxHealth();
        baseHealth = max;
        lastHurtGameTime = 0;
        if (sync)
            sync();
    }
    @Override public void init() { init(true); }
    @Override public void clear() { init(true); }
    public int getEffectiveHealth(long gameTime) {
        int max = maxHealth();
        if (baseHealth >= max || lastHurtGameTime <= 0) { return Math.min(baseHealth, max); }
        long regenStart = lastHurtGameTime + regenDelayTicks();
        if (gameTime <= regenStart) { return Math.max(0, baseHealth); }
        long regained = (gameTime - regenStart) / 20;
        return (int) Mth.clamp(baseHealth + regained, 0, max);
    }
    public boolean shouldShowBar(long gameTime) { return getEffectiveHealth(gameTime) < maxHealth(); }
    private static final java.util.List<java.util.function.ObjIntConsumer<Player>> DAMAGE_OBSERVERS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerSurvivingDamage(java.util.function.ObjIntConsumer<Player> observer) {
        DAMAGE_OBSERVERS.add(observer);
    }

    public boolean hurt(@Nullable ServerPlayer attacker, int damage, ResourceLocation deathReason) {
        if (!(player instanceof ServerPlayer sp) || damage <= 0) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        long gameTime = sp.level().getGameTime();
        int current = getEffectiveHealth(gameTime);
        baseHealth = current - damage;
        lastHurtGameTime = gameTime;
        if (baseHealth <= 0) {
            baseHealth = 0;
            sync();
            GameUtils.killPlayer(sp, true, attacker, deathReason);
            return true;
        }
        for (var observer : DAMAGE_OBSERVERS) observer.accept(sp, damage);
        sync();
        return true;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("baseHealth", baseHealth);
        tag.putLong("lastHurt", lastHurtGameTime);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        baseHealth = RoleComponent.getIntTagOrDefault(tag, "baseHealth", maxHealth());
        lastHurtGameTime = RoleComponent.getLongTagOrDefault(tag, "lastHurt", 0);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
}
