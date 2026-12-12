package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.rules.ReplayRules;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

public final class RoleVisibilityService {
    private static final ExtensionRegistry<Function<ServerPlayer, SRERole>> DISGUISES = new ExtensionRegistry<>();
    private final ServerLevel world;
    private final Map<UUID, Access> sentAccess = new HashMap<>();
    private final Set<UUID> bodyReaders = new HashSet<>();
    private final Map<UUID, Map<UUID, Grant>> grants = new HashMap<>();
    private boolean settled;

    public RoleVisibilityService(ServerLevel world) { this.world = world; }

    public static void registerDisguise(ResourceLocation role, Function<ServerPlayer, SRERole> display) {
        DISGUISES.register(role, display);
    }

    public static RoleVisibilityService get(ServerLevel level) {
        return SRERoleWorldComponent.KEY.get(level).visibility();
    }

    private enum Access { NONE, SELF, PLAYING, OBSERVER, FINAL }
    private record Grant(int viewerId, int targetId, SRERole viewerRole, SRERole targetRole, long until) {}
    public record View(Map<UUID, SRERole> roles, Set<UUID> teammates, Set<UUID> inspected, boolean finalRoles, boolean active) {}

    private Access access(ServerPlayer viewer) {
        if (viewer.level() != world) return Access.NONE;
        var game = SREGameWorldComponent.KEY.get(world);
        if (game.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE) return Access.NONE;
        if (settled && game.getModeRuntime().revealFinalRoles()) return Access.FINAL;
        if (!game.isRunning() || ReplayRules.matchesCantSendReplay(viewer)) return Access.SELF;
        if (GameUtils.isPlayerSpectatingOrCreative(viewer)) {
            return game.getModeRuntime().allowSpectatorRoles(viewer) ? Access.OBSERVER : Access.SELF;
        }
        return Access.PLAYING;
    }

    public boolean canInspectBodies(ServerPlayer viewer) {
        return canInspectBodies(viewer, access(viewer));
    }

    private boolean canInspectBodies(ServerPlayer viewer, Access access) {
        if (access == Access.OBSERVER || access == Access.FINAL) return true;
        SRERole role = SREGameWorldComponent.KEY.get(world).getRole(viewer);
        return access == Access.PLAYING && role != null && role.canSeeBodyRoleInfo(viewer);
    }

