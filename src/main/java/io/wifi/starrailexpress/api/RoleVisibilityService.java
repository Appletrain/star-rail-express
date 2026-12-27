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
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

public final class RoleVisibilityService {
    private static final ExtensionRegistry<Function<ServerPlayer, SRERole>> DISGUISES = new ExtensionRegistry<>();
    private static final CopyOnWriteArrayList<PrioritizedInstinctProvider> INSTINCT_PROVIDERS = new CopyOnWriteArrayList<>();
    private final ServerLevel world;
    private final Map<UUID, Access> sentAccess = new HashMap<>();
    private final Map<UUID, Set<UUID>> sentInstinctHidden = new HashMap<>();
    private final Map<UUID, Set<UUID>> sentHiddenWhenEnabled = new HashMap<>();
    private final Map<UUID, Map<UUID, Integer>> sentInstinctColors = new HashMap<>();
    private final Map<UUID, BodyAccess> bodyReaders = new HashMap<>();
    private final Map<UUID, Map<UUID, Grant>> grants = new HashMap<>();
    private boolean settled;
    private boolean instinctDirty;

    public RoleVisibilityService(ServerLevel world) { this.world = world; }

    public enum InstinctMode { PASS, HIDE, ALLOW, COLOR }

    public record InstinctOverride(InstinctMode mode, int color) {
        private static final InstinctOverride PASS_INSTANCE = new InstinctOverride(InstinctMode.PASS, 0);
        private static final InstinctOverride HIDE_INSTANCE = new InstinctOverride(InstinctMode.HIDE, 0);
        private static final InstinctOverride ALLOW_INSTANCE = new InstinctOverride(InstinctMode.ALLOW, 0);

        public static InstinctOverride pass() { return PASS_INSTANCE; }
        public static InstinctOverride hide() { return HIDE_INSTANCE; }
        public static InstinctOverride allow() { return ALLOW_INSTANCE; }
        public static InstinctOverride color(int argb) { return new InstinctOverride(InstinctMode.COLOR, argb); }
    }

    @FunctionalInterface
    public interface InstinctProvider {
        InstinctOverride evaluate(ServerLevel level, ServerPlayer viewer, SRERole viewerRole,
                                  ServerPlayer target, SRERole targetRole);
    }

    private record PrioritizedInstinctProvider(int priority, InstinctProvider provider) {}

    public static void registerInstinctProvider(InstinctProvider provider) {
        registerInstinctProvider(0, provider);
    }

    public static void registerInstinctProvider(int priority, InstinctProvider provider) {
        Objects.requireNonNull(provider, "provider");
        synchronized (INSTINCT_PROVIDERS) {
            List<PrioritizedInstinctProvider> next = new ArrayList<>(INSTINCT_PROVIDERS);
            next.add(new PrioritizedInstinctProvider(priority, provider));
            next.sort(Comparator.comparingInt(PrioritizedInstinctProvider::priority).reversed());
            INSTINCT_PROVIDERS.clear();
            INSTINCT_PROVIDERS.addAll(next);
        }
    }

    public void markInstinctDirty() {
        this.instinctDirty = true;
    }

    public static void registerDisguise(ResourceLocation role, Function<ServerPlayer, SRERole> display) {
        DISGUISES.register(role, display);
    }

    public static RoleVisibilityService get(ServerLevel level) {
        return SRERoleWorldComponent.KEY.get(level).visibility();
    }

