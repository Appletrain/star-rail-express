package io.wifi.starrailexpress.contract.role;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import java.util.Optional;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** Shared role extension, target protection and per-entity sandbox contracts. */
public final class RoleCatalogBridgeSpi {
    private static volatile @Nullable RoleCatalogBridge activeBridge;
    private static final List<TargetValidationPredicate> TARGET_VALIDATORS = new CopyOnWriteArrayList<>();
    private static final List<PlayZonePredicate> PLAY_ZONES = new CopyOnWriteArrayList<>();

    private RoleCatalogBridgeSpi() {}

    /** A compiled role can be published only under its declared key, without replacing another role. */
    public interface NativeRole {
        /** Returns false when the server has disabled the role's namespace. */
        boolean registerAs(ResourceLocation declaredId);
        boolean registeredNatively();
    }

    /** A catalog may reject an attempted legacy registration before it mutates the registry. */
    public interface RoleCatalogBridge {
        default Optional<Component> resolveDisplayName(ResourceLocation roleId, @Nullable Player viewer) {
            return Optional.empty();
        }
        default Optional<Component> resolveDescription(ResourceLocation roleId) { return Optional.empty(); }
        /** Null keeps the native kit. An empty list intentionally grants nothing. */
        default @Nullable List<ItemStack> resolveInitialItems(ResourceLocation roleId, @Nullable ServerPlayer player) {
            return null;
        }
        default Optional<ResourceLocation> resolveRoleSkinOverride(ResourceLocation roleId, @Nullable Player target) {
            return Optional.empty();
        }
        default boolean onLegacyRoleRegisterAttempt(ResourceLocation roleId) { return true; }
        default boolean allowNativeRole(ResourceLocation roleId) { return onLegacyRoleRegisterAttempt(roleId); }
        default ResourceLocation canonicalizeRoleId(ResourceLocation roleId) { return roleId; }
    }

    public static synchronized void installBridge(RoleCatalogBridge bridge) {
        Objects.requireNonNull(bridge, "bridge");
        if (activeBridge != null && activeBridge != bridge) {
            throw new IllegalStateException("RoleCatalogBridge already installed by " + activeBridge.getClass().getName());
        }
        activeBridge = bridge;
    }

    public static @Nullable RoleCatalogBridge bridge() {
        return activeBridge;
    }

    // =========================================================================
    // 2. TargetValidationPredicate (技能与机制目标校验原生化)
    // =========================================================================

    public record TargetCheckContext(
            Player actor,
            UUID targetUuid,
            @Nullable Entity candidateTarget,
            ResourceLocation skillOrMechanicId,
            boolean clientSidePreview
    ) {}

    public sealed interface TargetVerdict permits TargetVerdict.Allowed, TargetVerdict.Blocked {
        record Allowed() implements TargetVerdict {}
        record Blocked(@Nullable String reasonTranslationKey) implements TargetVerdict {}

        TargetVerdict ALLOWED = new Allowed();
    }

    @FunctionalInterface
    public interface TargetValidationPredicate {
        TargetVerdict validate(TargetCheckContext ctx);
    }

    public static void registerTargetValidator(TargetValidationPredicate predicate) {
        TARGET_VALIDATORS.add(Objects.requireNonNull(predicate, "predicate"));
    }

    public static TargetVerdict checkTargetAllowed(
            Player actor,
            @Nullable Entity candidateTarget,
            ResourceLocation skillOrMechanicId,
            boolean clientSidePreview
    ) {
        if (candidateTarget == null) return TargetVerdict.ALLOWED;
        return validate(new TargetCheckContext(actor, candidateTarget.getUUID(), candidateTarget,
                skillOrMechanicId, clientSidePreview));
    }

    /** UUIDs must be checked even for remote/offline targets that cannot be resolved in this level. */
    public static boolean isBlocked(Player actor, @Nullable UUID target, ResourceLocation mechanic) {
        if (target == null || TARGET_VALIDATORS.isEmpty()) return false;
        Entity candidate = actor == null ? null : actor.level().getPlayerByUUID(target);
        return validate(new TargetCheckContext(actor, target, candidate, mechanic, false)) instanceof TargetVerdict.Blocked;
    }

    private static TargetVerdict validate(TargetCheckContext ctx) {
        for (TargetValidationPredicate validator : TARGET_VALIDATORS) {
            TargetVerdict verdict = validator.validate(ctx);
            if (verdict instanceof TargetVerdict.Blocked) {
                return verdict;
            }
        }
        return TargetVerdict.ALLOWED;
    }

    // =========================================================================
    // 3. PlayZonePredicate (局部训练场 / 独立子沙盒空间隔离断言)
    // =========================================================================

    public interface PlayZonePredicate {
        ResourceLocation zoneId();

        /** 判断指定实体当前是否处于激活的沙盒练习场内（使 RoleSkill 与武器在主局未开时也可在场内局部可用） */
        boolean isEntityInActiveSandbox(Entity entity);

        /** 返回该沙盒的物理隔离包围盒（用于防止主对局的全体扫描/特效波及训练场内玩家与假人） */
        @Nullable AABB isolatedBounds(ServerLevel level);
    }

    public static void registerPlayZone(PlayZonePredicate zonePredicate) {
        PLAY_ZONES.add(Objects.requireNonNull(zonePredicate, "zonePredicate"));
    }

    public static boolean isInActivePlayZone(Entity entity) {
        for (PlayZonePredicate zone : PLAY_ZONES) {
            if (zone.isEntityInActiveSandbox(entity)) {
                return true;
            }
        }
        return false;
    }

    private static final java.util.Map<String, ResourceLocation> LEGACY_PATHS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Compatibility for pre-namespace saves. Live role registrations take priority. */
    public static void registerLegacyPath(String path, ResourceLocation target) {
        var prior = LEGACY_PATHS.putIfAbsent(path, target);
        if (prior != null && !prior.equals(target)) throw new IllegalStateException("Conflicting legacy path " + path);
    }

    public static @Nullable ResourceLocation legacyRoleId(String path) {
        return path == null ? null : LEGACY_PATHS.get(path);
    }
}
