// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.admirer;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
public class AdmirerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AdmirerPlayerComponent> KEY = ModComponents.ADMIRER;
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return target == this.player; }
    public static final int MAX_ENERGY = 90;
    public static final double GAZE_ANGLE = 65.0;
    public static final double GAZE_DISTANCE = 48.0;
    private final Player player;
    public int energy = 0;
    public boolean isGazing = false;
    public int gazingTargetCount = 0;
    public boolean isAdmirerMarked = false;
    public boolean hasTransformed = false;
    private int energyTickCounter = 0;
    private UUID boundTargetUUID = null;
    public String boundTargetName = "";
    public AdmirerPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.energy = 0;
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.isAdmirerMarked = true;
        this.hasTransformed = false;
        this.energyTickCounter = 0;
        this.boundTargetUUID = null;
        this.boundTargetName = "";
        bindRandomTarget();
        this.sync();
    }
    public void clearAll() {
        this.energy = 0;
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.isAdmirerMarked = false;
        this.hasTransformed = false;
        this.energyTickCounter = 0;
        this.boundTargetUUID = null;
        this.boundTargetName = "";
        this.sync();
    }
    public void addEnergy(int amount) {
        if (player.level().isClientSide() || amount <= 0 || hasTransformed || !isActiveAdmirer()
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        this.energy += amount;
        if (this.energy >= MAX_ENERGY) {
            transform();
            return;
        }
        this.sync();
    }
    private void transform() {
        if (hasTransformed || !isActiveAdmirer() || !GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        hasTransformed = true;
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.energyTickCounter = 0;
        SRERole selectedRole = ModRoles.MANIPULATOR;
        this.isAdmirerMarked = true;
        RoleUtils.changeRole(player, selectedRole);
        if (selectedRole.canUseKiller()) {
            io.wifi.starrailexpress.cca.SREPlayerShopComponent shopComponent = io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY
                    .get(player);
            shopComponent.award(200, LedgerCategory.MODIFIER_EFFECT);
            shopComponent.sync();
        }
        RoleUtils.sendWelcomeAnnouncement(serverPlayer);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.admirer.transform",
                        Component.translatable("announcement.star.role." + selectedRole.identifier().getPath()))
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0F, 1.5F);
        this.sync();
    }
    public void bindRandomTarget() {
        Level world = player.level();
        if (world.isClientSide())
            return;
        List<Player> candidates = new ArrayList<>();
        for (Player target : world.players()) {
            if (target.equals(player))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            candidates.add(target);
        }
        if (candidates.isEmpty()) {
            this.boundTargetUUID = null;
            this.boundTargetName = "";
            this.sync();
            return;
        }
        Player selected = candidates.get(player.getRandom().nextInt(candidates.size()));
        this.boundTargetUUID = selected.getUUID();
        this.boundTargetName = selected.getName().getString();
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.admirer.bound", boundTargetName)
                            .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        }
        this.sync();
    }
    public Player getBoundTarget() {
        if (boundTargetUUID == null)
            return null;
        return player.level().getPlayerByUUID(boundTargetUUID);
    }
    private void checkBoundTarget() {
        if (player.level().getGameTime() % 20 == 0) {
            Player boundTarget = getBoundTarget();
            var gameCp = SREGameWorldComponent.KEY.get(this.player.level());
            if (gameCp != null && gameCp.isRunning() && gameCp.isRole(this.player, ModRoles.ADMIRER)) {
                if (GameUtils.isPlayerAliveAndSurvival(this.player)) {
                    if (boundTarget == null || boundTarget.level() != this.player.level()
                            || !GameUtils.isPlayerAliveAndSurvival(boundTarget)) {
                        if (player instanceof ServerPlayer serverPlayer) {
                            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.admirer.target_died")
                                            .withStyle(ChatFormatting.RED), false);
                        }
                        bindRandomTarget();
                    }
                }
            }
        }
    }
    public void startGazing() {
        if (player.level().isClientSide())
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!isActiveAdmirer() || !GameUtils.isPlayerAliveAndSurvival(player) || !gameWorld.isSkillAvailable)
            return;
        if (player.hasEffect(ModEffects.SAFE_TIME)
                || player.hasEffect(ModEffects.SKILL_BANED)
                || player.hasEffect(ModEffects.SKILL_FREEZED))
            return;
        if (!this.isGazing) {
            this.isGazing = true;
            this.sync();
        }
    }
    public void stopGazing() {
        boolean changed = this.isGazing || this.gazingTargetCount != 0;
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.energyTickCounter = 0;
        if (changed) { this.sync(); }
    }
    public boolean isBoundTargetVisible() {
        Player boundTarget = getBoundTarget();
        if (boundTarget == null || boundTarget.level() != player.level())
            return false;
        if (!GameUtils.isPlayerAliveAndSurvival(boundTarget))
            return false;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookDir = player.getViewVector(1.0f);
        Vec3 targetPos = boundTarget.getEyePosition();
        double distance = eyePos.distanceTo(targetPos);
        if (distance > GAZE_DISTANCE)
            return false;
        if (distance >= 1.0E-4) {
            Vec3 toTarget = targetPos.subtract(eyePos).normalize();
            double dot = lookDir.dot(toTarget);
            if (dot < Math.cos(Math.toRadians(GAZE_ANGLE)))
                return false;
        }
        Level world = player.level();
        ClipContext context = new ClipContext(eyePos, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        BlockHitResult hit = world.clip(context);
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(targetPos) < 1.0;
    }
    private void updateGazing() {
        boolean targetVisible = isBoundTargetVisible();
        int nextCount = targetVisible ? 1 : 0;
        boolean countChanged = (nextCount != gazingTargetCount);
        gazingTargetCount = nextCount;
        energyTickCounter++;
        if (energyTickCounter >= 20) {
            energyTickCounter = 0;
            if (targetVisible) {
                addEnergy(1);
                return;
            }
        }
        if (countChanged) { this.sync(); }
    }
    public boolean isActiveAdmirer() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.ADMIRER))
            return false;
        return isAdmirerMarked && !hasTransformed;
    }
    public float getEnergyPercent() { return (float) energy / MAX_ENERGY; }
    public void sync() { ModComponents.ADMIRER.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRole(player, ModRoles.ADMIRER)) {
            if (!hasTransformed && (isAdmirerMarked || isGazing || boundTargetUUID != null)) {
                clearAll();
            }
            return;
        }
        if (!gameWorldComponent.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (isGazing) { stopGazing(); }
            return;
        }
        if (!isAdmirerMarked || hasTransformed) {
            return;
        }
        if (!gameWorldComponent.isSkillAvailable
                || player.hasEffect(ModEffects.SAFE_TIME)
                || player.hasEffect(ModEffects.SKILL_BANED)
                || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            if (isGazing) { stopGazing(); }
            return;
        }
        checkBoundTarget();
        if (isGazing) { updateGazing(); }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("energy", this.energy);
        tag.putBoolean("isGazing", this.isGazing);
        tag.putInt("gazingTargetCount", this.gazingTargetCount);
        tag.putBoolean("isAdmirerMarked", this.isAdmirerMarked);
        tag.putBoolean("hasTransformed", this.hasTransformed);
        if (this.boundTargetUUID != null) { tag.putUUID("boundTargetUUID", this.boundTargetUUID); }
        tag.putString("boundTargetName", this.boundTargetName);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.energy = tag.contains("energy") ? tag.getInt("energy") : 0;
        this.isGazing = tag.contains("isGazing") && tag.getBoolean("isGazing");
        this.gazingTargetCount = tag.contains("gazingTargetCount") ? tag.getInt("gazingTargetCount") : 0;
        this.isAdmirerMarked = tag.contains("isAdmirerMarked") && tag.getBoolean("isAdmirerMarked");
        this.hasTransformed = tag.contains("hasTransformed") && tag.getBoolean("hasTransformed");
        this.boundTargetUUID = tag.hasUUID("boundTargetUUID") ? tag.getUUID("boundTargetUUID") : null;
        this.boundTargetName = tag.contains("boundTargetName") ? tag.getString("boundTargetName") : "";
    }
    @Override public void clear() { clearAll(); }
}
