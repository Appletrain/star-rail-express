package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.api.SkillExecutionService.Result;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class SkillExtensions {
    public interface Restrictions {
        default boolean blocksInput(ServerPlayer player, boolean possessed) { return false; }
        default boolean blocksCast(ServerPlayer player, boolean possessed) { return false; }
        default boolean consumeFailure(ServerPlayer player) { return false; }
    }

    private static final ExtensionRegistry<Restrictions> RESTRICTIONS = new ExtensionRegistry<>();
    private static final ExtensionRegistry<BiFunction<ServerPlayer, UUID, Result>> TARGETS = new ExtensionRegistry<>();
    private static final ExtensionRegistry<Function<ServerPlayer, Result>> FALLBACKS = new ExtensionRegistry<>();

    private SkillExtensions() {}

    public static void registerRestrictions(ResourceLocation id, Restrictions restrictions) {
        RESTRICTIONS.register(id, restrictions);
    }

    public static void registerTarget(ResourceLocation roleId, BiFunction<ServerPlayer, UUID, Result> handler) {
        TARGETS.register(roleId, handler);
    }

    public static void registerFallback(ResourceLocation id, Function<ServerPlayer, Result> handler) {
        FALLBACKS.register(id, handler);
    }

    @ApiStatus.Internal
    public static void require(ResourceLocation provider, ResourceLocation... targetRoles) {
        RESTRICTIONS.require(provider);
        FALLBACKS.require(provider);
        for (var role : targetRoles) TARGETS.require(role);
    }

    static boolean blocksInput(ServerPlayer player, boolean possessed) {
        for (var rule : RESTRICTIONS.ordered()) if (rule.blocksInput(player, possessed)) return true;
        return false;
    }

    static boolean blocksCast(ServerPlayer player, boolean possessed) {
        for (var rule : RESTRICTIONS.ordered()) if (rule.blocksCast(player, possessed)) return true;
        return false;
    }

    static boolean consumeFailure(ServerPlayer player) {
        for (var rule : RESTRICTIONS.ordered()) if (rule.consumeFailure(player)) return true;
        return false;
    }

    static boolean hasTargetHandler(ResourceLocation role) {
        return TARGETS.get(role) != null;
    }

    static Result targeted(ResourceLocation role, ServerPlayer player, UUID target) {
        var handler = TARGETS.get(role);
        return handler == null ? Result.UNHANDLED : Objects.requireNonNull(handler.apply(player, target));
    }

    static Result fallback(ServerPlayer player) {
        for (var handler : FALLBACKS.ordered()) {
            var result = Objects.requireNonNull(handler.apply(player));
            if (result != Result.UNHANDLED) return result;
        }
        return Result.UNHANDLED;
    }
}