    private static final ResourceLocation LOOSE_END_ID =
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "loose_end");
    private static final ResourceLocation SUPER_LOOSE_END_ID =
            ResourceLocation.fromNamespaceAndPath("xiao_hei_hand", "super_loose_end");

    public static boolean isLooseEndRole(@Nullable SRERole role) {
        if (role == null) return false;
        ResourceLocation id = role.identifier();
        return LOOSE_END_ID.equals(id) || SUPER_LOOSE_END_ID.equals(id);
    }

    public static boolean hasPublicFixedSkin(@Nullable SRERole role, @Nullable Player player) {
        if (role == null) return false;
        if (isLooseEndRole(role)) return true;
        try {
            return role.getNormalSkin(player, false) != null || role.getNormalSkin(player, true) != null;
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private enum Access { NONE, SELF, PLAYING, OBSERVER, FINAL }
    private record Grant(int viewerId, int targetId, SRERole viewerRole, SRERole targetRole, long until) {}
    public record View(Map<UUID, SRERole> roles, Set<UUID> teammates, Set<UUID> inspected,
                       Set<UUID> instinctHidden, Map<UUID, Integer> instinctColors,
                       Set<UUID> hiddenWhenEnabled,
                       Map<UUID, ResourceLocation> publicSkinRoles,
                       boolean finalRoles, boolean active) {
        public View(Map<UUID, SRERole> roles, Set<UUID> teammates, Set<UUID> inspected,
                    Set<UUID> instinctHidden, Map<UUID, Integer> instinctColors,
                    Set<UUID> hiddenWhenEnabled,
                    boolean finalRoles, boolean active) {
            this(roles, teammates, inspected, instinctHidden, instinctColors, hiddenWhenEnabled, Map.of(), finalRoles, active);
        }
        public View(Map<UUID, SRERole> roles, Set<UUID> teammates, Set<UUID> inspected,
                    Set<UUID> instinctHidden, Map<UUID, Integer> instinctColors, boolean finalRoles, boolean active) {
            this(roles, teammates, inspected, instinctHidden, instinctColors, Set.of(), Map.of(), finalRoles, active);
        }
        public View(Map<UUID, SRERole> roles, Set<UUID> teammates, Set<UUID> inspected, boolean finalRoles, boolean active) {
            this(roles, teammates, inspected, Set.of(), Map.of(), Set.of(), Map.of(), finalRoles, active);
        }
    }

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

    public record BodyAccess(boolean role, boolean reason, boolean killer, boolean category) {
        private static final BodyAccess NONE = new BodyAccess(false, false, false, false);
    }

    public BodyAccess bodyAccess(ServerPlayer viewer) {
        return bodyAccess(viewer, access(viewer));
    }

    private BodyAccess bodyAccess(ServerPlayer viewer, Access access) {
        if (access == Access.OBSERVER || access == Access.FINAL) return new BodyAccess(true, true, true, false);
        if (access != Access.PLAYING) return BodyAccess.NONE;
        var role = SREGameWorldComponent.KEY.get(world).getRole(viewer);
        var cfg = io.wifi.starrailexpress.SREConfig.instance();
        boolean reason = role != null && role.canSeeBodyDeathReason(viewer);
        return new BodyAccess(canInspectBodies(viewer, access), reason, reason && role.canSeeBodyKiller(),
                !reason && cfg.enableForensicEvidence && cfg.forensicShowWeaponCategory);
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
        var instinctHidden = new HashSet<UUID>();
        var hiddenWhenEnabled = new HashSet<UUID>();
        var instinctColors = new HashMap<UUID, Integer>();
        var publicSkinRoles = new HashMap<UUID, ResourceLocation>();
        var view = new View(visible, teammates, inspected, instinctHidden, instinctColors, hiddenWhenEnabled,
                publicSkinRoles, access == Access.FINAL, access != Access.NONE);
        if (access == Access.NONE) return view;
        var roles = SRERoleWorldComponent.KEY.get(world).roleView();
        // Keep the scoped player list (including training ground filters) local to this one view.
        var audience = world.players();
        var byId = HashMap.<UUID, ServerPlayer>newHashMap(audience.size());
        for (var player : audience) byId.putIfAbsent(player.getUUID(), player);
        for (var entry : roles.entrySet()) {
            UUID target = entry.getKey();
            SRERole role = entry.getValue();
            if (target == null || role == null) continue;
            Player targetPlayer = byId.get(target);
            if (hasPublicFixedSkin(role, targetPlayer)) {
                publicSkinRoles.put(target, role.identifier());
            }
        }
        UUID self = viewer.getUUID();
        SRERole own = roles.get(self);
        if (own != null) visible.put(self, own);
        if (access == Access.SELF) {
            // A living restricted viewer (e.g. split personality) must still honor hidden targets.
            if (own != null && SREGameWorldComponent.KEY.get(world).isRunning()) {
                computeInstinctVisibility(viewer, own, roles, instinctHidden, hiddenWhenEnabled, new HashMap<>());
            }
            return view;
        }
        if (own == null && access == Access.PLAYING) return view;
        var game = SREGameWorldComponent.KEY.get(world);
        boolean convertedViewer = game.isConverted(self);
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
            if (own.canIdentifyKillerTeammates() && (convertedViewer || own.isKillerTeam())
                    && !own.isHideRoleInfoWhenSeen() && !role.isHideRoleInfoWhenSeen()) {
                var disguise = DISGUISES.get(role.identifier());
                SRERole seenRole = role;
                if (disguise != null) {
                    var player = byId.get(target);
                    seenRole = player != null ? disguise.apply(player) : null;
                }
                if (seenRole != null && (game.isConverted(target) || seenRole.isVisibleKillerTeammate())) {
                    teammates.add(target);
                    if (!inspectedTarget && (convertedViewer || own.canSeeTeammateKillerRole())) visible.put(target, seenRole);
                }
            }
        }
        if (access == Access.PLAYING && own != null) {
            computeInstinctVisibility(viewer, own, roles, instinctHidden, hiddenWhenEnabled, instinctColors);
        }
        return view;
    }

    private void computeInstinctVisibility(ServerPlayer viewer, SRERole viewerRole, Map<UUID, SRERole> roles,
                                           Set<UUID> hiddenOut, Set<UUID> hiddenWhenEnabled, Map<UUID, Integer> colorsOut) {
        if (!GameUtils.isPlayerAliveAndSurvival(viewer)) {
            return;
        }
        UUID selfId = viewer.getUUID();
        for (ServerPlayer target : world.players()) {
            UUID targetId = target.getUUID();
            if (selfId.equals(targetId) || !GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            SRERole targetRole = roles.get(targetId);
            if (targetRole == null) {
                continue;
            }
            // Explicit grants and vetoes take precedence over a provider that merely supplies a color.
            InstinctOverride result = InstinctOverride.pass();
            for (PrioritizedInstinctProvider entry : INSTINCT_PROVIDERS) {
                InstinctOverride override = entry.provider().evaluate(world, viewer, viewerRole, target, targetRole);
                if (override == null || override.mode() == InstinctMode.PASS) {
                    continue;
                }
                if (override.mode() == InstinctMode.COLOR) {
                    if (result.mode() == InstinctMode.PASS) result = override;
                    continue;
                }
                result = override;
                break;
            }
            if (result.mode() == InstinctMode.ALLOW) continue;
            if (result.mode() == InstinctMode.HIDE) {
                hiddenOut.add(targetId);
            } else if (targetRole.getToggledOnBeSeenInstinctType().isNone()) {
                // The server does not know the local toggle. Preserve independent marks while it is off.
                if (targetRole.getToggledOffBeSeenInstinctType().isNone()) hiddenOut.add(targetId);
                else hiddenWhenEnabled.add(targetId);
            } else if (result.mode() == InstinctMode.COLOR) {
                colorsOut.put(targetId, result.color());
            }
        }
    }

    public void recordSync(ServerPlayer viewer, View view) {
        if (viewer.level() == world) {
            UUID id = viewer.getUUID();
            sentAccess.put(id, access(viewer));
            if (view != null) {
                sentInstinctHidden.put(id, Set.copyOf(view.instinctHidden()));
                sentHiddenWhenEnabled.put(id, Set.copyOf(view.hiddenWhenEnabled()));
                sentInstinctColors.put(id, Map.copyOf(view.instinctColors()));
            }
        }
    }

    public void recordSync(ServerPlayer viewer) {
        if (viewer.level() == world) sentAccess.put(viewer.getUUID(), access(viewer));
    }

    public void tick() {
        boolean checkInstinct = instinctDirty || (world.getGameTime() % 4L) == 0L;
        instinctDirty = false;
        var players = world.players();
        if (players.isEmpty()) return;
        var game = SREGameWorldComponent.KEY.get(world);
        if (game.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE
                && sentAccess.isEmpty() && grants.isEmpty() && bodyReaders.isEmpty()) return;
        Map<UUID, SRERole> roles = checkInstinct ? SRERoleWorldComponent.KEY.get(world).roleView() : Map.of();
        for (ServerPlayer viewer : players) {
            UUID id = viewer.getUUID();
            Access access = access(viewer);
            BodyAccess permissions = bodyAccess(viewer, access);
            BodyAccess previousBody = permissions.equals(BodyAccess.NONE)
                    ? bodyReaders.remove(id) : bodyReaders.put(id, permissions);
            if (!permissions.equals(previousBody == null ? BodyAccess.NONE : previousBody)) {
                for (var body : world.getEntities(TMMEntities.PLAYER_BODY, body -> PlayerLookup.tracking(body).contains(viewer))) {
                    PlayerBodyEntityComponent.KEY.syncWith(viewer, body.asComponentProvider());
                }
            }
            Access previous = sentAccess.get(id);
            boolean changed = previous == null ? access != Access.NONE : previous != access;
            var authorized = grants.get(id);
            if (authorized != null) {
                changed |= authorized.entrySet().removeIf(entry -> access != Access.PLAYING
                        || !valid(viewer, entry.getKey(), entry.getValue()));
                if (authorized.isEmpty()) grants.remove(id);
            }
            if (!changed && checkInstinct && previous != null
                    && (access == Access.PLAYING || (access == Access.SELF && game.isRunning()))) {
                SRERole own = roles.get(id);
                var hidden = new HashSet<UUID>();
                var hiddenWhenEnabled = new HashSet<UUID>();
                var colors = new HashMap<UUID, Integer>();
                if (own != null) {
                    computeInstinctVisibility(viewer, own, roles, hidden, hiddenWhenEnabled, colors);
                    if (access == Access.SELF) colors.clear();
                }
                if (!Objects.equals(sentInstinctHidden.getOrDefault(id, Set.of()), hidden)
                        || !Objects.equals(sentHiddenWhenEnabled.getOrDefault(id, Set.of()), hiddenWhenEnabled)
                        || !Objects.equals(sentInstinctColors.getOrDefault(id, Map.of()), colors)) {
                    changed = true;
                }
            }
            if (changed) SRERoleWorldComponent.KEY.get(world).syncWith(viewer);
        }
    }

    public void invalidate(UUID id) {
        if (grants.remove(id) != null) sentAccess.put(id, Access.NONE);
        instinctDirty = true;
        for (var entry : grants.entrySet()) {
            if (entry.getValue().remove(id) != null) sentAccess.put(entry.getKey(), Access.NONE);
        }
    }

    public void disconnect(UUID id) {
        invalidate(id);
        sentAccess.remove(id);
        sentInstinctHidden.remove(id);
        sentHiddenWhenEnabled.remove(id);
        sentInstinctColors.remove(id);
        bodyReaders.remove(id);
    }

    public void publishFinalRoles() {
        settled = true;
        grants.clear();
        SRERoleWorldComponent.KEY.get(world).sync();
    }

    public void reset() {
        settled = false;
        instinctDirty = false;
        sentAccess.clear();
        sentInstinctHidden.clear();
        sentHiddenWhenEnabled.clear();
        sentInstinctColors.clear();
        bodyReaders.clear();
        grants.clear();
    }
}
