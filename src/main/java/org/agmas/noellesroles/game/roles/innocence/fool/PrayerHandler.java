// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import java.util.List;
public class PrayerHandler {
    public static final int PRAYER_DURATION_TICKS = 3 * 20;
    public static final double NOTE_DETECTION_RANGE = 5.0;
    public static void startPrayer(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning()) { return; }
        net.minecraft.core.BlockPos pendingManhole = org.agmas.noellesroles.content.block.scene.ManholeBlock
                .consumePendingTarget(player);
        if (pendingManhole != null) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
            org.agmas.noellesroles.content.block.scene.ManholeBlock.doTeleport(player, pendingManhole, serverLevel);
            return;
        }
        ServerPlayer fool = TarotAssemblyManager.findFoolPlayer(serverLevel, gameComponent);
        FoolPlayerComponent foolComp = fool != null ? FoolPlayerComponent.KEY.get(fool) : null;
        if (gameComponent.isRole(player, ModRoles.PELICAN)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.fool.pelican_cannot_join")
                            .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (gameComponent.isRole(player, ModRoles.THE_FOOL)) {
            FoolPlayerComponent selfFoolComp = FoolPlayerComponent.KEY.get(player);
            if (TarotAssemblyManager.havingMeeting && selfFoolComp.inMeeting
                    && TarotAssemblyManager.isParticipant(player)) {
                TarotAssemblyManager.requestVoteScreen(player);
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) return;
        if (foolComp != null && foolComp.isTarotMember(player.getUUID())) {
            if (TarotAssemblyManager.havingMeeting && foolComp.inMeeting && fool.level() == serverLevel) {
                if (TarotAssemblyManager.isParticipant(player)) {
                    TarotAssemblyManager.requestVoteScreen(player);
                } else {
                    TarotAssemblyManager.memberJoinMeeting(player);
                }
            } else {
                player.displayClientMessage(Component.translatable("message.noellesroles.fool.already_member")
                                .withStyle(ChatFormatting.YELLOW), true);
            }
            return;
        }
        if (!isNearHonoredNote(player)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.fool.no_note_nearby")
                            .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        completePrayer(player);
    }
    public static void completePrayer(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning()) { return; }
        ServerPlayer fool = TarotAssemblyManager.findFoolPlayer(serverLevel, gameComponent);
        if (fool == null || fool.level() != serverLevel || fool.getUUID().equals(player.getUUID())) return;
        if (!isNearHonoredNote(player)) { return; }
        FoolPlayerComponent foolComp = FoolPlayerComponent.KEY.get(fool);
        if (foolComp.isTarotMember(player.getUUID())) { return; }
        if (!foolComp.addTarotMember(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.fool.tarot_members_full",
                            FoolPlayerComponent.MAX_TAROT_MEMBERS).withStyle(ChatFormatting.RED), true);
            return;
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.fool.prayer_complete")
                        .withStyle(ChatFormatting.GOLD), true);
        fool.displayClientMessage(Component.translatable("message.noellesroles.fool.player_prayed", player.getName().getString())
                        .withStyle(ChatFormatting.GOLD), true);
    }
    public static boolean isNearHonoredNote(ServerPlayer player) {
        Vec3 playerPos = player.position();
        AABB searchBox = new AABB(playerPos.x - NOTE_DETECTION_RANGE, playerPos.y - NOTE_DETECTION_RANGE,
                playerPos.z - NOTE_DETECTION_RANGE, playerPos.x + NOTE_DETECTION_RANGE, playerPos.y + NOTE_DETECTION_RANGE,
                playerPos.z + NOTE_DETECTION_RANGE);
        List<HonoredNoteItem.HonoredNoteEntity> entities = player.level().getEntitiesOfClass(HonoredNoteItem.HonoredNoteEntity.class, searchBox,
                entity -> true);
        for (NoteEntity noteEntity : entities) {
            double distance = player.distanceTo(noteEntity);
            if (distance <= NOTE_DETECTION_RANGE) {
                if (hasLineOfSight(player, noteEntity)) { return true; }
            }
        }
        return false;
    }
    private static boolean hasLineOfSight(ServerPlayer player, Entity target) {
        Vec3 playerEye = player.getEyePosition();
        Vec3 targetPos = target.position().add(0, target.getBbHeight() / 2.0, 0);
        return player.level().clip(new net.minecraft.world.level.ClipContext(playerEye, targetPos,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }
}
