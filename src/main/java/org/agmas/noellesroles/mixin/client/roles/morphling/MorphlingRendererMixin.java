// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.morphling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.JebBuiltInSkins;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import java.util.UUID;
@Mixin(PlayerRenderer.class)
public abstract class MorphlingRendererMixin {
    @Shadow
    public abstract ResourceLocation getTextureLocation(AbstractClientPlayer abstractClientPlayerEntity);
    @Unique
    private static final ThreadLocal<Boolean> isInMorphingCall = ThreadLocal.withInitial(() -> false);
    @Unique
    private static UUID effectivePlayerUuid(AbstractClientPlayer player) {
        return player instanceof MirrorPlayerCopy mirror ? mirror.getSourceId() : player.getUUID();
    }
    @Unique
    private static PlayerSkin resolveJebSkin(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby || player.hasEffect(ModEffects.DISGUISE)) {
            return null;
        }
        final var level = player.level();
        if (level == null) { return null; }
        UUID effectiveUuid = effectivePlayerUuid(player);
        var worldModifiers = WorldModifierComponent.KEY.getNullable(level);
        if (worldModifiers == null || !worldModifiers.isModifier(effectiveUuid, SEModifiers.JEB_)) {
            return null;
        }
        UUID shuffledTarget = NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.get(effectiveUuid);
        if (shuffledTarget != null && !shuffledTarget.equals(effectiveUuid)) {
            final var playerInfo = ClientSkinCache.getCachedPlayerInfo(shuffledTarget);
            if (playerInfo != null && playerInfo.getSkin() != null && playerInfo.getSkin().texture() != null) {
                return playerInfo.getSkin();
            }
        }
        return JebBuiltInSkins.getOrAssign(effectiveUuid);
    }
    @Unique
    private static UUID getShuffledTarget(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby) { return null; }
        final var level = player.level();
        if (level == null) { return null; }
        UUID effectiveUuid = effectivePlayerUuid(player);
        if (SREClient.moodComponent == null) { return null; }
        if (!NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.containsKey(effectiveUuid)) { return null; }
        var configWorld = ConfigWorldComponent.KEY.getNullable(level);
        if (configWorld != null && configWorld.insaneSeesMorphs && SREClient.moodComponent.isLowerThanDepressed()) {
            return NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.get(effectiveUuid);
        }
        return null;
    }
    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;", at = @At("HEAD"), cancellable = true)
    void renderMorphlingSkin(AbstractClientPlayer abstractClientPlayerEntity, CallbackInfoReturnable<ResourceLocation> cir) {
        if (abstractClientPlayerEntity == null || isInMorphingCall.get()) { return; }
        try {
            isInMorphingCall.set(true);
            final var level = abstractClientPlayerEntity.level();
            if (level == null)
                return;
            final var jebSkin = resolveJebSkin(abstractClientPlayerEntity);
            if (jebSkin != null && jebSkin.texture() != null) {
                cir.setReturnValue(jebSkin.texture());
                cir.cancel();
                return;
            }
            final var shuffledTarget = getShuffledTarget(abstractClientPlayerEntity);
            if (shuffledTarget != null) {
                final var playerInfo = ClientSkinCache.getCachedPlayerInfo(shuffledTarget);
                if (playerInfo == null)
                    return;
                final var skin = playerInfo.getSkin();
                if (skin == null)
                    return;
                final var texture = skin.texture();
                if (texture != null) {
                    cir.setReturnValue(texture);
                    cir.cancel();
                }
                return;
            }
            var splitPersonalityComponent = SkinSplitPersonalityComponent.KEY.getNullable(abstractClientPlayerEntity);
            if (splitPersonalityComponent != null) {
                final var skinToAppearAs = splitPersonalityComponent.getSkinToAppearAs();
                if (skinToAppearAs != null) {
                    final var playerInfo = ClientSkinCache.getCachedPlayerInfo(skinToAppearAs);
                    if (playerInfo == null) { return; }
                    final var skin = playerInfo.getSkin();
                    if (skin == null)
                        return;
                    final var texture = skin.texture();
                    if (texture != null) {
                        cir.setReturnValue(texture);
                        cir.cancel();
                    }
                    return;
                }
            }
            final var morphlingPlayerComponent = MorphlingPlayerComponent.KEY.getNullable(abstractClientPlayerEntity);
            if (morphlingPlayerComponent != null && morphlingPlayerComponent.getMorphTicks() > 0) {
                final var disguise = morphlingPlayerComponent.disguise;
                if (disguise == null)
                    return;
                final var playerInfo = ClientSkinCache.getCachedPlayerInfo(disguise);
                if (playerInfo == null)
                    return;
                final var skin = playerInfo.getSkin();
                if (skin == null)
                    return;
                final var texture = skin.texture();
                if (texture != null) {
                    cir.setReturnValue(texture);
                    cir.cancel();
                }
                return;
            }
        } finally { isInMorphingCall.set(false); }
    }
    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getSkin()Lnet/minecraft/client/resources/PlayerSkin;"))
    PlayerSkin renderArm(AbstractClientPlayer instance, Operation<PlayerSkin> original) {
        try {
            if (instance == null)
                return original.call(instance);
            final var level = instance.level();
            if (level == null)
                return original.call(instance);
            final var jebSkin = resolveJebSkin(instance);
            if (jebSkin != null && jebSkin.texture() != null) {
                return jebSkin;
            }
            var splitPersonalityComponent = SplitPersonalityComponent.KEY.getNullable(instance);
            if (splitPersonalityComponent != null && !splitPersonalityComponent.isCurrentlyActive()) {
                UUID mainPersonalityId = splitPersonalityComponent.getMainPersonality();
                if (mainPersonalityId != null) {
                    final var playerInfo = ClientSkinCache.getCachedPlayerInfo((mainPersonalityId));
                    if (playerInfo == null) { return original.call(instance); }
                    final var skin = playerInfo.getSkin();
                    if (skin == null)
                        return original.call(instance);
                    return skin;
                }
            }
            var component = MorphlingPlayerComponent.KEY.getNullable(instance);
            if (component != null && component.getMorphTicks() > 0 && component.disguise != null) {
                final var playerInfo = ClientSkinCache.getCachedPlayerInfo((component.disguise));
                if (playerInfo != null) {
                    final var skin = playerInfo.getSkin();
                    if (skin != null) { return skin; }
                } else { Log.info(LogCategory.GENERAL, "Morphling disguise is null!!!"); }
            }
            final var shuffledTarget = getShuffledTarget(instance);
            if (shuffledTarget != null) {
                var playerInfo = ClientSkinCache.getCachedPlayerInfo(shuffledTarget);
                if (playerInfo != null) {
                    final var skin = playerInfo.getSkin();
                    if (skin != null) { return skin; }
                }
            }
        } catch (Exception e) { Noellesroles.LOGGER.error("Error in renderArm", e); }
        return original.call(instance);
    }
}
