// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.rules;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.registry.RoleAssets;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.roles.RoleViewRules;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import static org.agmas.noellesroles.client.AgentListenStepHandler.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.CommonColors;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.AgentListenStepHandler;
import org.agmas.noellesroles.client.C4ModelTransforms;
import org.agmas.noellesroles.client.ClientWallManager;
import org.agmas.noellesroles.client.ImmersiveFilterShader;
import org.agmas.noellesroles.client.LeatherPigDisguiseRenderer;
import org.agmas.noellesroles.client.OtherworldShader;
import org.agmas.noellesroles.client.PointerClientHandle;
import org.agmas.noellesroles.client.TimeStopShader;
import org.agmas.noellesroles.client.TwoDimensionalCameraClientHandle;
import org.agmas.noellesroles.client.YouluFreeCamClient;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.c4.C4PlacementPreset;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.SilencerHelpC2SPacket;
import org.agmas.noellesroles.packet.TryThrowItemPacket;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

/** Player effects shared by render, input, and the audio listener. */
public final class BuiltinViewRules implements RoleViewRules {
    private static final Integer OUTLINE_COLOR = 0x7FE7E0;
    private static final double OCTANT = Math.PI / 4.0D;

    @Override public boolean hidden(Player target, Player viewer, boolean original) {
        var client = Minecraft.getInstance();
        if (target.hasEffect(ModEffects.WRAITH_DIMENSION)) {
            if (target.hasEffect(ModEffects.WRAITH_MANIFEST)) return false;
            // The dimension effect is synced to tracking clients even when the role is private.
            if (viewer == client.player && SREClient.gameComponent != null
                    && GameUtils.isPlayerAliveAndSurvival(viewer)) {
                return !WraithAssassinPlayerComponent.canPerceiveWraith(viewer);
            }
        }
        if (original || client.player == null || viewer != client.player || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRole(viewer, ModRoles.AMON)) return original;
        var amon = AmonPlayerComponent.KEY.getNullable(viewer);
        return amon != null && target.getUUID().equals(amon.clientPossessTarget);
    }

    @Override public Integer outlineColor(Entity self) {
        if (!(self instanceof Player target) || !target.level().isClientSide()) return null;
        Player viewer = Minecraft.getInstance().player;
        if (viewer == null || viewer == target) return null;
        return viewer.hasEffect(ModEffects.BACKWORLD_OUTLINE) && target.hasEffect(ModEffects.BACKWORLD_OUTLINE)
                ? OUTLINE_COLOR : null;
    }

    @Override public float movementYaw(Entity self, float original) {
        return PointerClientHandle.isMovementYawLocked(self) ? PointerClientHandle.lockedMovementYaw() : original;
    }

    @Override public Vec3 movement(Entity self, Vec3 relative) {
        if (!PointerClientHandle.isMovementYawLocked(self)) { return relative; }
        double lengthSqr = relative.x * relative.x + relative.z * relative.z;
        if (lengthSqr <= 1.0E-8D) { return relative; }
        double length = Math.sqrt(lengthSqr);
        double snapped = Math.round(Math.atan2(relative.z, relative.x) / OCTANT) * OCTANT;
        return new Vec3(Math.cos(snapped) * length, relative.y, Math.sin(snapped) * length);
    }

    @Override public boolean sprint(LocalPlayer player, boolean starting, boolean original) {
        if (!PointerClientHandle.isMovementYawLocked(player)) return original;
        float impulse = Math.max(Math.abs(player.input.forwardImpulse), Math.abs(player.input.leftImpulse));
        return starting && !player.isUnderWater() ? impulse >= 0.8F : impulse > 1.0E-5F;
    }

    @Override public boolean throwItem(LocalPlayer player) {
        var item = player.getMainHandItem().getItem();
        if (item != ModItems.THROWING_KNIFE && !(item instanceof StalkerKnifeItem)
                && !(item instanceof YinYangSwordItem)) return false;
        ClientPlayNetworking.send(new TryThrowItemPacket());
        return true;
    }

    private static boolean isTimeStopped(LocalPlayer player) {
        return player != null && player.hasEffect(ModEffects.TIME_STOP)
                && !TimeStopEffect.canMovePlayers.contains(player.getUUID());
    }

    @Override public boolean frozen() {
        return isTimeStopped(Minecraft.getInstance().player);
    }

