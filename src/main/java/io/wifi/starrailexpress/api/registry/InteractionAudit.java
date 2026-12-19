package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class InteractionAudit {
    private InteractionAudit() {}

    private static @Nullable RoleComponents.Interaction rule(ServerPlayer player) {
        var game = SREGameWorldComponent.KEY.getNullable(player.level());
        var role = game == null ? null : game.getRole(player);
        if (role == null) return null;
        var rule = RolePacks.components(role.identifier()).get(RoleComponents.AUDIT);
        return rule == null || (rule.ignoreFakePlayers() && player instanceof FakePlayer) ? null : rule;
    }

    public static @Nullable RoleInteractions.UseHandler recording(ServerPlayer player) {
        var rule = rule(player);
        if (rule == null || !rule.captureAcceptedItemUse()) return null;
        var handler = RoleInteractions.use(rule.onAcceptedUseHandler());
        return handler != null && handler.recording().test(player) ? handler : null;
    }

    public static @Nullable Integer retrieve(FishingHook hook, ItemStack rod, int nibble) {
        if (!(hook.getPlayerOwner() instanceof ServerPlayer player)) return null;
        var rule = rule(player);
        var handler = rule == null ? null : RoleInteractions.fishing(rule.onFishingRetrieveHandler());
        if (handler != null) {
            var cost = handler.retrieve(new RoleInteractions.FishingRetrieveContext(hook, rod, nibble));
            if (cost != null) return cost;
        }
        // A role change between casting and retrieval must not convert a restricted rod into vanilla loot.
        if (!RoleInteractions.restrictedRod(rod)) return null;
        hook.discard();
        return 0;
    }
}
