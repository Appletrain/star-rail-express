// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeBat;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import java.util.HashMap;
import java.util.UUID;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.JebBuiltInSkins;
import org.agmas.noellesroles.client.LeatherPigDisguiseRenderer;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pro.fazeclan.river.stupid_express.client.StupidExpressClient;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.isPlayerBodyEntity;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.playerBodyEntities;

@Mixin(PlayerRenderer.class)
public abstract class SrePlayerRenderAdapterMixin {
    @Inject(method = "getArmPose", at = @At("TAIL"), cancellable = true)
    private static void tmm$customArmPose(@NotNull AbstractClientPlayer player,
            @NotNull InteractionHand hand, CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        ItemStack heldStack = player.getItemInHand(hand);
        if (heldStack.is(TMMItemTags.HELD_LIKE_BAT_ITEMS) || heldStack.getItem() instanceof HeldLikeBat) {
            cir.setReturnValue(HumanoidModel.ArmPose.CROSSBOW_CHARGE);
        }
        cir.setReturnValue(PlayerPoseRenderRegistry.ARM_POSE.invoker().resolve(player, hand, cir.getReturnValue()));
    }
    @ModifyExpressionValue(method = "getArmPose", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack tmm$changeNoteAndPsychosisItemsArmPos(@NotNull ItemStack original,
            @NotNull AbstractClientPlayer player,
            @NotNull InteractionHand hand) {
        if (hand.equals(InteractionHand.MAIN_HAND)) {
            for (var i : TMMItems.INVISIBLE_ITEMS) {
                if (i != null && original.is(i)) { return ItemStack.EMPTY; }
            }
            var eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, original, true);
            if (eventRes != null) { return eventRes; }
            if (SREClient.moodComponent != null && SREClient.moodComponent.isLowerThanMid() && !player.isInvisible()) {
                HashMap<UUID, ItemStack> psychosisItems = SREClient.moodComponent.getPsychosisItems();
                UUID uuid = player.getUUID();
                if (psychosisItems.containsKey(uuid)) { return psychosisItems.get(uuid); }
            }
        } else {
            for (var i : TMMItems.INVISIBLE_ITEMS) {
                if (i != null && original.is(i)) { return ItemStack.EMPTY; }
            }
            var eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, original, false);
            if (eventRes != null) { return eventRes; }
        }
        return original;
    }


    @WrapMethod(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V")
    protected void tmm$disableNameTags(AbstractClientPlayer abstractClientPlayerEntity, Component text,
            PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i, float f, Operation<Void> original) {
        if (SREClient.isInLobby) { original.call(abstractClientPlayerEntity, text, matrixStack, vertexConsumerProvider, i, f); }
    }
    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;", at = @At("HEAD"), cancellable = true)
    private void tmm$psychoSkinTexture(
            AbstractClientPlayer abstractClientPlayerEntity, CallbackInfoReturnable<ResourceLocation> cir) {
        if (SREClient.gameComponent == null)
            return;
        SRERole role = SREClient.gameComponent.getRole(abstractClientPlayerEntity.getUUID());
        PlayerSkin.Model model = (abstractClientPlayerEntity.getSkin()).model();
        boolean isSLIM = (model == PlayerSkin.Model.SLIM);
        if (role != null) {
            ResourceLocation rolenormalskinresult = role.getNormalSkin(abstractClientPlayerEntity, isSLIM);
            if (rolenormalskinresult != null) {
                cir.setReturnValue(rolenormalskinresult);
                cir.cancel();
                return;
            }
        }
        if (SREClient.PLAYER_PSYCHO_CACHE.getOrDefault(abstractClientPlayerEntity.getUUID(), false)) {
            String suffix = isSLIM ? "_thin" : "";
            ResourceLocation texture = SRE.watheId("textures/entity/psycho" + suffix + ".png");
            SRERole psychoRole = role;
            SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.getNullable(abstractClientPlayerEntity);
            if (psychoComp != null && psychoComp.psychoSkinRoleId != null) {
                SRERole syncedRole = TMMRoles.ROLES.get(psychoComp.psychoSkinRoleId);
                if (syncedRole != null) { psychoRole = syncedRole; }
            }
            if (psychoRole != null) {
                var res = psychoRole.getPsychoSkin(abstractClientPlayerEntity, isSLIM);
                if (res != null) { texture = res; }
            }
            cir.setReturnValue(texture);
            cir.cancel();
        }
    }
    @ModifyExpressionValue(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/PlayerSkin;texture()Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation tmm$psychoArmTexture(ResourceLocation skinTexture) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && SREClient.localPlayerPsychoActive) {
            if (SREClient.gameComponent == null)
                return skinTexture;
            SRERole role = SREClient.gameComponent.getRole(client.player.getUUID());
            PlayerSkin.Model model = client.player.getSkin().model();
            boolean isSLIM = (model == PlayerSkin.Model.SLIM);
            if (role != null) {
                ResourceLocation rolenormalskinresult = role.getNormalSkin(client.player, isSLIM);
                if (rolenormalskinresult != null) { return (rolenormalskinresult); }
            }
            if (SREClient.PLAYER_PSYCHO_CACHE.getOrDefault(client.player.getUUID(), false)) {
                String suffix = isSLIM ? "_thin" : "";
                ResourceLocation texture = SRE.watheId("textures/entity/psycho" + suffix + ".png");
                SRERole psychoRole = role;
                SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.getNullable(client.player);
                if (psychoComp != null && psychoComp.psychoSkinRoleId != null) {
                    SRERole syncedRole = TMMRoles.ROLES.get(psychoComp.psychoSkinRoleId);
                    if (syncedRole != null) { psychoRole = syncedRole; }
                }
                if (psychoRole != null) {
                    var res = psychoRole.getPsychoSkin(client.player, isSLIM);
                    if (res != null) { texture = res; }
                }
                return (texture);
            }
        }
        return skinTexture;
    }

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
        if (OnRenderRoleName.RENDER_MODEL.invoker().draw(abstractClientPlayer, f, g, poseStack, multiBufferSource, i)) {
            ci.cancel();
            return;
        }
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
                || !gameWorld.isRunning()) {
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


    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$renderLeatherPigAsPig(AbstractClientPlayer player, float yaw, float tickDelta,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, CallbackInfo ci) {
        if (!LeatherPigDisguiseRenderer.shouldDisguise(player)) { return; }
        if (LeatherPigDisguiseRenderer.render(player, yaw, tickDelta, poseStack, bufferSource, packedLight)) { ci.cancel(); }
    }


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


    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$hideActiveSaltedFishPlayer(AbstractClientPlayer player, float yaw, float tickDelta,
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, CallbackInfo ci) {
        SaltedFishPlayerComponent component = player == null ? null
                : SaltedFishPlayerComponent.KEY.getNullable(player);
        if (component != null && component.isActive()) { ci.cancel(); }
    }

    @ModifyVariable(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), argsOnly = true
    )
    public AbstractClientPlayer modifyRenderedPlayer(AbstractClientPlayer abstractClientPlayer) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.hasEffect(ModEffects.TIME_STOP)) {
            if (TimeStopEffect.canMovePlayers.contains(abstractClientPlayer.getUUID())&&TimeStopEffect.canMovePlayers.contains(player.getUUID()))return abstractClientPlayer;
            AbstractClientPlayer replacement = NoellesrolesClient.lastTimeStopRenderPlayer.get(abstractClientPlayer.getUUID());
            if (replacement != null) {
                abstractClientPlayer.setPos(replacement.getX(), replacement.getY(), replacement.getZ());
                abstractClientPlayer.setYHeadRot(replacement.getYHeadRot());
                abstractClientPlayer.setXRot(replacement.getXRot());
                abstractClientPlayer.setYBodyRot(replacement.yBodyRot);
                abstractClientPlayer.setYRot(replacement.getYRot());
                abstractClientPlayer.setPose(replacement.getPose());
                abstractClientPlayer.setDeltaMovement(0,0,0);
                return abstractClientPlayer;
            }
        }
        return abstractClientPlayer;
    }


    @Inject(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true
    )
    void preventSplitPersonalityObserverRender(AbstractClientPlayer player, float f, float g, PoseStack poseStack, MultiBufferSource multiBufferSource, int i, CallbackInfo ci) {
        if (player == Minecraft.getInstance().player && StupidExpressClient.isSplitPerson) {
            ci.cancel();
            return;
        }
        var component = SplitPersonalityComponent.KEY.getNullable(player);
        if (component != null && component.getMainPersonality() != null && !component.isCurrentlyActive()) {
            ci.cancel();
        }
    }

    @WrapMethod(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V")
    private void sre$adjustBodyYaw(AbstractClientPlayer player, PoseStack pose, float age, float yaw,
            float partialTick, float scale, Operation<Void> original) {
        float adjusted = io.wifi.starrailexpress.contract.client.PlayerLayerEvents.BODY_YAW.invoker()
                .apply(player, yaw, partialTick);
        original.call(player, pose, age, adjusted, partialTick, scale);
    }
}
