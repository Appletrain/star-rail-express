// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.api.registry.RoleComponents;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import net.minecraft.resources.ResourceLocation;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.contract.client.ClientCosmetics;
import io.wifi.starrailexpress.hat.HatEquipmentApi;
import java.util.UUID;
import net.minecraft.client.player.AbstractClientPlayer;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

final class BuiltinCosmetics implements ClientCosmetics.Provider {
    @Override public @Nullable UUID visibleHatOwner(AbstractClientPlayer player, @Nullable UUID viewer) {
        var config = SREClientConfig.instance();
        if (viewer == null || config.hideAllHats || (config.showOwnHatOnly && !viewer.equals(player.getUUID()))
                || player.hasEffect(ModEffects.DISGUISE) || HatEquipmentApi.isConcealedByFixedSkin(player)) return null;
        var owner = HatEquipmentApi.resolveDisplayedOwnerUuid(player);
        return HatEquipmentApi.ANONYMOUS_OWNER_UUID.equals(owner) ? null : owner;
    }

    @Override public int mainHandChargeTicks(AbstractClientPlayer player, int fallback) {
        var stack = player.getMainHandItem();
        var chargeable = ChargeableItemRegistry.getChargeable(stack.getItem());
        return chargeable == null ? fallback : Math.max(1, chargeable.getMaxChargeTime(stack, player));
    }

    @Override public boolean lowMotion() { return SleeperModalChrome.isLowMotion(); }

    @Override public @Nullable ResourceLocation cameraProfile(ResourceLocation role) {
        var perception = RolePacks.components(role).get(RoleComponents.PERCEPTION);
        return perception == null ? null : perception.profileId();
    }

    @Override public boolean disableScreenShake() {
        return SREClientConfig.instance().disableScreenShake;
    }

    @Override public int totalGamesPlayed(@Nullable UUID playerId) {
        return ClientPlayerStatsCache.getTotalGamesPlayed(playerId);
    }
}
