// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.psychologist;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class PsychologistPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PsychologistPlayerComponent> KEY = ModComponents.PSYCHOLOGIST;
    final static boolean isStopPsychoFuncEnable = false;
    @Override public Player getPlayer() { return player; }
    public static final int HEALING_DURATION = 200;
    public static final int ABILITY_COOLDOWN = 3600;
    public static final double MOVEMENT_THRESHOLD = 0.1;
    public static final double MAX_HEALING_DISTANCE = 5.0;
    public static final double AURA_RADIUS = 4.0;
    public static final int AURA_DURATION_TICKS = 5 * 20;
    public static final float FULL_SANITY = 1.0f;
    public static final float SANITY_THRESHOLD = 0.7f;
    private final Player player;
    public int cooldown = 0;
    public UUID healingTarget = null;
    public String healingTargetName = "";
    public int healingTicks = 0;
    public boolean isHealing = false;
    private Vec3 targetLastPos = null;
    private int auraTicks = 0;
    public PsychologistPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.cooldown = 0;
        this.healingTarget = null;
        this.healingTargetName = "";
        this.healingTicks = 0;
        this.isHealing = false;
        this.targetLastPos = null;
        this.auraTicks = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean canUseAbility() {
        if (cooldown > 0)
            return false;
        SREPlayerMoodComponent selfMood = SREPlayerMoodComponent.KEY.get(player);
        float currentSan = selfMood.getMood();
        return currentSan >= SANITY_THRESHOLD;
    }
    public boolean startHealing(Player target) {
        if (player == null || player.level().isClientSide() || target == null) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.PSYCHOLOGIST)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!canUseAbility()) {
            if (cooldown > 0) {
                player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.on_cooldown",
                        getCooldownSeconds()), true);
            } else {
                player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.not_full_san"), true);
            }
            return false;
        }
        if (target.getUUID().equals(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.cannot_heal_self"), true);
            return false;
        }
        if (target.level() != player.level() || !GameUtils.isPlayerAliveAndSurvival(target)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.invalid_target"), true);
            return false;
        }
        if (player.distanceToSqr(target) > MAX_HEALING_DISTANCE * MAX_HEALING_DISTANCE) {
            player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.too_far"), true);
            return false;
        }
        this.healingTarget = target.getUUID();
        this.healingTargetName = target.getName().getString();
        this.healingTicks = 0;
        this.isHealing = true;
        this.targetLastPos = target.position();
        player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.healing_started",
                healingTargetName), true);
        if (target instanceof ServerPlayer serverTarget) {
            serverTarget.displayClientMessage(Component.translatable("message.noellesroles.psychologist.being_healed",
                    player.getName().getString()).withStyle(ChatFormatting.GREEN), true);
            if (isStopPsychoFuncEnable) {
                SREPlayerPsychoComponent ppc = SREPlayerPsychoComponent.KEY.get(serverTarget);
                if (ppc.psychoTicks > 0) {
                    this.cooldown = 60 * 20;
                    ppc.stopPsycho();
                    this.completeHealing(serverTarget);
                    return true;
                }
            }
        }
        this.sync();
        return true;
    }
    public void stopHealing(String reason) {
        if (isHealing) {
            isHealing = false;
            healingTarget = null;
            healingTargetName = "";
            healingTicks = 0;
            targetLastPos = null;
            if (reason != null && player instanceof ServerPlayer) {
                player.displayClientMessage(Component.translatable(reason).withStyle(ChatFormatting.RED), true);
            }
            this.sync();
        }
    }
    private void completeHealing(Player target) {
        SREPlayerMoodComponent targetMood = SREPlayerMoodComponent.KEY.get(target);
        targetMood.setMood(FULL_SANITY);
        targetMood.sync();
        player.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.5F);
        if (player instanceof ServerPlayer) {
            player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.healing_complete",
                    healingTargetName).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        }
        if (target instanceof ServerPlayer serverTarget) {
            serverTarget.displayClientMessage(Component.translatable("message.noellesroles.psychologist.healed_by",
                    player.getName().getString()).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        }
        this.cooldown = ABILITY_COOLDOWN;
        this.isHealing = false;
        this.healingTarget = null;
        this.healingTargetName = "";
        this.healingTicks = 0;
        this.targetLastPos = null;
        this.sync();
    }
    public int getCooldownSeconds() { return (cooldown + 19) / 20; }
    public float getHealingSeconds() { return healingTicks / 20.0f; }
    public float getRemainingHealingSeconds() { return (HEALING_DURATION - healingTicks) / 20.0f; }
    public void sync() { ModComponents.PSYCHOLOGIST.sync(this.player); }
    public boolean isActivePsychologist() {
        if (player.level().isClientSide()) { return isHealing || cooldown > 0; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning()
                && gameWorld.isRole(player, ModRoles.PSYCHOLOGIST)
                && GameUtils.isPlayerAliveAndSurvival(player);
    }
    @Override public void serverTick() {
        if (player == null || player.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.PSYCHOLOGIST)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isHealing) {
                stopHealing(null);
            }
            this.auraTicks = 0;
            if (!gameWorld.isRunning() && this.cooldown > 0) {
                this.cooldown = 0;
                this.sync();
            }
            return;
        }
        if (this.auraTicks++ % 20 == 0) { applyAuraEffects(); }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 200 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.isHealing) {
            if (this.healingTarget == null) {
                stopHealing(null);
                return;
            }
            Player target = player.level().getPlayerByUUID(healingTarget);
            if (target == null || target.level() != player.level() || !GameUtils.isPlayerAliveAndSurvival(target)) {
                stopHealing("message.noellesroles.psychologist.target_lost");
                return;
            }
            if (player.distanceToSqr(target) > MAX_HEALING_DISTANCE * MAX_HEALING_DISTANCE) {
                stopHealing("message.noellesroles.psychologist.target_too_far");
                return;
            }
            if (targetLastPos != null) {
                double movedDistance = target.position().distanceTo(targetLastPos);
                if (movedDistance > MOVEMENT_THRESHOLD) {
                    stopHealing("message.noellesroles.psychologist.target_moved");
                    return;
                }
            }
            targetLastPos = target.position();
            healingTicks++;
            if (healingTicks % 20 == 0) {
                int seconds = healingTicks / 20;
                player.displayClientMessage(Component.translatable("message.noellesroles.psychologist.healing_progress",
                        seconds, HEALING_DURATION / 20), true);
                this.sync();
            }
            if (healingTicks >= HEALING_DURATION) { completeHealing(target); }
        }
    }
    private void applyAuraEffects() {
        double radiusSqr = AURA_RADIUS * AURA_RADIUS;
        for (Player nearby : player.level().players()) {
            if (nearby.getUUID().equals(player.getUUID())) { continue; }
            if (!GameUtils.isPlayerAliveAndSurvival(nearby)) { continue; }
            if (player.distanceToSqr(nearby) > radiusSqr) { continue; }
            nearby.addEffect(new MobEffectInstance(ModEffects.LOW_SAN_SHADER_RESISTANCE, AURA_DURATION_TICKS, 1, true, false,
                    false));
            nearby.addEffect(new MobEffectInstance(ModEffects.MOOD_DRAIN_REDUCTION, AURA_DURATION_TICKS, 0, true, false, false));
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("healingTicks", this.healingTicks);
        tag.putBoolean("isHealing", this.isHealing);
        tag.putString("healingTargetName", this.healingTargetName);
        if (this.healingTarget != null) { tag.putUUID("healingTarget", this.healingTarget); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.healingTicks = tag.contains("healingTicks") ? tag.getInt("healingTicks") : 0;
        this.isHealing = tag.contains("isHealing") && tag.getBoolean("isHealing");
        this.healingTargetName = tag.contains("healingTargetName") ? tag.getString("healingTargetName") : "";
        if (tag.hasUUID("healingTarget")) {
            this.healingTarget = tag.getUUID("healingTarget");
        } else {
            this.healingTarget = null;
        }
    }
    @Override public void clientTick() {
        if (this.cooldown > 1) { this.cooldown--; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
