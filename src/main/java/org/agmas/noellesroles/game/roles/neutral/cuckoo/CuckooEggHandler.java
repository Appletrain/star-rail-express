// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.cuckoo;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.ModRoles;
import java.util.UUID;
public class CuckooEggHandler {
    public static final int BREAK_TICKS = 100;
    private static final double BREAK_DISTANCE = 3.0;
    private static final double HINT_DISTANCE = 1.0;
    public static void register() { ServerTickEvents.END_SERVER_TICK.register(CuckooEggHandler::tick); }
    private static void tick(net.minecraft.server.MinecraftServer server) {
        if (CuckooEggData.getAllEggs().isEmpty()) return;
        var iter = CuckooEggData.getAllEggs().entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            UUID eggUuid = entry.getKey();
            CuckooEggData.EggInfo info = entry.getValue();
            if (info == null || info.ownerUuid == null) {
                iter.remove();
                continue;
            }
            Entity eggEntity = info.eggEntity;
            if (eggEntity == null || eggEntity.isRemoved() || !(eggEntity instanceof Display.BlockDisplay)
                    || !eggEntity.getUUID().equals(eggUuid)) {
                iter.remove();
                continue;
            }
            if (!(eggEntity.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) continue;
            var gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
            if (!gameWorld.isRunning()) continue;
            boolean hasActiveBreaker = false;
            for (var player : serverLevel.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(player) || player.isSpectator()) continue;
                double dist = player.distanceTo(eggEntity);
                if (gameWorld.isRole(player, ModRoles.CUCKOO)) {
                    if (dist <= BREAK_DISTANCE && player.isShiftKeyDown() && isLookingAt(player, eggEntity)
                            && info.ownerUuid.equals(player.getUUID())) {
                        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                            sp.displayClientMessage(Component.translatable("message.noellesroles.cuckoo.cant_break_own_egg")
                                    .withStyle(ChatFormatting.RED), true);
                        }
                    }
                    continue;
                }
                if (dist <= HINT_DISTANCE) {
                    if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                        sp.displayClientMessage(Component.translatable("message.noellesroles.cuckoo.egg_hint")
                                .withStyle(ChatFormatting.GREEN), true);
                    }
                }
                if (dist <= BREAK_DISTANCE && player.isShiftKeyDown() && isLookingAt(player, eggEntity)) {
                    info.breakProgress++;
                    hasActiveBreaker = true;
                    int secondsLeft = Math.max(1, (BREAK_TICKS - info.breakProgress + 19) / 20);
                    if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                        sp.displayClientMessage(Component.translatable("message.noellesroles.cuckoo.egg_break_progress", secondsLeft)
                                .withStyle(ChatFormatting.YELLOW), true);
                    }
                    if (info.breakProgress >= BREAK_TICKS) {
                        iter.remove();
                        breakEgg(eggEntity, info, server);
                        hasActiveBreaker = false;
                        break;
                    }
                }
            }
            if (!hasActiveBreaker && info.breakProgress > 0) { info.breakProgress = Math.max(0, info.breakProgress - 2); }
        }
    }
    private static boolean isLookingAt(net.minecraft.world.entity.player.Player player, Entity target) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        Vec3 toTarget = target.position().add(0, target.getBbHeight() / 2.0, 0).subtract(eyePos);
        double dist = toTarget.length();
        if (dist > BREAK_DISTANCE || dist < 1.0E-4) return false;
        toTarget = toTarget.normalize();
        double dot = lookVec.dot(toTarget);
        return dot > 0.766;
    }
    public static void breakEgg(Entity eggEntity, CuckooEggData.EggInfo info, net.minecraft.server.MinecraftServer server) {
        if (eggEntity != null && !eggEntity.isRemoved()) {
            eggEntity.level().playSound(null, eggEntity.blockPosition(), net.minecraft.sounds.SoundEvents.TURTLE_EGG_BREAK,
                    net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
            eggEntity.remove(Entity.RemovalReason.DISCARDED);
        }
        UUID owner = info != null ? info.ownerUuid : null;
        if (owner != null && server != null) {
            var ownerPlayer = server.getPlayerList().getPlayer(owner);
            if (ownerPlayer != null) {
                var comp = CuckooPlayerComponent.KEY.getNullable(ownerPlayer);
                if (comp != null) comp.onEggBroken(eggEntity);
            }
        }
    }
}
