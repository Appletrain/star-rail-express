// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.special.super_loose_end;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.TimeStopClock;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import java.util.OptionalInt;
public class SuperLooseEnd extends CustomWinnerRole {
    public static final RandomSource RANDOM = RandomSource.create();
    public static final int MAX_SPEED_LVL = 9;
    public SuperLooseEnd(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller, MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public void onInit(MinecraftServer server, ServerPlayer serverPlayer) {
        RoleUtils.giveOrDropItem(serverPlayer, TMMItems.KNIFE.getDefaultInstance());
        RoleUtils.giveOrDropItem(serverPlayer, TMMItems.CROWBAR.getDefaultInstance());
        int gunChoice = RANDOM.nextInt(3);
        if (gunChoice == 0) {
            RoleUtils.giveOrDropItem(serverPlayer, ModItems.PATROLLER_REVOLVER.getDefaultInstance());
        } else if (gunChoice == 1) {
            ItemStack sniper = TMMItems.SNIPER_RIFLE.getDefaultInstance();
            SniperRifleItem.setAmmoCount(sniper, SniperRifleItem.MAX_AMMO);
            RoleUtils.giveOrDropItem(serverPlayer, sniper);
        } else {
            RoleUtils.giveOrDropItem(serverPlayer, TMMItems.DERRINGER.getDefaultInstance());
        }
        serverPlayer.removeEffect(MobEffects.MOVEMENT_SPEED);
        serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 1, false, false));
    }
    @Override public void serverTick(ServerPlayer serverPlayer) {
        if (!GameUtils.isGameRunning(serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        Inventory inventory = serverPlayer.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.is(TMMItems.SNIPER_RIFLE)
                    && SniperRifleItem.getAmmoCount(stack) < SniperRifleItem.MAX_AMMO) {
                SniperRifleItem.setAmmoCount(stack, SniperRifleItem.MAX_AMMO);
            }
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld.getGameMode() != io.wifi.starrailexpress.api.SREGameModes.EVIL_WAR) {
            MobEffectInstance speed = serverPlayer.getEffect(MobEffects.MOVEMENT_SPEED);
            if (speed == null) {
                serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 1, false, false));
            } else if (speed.getDuration() <= 40) {
                int renewedAmplifier = Math.max(1, speed.getAmplifier());
                serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, renewedAmplifier, false, false));
            }
        }
    }
    @Override public WinStatus checkWin(ServerPlayer player, WinStatus winStatus) {
        if (winStatus == WinStatus.NONE || winStatus == WinStatus.TIME) {
            return WinStatus.NOT_MODIFY;
        }
        ServerLevel serverLevel = player.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        int superLooseEndCount = 0;
        int otherAliveCount = 0;
        ServerPlayer lastSuperLooseEnd = null;
        for (ServerPlayer p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && !PelicanManager.isStashed(p)) {
                if (gameWorld.isRole(p, SpecialGameModeRoles.SUPER_LOOSE_END)) {
                    superLooseEndCount++;
                    lastSuperLooseEnd = p;
                } else {
                    otherAliveCount++;
                }
            }
        }
        if (superLooseEndCount == 1 && otherAliveCount == 0 && lastSuperLooseEnd != null) {
            gameWorld.setLooseEndWinner(lastSuperLooseEnd.getUUID());
            return WinStatus.CUSTOM;
        }
        if (superLooseEndCount > 0 && (winStatus == WinStatus.KILLERS || winStatus == WinStatus.PASSENGERS
                || winStatus == WinStatus.NO_PLAYER || winStatus == WinStatus.LOOSE_END)) {
            return WinStatus.NONE;
        }
        return WinStatus.NOT_MODIFY;
    }
    @Override public void win(ServerPlayer player) {
        RoleUtils.customWinnerWin(player.serverLevel(), WinStatus.LOOSE_END, "loose_end", OptionalInt.of(this.color()));
    }
    @Override public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus) {
        if (winStatus == WinStatus.LOOSE_END && !GameUtils.isPlayerEliminated(player)) {
            return true;
        }
        return original;
    }
    @Override public void onKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        if (killer != null) {
            var effect = killer.getEffect(MobEffects.MOVEMENT_SPEED);
            int speedLvl = 1;
            if (effect != null) { speedLvl = Math.max(1, effect.getAmplifier()); }
            killer.removeEffect(MobEffects.MOVEMENT_SPEED);
            killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, Math.min(speedLvl + 1, MAX_SPEED_LVL), false,
                            false
                    ));
            int r = RANDOM.nextInt(100);
            if (r < 50) {
                Inventory inventory = killer.getInventory();
                boolean hasRecovery = false;
                for (var item : inventory.items) {
                    if (item.isEmpty())
                        continue;
                    if (item.is(ModItems.TIME_STOP_CLOCK) && item.getDamageValue() > 0) {
                        item.setDamageValue(item.getDamageValue() - 1);
                        hasRecovery = true;
                        break;
                    }
                }
                if (!hasRecovery) {
                    ItemStack timeStopClock = new ItemStack(ModItems.TIME_STOP_CLOCK);
                    ItemComponentUtils.setCustomDataTagIntValue(timeStopClock, TimeStopClock.TAG_STOP_TIME, SREConfig.instance().superLooseEndClockStopTick);
                    ItemComponentUtils.setCustomDataTagIntValue(timeStopClock, TimeStopClock.TAG_COOLDOWN, SREConfig.instance().superLooseEndClockCooldownTick);
                    timeStopClock.setDamageValue(TimeStopClock.MAX_DURABILITY - 1);
                    RoleUtils.giveOrDropItem(killer, timeStopClock);
                }
            }
            else
                RoleUtils.giveOrDropItem(killer, TMMItems.DEFENSE_VIAL.getDefaultInstance());
            SREPlayerShopComponent.KEY.get(killer).addToBalance(50);
        }
    }
}