    public boolean grant(ServerPlayer viewer, ServerPlayer target, int ticks) {
        if (ticks <= 0 || viewer == target || target.level() != world || access(viewer) != Access.PLAYING
                || world.getPlayerByUUID(viewer.getUUID()) != viewer || world.getPlayerByUUID(target.getUUID()) != target) return false;
        var game = SREGameWorldComponent.KEY.get(world);
        SRERole viewerRole = game.getRole(viewer);
        SRERole targetRole = game.getRole(target);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE || game.getModeRuntime().isRoleSelectionPending()
                || viewerRole == null || targetRole == null || !GameUtils.isPlayerAliveAndSurvival(target)) return false;
        grants.computeIfAbsent(viewer.getUUID(), ignored -> new HashMap<>()).put(target.getUUID(),
                new Grant(viewer.getId(), target.getId(), viewerRole, targetRole, world.getGameTime() + ticks));
        SRERoleWorldComponent.KEY.get(world).syncWith(viewer);
        return true;
    }

    public void revoke(ServerPlayer viewer, UUID target) {
        var authorized = grants.get(viewer.getUUID());
        if (authorized != null && authorized.remove(target) != null && viewer.level() == world) {
            SRERoleWorldComponent.KEY.get(world).syncWith(viewer);
        }
    }

    private boolean valid(ServerPlayer viewer, UUID targetId, Grant grant) {
        if (grant == null || grant.until <= world.getGameTime() || viewer.getId() != grant.viewerId) return false;
        var target = world.getPlayerByUUID(targetId);
        var game = SREGameWorldComponent.KEY.get(world);
        return target != null && target.getId() == grant.targetId && GameUtils.isPlayerAliveAndSurvival(target)
                && game.getRole(viewer) == grant.viewerRole && game.getRole(target) == grant.targetRole;
    }

    public View snapshot(ServerPlayer viewer) {
        Access access = access(viewer);
        var visible = new HashMap<UUID, SRERole>();
        var teammates = new HashSet<UUID>();
        var inspected = new HashSet<UUID>();
        var view = new View(visible, teammates, inspected, access == Access.FINAL, access != Access.NONE);
        if (access == Access.NONE) return view;
        var roles = SRERoleWorldComponent.KEY.get(world).getRoles();
        UUID self = viewer.getUUID();
        SRERole own = roles.get(self);
        if (own != null) visible.put(self, own);
        if (access == Access.SELF || (own == null && access == Access.PLAYING)) return view;
        var authorized = grants.getOrDefault(self, Map.of());
        for (var entry : roles.entrySet()) {
            UUID target = entry.getKey();
            SRERole role = entry.getValue();
            if (role == null || target == null || self.equals(target)) continue;
            if (access == Access.FINAL || access == Access.OBSERVER) {
                visible.put(target, role);
                continue;
            }
            boolean inspectedTarget = valid(viewer, target, authorized.get(target));
            if (inspectedTarget) {
                visible.put(target, role);
                inspected.add(target);
            }
            if (own.isKillerTeam() && !own.isHideRoleInfoWhenSeen() && !role.isHideRoleInfoWhenSeen()) {
                var disguise = DISGUISES.get(role.identifier());
                if (disguise != null) {
                    role = world.getPlayerByUUID(target) instanceof ServerPlayer player ? disguise.apply(player) : null;
                }
                if (role == null || !role.isVisibleKillerTeammate()) continue;
                teammates.add(target);
                if (!inspectedTarget && own.canSeeTeammateKillerRole()) visible.put(target, role);
            }
        }
        return view;
    }

    public void recordSync(ServerPlayer viewer) {
        if (viewer.level() == world) sentAccess.put(viewer.getUUID(), access(viewer));
    }

    public void tick() {
        if (sentAccess.isEmpty() && grants.isEmpty()) return;
        for (ServerPlayer viewer : world.players()) {
            UUID id = viewer.getUUID();
            Access access = access(viewer);
            boolean canRead = canInspectBodies(viewer, access);
            if (canRead ? bodyReaders.add(id) : bodyReaders.remove(id)) {
                for (var body : world.getEntities(TMMEntities.PLAYER_BODY, body -> PlayerLookup.tracking(body).contains(viewer))) {
                    PlayerBodyEntityComponent.KEY.syncWith(viewer, body.asComponentProvider());
                }
            }
            boolean changed = sentAccess.containsKey(id) && sentAccess.get(id) != access;
            var authorized = grants.get(id);
            if (authorized != null) {
                changed |= authorized.entrySet().removeIf(entry -> access != Access.PLAYING
                        || !valid(viewer, entry.getKey(), entry.getValue()));
                if (authorized.isEmpty()) grants.remove(id);
            }
            if (changed) SRERoleWorldComponent.KEY.get(world).syncWith(viewer);
        }
    }

    public void invalidate(UUID id) {
        grants.remove(id);
        for (var entry : grants.entrySet()) {
            if (entry.getValue().remove(id) != null) sentAccess.put(entry.getKey(), Access.NONE);
        }
    }

    public void disconnect(UUID id) {
        invalidate(id);
        sentAccess.remove(id);
        bodyReaders.remove(id);
    }

    public void publishFinalRoles() {
        settled = true;
        grants.clear();
        SRERoleWorldComponent.KEY.get(world).sync();
    }

    public void reset() {
        settled = false;
        sentAccess.clear();
        bodyReaders.clear();
        grants.clear();
    }
}
