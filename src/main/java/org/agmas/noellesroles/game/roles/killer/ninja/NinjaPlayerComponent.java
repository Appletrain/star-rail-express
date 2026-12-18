// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.ninja;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class NinjaPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<NinjaPlayerComponent> KEY = ModComponents.NINJA;
    private static final int ABILITY_COOLDOWN = 300 * 20;
    private static final int ABILITY_DURATION = 2 * 20 + 10;
    private static final int BOUNTY_AMOUNT = 100;
    private final Player player;
    public int cooldown = 0;
    public int duration = 0;
    public boolean hasShield = false;
    public boolean shieldUsed = false;
    public boolean isOnCooldown() { return cooldown > 0; }
    public boolean isAbilityActive() { return duration > 0; }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public float getDurationSeconds() { return duration / 20.0f; }
    public NinjaPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.cooldown = 0;
        this.duration = 0;
        this.hasShield = false;
        this.shieldUsed = false;
        sync();
    }
    @Override public void clear() { init(); }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return this.player == target; }
    public void sync() { KEY.sync(this.player); }
    public boolean canUseAbility() { return cooldown <= 0 && duration <= 0 && !hasShield; }
    public void clearShieldAndState() {
        boolean dirty = this.cooldown != 0 || this.duration != 0 || this.hasShield || this.shieldUsed;
        this.cooldown = 0;
        this.duration = 0;
        this.hasShield = false;
        this.shieldUsed = false;
        if (dirty) { sync(); }
    }
    public boolean useAbility() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(player, ModRoles.NINJA))
            return false;
        if (!canUseAbility()) {
            if (player instanceof ServerPlayer sp && cooldown > 0) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.ninja.block_cooldown", (cooldown + 19) / 20)
                                .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        this.hasShield = true;
        this.shieldUsed = false;
        this.duration = ABILITY_DURATION;
        sync();
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.ninja.block_activate")
                            .withStyle(ChatFormatting.GREEN), true);
        }
        return true;
    }
    public boolean tryBlockDamage() {
        if (hasShield && !shieldUsed) {
            this.shieldUsed = true;
            this.hasShield = false;
            this.duration = 0;
            this.cooldown = ABILITY_COOLDOWN;
            sync();
            player.level().playSound(null, player.blockPosition(), TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.PLAYERS, 1.0F, 0.8F);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.ninja.block_success")
                                .withStyle(ChatFormatting.GOLD), true);
            }
            return true;
        }
        return false;
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.NINJA)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            clearShieldAndState();
            return;
        }
        if (duration > 0) {
            duration--;
            if (duration <= 0) {
                hasShield = false;
                shieldUsed = false;
                cooldown = ABILITY_COOLDOWN;
                sync();
            } else if (duration % 200 == 0) { sync(); }
        }
        if (cooldown > 0) {
            cooldown--;
            if (cooldown % 200 == 0 || cooldown == 0)
                sync();
        }
    }
    @Override public void clientTick() {
        if (cooldown > 1) { cooldown--; }
        if (duration > 0) { duration--; }
    }
    private static boolean eventsRegistered = false;
    public static void registerEvents() {
        if (eventsRegistered)
            return;
        eventsRegistered = true;
        OnPlayerKilledPlayer.EVENT.register((victim, killer, reason) -> {
            if (killer == null || victim == null || killer.equals(victim))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(killer.level());
            if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(killer, ModRoles.NINJA))
                return;
            int lightLevel = killer.level().getRawBrightness(killer.blockPosition(), 0);
            var blackOut = SREWorldBlackoutComponent.KEY.getNullable(killer.level());
            boolean isDark = lightLevel <= 5 || (blackOut != null && blackOut.isBlackoutActive());
            if (!isDark)
                return;
            if (killer instanceof ServerPlayer sp) {
                SREPlayerShopComponent shopComp = SREPlayerShopComponent.KEY.get(sp);
                shopComp.award(BOUNTY_AMOUNT, LedgerCategory.KILL_BOUNTY);
                shopComp.sync();
                sp.displayClientMessage(Component.translatable("message.noellesroles.ninja.bounty", BOUNTY_AMOUNT)
                                .withStyle(ChatFormatting.GOLD), true);
            }
        });
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer))
                return true;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(victim, ModRoles.NINJA)
                    || !GameUtils.isPlayerAliveAndSurvival(victim))
                return true;
            NinjaPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null && comp.tryBlockDamage())
                return false;
            return true;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            NinjaPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null) { comp.clearShieldAndState(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.NINJA)) {
                NinjaPlayerComponent comp = KEY.getNullable(player);
                if (comp != null) { comp.clearShieldAndState(); }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            NinjaPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null) { comp.clearShieldAndState(); }
        });
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", cooldown);
        tag.putInt("duration", duration);
        tag.putBoolean("hasShield", hasShield);
        tag.putBoolean("shieldUsed", shieldUsed);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        cooldown = tag.getInt("cooldown");
        duration = tag.getInt("duration");
        hasShield = tag.getBoolean("hasShield");
        shieldUsed = tag.getBoolean("shieldUsed");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
