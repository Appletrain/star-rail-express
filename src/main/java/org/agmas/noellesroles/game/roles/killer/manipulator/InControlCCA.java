// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.manipulator;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.Set;
public class InControlCCA implements RoleComponent, ServerTickingComponent {
    public static final SparseRoleSlotKey<InControlCCA> KEY = SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "in_control"), InControlCCA.class, InControlCCA::new);
    public Player player;
    private boolean hasSafePos = false;
    private double safeX, safeY, safeZ;
    private static boolean eventsRegistered = false;
    public InControlCCA(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return false; }
    private void resetState() {
        hasSafePos = false;
    }
    @Override public void init() {
        resetState();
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
    public void bounceToSafe() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        sp.setDeltaMovement(0, 0, 0);
        sp.fallDistance = 0;
        if (hasSafePos) {
            sp.teleportTo(safeX, safeY, safeZ);
            sp.connection.teleport(safeX, safeY, safeZ, sp.getYRot(), sp.getXRot());
        }
    }
    public static boolean isControlledOrWandering(Player player) {
        return player != null && player.hasEffect(ModEffects.PUPPET_WANDER);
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
            if (cca != null) { cca.resetState(); }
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
            if (cca != null) { cca.resetState(); }
        });
    }
    public static boolean blockHazardDeathIfControlled(Player victim, ResourceLocation deathReason) {
        if (victim == null || !isHazardDeath(deathReason)) { return false; }
        return bounceBackIfControlled(victim);
    }
    public static boolean isHazardDeath(ResourceLocation reason) { return reason != null && HAZARD_DEATHS.contains(reason); }
    @Override public void readFromSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
    }
    @Override public void writeToSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
    }
    @Override public void serverTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            if (player.hasEffect(ModEffects.PUPPET_WANDER)) {
                ManipulatorPlayerComponent.removePuppetWanderEffects(player);
            }
            resetState();
            return;
        }
        if (player instanceof ServerPlayer sp && sp.hasEffect(ModEffects.PUPPET_WANDER)) {
            if (sp.onGround() && sp.getY() > sp.level().getMinBuildHeight() + 1
                    && !sp.isInWater() && !sp.isUnderWater() && !sp.isInLava()) {
                hasSafePos = true;
                safeX = sp.getX();
                safeY = sp.getY();
                safeZ = sp.getZ();
            } else if (!hasSafePos) {
                recordSafePosition(sp);
            }
        } else if (hasSafePos) {
            hasSafePos = false;
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
