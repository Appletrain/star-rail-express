// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.meatball.MeatballPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class MeatballHud {
    private static final double DOOR_CHECK_RANGE = 1.5;
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.MEATBALL_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.gameComponent == null) { return; }
            if (!SREClient.isPlayerAliveAndInSurvival()) { return; }
            MeatballPlayerComponent component = ModComponents.MEATBALL.getNullable(client.player);
            if (component == null) { return; }
            int bounty = component.getBounty();
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int bountyY = screenHeight - 25 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            int bountyX = screenWidth - 120;
            int statusX = screenWidth - 160;
            int statusY = bountyY - 12;
            Player player = client.player;
            if (isNearModDoor(player)) {
                Component nearDoorText = Component.translatable("hud.noellesroles.meatball.near_door")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
                guiGraphics.drawString(client.font, nearDoorText, statusX, statusY, 0xFF5555);
            }
            if (bounty > 0) {
                Component bountyText = Component.translatable("hud.noellesroles.meatball.bounty", bounty)
                        .withStyle(ChatFormatting.GOLD);
                guiGraphics.drawString(client.font, bountyText, bountyX, bountyY, 0xFFFFFF);
            } else {
                Component noBountyText = Component.translatable("hud.noellesroles.meatball.no_bounty")
                        .withStyle(ChatFormatting.GRAY);
                guiGraphics.drawString(client.font, noBountyText, bountyX, bountyY, 0xAAAAAA);
            }
        });
    }
    private static boolean isNearModDoor(Player player) {
        if (player.level() == null) return false;
        int bx = player.getBlockX(), by = player.getBlockY(), bz = player.getBlockZ();
        double px = player.getX(), py = player.getY(), pz = player.getZ(), rangeSq = DOOR_CHECK_RANGE * DOOR_CHECK_RANGE;
        BlockPos.MutableBlockPos checkPos = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            double xDiff = (bx + dx + 0.5) - px;
            for (int dy = -2; dy <= 2; dy++) {
                double yDiff = (by + dy + 0.5) - py;
                for (int dz = -2; dz <= 2; dz++) {
                    double zDiff = (bz + dz + 0.5) - pz;
                    if (xDiff * xDiff + yDiff * yDiff + zDiff * zDiff <= rangeSq) {
                        checkPos.set(bx + dx, by + dy, bz + dz);
                        if (player.level().getBlockState(checkPos).getBlock() instanceof SmallDoorBlock) return true;
                    }
                }
            }
        }
        return false;
    }
}
