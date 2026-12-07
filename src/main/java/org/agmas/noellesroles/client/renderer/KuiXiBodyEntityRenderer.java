// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.content.entity.KuiXiPuppetEntity;
import java.util.UUID;
public class KuiXiBodyEntityRenderer extends EntityRenderer<KuiXiPuppetEntity> {
    public KuiXiBodyEntityRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public void render(KuiXiPuppetEntity entity, float yaw, float tickDelta, PoseStack matrices,
            MultiBufferSource vertexConsumers, int light) {
        final var instance = Minecraft.getInstance();
        UUID ownerUuid = entity.getOwnerUuid();
        PlayerInfo entry = ClientSkinCache.getCachedPlayerInfo(ownerUuid);
        if (entry != null) {
            AbstractClientPlayer fakePlayer = new RemotePlayer(instance.level,
                    new GameProfile(ownerUuid, entry.getProfile().getName()));
            Minecraft.getInstance().getEntityRenderDispatcher().render(fakePlayer, 0.0D, 0.0D, 0, 0, 0, matrices,
                    vertexConsumers, light);
        } else { super.render(entity, tickDelta, light, matrices, vertexConsumers, light); }
    }
    @Override public ResourceLocation getTextureLocation(KuiXiPuppetEntity entity) {
        UUID ownerUuid = entity.getOwnerUuid();
        if (ownerUuid != null) {
            PlayerInfo entry = ClientSkinCache.getCachedPlayerInfo(ownerUuid);
            if (entry != null) { return entry.getSkin().texture(); }
            return DefaultPlayerSkin.get(ownerUuid).texture();
        }
        return DefaultPlayerSkin.get(UUID.fromString("7833c811-436e-40c4-868a-ffb1073f48a2")).texture();
    }
}
