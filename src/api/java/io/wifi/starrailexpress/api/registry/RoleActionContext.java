package io.wifi.starrailexpress.api.registry;

import net.minecraft.core.component.DataComponentMap;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import io.wifi.starrailexpress.contract.role.TransientDummyMarker;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Scoped, capability-checked execution context passed to RoleSkillHandler and engine hooks.
 * Eliminates private reflection (SREPlayerShopComponent.KEY, TrainVoicePlugin.SERVER_API)
 * and duplicate ItemCooldowns access wideners across L3/L4 addons.
 */
public interface RoleActionContext {

    /**
     * Training tools can create a temporary player before a match or role assignment.
     * Only the engine may place that identity in the player list, on the actor's server.
     */
    static <P extends ServerPlayer & TransientDummyMarker> P spawnTransientDummy(
            ServerPlayer actor, P dummy, Connection connection) {
        var server = actor.serverLevel().getServer();
        if (!server.isSameThread() || dummy.serverLevel() != actor.serverLevel()
                || server.getPlayerList().getPlayer(actor.getUUID()) != actor
                || server.getPlayerList().getPlayer(dummy.getUUID()) != null
                || server.getPlayerList().getPlayerByName(dummy.getGameProfile().getName()) != null) {
            throw new IllegalArgumentException("Invalid transient player identity or server context");
        }
        server.getPlayerList().placeNewPlayer(connection, dummy,
                new CommonListenerCookie(dummy.getGameProfile(), 0, dummy.clientInformation(), false));
        return dummy;
    }

    ServerPlayer player();

    ServerLevel level();

    ResourceLocation roleId();

    DataComponentMap roleComponents();

    Optional<java.util.UUID> target();

    /**
     * Read-only sparse state lookup.
     * Guaranteed NEVER to allocate or trigger network delta sync when absent.
     */
    <C> Optional<C> peekState(ResourceLocation sparseSlotId, Class<C> stateType);

    /**
     * Mutates or initializes sparse state and marks the slot dirty for delta sync.
     */
    <C> void editState(ResourceLocation sparseSlotId, Class<C> stateType, Consumer<C> mutator);

    /**
     * Routes through unified RoleChangeService, enforcing target's sre:role_change_policy
     * (replaces direct RoleUtils.changeRole calls and qihai's dual lock Mixins).
     */
    RoleChangeOutcome requestRoleChange(ServerPlayer target, ResourceLocation newRoleId, String reason);

    /**
     * Audited economy accounting contract (replaces reflection into SREPlayerShopComponent).
     */
    boolean trySpendCoins(int amount, String ledgerReason);

    void grantCoins(int amount, String ledgerReason);

    /**
     * Public cooldown query & scaled application (replaces ItemCooldowns access wideners).
     */
    int remainingCooldownTicks(Item item);

    /**
     * Install once at bootstrap. The status predicate reads live state so expiry, early
     * removal and reconnect use the same source of truth as the rest of the effect.
     * A role-specific adjustment takes precedence over this temporary modifier.
     */
    static void addTemporaryCooldownModifier(TagKey<Item> items, float factor, Predicate<ServerPlayer> active) {
        if (!Float.isFinite(factor) || factor <= 0 || items == null || active == null)
            throw new IllegalArgumentException("Invalid temporary cooldown modifier");
        ItemCooldownModifierApi.AFTER_ROLE_RULES.register((player, item, original, scaled) -> {
            if (scaled != original || !item.builtInRegistryHolder().is(items) || !active.test(player))
                return scaled;
            return Math.max(1, Math.round(original * factor));
        });
    }

    void applyCooldownWithRoleRules(Item item, int baseTicks);

    /**
     * Safe Simple Voice Chat group bridge (replaces reflection into TrainVoicePlugin.SERVER_API).
     */
    Optional<VoiceChannelBridge> voiceBridge();

    enum RoleChangeOutcome {
        APPLIED,
        VETOED_BY_TARGET_POLICY,
        INVALID_TARGET_OR_ROUND_STATE
    }

    interface VoiceChannelBridge {
        void joinIsolatedChannel(ResourceLocation channelKey, boolean spectatorMutedInReplay);

        void leaveIsolatedChannel();
    }
}
