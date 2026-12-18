// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.morphling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import java.util.UUID;
@Mixin(CapeLayer.class)
public abstract class MorphlingCapeRendererMixin {
    @Shadow public abstract void render(PoseStack poseStack, MultiBufferSource multiBufferSource, int i, AbstractClientPlayer abstractClientPlayer, float f, float g, float h, float j, float k, float l);
    private static AbstractClientPlayer abstractClientPlayerEntity;
    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At("HEAD"), cancellable = true
    )
    void renderMorphlingSkin(PoseStack poseStack, MultiBufferSource multiBufferSource, int i, AbstractClientPlayer abstractClientPlayer, float f, float g, float h, float j, float k, float l, CallbackInfo ci) {
        if (io.wifi.starrailexpress.contract.client.PlayerLayerEvents.HIDE_CAPE.invoker().hide(abstractClientPlayer)) {
            ci.cancel();
            return;
        }
        abstractClientPlayerEntity = abstractClientPlayer;
    }
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("RETURN"))
    void clearMorphlingSkinRef(PoseStack poseStack, MultiBufferSource multiBufferSource, int i, AbstractClientPlayer abstractClientPlayer, float f, float g, float h, float j, float k, float l, CallbackInfo ci) {
        abstractClientPlayerEntity = null;
    }
    @Unique
    private static final ThreadLocal<Boolean> isInMorphingCall = ThreadLocal.withInitial(() -> false);
    @Unique
    private static UUID effectivePlayerUuid(AbstractClientPlayer player) {
        return player instanceof MirrorPlayerCopy mirror ? mirror.getSourceId() : player.getUUID();
    }
    @Unique
    private static boolean hasActiveJeb(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby || player.hasEffect(ModEffects.DISGUISE)) {
            return false;
        }
        final var level = player.level();
        if (level == null) { return false; }
        var worldModifiers = WorldModifierComponent.KEY.getNullable(level);
        return worldModifiers != null && worldModifiers.isModifier(effectivePlayerUuid(player), SEModifiers.JEB_);
    }
    @Unique
    private static UUID getShuffledTarget(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby) { return null; }
        final var level = player.level();
        if (level == null) { return null; }
        UUID effectiveUuid = effectivePlayerUuid(player);
        var worldModifiers = WorldModifierComponent.KEY.getNullable(level);
        if (worldModifiers != null && worldModifiers.isModifier(effectiveUuid, SEModifiers.JEB_)) {
            UUID target = NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.get(effectiveUuid);
            return target != null && !target.equals(effectiveUuid) ? target : null;
        }
        if (SREClient.moodComponent == null) { return null; }
        if (!NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.containsKey(effectiveUuid)) { return null; }
        var configWorld = ConfigWorldComponent.KEY.getNullable(level);
        if (configWorld != null && configWorld.insaneSeesMorphs && SREClient.moodComponent.isLowerThanDepressed()) {
            return NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.get(effectiveUuid);
        }
        return null;
    }
    @WrapOperation(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/PlayerSkin;capeTexture()Lnet/minecraft/resources/ResourceLocation;"))
    ResourceLocation renderMorphlingSkin(PlayerSkin instance, Operation<ResourceLocation> original) {
        if (abstractClientPlayerEntity == null || isInMorphingCall.get()) { return original.call(instance); }
        try {
            isInMorphingCall.set(true);
            if (hasActiveJeb(abstractClientPlayerEntity)) {
                final var jebTarget = getShuffledTarget(abstractClientPlayerEntity);
                if (jebTarget != null) {
                    final var playerInfo = ClientSkinCache.getCachedPlayerInfo(jebTarget);
                    if (playerInfo != null && playerInfo.getSkin() != null) {
                        return playerInfo.getSkin().capeTexture();
                    }
                }
                return null;
            }
            final var shuffledTarget = getShuffledTarget(abstractClientPlayerEntity);
            if (shuffledTarget != null) {
                final var playerInfo = ClientSkinCache.getCachedPlayerInfo(shuffledTarget);
                if (playerInfo == null)
                    return original.call(instance);
                final var skin = playerInfo.getSkin();
                if (skin == null)
                    return original.call(instance);
                final var texture = skin.capeTexture();
                return texture;
            }
            var skinSplitPersonalityComponent = SkinSplitPersonalityComponent.KEY.getNullable(abstractClientPlayerEntity);
            if (skinSplitPersonalityComponent != null) {
                final var skinToAppearAs = skinSplitPersonalityComponent.getSkinToAppearAs();
                if (skinToAppearAs != null) {
                    final var playerInfo = ClientSkinCache.getCachedPlayerInfo(skinToAppearAs);
                    if (playerInfo == null) { return original.call(instance); }
                    final var skin = playerInfo.getSkin();
                    if (skin == null) { return original.call(instance); }
                    final var texture = skin.capeTexture();
                    return texture;
                }
            }
            final var morphlingPlayerComponent = MorphlingPlayerComponent.KEY.getNullable(abstractClientPlayerEntity);
            if (morphlingPlayerComponent != null && morphlingPlayerComponent.getMorphTicks() > 0) {
                UUID disguiseUuid = morphlingPlayerComponent.disguise;
                if (disguiseUuid != null) {
                    final var playerInfo = ClientSkinCache.getCachedPlayerInfo(disguiseUuid);
                    if (playerInfo != null) {
                        final var skin = playerInfo.getSkin();
                        if (skin != null) {
                            final var texture = skin.capeTexture();
                            if (texture != null) { return texture; }
                        }
                    }
                    var localPlayer = Minecraft.getInstance().player;
                    if (localPlayer != null && disguiseUuid.equals(localPlayer.getUUID())) {
                        if (localPlayer != abstractClientPlayerEntity) {
                            var localSkin = localPlayer.getSkin();
                            if (localSkin != null) {
                                return localSkin.capeTexture();
                            }
                        }
                    }
                }
                return original.call(instance);
            }
        } finally { isInMorphingCall.set(false); }
        return original.call(instance);
    }
}
