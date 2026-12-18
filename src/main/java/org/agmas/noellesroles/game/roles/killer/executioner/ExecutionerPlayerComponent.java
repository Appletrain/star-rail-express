// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.executioner;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.AlivePlayerRoleTeamInfo;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
public class ExecutionerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ExecutionerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "executioner"), ExecutionerPlayerComponent.class, ExecutionerPlayerComponent::new);
    private final Player player;
    public UUID target;
    public boolean targetSelected = false;
    public boolean shopUnlocked = false;
    private transient int retryCooldown = 0;
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.target = null;
        this.targetSelected = false;
        this.shopUnlocked = false;
        this.retryCooldown = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public ExecutionerPlayerComponent(Player player) {
        this.player = player;
        this.target = null;
        this.targetSelected = false;
        this.shopUnlocked = false;
    }
    public void sync() { KEY.sync(this.player); }
    public void serverTick() {
        SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.EXECUTIONER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (target == null) {
            if (this.targetSelected && NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) {
                this.targetSelected = false;
                this.sync();
            }
            if (retryCooldown > 0) {
                retryCooldown--;
            } else if (!assignRandomTarget(false)) {
                retryCooldown = 20;
            }
        }
        if (target != null) {
            retryCooldown = 0;
            if (PelicanManager.isStashed(target)) {
                if (redirectTargetToAlivePelicanIfStashed(gameWorldComponent))
                    return;
                this.target = null;
                this.targetSelected = false;
                if (!assignRandomTarget(false)) {
                    retryCooldown = 20;
                    this.sync();
                }
                return;
            }
            Player targetPlayer = player.level().getPlayerByUUID(target);
            if (targetPlayer == null) {
                this.shopUnlocked = true;
                this.target = null;
                this.targetSelected = false;
                if (!assignRandomTarget(false)) {
                    retryCooldown = 20;
                    this.sync();
                }
                return;
            }
            var t_role = gameWorldComponent.getRole(targetPlayer);
            boolean targetIsAlivePelican = isAlivePelicanTarget(targetPlayer, gameWorldComponent);
            AlivePlayerRoleTeamInfo teamInfo = gameWorldComponent.getAlivePlayerRoleTeamInfo();
            boolean needChange = !targetIsAlivePelican && judgeRole(teamInfo, t_role);
            if (t_role == null || GameUtils.isPlayerEliminatedIgnoreShitSplit(targetPlayer) || needChange) {
                this.shopUnlocked = true;
                this.target = null;
                this.targetSelected = false;
                if (!assignRandomTarget(false)) {
                    retryCooldown = 20;
                    this.sync();
                }
            }
        }
    }
    public static boolean judgeRole(Level level, SRERole t_role) {
        if (t_role == null)
            return true;
        return judgeRole(SREGameWorldComponent.KEY.get(level).getAlivePlayerRoleTeamInfo(), t_role);
    }
    private static boolean judgeRole(AlivePlayerRoleTeamInfo info, SRERole t_role) {
        if (t_role == null)
            return true;
        if (RoleUtils.compareRole(t_role, SpecialGameModeRoles.SUPER_LOOSE_END)) { return false; }
        if (t_role.isInnocent()) { return false; }
        if (info.hasInnocentAndVigilante()) { return true; }
        if (t_role.isNeutrals() && !t_role.isNeutralForKiller()) { return false; }
        return true;
    }
    private boolean redirectTargetToAlivePelicanIfStashed(SREGameWorldComponent gameWorldComponent) {
        UUID pelicanId = PelicanManager.getPelicanForStashed(this.target);
        if (pelicanId == null) { return false; }
        Player pelican = player.level().getPlayerByUUID(pelicanId);
        if (!isAlivePelicanTarget(pelican, gameWorldComponent)) { return false; }
        this.target = pelicanId;
        this.targetSelected = true;
        this.sync();
        return true;
    }
    private boolean isAlivePelicanTarget(Player targetCandidate, SREGameWorldComponent gameWorldComponent) {
        return targetCandidate != null && !targetCandidate.getUUID().equals(player.getUUID())
                && GameUtils.isPlayerAliveAndSurvival(targetCandidate) && !PelicanManager.isStashed(targetCandidate)
                && gameWorldComponent.isRole(targetCandidate, ModRoles.PELICAN);
    }
    private Player findAlivePelicanTarget(SREGameWorldComponent gameWorldComponent) {
        List<Player> pelicans = new ArrayList<>();
        for (Player candidate : player.level().players()) {
            if (target != null && target.equals(candidate.getUUID())) { continue; }
            if (isAlivePelicanTarget(candidate, gameWorldComponent)) { pelicans.add(candidate); }
        }
        if (pelicans.isEmpty()) { return null; }
        Collections.shuffle(pelicans);
        return pelicans.getFirst();
    }
    public void assignRandomTarget() { assignRandomTarget(false); }
    private boolean hasAnotherSelectableTarget(SREGameWorldComponent gameWorldComponent) {
        var lovercca = LoversComponent.KEY.get(player);
        Player mylover = lovercca.isLover() ? lovercca.getLoverAsPlayer() : null;
        AlivePlayerRoleTeamInfo teamInfo = gameWorldComponent.getAlivePlayerRoleTeamInfo();
        for (Player p : player.level().players()) {
            if (p.getUUID().equals(player.getUUID())) { continue; }
            if (mylover != null && p.getUUID().equals(mylover.getUUID())) { continue; }
            if (this.target != null && this.target.equals(p.getUUID())) { continue; }
            if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            if (PelicanManager.isStashed(p)) { continue; }
            final var role = gameWorldComponent.getRole(p);
            if (role == null) { continue; }
            if (!judgeRole(teamInfo, role) || isAlivePelicanTarget(p, gameWorldComponent)) {
                return true;
            }
        }
        return false;
    }
    public boolean assignRandomTarget(boolean bindNewOne) {
        SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null)
            return false;
        if (NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) {
            if (!bindNewOne || (this.target == null && !this.targetSelected)) { return false; }
            if (!hasAnotherSelectableTarget(gameWorldComponent)) { return false; }
            this.target = null;
            this.targetSelected = false;
            this.sync();
            return true;
        }
        if (!bindNewOne && (target != null)) { return false; }
        List<Player> eligibleTargets = new ArrayList<>();
        List<Player> nonMeatballTargets = new ArrayList<>();
        var lovercca = LoversComponent.KEY.get(player);
        Player mylover = null;
        if (lovercca.isLover()) { mylover = lovercca.getLoverAsPlayer(); }
        AlivePlayerRoleTeamInfo teamInfo = gameWorldComponent.getAlivePlayerRoleTeamInfo();
        for (Player p : player.level().players()) {
            if (p.getUUID().equals(player.getUUID())) { continue; }
            if (mylover != null && p.getUUID().equals(mylover.getUUID())) { continue; }
            if (bindNewOne && target != null && target.equals(p.getUUID()))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            if (PelicanManager.isStashed(p)) { continue; }
            final var role = gameWorldComponent.getRole(p);
            if (role != null && !judgeRole(teamInfo, role)) {
                eligibleTargets.add(p);
                if (!RoleUtils.compareRole(role, ModRoles.MEATBALL)) { nonMeatballTargets.add(p); }
            }
        }
        if (bindNewOne && target != null && nonMeatballTargets.isEmpty() && !eligibleTargets.isEmpty()) { return false; }
        List<Player> selectionPool = nonMeatballTargets.isEmpty() ? eligibleTargets : nonMeatballTargets;
        if (!selectionPool.isEmpty()) {
            Collections.shuffle(selectionPool);
            this.target = selectionPool.getFirst().getUUID();
            this.targetSelected = true;
            this.sync();
            return true;
        }
        Player pelicanTarget = findAlivePelicanTarget(gameWorldComponent);
        if (pelicanTarget != null) {
            this.target = pelicanTarget.getUUID();
            this.targetSelected = true;
            this.sync();
            return true;
        }
        return false;
    }
    public void setTarget(UUID target) {
        if (RoleCatalogBridgeSpi.isBlocked(getPlayer(), target, Noellesroles.id("executioner"))) return;
        if (!NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) { return; }
        if (target == null) {
            this.target = null;
            this.targetSelected = false;
            this.sync();
            return;
        }
        if (target.equals(player.getUUID())) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        if (PelicanManager.isStashed(target)) {
            UUID pelicanId = PelicanManager.getPelicanForStashed(target);
            if (pelicanId == null) { return; }
            Player pelican = player.level().getPlayerByUUID(pelicanId);
            if (!isAlivePelicanTarget(pelican, gameWorld)) { return; }
            this.target = pelicanId;
            this.targetSelected = true;
            this.sync();
            return;
        }
        Player targetPlayer = player.level().getPlayerByUUID(target);
        if (targetPlayer == null || targetPlayer.equals(player) || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
            return;
        }
        SRERole targetRole = gameWorld.getRole(targetPlayer);
        if (targetRole == null) { return; }
        AlivePlayerRoleTeamInfo teamInfo = gameWorld.getAlivePlayerRoleTeamInfo();
        if (judgeRole(teamInfo, targetRole) && !isAlivePelicanTarget(targetPlayer, gameWorld)) { return; }
        this.target = target;
        this.targetSelected = true;
        this.sync();
    }
    public void unlockShop() {
        this.shopUnlocked = true;
        this.sync();
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.target != null) { tag.putUUID("target", this.target); }
        tag.putBoolean("targetSelected", this.targetSelected);
        tag.putBoolean("shopUnlocked", this.shopUnlocked);
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.target = tag.contains("target") ? tag.getUUID("target") : null;
        this.targetSelected = tag.getBoolean("targetSelected");
        this.shopUnlocked = tag.getBoolean("shopUnlocked");
    }
    @Override public void clientTick() {
    }
    public static void registerBackfireEvent() {
        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            if (player == null || target == null) { return TrueFalseResult.PASS; }
            if (ShootingFrenzyPlayerComponent.isInFrenzy(player)) { return TrueFalseResult.FALSE; }
            SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent == null) { return TrueFalseResult.PASS; }
            if (gameWorldComponent.isRole(target, ModRoles.VOODOO) && NoellesRolesConfig.HANDLER.instance().voodooShotLikeEvil) {
                return TrueFalseResult.FALSE;
            }
            if (gameWorldComponent.isRole(player, ModRoles.EXECUTIONER)) {
                if (player.getMainHandItem().is(TMMItems.DERRINGER)) {
                    return TrueFalseResult.PASS;
                }
                ExecutionerPlayerComponent executionerPlayerComponent = ExecutionerPlayerComponent.KEY.get(player);
                if (executionerPlayerComponent.target != null && executionerPlayerComponent.target.equals(target.getUUID())
                        && player.getMainHandItem().is(TMMItems.REVOLVER)) {
                    return TrueFalseResult.FALSE;
                }
            }
            return TrueFalseResult.PASS;
        });
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
