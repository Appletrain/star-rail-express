// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.manipulator;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.killer.manipulator.RandomMoveData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Player.class)
public class PlayerControlMixin {
    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true)
    public void noe$aiStep(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (player instanceof ServerPlayer serverPlayer) {
            final var gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.serverLevel());
            if (gameWorldComponent.isRunning() && GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
                final var inControlCCA = InControlCCA.KEY.getNullable(serverPlayer);
                if (inControlCCA != null && inControlCCA.isControlling) {
                    RandomMoveData data = RandomMoveData.randomMoveData.computeIfAbsent(serverPlayer.getUUID(), k -> new RandomMoveData());
                    data.tick();
                    if (data.shouldTurn()) {
                        float angle = RandomMoveData.random.nextFloat() * (float) Math.PI * 2;
                        data.moveDirection = new Vec3(Math.sin(angle) * RandomMoveData.MOVE_SPEED, 0,
                                Math.cos(angle) * RandomMoveData.MOVE_SPEED);
                    }
                    applyRandomMovement(serverPlayer, data);
                    serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer.getId(), data.moveDirection));
                    applyRandomLooking(serverPlayer);
                }
            }
        }
    }
    private void applyRandomMovement(ServerPlayer player, RandomMoveData data) {
        if (!player.onGround() && player.getDeltaMovement().y < 0) { return; }
        Vec3 currentPos = player.position();
        Vec3 newPos = currentPos.add(data.moveDirection);
        if (!isPathBlocked(player, currentPos, newPos)) {
            player.setDeltaMovement(data.moveDirection.x, player.getDeltaMovement().y, data.moveDirection.z);
            if (player.onGround()) { player.setDeltaMovement(player.getDeltaMovement().x, 0, player.getDeltaMovement().z); }
        } else { data.moveDirection = data.moveDirection.yRot((float) Math.PI / 2); }
    }
    @SuppressWarnings("unused")
    private boolean isPathBlocked(ServerPlayer player, Vec3 from, Vec3 to) {
        Vec3 lookVec = player.getLookAngle().normalize();
        Vec3 checkPos = from.add(lookVec.scale(1.0));
        Vec3 footPos = from.add(0, -0.5, 0);
        return false;
    }
    private void applyRandomLooking(ServerPlayer player) {
        if (player.tickCount % 10 == 0 && RandomMoveData.random.nextFloat() < 0.1f) {
            float yaw = player.getYRot() + (RandomMoveData.random.nextFloat() - 0.5f) * 90;
            float pitch = player.getXRot() + (RandomMoveData.random.nextFloat() - 0.5f) * 30;
            yaw = yaw % 360;
            pitch = Math.max(-90, Math.min(90, pitch));
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.yRotO = yaw;
            player.xRotO = pitch;
        }
    }
}
