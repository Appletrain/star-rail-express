// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.manipulator;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.Set;
import java.util.UUID;
public class InControlCCA implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<InControlCCA> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "in_control"), InControlCCA.class, InControlCCA::new);
    public UUID controller;
    public Player player;
    public boolean isControlling = false;
    public int controlTimer;
    private int inputBits = 0;
    private float inputYaw;
    private float inputPitch;
    private int inputFreshTicks = 0;
    private double verticalVelocity = 0;
    private boolean useHeldLast = false;
    private boolean hasSafePos = false;
    private double safeX, safeY, safeZ;
    private static boolean eventsRegistered = false;
    public InControlCCA(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public void sync() { KEY.sync(player); }
    private void resetState() {
        this.controller = null;
        isControlling = false;
        controlTimer = 0;
        inputBits = 0;
        inputFreshTicks = 0;
        verticalVelocity = 0;
        useHeldLast = false;
        hasSafePos = false;
    }
    @Override public void init() {
        resetState();
        sync();
    }
    @Override public void clear() { this.init(); }
    public void recordSafePosition(ServerPlayer sp) {
        if (sp == null) { return; }
        if (!hasSafePos || (sp.onGround() && sp.getY() > sp.level().getMinBuildHeight() + 1
                && !sp.isInWater() && !sp.isUnderWater() && !sp.isInLava())) {
            hasSafePos = true;
            safeX = sp.getX();
            safeY = sp.getY();
            safeZ = sp.getZ();
        }
    }
    public void applyControlInput(int bits, float yaw, float pitch) {
        this.inputBits = bits;
        this.inputYaw = yaw;
        this.inputPitch = pitch;
        this.inputFreshTicks = 5;
    }
    public void bounceToSafe() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        verticalVelocity = 0;
        sp.setDeltaMovement(0, 0, 0);
        sp.fallDistance = 0;
        if (hasSafePos) {
            sp.teleportTo(safeX, safeY, safeZ);
            sp.connection.teleport(safeX, safeY, safeZ, sp.getYRot(), sp.getXRot());
        }
    }
    public static boolean isControlledOrWandering(Player player) {
        if (player == null) { return false; }
        if (player.hasEffect(ModEffects.PUPPET_WANDER)) { return true; }
        InControlCCA cca = KEY.getNullable(player);
        return cca != null && cca.isControlling;
    }
    public static boolean bounceBackIfControlled(Player player) {
        if (!isControlledOrWandering(player)) { return false; }
        InControlCCA cca = KEY.getNullable(player);
        if (cca != null) {
            cca.bounceToSafe();
        } else if (player instanceof ServerPlayer sp) {
            sp.setDeltaMovement(0, 0, 0);
            sp.fallDistance = 0;
        }
        return true;
    }
    public static final Set<ResourceLocation> HAZARD_DEATHS = Set.of(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.FALL_DAMAGE, GameConstants.DeathReasons.CANNOT_SWIM, GameConstants.DeathReasons.DROWNED,
            GameConstants.DeathReasons.LAVA, GameConstants.DeathReasons.FROZEN, GameConstants.DeathReasons.DEATH_IN_DARKNESS,
            GameConstants.DeathReasons.MANHOLE_SUFFOCATION, GameConstants.DeathReasons.STALACTITE_IMPALE,
            GameConstants.DeathReasons.BOULDER_CRUSH, GameConstants.DeathReasons.LOG_CRUSH,
            GameConstants.DeathReasons.INCINERATOR_PUSHED, GameConstants.DeathReasons.FLAMETHROWER_BURNED,
            GameConstants.DeathReasons.THIRST, GameConstants.DeathReasons.STARVED, GameConstants.DeathReasons.DRY_DEATH,
            GameConstants.DeathReasons.SELF_LOST, GameConstants.DeathReasons.ANCIENT_BITE,
            GameConstants.DeathReasons.TOUCH_INCORRECT);
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer)) { return true; }
            return !blockHazardDeathIfControlled(victim, deathReason);
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim == null) { return; }
            ManipulatorPlayerComponent.removePuppetWanderEffects(victim);
            InControlCCA cca = KEY.getNullable(victim);
            if (cca != null && cca.isControlling) { cca.stopControlFromUpstream(false); }
            ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(victim);
            if (comp != null) { comp.clearControlAndWander(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (player == null) { return; }
            if (RoleUtils.compareRole(role, ModRoles.MANIPULATOR)) {
                ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(player);
                if (comp != null) { comp.clearControlAndWander(); }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null) { return; }
            ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(sp);
            if (comp != null) { comp.clearControlAndWander(); }
            ManipulatorPlayerComponent.removePuppetWanderEffects(sp);
            InControlCCA cca = KEY.getNullable(sp);
            if (cca != null && cca.isControlling) { cca.stopControlFromUpstream(false); }
        });
    }
    public static boolean blockHazardDeathIfControlled(Player victim, ResourceLocation deathReason) {
        if (victim == null || !isHazardDeath(deathReason)) { return false; }
        return bounceBackIfControlled(victim);
    }
    public static boolean isHazardDeath(ResourceLocation reason) { return reason != null && HAZARD_DEATHS.contains(reason); }
    @Override public void readFromSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        isControlling = compoundTag.getBoolean("isControlling");
        controlTimer = compoundTag.getInt("controlTimer");
        controller = compoundTag.hasUUID("controller") ? compoundTag.getUUID("controller") : null;
    }
    @Override public void writeToSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        compoundTag.putBoolean("isControlling", isControlling);
        compoundTag.putInt("controlTimer", controlTimer);
        if (controller != null)
            compoundTag.putUUID("controller", controller);
    }
    public void stopControl() {
        stopControl(true);
    }
    public void stopControl(boolean notifyVictim) {
        if (isControlling && this.player.fallDistance > 3) { bounceToSafe(); }
        if (notifyVictim && isControlling && this.player != null) {
            this.player.displayClientMessage(Component.translatable("message.noellesroles.manipulator.control_ended")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        this.resetState();
        this.sync();
    }
    public void stopControlFromUpstream(boolean isTimeout) {
        UUID ctrlUuid = this.controller;
        this.controller = null;
        if (ctrlUuid != null && player instanceof ServerPlayer sp) {
            Player controllerPlayer = sp.level().getPlayerByUUID(ctrlUuid);
            if (controllerPlayer != null) {
                ManipulatorPlayerComponent controllerComponent = ManipulatorPlayerComponent.KEY.getNullable(controllerPlayer);
                if (controllerComponent != null) {
                    controllerComponent.stopControl(isTimeout);
                    return;
                }
            }
        }
        if (this.isControlling || this.controlTimer > 0) {
            this.stopControl();
        } else {
            this.init();
        }
    }
    @Override public void serverTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isControlling) { this.stopControlFromUpstream(false); }
            if (player.hasEffect(ModEffects.PUPPET_WANDER)) {
                ManipulatorPlayerComponent.removePuppetWanderEffects(player);
            }
            return;
        }
        if (isControlling) {
            if (controlTimer > 0) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 10, 0, true, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 10, 0, true, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 10, 0, true, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 10, 0, true, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, 10, 0, true, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, 10, 0, true, false, true));
                player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 10, 0, true, false, true));
                if (player instanceof ServerPlayer sp) { driveMovement(sp); }
                --controlTimer;
                if (controlTimer % 20 == 0) { sync(); }
            }
            if (controlTimer <= 0) { this.stopControlFromUpstream(true); }
        } else if (player instanceof ServerPlayer sp && sp.hasEffect(ModEffects.PUPPET_WANDER)) {
            if (sp.onGround() && sp.getY() > sp.level().getMinBuildHeight() + 1
                    && !sp.isInWater() && !sp.isUnderWater() && !sp.isInLava()) {
                hasSafePos = true;
                safeX = sp.getX();
                safeY = sp.getY();
                safeZ = sp.getZ();
            } else if (!hasSafePos) {
                recordSafePosition(sp);
            }
        }
    }
    private void driveMovement(ServerPlayer sp) {
        if (!hasSafePos) {
            hasSafePos = true;
            safeX = sp.getX();
            safeY = sp.getY();
            safeZ = sp.getZ();
        }
        if (sp.onGround() && sp.getY() > sp.level().getMinBuildHeight() + 1
                && !sp.isInWater() && !sp.isUnderWater() && !sp.isInLava()) {
            hasSafePos = true;
            safeX = sp.getX();
            safeY = sp.getY();
            safeZ = sp.getZ();
        }
        boolean fresh = inputFreshTicks > 0;
        if (fresh) {
            sp.setYRot(inputYaw);
            sp.setYHeadRot(inputYaw);
            sp.setXRot(inputPitch);
        }
        boolean useHeld = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_USE) != 0;
        if (useHeld && !useHeldLast) { tryUseInteraction(sp); }
        useHeldLast = useHeld;
        double f = 0, l = 0;
        if (fresh) {
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_FORWARD) != 0)
                f += 1;
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_BACK) != 0)
                f -= 1;
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_LEFT) != 0)
                l += 1;
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_RIGHT) != 0)
                l -= 1;
        }
        boolean sprint = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_SPRINT) != 0;
        double speed = sprint ? 0.26 : 0.20;
        double rad = Math.toRadians(inputYaw);
        double sin = Math.sin(rad), cos = Math.cos(rad);
        Vec3 fwd = new Vec3(-sin, 0, cos);
        Vec3 left = new Vec3(cos, 0, sin);
        Vec3 horizontal = fwd.scale(f).add(left.scale(l));
        if (horizontal.lengthSqr() > 1.0e-4) {
            horizontal = horizontal.normalize().scale(speed);
        } else { horizontal = Vec3.ZERO; }
        if (sp.onGround()) {
            verticalVelocity = 0;
            if (fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_JUMP) != 0) { verticalVelocity = 0.42; }
        } else {
            verticalVelocity -= 0.08;
            verticalVelocity *= 0.98;
            if (verticalVelocity < -3.0)
                verticalVelocity = -3.0;
        }
        Vec3 delta = new Vec3(horizontal.x, verticalVelocity, horizontal.z);
        sp.move(MoverType.SELF, delta);
        sp.setDeltaMovement(horizontal.x, verticalVelocity, horizontal.z);
        if (sp.isInWater() || sp.isUnderWater() || sp.isInLava()) { bounceToSafe(); }
        if (delta.lengthSqr() > 1.0e-5) { sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), sp.getXRot()); }
        sp.hasImpulse = true;
        if (inputFreshTicks > 0)
            inputFreshTicks--;
    }
    private void tryUseInteraction(ServerPlayer sp) {
        double reach = 4.5;
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(reach));
        BlockHitResult hit = sp.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
        if (hit.getType() != HitResult.Type.BLOCK)
            return;
        InteractionResult result = sp.level().getBlockState(hit.getBlockPos()).useWithoutItem(sp.level(), sp, hit);
        if (result.consumesAction()) { sp.swing(InteractionHand.MAIN_HAND, true); }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
