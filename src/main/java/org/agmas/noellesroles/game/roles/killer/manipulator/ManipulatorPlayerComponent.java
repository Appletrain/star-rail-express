// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.manipulator;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowPlayerControlled;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class ManipulatorPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final SparseRoleSlotKey<ManipulatorPlayerComponent> KEY = SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "manipulator"), ManipulatorPlayerComponent.class, ManipulatorPlayerComponent::new);
    public static final int DIRECT_CONTROL_RANGE = 200;
    @Override public Player getPlayer() { return player; }
    private final Player player;
    public UUID target;
    private UUID wanderTarget;
    private int wanderTicksRemaining;
    public int cooldown;
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public ManipulatorPlayerComponent(Player player) {
        this.player = player;
        this.target = null;
        this.cooldown = 0;
    }
    private static NoellesRolesConfig config() { return NoellesRolesConfig.HANDLER.instance(); }
    @Override public void init() {
        clearControlAndWander();
    }
    @Override public void clear() { clearControlAndWander(); }
    public void clearAll() { clearControlAndWander(); }
    public void clearControlAndWander() {
        clearActiveWanderTarget(false);
        this.target = null;
        this.cooldown = 0;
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
            if (this.wanderTarget.equals(this.target)) {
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
    public void setTarget(UUID targetUuid) {
        if (RoleCatalogBridgeSpi.isBlocked(getPlayer(), targetUuid, Noellesroles.id("manipulator"))) return;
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
    public float getCooldownSeconds() {
        if (player instanceof ServerPlayer || player.level().isClientSide) {
            return SREAbilityPlayerComponent.KEY.get(player).cooldown / 20.0f;
        }
        return cooldown / 20.0f;
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp))
            return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (!gw.isRunning() || !gw.isRole(sp, ModRoles.MANIPULATOR) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (this.wanderTarget != null) { this.clearActiveWanderTarget(true); }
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
    }
    private boolean isActiveManipulator() {
        if (player == null || player.level().isClientSide())
            return false;
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.MANIPULATOR);
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.target != null) { tag.putUUID("target", this.target); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.target = tag.hasUUID("target") ? tag.getUUID("target") : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
