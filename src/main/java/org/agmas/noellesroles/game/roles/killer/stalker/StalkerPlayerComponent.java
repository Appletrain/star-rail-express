// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.stalker;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayerIdentifier;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
public class StalkerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<StalkerPlayerComponent> KEY = ModComponents.STALKER;
    public static final int PHASE_3_TIME = 120 * 20;
    public static final int EXECUTION_REDUCTION = 60 * 20;
    public static final double GAZE_ANGLE = 80.0;
    public static final double GAZE_DISTANCE = 48.0;
    public static final int MIN_CHARGE_TIME = 10;
    public static final int MAX_CHARGE_TIME = 60;
    public static final double BASE_DASH_DISTANCE = 8.0;
    public static final double DASH_DISTANCE_PER_SECOND = 6.0;
    public static final int PHASE_2_ATTACK_COOLDOWN = 200;
    public static final int DASH_COOLDOWN = 20;
    public static final ToIntFunction<Player> MAX_SPRINT_TIME_IntSupplier = (player) -> {
        if (player == null)
            return Integer.MAX_VALUE;
        var spc = StalkerPlayerComponent.KEY.getNullable(player);
        if (spc == null)
            return Integer.MAX_VALUE;
        if (spc.phase >= 2) {
            return 0;
        } else { return Integer.MAX_VALUE; }
    };
    private final Player player;
    public int phase = 0;
    public int energy = 0;
    public int phase2Kills = 0;
    public boolean immunityUsed = false;
    public int phase3Timer = 0;
    public boolean isGazing = false;
    public int gazingTargetCount = 0;
    public boolean dashModeActive = false;
    public boolean isCharging = false;
    public int chargeTime = 0;
    public boolean isDashing = false;
    public double dashDistanceRemaining = 0;
    public Vec3 dashDirection = Vec3.ZERO;
    public boolean isStalkerMarked = false;
    private int energyTickCounter = 0;
    public int dashCooldown = 0;
    public int ph1_energy_need = 500;
    public int ph2_energy_need = 30;
    public int ph2_kill_need = 2;
    public StalkerPlayerComponent(Player player) { this.player = player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        this.phase = 1;
        this.energy = 0;
        this.phase2Kills = 0;
        this.immunityUsed = false;
        this.phase3Timer = 0;
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.dashModeActive = false;
        this.isCharging = false;
        this.chargeTime = 0;
        this.isDashing = false;
        this.dashDistanceRemaining = 0;
        this.dashDirection = Vec3.ZERO;
        this.isStalkerMarked = true;
        this.energyTickCounter = 0;
        this.dashCooldown = 0;
        final var playerCount = getPlayerCount();
        int kills = (int) Math.ceil(playerCount / 6.0);
        this.ph2_kill_need = Math.max(1, (int) ((float) kills / 1.5));
        this.ph1_energy_need = playerCount * 15;
        this.ph2_energy_need = playerCount * 2;
        this.sync();
    }
    @Override public void clear() { clearAll(); }
    public void clearAll() {
        this.phase = 0;
        this.energy = 0;
        this.phase2Kills = 0;
        this.immunityUsed = false;
        this.phase3Timer = 0;
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.dashModeActive = false;
        this.isCharging = false;
        this.chargeTime = 0;
        this.isDashing = false;
        this.dashDistanceRemaining = 0;
        this.dashDirection = Vec3.ZERO;
        this.isStalkerMarked = false;
        this.energyTickCounter = 0;
        this.dashCooldown = 0;
        this.sync();
    }
    private int getPlayerCount() {
        if (player.level().isClientSide()) { return 8; }
        if (player instanceof ServerPlayer serverPlayer) { return serverPlayer.getServer().getPlayerList().getPlayerCount(); }
        return 8;
    }
    public int getPhase1EnergyRequired() { return ph1_energy_need; }
    public int getPhase2EnergyRequired() { return ph2_energy_need; }
    public int getPhase2KillsRequired() { return ph2_kill_need; }
    public void addEnergy(int amount) {
        this.energy += amount;
        checkPhaseAdvance();
        this.sync();
    }
    public void checkPhaseAdvance() {
        if (phase == 2 && ProductionBalance.active(player, Role.STALKER)) {
            if (phase2Kills >= getPhase2KillsRequired()) {
                phase = 3;
                phase3Timer = PHASE_3_TIME;
                dashModeActive = true;
                sync();
                player.displayClientMessage(Component.translatable("message.vanilla_override.stalker.phase3"), true);
                player.level().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.1F, 1.0F);
            }
            return;
        }
        if (phase == 1 && energy >= getPhase1EnergyRequired()) {
            advanceToPhase2();
        } else if (phase == 2 && energy >= getPhase2EnergyRequired() && phase2Kills >= getPhase2KillsRequired()) {
            advanceToPhase3();
        }
    }
    public void advanceToPhase2() {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning() || !gameWorldComponent.isSkillAvailable) { return; }
        enterPhase2();
    }
    // Passive immunity can be consumed even while active skills are disabled.
    public void enterPhase2() {
        if (phase != 1 || !(player instanceof ServerPlayer serverPlayer)) return;
        this.phase = 2;
        this.energy = 0;
        this.immunityUsed = true;
        ConfigWorldComponent.onPlayerUsedSkill( (ServerPlayer) player);
        RoleUtils.giveOrDropItem(player, ModItems.STALKER_KNIFE.getDefaultInstance());
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.stalker.phase2_advance")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0F, 1.5F);
        this.sync();
    }
    public void advanceToPhase3() {
        this.phase = 3;
        this.phase3Timer = PHASE_3_TIME;
        this.dashModeActive = true;
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.stalker.phase3_advance")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        this.sync();
    }
    public void regressToPhase2() {
        if (ProductionBalance.active(player, Role.STALKER)) return;
        this.phase = 2;
        this.dashModeActive = false;
        this.phase2Kills = 0;
        this.phase3Timer = 0;
        this.isCharging = false;
        this.chargeTime = 0;
        this.isDashing = false;
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.stalker.phase_regress")
                            .withStyle(ChatFormatting.YELLOW), true);
        }
        this.sync();
    }
    public void addKill() {
        if (phase >= 2) {
            this.phase2Kills++;
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            checkPhaseAdvance();
            this.sync();
        }
    }
    public boolean isDashOnCooldown() { return dashCooldown > 0; }
    public float getDashCooldownSeconds() { return dashCooldown / 20.0f; }
    public void onExecution() {
        if (phase == 3) {
            this.phase3Timer -= EXECUTION_REDUCTION;
            if (this.phase3Timer < 0) { this.phase3Timer = 0; }
            this.sync();
        }
    }
    public void startGazing() {
        this.isGazing = true;
        this.sync();
    }
    public void stopGazing() {
        this.isGazing = false;
        this.gazingTargetCount = 0;
        this.sync();
    }
    public boolean canHoldDash() {
        return phase == 3 && dashModeActive && isActiveStalker()
                && GameUtils.isPlayerAliveAndSurvival(player)
                && player.getMainHandItem().getItem() instanceof org.agmas.noellesroles.content.item.StalkerKnifeItem;
    }
    private void cancelCharge() {
        isCharging = false;
        chargeTime = 0;
        sync();
    }
    public void startCharging() {
        if (!canHoldDash()) return;
        if (isDashing)
            return;
        if (dashCooldown > 0)
            return;
        this.isCharging = true;
        this.chargeTime = 0;
        this.sync();
    }
    public void releaseCharge() {
        if (!isCharging)
            return;
        if (!canHoldDash() || !SREGameWorldComponent.KEY.get(player.level()).isSkillAvailable || chargeTime < MIN_CHARGE_TIME) {
            this.isCharging = false;
            this.chargeTime = 0;
            this.sync();
            return;
        }
        double chargeSeconds = Math.min(chargeTime, MAX_CHARGE_TIME) / 20.0;
        double dashDistance = BASE_DASH_DISTANCE + (chargeSeconds - 1.0) * DASH_DISTANCE_PER_SECOND;
        this.isCharging = false;
        this.chargeTime = 0;
        this.isDashing = true;
        this.dashDistanceRemaining = dashDistance;
        this.dashCooldown = DASH_COOLDOWN;
        Vec3 lookDir = player.getViewVector(1.0f);
        Vec3 horizontalDir = new Vec3(lookDir.x, 0, lookDir.z).normalize();
        if (horizontalDir.lengthSqr() < 0.001) {
            float yaw = player.getYRot() * ((float) Math.PI / 180F);
            horizontalDir = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        this.dashDirection = horizontalDir;
        if (ProductionBalance.active(player, Role.STALKER)) {
            this.dashCooldown = io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0 ? 35 : 40;
            this.dashDirection = player.getLookAngle().normalize();
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.BREEZE_CHARGE, SoundSource.PLAYERS, 1.0F, 0.5F);
        this.sync();
    }
    public List<Player> getVisiblePlayers() {
        List<Player> visible = new ArrayList<>();
        Level world = player.level();
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookDir = player.getViewVector(1.0f);
        for (Player target : world.players()) {
            if (target.equals(player))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            Vec3 targetPos = target.getEyePosition();
            double distance = eyePos.distanceTo(targetPos);
            if (distance > GAZE_DISTANCE)
                continue;
            Vec3 delta = targetPos.subtract(eyePos);
            if (delta.lengthSqr() < 1.0e-6)
                continue;
            Vec3 toTarget = delta.normalize();
            double dot = lookDir.dot(toTarget);
            if (dot < Math.cos(Math.toRadians(GAZE_ANGLE)))
                continue;
            ClipContext context = new ClipContext(eyePos, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
            BlockHitResult hit = world.clip(context);
            if (hit.getType() == HitResult.Type.MISS) { visible.add(target); }
        }
        return visible;
    }
    private void updateGazing() {
        if (energyTickCounter % 10 == 0) {
            int prevCount = gazingTargetCount;
            List<Player> visible = getVisiblePlayers();
            gazingTargetCount = visible.size();
            if (gazingTargetCount != prevCount) { sync(); }
        }
        energyTickCounter++;
        if (energyTickCounter >= 20) {
            energyTickCounter = 0;
            if (gazingTargetCount > 0) { addEnergy(gazingTargetCount); }
        }
    }
    private void performDash() {
        if (!isDashing || dashDistanceRemaining <= 0) {
            isDashing = false;
            dashDistanceRemaining = 0;
            sync();
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)
                || !isActiveStalker()
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.MOVE_BANED)) {
            isDashing = false;
            dashDistanceRemaining = 0;
            sync();
            return;
        }
        double movePerTick = 2.0;
        double actualMove = Math.min(movePerTick, dashDistanceRemaining);
        Vec3 currentPos = player.position();
        Vec3 newPos = currentPos.add(dashDirection.scale(actualMove));
        ClipContext feetContext = new ClipContext(currentPos.add(0, 0.25, 0), newPos.add(0, 0.25, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        BlockHitResult feetHit = player.level().clip(feetContext);
        ClipContext headContext = new ClipContext(currentPos.add(0, 1.5, 0), newPos.add(0, 1.5, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        BlockHitResult headHit = player.level().clip(headContext);
        if (feetHit.getType() != HitResult.Type.MISS || headHit.getType() != HitResult.Type.MISS) {
            isDashing = false;
            dashDistanceRemaining = 0;
            sync();
            return;
        }
        for (Player target : player.level().players()) {
            if (target.equals(player))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            double distToTarget = currentPos.distanceTo(target.position());
            if (distToTarget <= 2.5 && serverPlayer.hasLineOfSight(target)) {
                executePlayer(target);
                isDashing = false;
                dashDistanceRemaining = 0;
                sync();
                return;
            }
        }
        serverPlayer.teleportTo(serverPlayer.serverLevel(), newPos.x, newPos.y, newPos.z,
                serverPlayer.getYRot(), serverPlayer.getXRot());
        dashDistanceRemaining -= actualMove;
        if (dashDistanceRemaining <= 0) {
            isDashing = false;
            sync();
        }
    }
    private void executePlayer(Player target) {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.KNIFE);
        if (!GameUtils.isPlayerAliveAndSurvival(target)) {
            onExecution();
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.stalker.execution_success", target.getName())
                            .withStyle(ChatFormatting.RED), true);
            player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0F, 1.5F);
        }
    }
    public boolean isActiveStalker() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null)
            return false;
        if (!gameWorldComponent.isRole(player, ModRoles.STALKER))
            return false;
        return isStalkerMarked && phase > 0;
    }
    public float getPhase3TimerSeconds() { return phase3Timer / 20.0f; }
    public float getChargeSeconds() { return chargeTime / 20.0f; }
    public void sync() { ModComponents.STALKER.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw == null || !gw.isRunning() || !isActiveStalker() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (isDashing || isCharging || isGazing) {
                isDashing = false;
                dashDistanceRemaining = 0;
                isCharging = false;
                chargeTime = 0;
                isGazing = false;
                gazingTargetCount = 0;
                sync();
            }
            return;
        }
        if (phase >= 2 && player.isSprinting()) { player.setSprinting(false); }
        if (dashCooldown > 0) {
            dashCooldown--;
            if (dashCooldown == 0) { sync(); }
        }
        if (isGazing && phase <= 2) { updateGazing(); }
        if (phase == 3) {
            if (dashModeActive && phase3Timer <= 2 && ProductionBalance.active(player, Role.STALKER)) phase3Timer = PHASE_3_TIME;
            if (phase3Timer > 0) {
                phase3Timer--;
                if (phase3Timer % 200 == 0) { sync(); }
            }
            if (phase3Timer <= 0 && dashModeActive) {
                regressToPhase2();
                return;
            }
        }
        if (isCharging && (!canHoldDash() || !gw.isSkillAvailable)) cancelCharge();
        if (isCharging) {
            chargeTime++;
            if (chargeTime > MAX_CHARGE_TIME) { chargeTime = MAX_CHARGE_TIME; }
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 1, false, false, false));
        }
        if (isDashing) { performDash(); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.phase <= 0)
            return;
        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning()) { return; }
        tag.putInt("phase", this.phase);
        tag.putInt("energy", this.energy);
        tag.putInt("phase2Kills", this.phase2Kills);
        tag.putBoolean("immunityUsed", this.immunityUsed);
        tag.putInt("phase3Timer", this.phase3Timer);
        tag.putBoolean("isGazing", this.isGazing);
        tag.putInt("gazingTargetCount", this.gazingTargetCount);
        tag.putBoolean("dashModeActive", this.dashModeActive);
        tag.putBoolean("isCharging", this.isCharging);
        tag.putInt("chargeTime", this.chargeTime);
        tag.putBoolean("isDashing", this.isDashing);
        tag.putDouble("dashDistanceRemaining", this.dashDistanceRemaining);
        tag.putDouble("dashDirX", this.dashDirection.x);
        tag.putDouble("dashDirY", this.dashDirection.y);
        tag.putDouble("dashDirZ", this.dashDirection.z);
        tag.putBoolean("isStalkerMarked", this.isStalkerMarked);
        tag.putInt("dashCooldown", this.dashCooldown);
        tag.putInt("ph1_energy_need", this.ph1_energy_need);
        tag.putInt("ph2_energy_need", this.ph2_energy_need);
        tag.putInt("ph2_kill_need", this.ph2_kill_need);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.phase = tag.contains("phase") ? tag.getInt("phase") : 0;
        this.energy = tag.contains("energy") ? tag.getInt("energy") : 0;
        this.phase2Kills = tag.contains("phase2Kills") ? tag.getInt("phase2Kills") : 0;
        this.immunityUsed = tag.contains("immunityUsed") && tag.getBoolean("immunityUsed");
        this.phase3Timer = tag.contains("phase3Timer") ? tag.getInt("phase3Timer") : 0;
        this.isGazing = tag.contains("isGazing") && tag.getBoolean("isGazing");
        this.gazingTargetCount = tag.contains("gazingTargetCount") ? tag.getInt("gazingTargetCount") : 0;
        this.dashModeActive = tag.contains("dashModeActive") && tag.getBoolean("dashModeActive");
        this.isCharging = tag.contains("isCharging") && tag.getBoolean("isCharging");
        this.chargeTime = tag.contains("chargeTime") ? tag.getInt("chargeTime") : 0;
        this.isDashing = tag.contains("isDashing") && tag.getBoolean("isDashing");
        this.dashDistanceRemaining = tag.contains("dashDistanceRemaining") ? tag.getDouble("dashDistanceRemaining") : 0;
        double dirX = tag.contains("dashDirX") ? tag.getDouble("dashDirX") : 0;
        double dirY = tag.contains("dashDirY") ? tag.getDouble("dashDirY") : 0;
        double dirZ = tag.contains("dashDirZ") ? tag.getDouble("dashDirZ") : 0;
        this.dashDirection = new Vec3(dirX, dirY, dirZ);
        this.isStalkerMarked = tag.contains("isStalkerMarked") && tag.getBoolean("isStalkerMarked");
        this.dashCooldown = tag.contains("dashCooldown") ? tag.getInt("dashCooldown") : 0;
        this.ph1_energy_need = tag.contains("ph1_energy_need") ? tag.getInt("ph1_energy_need") : 500;
        this.ph2_energy_need = tag.contains("ph2_energy_need") ? tag.getInt("ph2_energy_need") : 30;
        this.ph2_kill_need = tag.contains("ph2_kill_need") ? tag.getInt("ph2_kill_need") : 2;
    }
    @Override public void clientTick() {
        if (!SREGameWorldComponent.KEY.get(player.level()).isRunning()) {
            isDashing = false;
            isCharging = false;
            isGazing = false;
            return;
        }
        if (phase >= 2 && player.isSprinting()) { player.setSprinting(false); }
        if (dashCooldown > 1) { dashCooldown--; }
        if (phase == 3) {
            if (phase3Timer > 1) { phase3Timer--; }
        }
    }
    public static void registerEvents() {
        OnPlayerKilledPlayerIdentifier.CONFIRMED.register((victim, killer, deathReason) -> {
            if (killer == null || victim == null)
                return;
            if (!GameConstants.DeathReasons.KNIFE.equals(deathReason))
                return;
            StalkerPlayerComponent stalkerComp = KEY.getNullable(killer);
            if (stalkerComp != null && stalkerComp.isActiveStalker() && stalkerComp.phase >= 2) { stalkerComp.addKill(); }
        });
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
