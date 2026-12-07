// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.veteran;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class VeteranKnifeHandler {
    private static final double INITIAL_KNIFE_TRIGGER_RADIUS_SQR = 14.0D * 14.0D;
    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final Set<UUID> grantedInitialKnife = ConcurrentHashMap.newKeySet();
    private static boolean eventsRegistered = false;
    public static void tick(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) { return; }
        if (player.tickCount % CHECK_INTERVAL_TICKS != 0) { return; }
        tryGrantInitialKnife(player);
    }
    public static void register() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> {
            grantedInitialKnife.clear();
        });
        OnGameEnd.EVENT.register((world, gameWorldComponent) -> {
            grantedInitialKnife.clear();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            grantedInitialKnife.remove(handler.player.getUUID());
        });
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(killer instanceof ServerPlayer serverKiller) || victim == null)
                return;
            if (serverKiller.level().isClientSide())
                return;
            if (!GameConstants.DeathReasons.KNIFE.equals(deathReason))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverKiller.level());
            if (!gameWorld.isRunning() || !gameWorld.isRole(serverKiller, ModRoles.VETERAN))
                return;
            ConfigWorldComponent.onPlayerUsedSkill(serverKiller);
            removeKnifeFromPlayer(serverKiller);
        });
    }
    private static void tryGrantInitialKnife(ServerPlayer player) {
        if (grantedInitialKnife.contains(player.getUUID())) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.VETERAN)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (!hasNearbyKnifeHolder(player)) { return; }
        ItemStack knife = TMMItems.KNIFE.getDefaultInstance().copy();
        RoleUtils.giveOrDropItem(player, knife);
        grantedInitialKnife.add(player.getUUID());
    }
    private static boolean hasNearbyKnifeHolder(ServerPlayer veteran) {
        for (Player other : veteran.level().players()) {
            if (other == veteran) { continue; }
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(other)) { continue; }
            if (other.distanceToSqr(veteran) > INITIAL_KNIFE_TRIGGER_RADIUS_SQR) { continue; }
            if (isHeldKnife(other.getMainHandItem()) || isHeldKnife(other.getOffhandItem())) { return true; }
        }
        return false;
    }
    public static boolean isHeldKnife(ItemStack stack) {
        return stack.getItem() instanceof TrainWeapon && !stack.is(TMMItemTags.GUNS);
    }
    private static void removeKnifeFromPlayer(ServerPlayer player) {
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(ModItems.SP_KNIFE) || mainHand.is(TMMItems.KNIFE)) {
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            player.containerMenu.broadcastChanges();
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.is(ModItems.SP_KNIFE) || offHand.is(TMMItems.KNIFE)) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            player.containerMenu.broadcastChanges();
        }
    }
}
