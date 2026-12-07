// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.component.TemporaryEffectPlayerComponent;
import org.agmas.noellesroles.content.entity.MudTrapEntity;
import org.agmas.noellesroles.content.entity.TripwireTrapEntity;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent;
import org.agmas.noellesroles.packet.PlayerResetS2CPacket;
import org.agmas.noellesroles.packet.SkincrawlerSkinS2CPacket;
import org.agmas.noellesroles.utils.RoleUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mixin(GameUtils.class)
public abstract class PlayerResetMixin {
    @Inject(method = "resetPlayer", at = @At("TAIL"))
    private static void clearAllComponentsOnReset(ServerPlayer player, CallbackInfo ci) {
        clearAllComponents(player);
        var defib = ModComponents.DEFIBRILLATOR.getNullable(player);
        if (defib != null) defib.clear();
        player.getInventory().offhand.set(0, ItemStack.EMPTY);
        ServerPlayNetworking.send(player, new PlayerResetS2CPacket());
        SREItemUtils.clearItem(player, s -> true);
    }

    @Inject(method = "initializeGame", at = @At("HEAD"))
    private static void clearAllComponentsOnReset(ServerLevel serverWorld, CallbackInfo ci) {
        serverWorld.players().forEach(pl -> ServerPlayNetworking.send(pl, new PlayerResetS2CPacket()));
    }

    private static void clearAllComponents(ServerPlayer player) {
        RoleUtils.removeAllPlayerAttributes(player);
        RoleUtils.removeAllEffects(player);
        player.setLastHurtMob(null);

        // Pre-clean special sparse components only if already allocated on this player
        StalkerPlayerComponent stalker = ModComponents.STALKER.getNullable(player);
        if (stalker != null) stalker.clearAll();
        TrapperPlayerComponent trapper = ModComponents.TRAPPER.getNullable(player);
        if (trapper != null) trapper.clearAll();
        SkincrawlerPlayerComponent skincrawler = ModComponents.SKINCRAWLER.getNullable(player);
        if (skincrawler != null && skincrawler.stolenSkin != null && player.getServer() != null) {
            for (ServerPlayer sp : player.getServer().getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(sp, new SkincrawlerSkinS2CPacket(player.getUUID(), null));
            }
        }

        // Clear and drop ALL active sparse role/modifier slots in O(active) without allocating new ones
        SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.getNullable(player);
        if (host != null) host.clearAllSlots(true);

        // Reset persistent base player CCAs
        var tempEffect = TemporaryEffectPlayerComponent.KEY.getNullable(player);
        if (tempEffect != null) tempEffect.init();
        var pvc = PlayerVolumeComponent.KEY.getNullable(player);
        if (pvc != null) pvc.clear();
        SREAbilityPlayerComponent ability = ModComponents.ABILITY.getNullable(player);
        if (ability != null) ability.clear();

        clearOwnedTraps(player);
    }

    private static void clearOwnedTraps(ServerPlayer player) {
        ServerLevel world = player.serverLevel();
        if (world == null) return;
        UUID ownerId = player.getUUID();
        List<Entity> toRemove = new ArrayList<>();
        for (Entity entity : world.getAllEntities()) {
            if (entity instanceof MudTrapEntity mud) {
                if (mud.getOwnerUuid().isPresent() && mud.getOwnerUuid().get().equals(ownerId)) toRemove.add(mud);
            } else if (entity instanceof TripwireTrapEntity trap) {
                if (trap.getOwnerUuid().isPresent() && trap.getOwnerUuid().get().equals(ownerId)) toRemove.add(trap);
            }
        }
        for (Entity entity : toRemove) entity.discard();
    }
}
