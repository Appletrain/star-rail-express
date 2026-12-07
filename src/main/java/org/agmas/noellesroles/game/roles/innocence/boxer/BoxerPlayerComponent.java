// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.boxer;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.forensic.ForensicCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class BoxerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BoxerPlayerComponent> KEY = ModComponents.FIGHTER;
    public static final int INITIAL_COOLDOWN = 1200;
    public static final int ABILITY_COOLDOWN = 2400;
    public static final int INVULNERABILITY_DURATION = 50;
    public static final int COUNTER_SLOWNESS_DURATION = 40;
    public static final int COUNTER_SLOWNESS_AMPLIFIER = 3;
    public static final int KNIFE_COOLDOWN = 1200;
    private final Player player;
    public int cooldown = 0;
    public int invulnerabilityTicks = 0;
    public boolean isInvulnerable = false;
    public BoxerPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.cooldown = INITIAL_COOLDOWN;
        this.invulnerabilityTicks = 0;
        this.isInvulnerable = false;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public boolean canUseAbility() { return cooldown <= 0 && !isInvulnerable; }
    public boolean useAbility() {
        if (!canUseAbility()) { return false; }
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.FIGHTER)) { return false; }
        this.isInvulnerable = true;
        this.invulnerabilityTicks = INVULNERABILITY_DURATION;
        this.cooldown = ABILITY_COOLDOWN;
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.boxer.ability_activated"), true);
        this.sync();
        return true;
    }
    public boolean handleCounterAttack(Player attacker, ItemStack weapon) {
        if (!isInvulnerable || invulnerabilityTicks <= 0 || attacker == null) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.FIGHTER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, COUNTER_SLOWNESS_DURATION,
                COUNTER_SLOWNESS_AMPLIFIER, false, true, true));
        if (weapon.is(io.wifi.starrailexpress.index.TMMItems.KNIFE)) {
            attacker.getCooldowns().addCooldown(weapon.getItem(), KNIFE_COOLDOWN);
            if (attacker instanceof ServerPlayer serverAttacker) {
                serverAttacker.displayClientMessage(Component.translatable("message.noellesroles.boxer.counter_knife"), true);
            }
        } else {
            if (attacker instanceof ServerPlayer serverAttacker) {
                serverAttacker.displayClientMessage(Component.translatable("message.noellesroles.boxer.counter_bat"), true);
            }
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.boxer.counter_success", attacker.getName()), true);
        }
        return true;
    }
    public void handleAnyDeathCounter(ResourceLocation deathReason) {
        if (!isInvulnerable || invulnerabilityTicks <= 0) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.FIGHTER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        player.level().playSound(null, player.blockPosition(), io.wifi.starrailexpress.index.TMMSounds.ITEM_PSYCHO_ARMOUR,
                SoundSource.MASTER, 5.0F, 1.0F);
        if (player instanceof ServerPlayer serverPlayer) {
            Component deathType = getDeathTypeName(deathReason);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.boxer.blocked_death", deathType)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        }
    }
    private Component getDeathTypeName(ResourceLocation deathReason) {
        if (deathReason == null) {
            return Component.translatable("message.noellesroles.boxer.death_type.unknown");
        }
        if (deathReason.equals(GameConstants.DeathReasons.KNIFE)
                || deathReason.equals(GameConstants.DeathReasons.NINJA_KNIFE_KILL)
                || deathReason.equals(GameConstants.DeathReasons.FIRE_AXE)
                || deathReason.equals(GameConstants.DeathReasons.THROWING_KNIFE_HIT)
                || deathReason.equals(GameConstants.DeathReasons.PUPPETEER_KNIFE)
                || deathReason.equals(GameConstants.DeathReasons.DREAM_DIAMOND_SWORD)) {
            return Component.translatable("message.noellesroles.boxer.death_type.knife");
        }
        if (deathReason.equals(GameConstants.DeathReasons.BAT)
                || deathReason.equals(GameConstants.DeathReasons.NUNCHUCK)
                || deathReason.equals(GameConstants.DeathReasons.BATON_KILL)
                || deathReason.equals(GameConstants.DeathReasons.DREAM_MACE)) {
            return Component.translatable("message.noellesroles.boxer.death_type.blunt");
        }
        if (deathReason.equals(GameConstants.DeathReasons.REVOLVER)
                || deathReason.equals(GameConstants.DeathReasons.DERRINGER)
                || deathReason.equals(GameConstants.DeathReasons.SNIPER_RIFLE)
                || deathReason.equals(GameConstants.DeathReasons.SNIPER_RIFLE_BACKFIRE)
                || deathReason.equals(GameConstants.DeathReasons.ZERO_ONE_FIVE)
                || deathReason.equals(GameConstants.DeathReasons.GUN_SHOT)
                || deathReason.equals(GameConstants.DeathReasons.BACKFIRE)
                || deathReason.equals(GameConstants.DeathReasons.SHORT_SHOTGUN)
                || deathReason.equals(GameConstants.DeathReasons.PUPPETEER_GUN)) {
            return Component.translatable("message.noellesroles.boxer.death_type.gunshot");
        }
        if (deathReason.equals(GameConstants.DeathReasons.POISON)
                || deathReason.equals(GameConstants.DeathReasons.INFECTION)
                || deathReason.equals(GameConstants.DeathReasons.UNDEAD_INFECTION)
                || deathReason.equals(GameConstants.DeathReasons.ALLERGIST)
                || deathReason.equals(GameConstants.DeathReasons.RADIATION)) {
            return Component.translatable("message.noellesroles.boxer.death_type.poison");
        }
        if (deathReason.equals(GameConstants.DeathReasons.FALL_DAMAGE)
                || deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)) {
            return Component.translatable("message.noellesroles.boxer.death_type.fall");
        }
        if (deathReason.equals(GameConstants.DeathReasons.FLAMETHROWER_BURNED)
                || deathReason.equals(GameConstants.DeathReasons.IGNITED)
                || deathReason.equals(GameConstants.DeathReasons.FAILED_IGNITE)
                || deathReason.equals(GameConstants.DeathReasons.LAVA)) {
            return Component.translatable("message.noellesroles.boxer.death_type.fire");
        }
        if (deathReason.equals(GameConstants.DeathReasons.GRENADE)
                || deathReason.equals(GameConstants.DeathReasons.SELF_EXPLOSION)
                || deathReason.equals(GameConstants.DeathReasons.C4_EXPLOSION)
                || deathReason.equals(GameConstants.DeathReasons.BOMB_DEATH)
                || deathReason.equals(GameConstants.DeathReasons.NIANSHOU_FIRECRACKERS)) {
            return Component.translatable("message.noellesroles.boxer.death_type.explosion");
        }
        if (deathReason.equals(GameConstants.DeathReasons.ARROW)
                || deathReason.equals(GameConstants.DeathReasons.NOELLES_ARROW)
                || deathReason.equals(GameConstants.DeathReasons.TRIDENT)
                || deathReason.equals(GameConstants.DeathReasons.NINJA_SHURIKEN_KILL)
                || deathReason.equals(GameConstants.DeathReasons.WIZARD_FIRE_ARROW)) {
            return Component.translatable("message.noellesroles.boxer.death_type.projectile");
        }
        ForensicCategory category = ForensicCategory.fromDeathReason(deathReason);
        if (category != ForensicCategory.UNKNOWN) {
            return Component.translatable(category.langKey);
        }
        return Component.translatable("message.noellesroles.boxer.death_type.unknown");
    }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public float getInvulnerabilitySeconds() { return invulnerabilityTicks / 20.0f; }
    public void sync() { ModComponents.FIGHTER.sync(this.player); }
    @Override public Player getPlayer() { return player; }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.FIGHTER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isInvulnerable || this.invulnerabilityTicks > 0) {
                this.isInvulnerable = false;
                this.invulnerabilityTicks = 0;
                this.sync();
            }
            return;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 200 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.invulnerabilityTicks > 0) {
            this.invulnerabilityTicks--;
            if (this.invulnerabilityTicks <= 0) {
                this.isInvulnerable = false;
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.boxer.ability_ended"), true);
                }
                this.sync();
            }
        }
    }
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        buf.writeVarInt(this.cooldown);
        buf.writeVarInt(this.invulnerabilityTicks);
        buf.writeBoolean(this.isInvulnerable);
    }
    @Override public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        this.cooldown = buf.readVarInt();
        this.invulnerabilityTicks = buf.readVarInt();
        this.isInvulnerable = buf.readBoolean();
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.FIGHTER)) {
            return;
        }
        if (this.cooldown > 0) { this.cooldown--; }
        if (this.invulnerabilityTicks > 0) {
            this.invulnerabilityTicks--;
            if (this.invulnerabilityTicks <= 0) { this.isInvulnerable = false; }
        }
    }
}
