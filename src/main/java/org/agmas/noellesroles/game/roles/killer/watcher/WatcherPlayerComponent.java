// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.watcher;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class WatcherPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<WatcherPlayerComponent> KEY = ModComponents.WATCHER;
    public static final int STANCE_SWITCH_COOLDOWN_TICKS = 60 * 20;
    private static final ResourceLocation WATCHER_STANCE_SKILL_ID = SRE.id("watcher_stance");
    private static final int SPEED_EFFECT_DURATION = 60;
    private static final int SPEED_REFRESH_THRESHOLD = 30;
    private final Player player;
    private boolean isCalm = true;
    private int cooldown = 0;
    private boolean shieldConsumed = false;
    private boolean ownArmorGranted = false;
    public WatcherPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public void sync() { KEY.sync(player); }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        removeOwnArmor();
        this.isCalm = true;
        this.cooldown = 0;
        this.shieldConsumed = false;
        applyCalmState();
        this.sync();
    }
    @Override public void clear() {
        removeOwnArmor();
        this.isCalm = true;
        this.cooldown = 0;
        this.shieldConsumed = false;
        var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
        if (speed != null && speed.getAmplifier() == 0 && speed.isAmbient()) {
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
        }
        this.sync();
    }
    private void grantOwnArmor() {
        if (!shieldConsumed && !ownArmorGranted) {
            SREArmorPlayerComponent.KEY.get(player).addArmor(1);
            ownArmorGranted = true;
        }
    }
    private void removeOwnArmor() {
        if (ownArmorGranted) {
            ownArmorGranted = false;
            var armorComponent = SREArmorPlayerComponent.KEY.getNullable(player);
            if (armorComponent != null && armorComponent.getArmor() > 0) {
                armorComponent.removeArmor();
            }
        }
    }
    public void setCooldown(int ticks) {
        this.cooldown = ticks;
        this.sync();
    }
    public int getCooldown() { return this.cooldown; }
    public boolean isInCalmStance() { return this.isCalm; }
    public void markShieldConsumed() {
        if (!this.shieldConsumed || this.ownArmorGranted) {
            this.shieldConsumed = true;
            this.ownArmorGranted = false;
            this.sync();
        }
    }
    public boolean toggleStance() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.WATCHER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (player.hasEffect(ModEffects.SAFE_TIME)
                || player.hasEffect(ModEffects.SKILL_BANED)
                || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (this.cooldown > 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.watcher.on_cooldown",
                    (this.cooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        this.isCalm = !this.isCalm;
        this.cooldown = STANCE_SWITCH_COOLDOWN_TICKS;
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.getNullable(player);
        if (ability != null) {
            ability.setSkillCooldown(WATCHER_STANCE_SKILL_ID, STANCE_SWITCH_COOLDOWN_TICKS);
        }
        if (this.isCalm) {
            applyCalmState();
            player.displayClientMessage(Component.translatable("message.noellesroles.watcher.stance_calm")
                            .withStyle(ChatFormatting.AQUA), true);
        } else {
            applyAngryState();
            player.displayClientMessage(Component.translatable("message.noellesroles.watcher.stance_angry")
                            .withStyle(ChatFormatting.RED), true);
        }
        this.sync();
        return true;
    }
    private void applyCalmState() {
        var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
        if (speed != null && speed.getAmplifier() == 0 && speed.isAmbient()) { player.removeEffect(MobEffects.MOVEMENT_SPEED); }
        grantOwnArmor();
    }
    private void applyAngryState() {
        removeOwnArmor();
        ensureAngrySpeed();
    }
    private void ensureAngrySpeed() {
        var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
        if (speed == null) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_EFFECT_DURATION, 0, true, false, true));
            return;
        }
        if (speed.getAmplifier() == 0 && speed.getDuration() < SPEED_REFRESH_THRESHOLD && speed.isAmbient()) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_EFFECT_DURATION, 0, true, false, true));
        }
    }
    @Override public void clientTick() {
        if (cooldown > 1) { cooldown--; }
    }
    @Override public void serverTick() {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.WATCHER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (ownArmorGranted || !isCalm || cooldown != 0) {
                removeOwnArmor();
                var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
                if (speed != null && speed.getAmplifier() == 0 && speed.isAmbient()) {
                    player.removeEffect(MobEffects.MOVEMENT_SPEED);
                }
                isCalm = true;
                cooldown = 0;
                sync();
            }
            return;
        }
        boolean shouldSync = false;
        if (cooldown > 0) {
            cooldown--;
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.getNullable(player);
            if (ability != null && ability.getSkillState(WATCHER_STANCE_SKILL_ID).cooldown < cooldown) {
                ability.setSkillCooldown(WATCHER_STANCE_SKILL_ID, cooldown);
            }
            if (cooldown % 200 == 0 || cooldown == 0) { shouldSync = true; }
        }
        if (isCalm) {
            var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
            if (speed != null && speed.getAmplifier() == 0 && speed.isAmbient()) { player.removeEffect(MobEffects.MOVEMENT_SPEED); }
            grantOwnArmor();
        } else { ensureAngrySpeed(); }
        if (shouldSync) { sync(); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isCalm", this.isCalm);
        tag.putInt("cooldown", this.cooldown);
        tag.putBoolean("shieldConsumed", this.shieldConsumed);
        tag.putBoolean("ownArmorGranted", this.ownArmorGranted);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isCalm = tag.getBoolean("isCalm");
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.shieldConsumed = tag.getBoolean("shieldConsumed");
        this.ownArmorGranted = tag.getBoolean("ownArmorGranted");
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
