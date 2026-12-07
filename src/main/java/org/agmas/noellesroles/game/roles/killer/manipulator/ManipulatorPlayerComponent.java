// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.manipulator;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerControlled;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
public class ManipulatorPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ManipulatorPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "manipulator"), ManipulatorPlayerComponent.class, ManipulatorPlayerComponent::new);
    public static final int DIRECT_CONTROL_RANGE = 200;
    @Override public Player getPlayer() { return player; }
    private final Player player;
    public UUID target;
    private UUID wanderTarget;
    private int wanderTicksRemaining;
    public final Set<UUID> markedTargets = new LinkedHashSet<>();
    public boolean isControlling;
    public int cooldown;
    private UUID staringAt;
    private int markProgressTicks;
    private double anchorX, anchorY, anchorZ;
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public ManipulatorPlayerComponent(Player player) {
        this.player = player;
        this.target = null;
        this.isControlling = false;
        this.cooldown = 0;
    }
    private static NoellesRolesConfig config() { return NoellesRolesConfig.HANDLER.instance(); }
    @Override public void init() {
        clearControlAndWander();
    }
    @Override public void clear() { clearControlAndWander(); }
    public void clearAll() { clearControlAndWander(); }
    public void clearControlAndWander() {
        if (isControlling && player instanceof ServerPlayer sp) { sp.setInvulnerable(false); }
        if (target != null) {
            Player targetPlayer = resolvePlayer(target);
            if (targetPlayer != null) {
                InControlCCA cca = InControlCCA.KEY.getNullable(targetPlayer);
                if (cca != null && cca.isControlling) { cca.stopControl(false); }
            }
        }
        clearActiveWanderTarget(false);
        this.target = null;
        this.markedTargets.clear();
        this.isControlling = false;
        this.cooldown = 0;
        this.staringAt = null;
        this.markProgressTicks = 0;
        this.sync();
    }
    private Player resolvePlayer(UUID uuid) {
        if (uuid == null || player == null) { return null; }
        if (player.getServer() != null) {
            ServerPlayer sp = player.getServer().getPlayerList().getPlayer(uuid);
            if (sp != null) { return sp; }
        }
        return player.level().getPlayerByUUID(uuid);
    }
    private void clearActiveWanderTarget(boolean sendSync) {
        boolean changed = this.wanderTarget != null || this.wanderTicksRemaining > 0;
        if (this.wanderTarget != null) {
            Player prevTarget = resolvePlayer(this.wanderTarget);
            if (prevTarget != null) { removePuppetWanderEffects(prevTarget); }
            if (!isControlling && this.wanderTarget.equals(this.target)) {
                this.target = null;
                changed = true;
            }
            this.wanderTarget = null;
        }
        this.wanderTicksRemaining = 0;
        if (sendSync && changed) { this.sync(); }
    }
    public static void removePuppetWanderEffects(Player target) {
        if (target == null) { return; }
        target.removeEffect(ModEffects.PUPPET_WANDER);
        target.removeEffect(ModEffects.BLACK_MONITOR);
        target.removeEffect(ModEffects.MOVE_BANED);
        target.removeEffect(ModEffects.TURN_BANED);
        target.removeEffect(ModEffects.USED_BANED);
        target.removeEffect(ModEffects.INVENTORY_BANED);
        target.removeEffect(ModEffects.SKILL_BANED);
    }
    public void sync() { KEY.sync(this.player); }
    public boolean canUseAbility() { return !isControlling; }
    public void setTarget(UUID targetUuid) {
        if (!(player instanceof ServerPlayer sp))
            return;
        if (!isActiveManipulator() || !GameUtils.isPlayerAliveAndSurvival(sp)
                || !SREGameWorldComponent.KEY.get(sp.level()).isRunning())
            return;
        if (targetUuid == null || targetUuid.equals(player.getUUID()))
            return;
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
        if (ability.cooldown > 0)
            return;
        Player targetPlayer = player.level().getPlayerByUUID(targetUuid);
        if (!(targetPlayer instanceof ServerPlayer targetServerPlayer))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(targetPlayer))
            return;
        if (sp.distanceTo(targetPlayer) > DIRECT_CONTROL_RANGE) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.manipulator.out_of_range")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!AllowPlayerControlled.EVENT.invoker().allowControlled(player, targetPlayer)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.manipulator.control_blocked")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        clearActiveWanderTarget(false);
        ConfigWorldComponent.onPlayerUsedSkill(sp);
        int controlTime = GameConstants.getInTicks(0, config().manipulatorControlSeconds);
        this.wanderTarget = targetUuid;
        this.wanderTicksRemaining = controlTime;
        this.target = targetUuid;
        InControlCCA.KEY.get(targetServerPlayer).recordSafePosition(targetServerPlayer);
        applyPuppetWander(targetServerPlayer, controlTime);
        ability.cooldown = GameConstants.getInTicks(0, config().manipulatorCooldown);
        ability.sync();
        this.sync();
        sp.displayClientMessage(Component.translatable("message.noellesroles.manipulator.control_started",
                targetPlayer.getName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }
    private static void applyPuppetWander(ServerPlayer target, int durationTicks) {
        target.addEffect(new MobEffectInstance(ModEffects.PUPPET_WANDER, durationTicks, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, durationTicks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, durationTicks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, durationTicks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, durationTicks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, durationTicks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, durationTicks, 0, false, false, false));
    }
    public void stopControl(boolean timeout) {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        if (target != null) {
            Player targetPlayer = player.level().getPlayerByUUID(target);
            if (targetPlayer != null) {
                InControlCCA cca = InControlCCA.KEY.getNullable(targetPlayer);
                if (cca != null) { cca.stopControl(); }
            }
        }
        isControlling = false;
        target = null;
        serverPlayer.setInvulnerable(false);
        if (timeout) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.manipulator.control_timeout")
                            .withStyle(ChatFormatting.YELLOW), true);
        } else {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.manipulator.control_stopped")
                            .withStyle(ChatFormatting.GREEN), true);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        this.sync();
    }
    public float getControlSeconds() {
        if (target == null)
            return 0f;
        Player targetPlayer = player.level().getPlayerByUUID(target);
        if (targetPlayer != null) {
            InControlCCA cca = InControlCCA.KEY.getNullable(targetPlayer);
            return cca != null ? cca.controlTimer / 20.0f : 0f;
        }
        return 0f;
    }
    public float getCooldownSeconds() {
        if (player instanceof ServerPlayer || player.level().isClientSide) {
            return SREAbilityPlayerComponent.KEY.get(player).cooldown / 20.0f;
        }
        return cooldown / 20.0f;
    }
    public float getMarkProgress() {
        int need = config().manipulatorMarkSeconds * 20;
        if (need <= 0)
            return 0f;
        return Math.min(1f, (float) markProgressTicks / need);
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp))
            return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (!gw.isRunning() || !gw.isRole(sp, ModRoles.MANIPULATOR) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (this.isControlling) { this.stopControl(false); }
            if (this.wanderTarget != null) { this.clearActiveWanderTarget(true); }
            resetStare();
            return;
        }
        if (this.wanderTarget != null) {
            if (this.wanderTicksRemaining > 0) { this.wanderTicksRemaining--; }
            Player wTarget = resolvePlayer(this.wanderTarget);
            if (this.wanderTicksRemaining <= 0 || wTarget == null
                    || !GameUtils.isPlayerAliveAndSurvival(wTarget)
                    || !wTarget.hasEffect(ModEffects.PUPPET_WANDER)) {
                clearActiveWanderTarget(true);
            }
        }
        if (isControlling) {
            sp.setInvulnerable(true);
            sp.setDeltaMovement(0, 0, 0);
            sp.fallDistance = 0;
            if (sp.distanceToSqr(anchorX, anchorY, anchorZ) > 2.25) { sp.teleportTo(anchorX, anchorY, anchorZ); }
            if (sp.level().getGameTime() % 20 == 0) {
                if (target != null) {
                    Player targetPlayer = sp.level().getPlayerByUUID(target);
                    InControlCCA cca = targetPlayer != null ? InControlCCA.KEY.getNullable(targetPlayer) : null;
                    if (cca == null || !cca.isControlling) { stopControl(false); }
                } else { stopControl(false); }
            }
            return;
        }
        resetStare();
    }
    private boolean isActiveManipulator() {
        if (player == null || player.level().isClientSide())
            return false;
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.MANIPULATOR);
    }
    private void resetStare() {
        staringAt = null;
        markProgressTicks = 0;
    }
    private void tickMarking(ServerPlayer sp) {
        if (!sp.isShiftKeyDown()) {
            resetStare();
            return;
        }
        ServerPlayer candidate = findStareCandidate(sp);
        if (candidate == null) {
            resetStare();
            return;
        }
        if (candidate.getUUID().equals(staringAt)) {
            markProgressTicks++;
        } else {
            staringAt = candidate.getUUID();
            markProgressTicks = 1;
        }
        int need = GameConstants.getInTicks(0, config().manipulatorMarkSeconds);
        if (markProgressTicks % 10 == 0 && markProgressTicks < need) {
            int remain = (need - markProgressTicks + 19) / 20;
            sp.displayClientMessage(Component.translatable("message.noellesroles.manipulator.mark_progress", remain)
                    .withStyle(ChatFormatting.GRAY), true);
        }
        if (markProgressTicks >= need) {
            if (markedTargets.add(candidate.getUUID())) {
                candidate.addEffect(new MobEffectInstance(MobEffects.CONFUSION,
                        GameConstants.getInTicks(0, config().manipulatorMarkNauseaSeconds), 0));
                int reward = config().manipulatorMarkReward;
                if (reward != 0) {
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
                    shop.addToBalance(reward);
                    shop.sync();
                }
                sp.displayClientMessage(Component.translatable("message.noellesroles.manipulator.mark_success",
                        candidate.getName()).withStyle(ChatFormatting.GREEN), true);
                sp.level().playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.4F);
                this.sync();
            }
            resetStare();
        }
    }
    private ServerPlayer findStareCandidate(ServerPlayer sp) {
        double maxRange = config().manipulatorMarkRange;
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getViewVector(1.0f).normalize();
        ServerPlayer best = null;
        double bestDot = 0.96;
        for (Player p : sp.level().players()) {
            if (!(p instanceof ServerPlayer other))
                continue;
            if (other == sp)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(other))
                continue;
            double dist = sp.distanceTo(other);
            if (dist > maxRange)
                continue;
            Vec3 targetEye = other.getEyePosition();
            Vec3 toTarget = targetEye.subtract(eye);
            if (toTarget.lengthSqr() < 1.0e-4)
                continue;
            Vec3 dirToTarget = toTarget.normalize();
            double dot = look.dot(dirToTarget);
            if (dot <= bestDot)
                continue;
            HitResult clip = sp.level().clip(new ClipContext(eye, targetEye,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
            if (clip.getType() == HitResult.Type.BLOCK)
                continue;
            best = other;
            bestDot = dot;
        }
        return best;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.target != null) { tag.putUUID("target", this.target); }
        ListTag markedList = new ListTag();
        for (UUID marked : this.markedTargets) { markedList.add(NbtUtils.createUUID(marked)); }
        tag.put("markedTargets", markedList);
        tag.putBoolean("isControlling", this.isControlling);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.target = tag.hasUUID("target") ? tag.getUUID("target") : null;
        this.markedTargets.clear();
        ListTag markedList = tag.getList("markedTargets", net.minecraft.nbt.Tag.TAG_INT_ARRAY);
        for (int i = 0; i < markedList.size(); i++) { this.markedTargets.add(NbtUtils.loadUUID(markedList.get(i))); }
        this.isControlling = tag.contains("isControlling") && tag.getBoolean("isControlling");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
