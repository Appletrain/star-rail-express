// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.jester;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
public final class JesterHandler {
    private static final double DOOR_CHECK_RANGE_SQR = 1.5 * 1.5;
    static {
        ModdedRoleRemoved.EVENT.register((player, oldRole) -> {
            if (ModRoles.JESTER.equals(oldRole)) { cleanupNearDoor(player); }
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> cleanupNearDoor(victim));
    }
    private static void cleanupNearDoor(Player player) {
        if (player != null && player.getTags().contains("nearDoor")) {
            player.removeEffect(ModEffects.NO_COLLIDE);
            player.removeTag("nearDoor");
        }
    }
    public static void handler(ServerPlayer player, SREGameWorldComponent cca) {
        if (player == null || cca == null)
            return;
        if (!cca.isRunning() || !cca.isRole(player, ModRoles.JESTER)
                || !GameUtils.isPlayerAliveAndSurvival(player)
                || player.hasEffect(ModEffects.SAFE_TIME)) {
            cleanupNearDoor(player);
            return;
        }
        Level level = player.level();
        if (level.getGameTime() % 20 == 5) {
            boolean hasTag = player.getTags().contains("nearDoor");
            BlockPos playerPos = player.blockPosition();
            boolean foundDoor = false;
            for (int dx = -2; dx <= 2 && !foundDoor; dx++) {
                for (int dy = -2; dy <= 2 && !foundDoor; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos checkPos = playerPos.offset(dx, dy, dz);
                        if (!level.isLoaded(checkPos))
                            continue;
                        double ddx = checkPos.getX() + 0.5 - player.getX();
                        double ddy = checkPos.getY() + 0.5 - player.getY();
                        double ddz = checkPos.getZ() + 0.5 - player.getZ();
                        if (ddx * ddx + ddy * ddy + ddz * ddz <= DOOR_CHECK_RANGE_SQR) {
                            if (level.getBlockState(checkPos).getBlock() instanceof SmallDoorBlock) {
                                foundDoor = true;
                                break;
                            }
                        }
                    }
                }
            }
            if (foundDoor) {
                if (!hasTag) {
                    player.addTag("nearDoor");
                }
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        ModEffects.NO_COLLIDE, 20 * 3, 0, true, false, false));
            } else if (hasTag) {
                cleanupNearDoor(player);
            }
        }
    }
}
