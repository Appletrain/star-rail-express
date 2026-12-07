// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.insane;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.isPlayerBodyEntity;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.playerBodyEntities;
@Environment(EnvType.CLIENT)
@Mixin(PlayerRenderer.class)
public abstract class InsaneKillerRenderMixin
        extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public InsaneKillerRenderMixin(EntityRendererProvider.Context context,
            PlayerModel<AbstractClientPlayer> entityModel, float f) { super(context, entityModel, f); }
    @Unique
    private static void insane$clearFakeBody(UUID playerUuid, ClientLevel clientLevel) {
        isPlayerBodyEntity.remove(playerUuid);
        PlayerBodyEntity body = playerBodyEntities.remove(playerUuid);
        if (body != null) {
            if (clientLevel != null) {
                clientLevel.removeEntity(body.getId(), Entity.RemovalReason.DISCARDED);
            }
            body.discard();
        }
    }
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    protected void setupRotations(AbstractClientPlayer abstractClientPlayer, float f, float g, PoseStack poseStack,
            MultiBufferSource multiBufferSource, int i, CallbackInfo ci) {
        if (abstractClientPlayer == null) {
            return;
        }
        ClientLevel clientLevel = abstractClientPlayer.clientLevel;
        if (clientLevel == null) {
            return;
        }
        UUID playerUuid = abstractClientPlayer.getUUID();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(clientLevel);
        if (abstractClientPlayer.isSpectator()
                || !GameUtils.isPlayerAliveAndSurvival(abstractClientPlayer)
                || gameWorld == null
                || !gameWorld.isRole(abstractClientPlayer, ModRoles.INSANE_KILLER)) {
            insane$clearFakeBody(playerUuid, clientLevel);
            return;
        }
        InsaneKillerPlayerComponent component = InsaneKillerPlayerComponent.KEY.getNullable(abstractClientPlayer);
        if (component != null && component.isActive) {
            ci.cancel();
            isPlayerBodyEntity.put(playerUuid, true);
            PlayerBodyEntity existing = playerBodyEntities.get(playerUuid);
            if (existing == null || existing.isRemoved() || existing.level() != clientLevel
                    || clientLevel.getEntity(existing.getId()) == null) {
                if (existing != null) {
                    existing.discard();
                }
                final var body = new PlayerBodyEntity(TMMEntities.PLAYER_BODY, clientLevel);
                body.setPlayerUuid(playerUuid);
                Vec3 look = abstractClientPlayer.getLookAngle();
                Vec3 spawnOffset = look.lengthSqr() > 1.0e-6 ? look.normalize() : Vec3.ZERO;
                Vec3 spawnPos = abstractClientPlayer.position().add(spawnOffset);
                body.moveTo(spawnPos.x(), abstractClientPlayer.getY(), spawnPos.z(), 0, 0f);
                clientLevel.addEntity(body);
                playerBodyEntities.put(playerUuid, body);
                existing = body;
            }
            Entity entity = clientLevel.getEntity(existing.getId());
            if (entity != null) {
                entity.setPos(abstractClientPlayer.getX(), abstractClientPlayer.getY(), abstractClientPlayer.getZ());
                entity.setYHeadRot(0);
            }
        } else {
            insane$clearFakeBody(playerUuid, clientLevel);
        }
    }
}