    @Override public boolean blockMouse(boolean scrolling) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (player.hasEffect(ModEffects.TURN_BANED) || (!scrolling && player.hasEffect(ModEffects.POINTER))) return true;
        return SREClient.gameComponent != null && SREClient.gameComponent.isRunning()
                && SREClient.isPlayerAliveAndInSurvival() && frozen();
    }

    @Override public boolean mouseMove(double x, double y) { return PointerClientHandle.onMouseMove(x, y); }

    @Override public void renderPost(float partialTick) {
        ImmersiveFilterShader.instance.initPostProcessor();
        ImmersiveFilterShader.instance.renderPostProcess(partialTick);
        OtherworldShader.instance.initPostProcessor();
        OtherworldShader.instance.renderPostProcess(partialTick);
        TimeStopShader.instance.initPostProcessor();
        TimeStopShader.instance.renderPostProcess(partialTick);
    }

    @Override public void resize(int width, int height) {
        ImmersiveFilterShader.instance.resize(width, height);
        if (OtherworldShader.instance != null) OtherworldShader.instance.resize(width, height);
        if (TimeStopShader.instance != null) TimeStopShader.instance.resize(width, height);
    }

    @Override public boolean hideModel(LivingEntity target) {
        var local = Minecraft.getInstance().player;
        return local != null && target instanceof Player && target != local && local.hasEffect(ModEffects.PLAYER_ISOLATION);
    }

    @Override public boolean hideName(LivingEntity target) {
        if (hideModel(target)) return true;
        if (!(target instanceof AbstractClientPlayer player)) return false;
        var component = SplitPersonalityComponent.KEY.getNullable(player);
        return component != null && component.getMainPersonality() != null
                && component.getTemporaryRevivalStartTick() <= 0 && !component.isDeath()
                && !component.isCurrentlyActive();
    }

    @Override public boolean blockSound(SoundInstance sound) {
        var mc = Minecraft.getInstance();
        var self = mc.player;
        if (self == null || mc.level == null || !self.hasEffect(ModEffects.PLAYER_ISOLATION)) return false;
        double x = sound.getX(), y = sound.getY(), z = sound.getZ();
        if (self.distanceToSqr(x, y, z) <= 2.25D) return false;
        if (sound.getSource() == SoundSource.PLAYERS) return true;
        for (var other : mc.level.players()) {
            if (other != self && other.distanceToSqr(x, y, z) <= 4.0D) return true;
        }
        return false;
    }

    @Override public Vec3 listener() { return TwoDimensionalCameraClientHandle.listenerPosition(); }

    @Override public void played(SoundInstance sound) {
        if (!inListen){ return; }
        if (soundInfos.size() >= 30){ return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null){ return; }
        Vec3 playerPos = mc.player.getPosition(mc.getTimer().getGameTimeDeltaPartialTick(true));
        double x = sound.getX();
        double y = sound.getY();
        double z = sound.getZ();
        double dis = 25d;
        if (playerPos.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) >= dis * dis) { return; }
        SoundSource source = sound.getSource();
        if (!(source == SoundSource.HOSTILE || source == SoundSource.NEUTRAL || source == SoundSource.PLAYERS)) { return; }
        long currentTime = mc.level.getGameTime();
        for (AgentListenStepHandler.SoundInfo existing : soundInfos) {
            if (existing.pos.distanceToSqr(x, y ,z) < 1.0d && currentTime - existing.time < 10) { return; }
        }
        AgentListenStepHandler.SoundInfo soundInfo;
        if (!soundInfoPool.empty()) { soundInfo = soundInfoPool.pop(); }
        else { soundInfo = new SoundInfo(); }
        soundInfo.pos = new Vec3(x, y, z);
        soundInfo.time = mc.level.getGameTime();
        soundInfos.add(soundInfo);
    }

    @Override public boolean hideUpdate(BlockPos pos) { return ClientWallManager.isWallAt(pos); }

    @Override public boolean drawPlayer(AbstractClientPlayer player, float yaw, float partialTick,
            PoseStack poses, MultiBufferSource buffers, int light) {
        return SrePlayerAppearanceService.drawPlayer(player, yaw, partialTick, poses, buffers, light);
    }

    @Override public ResourceLocation texture(AbstractClientPlayer player) {
        return SrePlayerAppearanceService.texture(player);
    }

    @Override public PlayerSkin handSkin(AbstractClientPlayer player) {
        return SrePlayerAppearanceService.handSkin(player);
    }

    @Override public ResourceLocation handTexture(ResourceLocation original) {
        var player = Minecraft.getInstance().player;
        if (player == null || !SREClient.localPlayerPsychoActive) return original;
        var texture = SrePlayerAppearanceService.roleTexture(player);
        return texture == null ? original : texture;
    }

    @Override public boolean hideHelmet(Player player) {
        if (SRE.isLobby || SREClient.isInLobby) return false;
        if (player.hasEffect(ModEffects.DISGUISE)) return true;
        var modifiers = WorldModifierComponent.KEY.getNullable(player.level());
        return modifiers != null && modifiers.isModifier(player, SEModifiers.JEB_);
    }

    @Override public int labelColor(Entity entity, int color) {
        if (color != CommonColors.WHITE || SREClient.isInLobby || SREClient.gameComponent == null) return color;
        return SREClient.gameComponent.isRole(entity.getUUID(), TMMRoles.KILLER) ? CommonColors.RED : color;
    }

    @Override public ResourceLocation cape(AbstractClientPlayer player, ResourceLocation original) {
        return SrePlayerAppearanceService.cape(player, original);
    }

    @Override public PlayerSkin skin(AbstractClientPlayer player, PlayerSkin original) {
        return SrePlayerAppearanceService.skin(player, original);
    }

    @Override public void interact(Player player, Entity target, InteractionHand interactionHand) {
        if (interactionHand != InteractionHand.MAIN_HAND || player != Minecraft.getInstance().player) return;
        if (target instanceof Player targetPlayer && targetPlayer != player) {
            ClientPlayNetworking.send(new SilencerHelpC2SPacket(targetPlayer.getUUID()));
        }
    }

    @Override public boolean renderSelf(Camera camera) {
        return camera.getEntity() instanceof AbstractClientPlayer player && LeatherPigDisguiseRenderer.shouldDisguise(player);
    }

    @Override public RoleAssets.Fog fog() {
        if (!YouluFreeCamClient.shouldBlackenFog()) return null;
        // Smoke affects bystanders too, so resolve the originating role's palette.
        var source = RoleAssets.get(ModRoles.YOULU_ID);
        return source == null ? null : source.fogOverride();
    }

    @Override public void overlay(GuiGraphics guiGraphics) {
        final var player = Minecraft.getInstance().player;
        if (player == null) { return; }
        if (player.hasEffect(MobEffects.UNLUCK)){
            guiGraphics.fill(0,0, Minecraft.getInstance().getWindow().getGuiScaledWidth(), Minecraft.getInstance().getWindow().getGuiScaledHeight(), 0xFF000000);
        }
        if (player.hasEffect(MobEffects.RAID_OMEN)) {
            float effectIntensity = Math.min(1.0f, player.getEffect(MobEffects.RAID_OMEN).getDuration() / 20.0f);
            int alpha = (int) (effectIntensity * 255);
            int color = (alpha << 24);
            guiGraphics.fill(0, 0, Minecraft.getInstance().getWindow().getGuiScaledWidth(), Minecraft.getInstance().getWindow().getGuiScaledHeight(), color);
        }
    }

    @Override public boolean renderItem(ItemRenderer itemRenderer, ItemEntity entity, float tickDelta, PoseStack matrices,
            MultiBufferSource vertexConsumers, int light) {
        ItemStack stack = entity.getItem();
        if (!stack.is(ModItems.C4)) return false;
        matrices.pushPose();
        if (entity.isNoGravity()) {
            C4ModelTransforms.rotateFrontToSurface(matrices, entity.getViewYRot(tickDelta), entity.getViewXRot(tickDelta));
        } else { rotateToVelocity(matrices, entity, tickDelta); }
        if (entity.isNoGravity()) {
            C4ModelTransforms.applySurfacePlacement(matrices, C4PlacementPreset.DEFAULT);
        } else { C4ModelTransforms.applyPlacement(matrices, C4PlacementPreset.DEFAULT); }
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, light,
            OverlayTexture.NO_OVERLAY, matrices, vertexConsumers, entity.level(), entity.getId());
        matrices.popPose();
        return true;
    }

    @Override public boolean blockSpectator() {
        var player = Minecraft.getInstance().player;
        if (SRE.isLobby || player == null) return false;
        var modifiers = WorldModifierComponent.KEY.getNullable(player.level());
        return modifiers != null && modifiers.isModifier(player, SEModifiers.SPLIT_PERSONALITY);
    }

    private static void rotateToVelocity(PoseStack matrices, ItemEntity entity, float tickDelta) {
        Vec3 velocity = entity.getDeltaMovement();
        if (velocity.lengthSqr() <= 1.0E-6D) {
            C4ModelTransforms.rotateToSurface(matrices, entity.getViewYRot(tickDelta), entity.getViewXRot(tickDelta));
            return;
        }
        double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        float flightYaw = (float) (Mth.atan2(velocity.x, velocity.z) * Mth.RAD_TO_DEG);
        float flightPitch = (float) (-Mth.atan2(velocity.y, horizontal) * Mth.RAD_TO_DEG);
        C4ModelTransforms.rotateToSurface(matrices, flightYaw, flightPitch);
    }
}
