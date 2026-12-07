// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.photographer;
import io.github.mortuusars.exposure.fabric.api.event.ModifyFrameExtraDataCallback;
import io.github.mortuusars.exposure.util.ExtraData;
import io.github.mortuusars.exposure.world.camera.frame.Frame;
import io.github.mortuusars.exposure.world.entity.PhotographFrameEntity;
import io.github.mortuusars.exposure.world.item.PhotographFrameItem;
import io.github.mortuusars.exposure.world.item.PhotographItem;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role.ModRoles;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class PhotographerFrameEvents {
    private static final Map<UUID, Long> LAST_TELEPORT_TICK = new ConcurrentHashMap<>();
    private static boolean eventsRegistered = false;
    private PhotographerFrameEvents() {
    }
    public static void register() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        ModifyFrameExtraDataCallback.EVENT.register((holder, camera, params, blocks, entities, extraData) -> {
            if (holder == null) { return; }
            if (holder.asHolderEntity() instanceof ServerPlayer sp && isPhotographer(sp)) {
                extraData.put(Frame.POSITION, sp.position());
                extraData.put(Frame.DIMENSION, sp.level().dimension().location());
                extraData.put(Frame.PITCH, sp.getXRot());
                extraData.put(Frame.YAW, sp.getYRot());
            }
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide || hand != InteractionHand.MAIN_HAND) { return InteractionResult.PASS; }
            if (entity instanceof PhotographFrameEntity frame && player instanceof ServerPlayer sp) {
                if (tryTeleport(frame, sp)) { return InteractionResult.SUCCESS; }
            }
            return InteractionResult.PASS;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            LAST_TELEPORT_TICK.remove(handler.player.getUUID());
        });
        OnGameEnd.EVENT.register((level, gameWorld) -> LAST_TELEPORT_TICK.clear());
        GameInitializeEvent.EVENT.register((level, gameWorld, readyPlayers) -> LAST_TELEPORT_TICK.clear());
    }
    public static boolean isPhotographer(Player player) {
        if (player == null) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        return gw != null && gw.isRole(player, ModRoles.PHOTOGRAPHER);
    }
    public static boolean tryTeleport(PhotographFrameEntity frame, ServerPlayer player) {
        if (frame == null || player == null || !frame.isAlive() || frame.isRemoved()) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw == null || !gw.isRunning()) { return false; }
        if (!(player.level() instanceof ServerLevel) || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (frame.level() != player.level() || player.distanceToSqr(frame) > 36.0) { return false; }
        NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
        SrePhotographerFrame frameState = (SrePhotographerFrame) frame;
        if (cfg.photographerFrameMaxTeleports > 0 && frameState.sre$getTeleportCount() >= cfg.photographerFrameMaxTeleports) {
            return false;
        }
        long now = player.level().getGameTime();
        Long last = LAST_TELEPORT_TICK.get(player.getUUID());
        if (last != null && now - last < (long) cfg.photographerFrameCooldownSeconds * 20L) { return false; }
        ItemStack photo = frame.getItem();
        if (photo.isEmpty() || !(photo.getItem() instanceof PhotographItem photographItem)) { return false; }
        Frame frameData = photographItem.getFrame(photo);
        if (frameData == null) { return false; }
        ExtraData data = frameData.getExtraDataForReading();
        Optional<Vec3> posOpt = data.get(Frame.POSITION);
        if (posOpt.isEmpty()) { return false; }
        Vec3 pos = posOpt.get();
        ServerLevel targetLevel = (ServerLevel) player.level();
        Optional<ResourceLocation> dimOpt = data.get(Frame.DIMENSION);
        if (dimOpt.isPresent() && !dimOpt.get().equals(player.level().dimension().location())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.photographer.frame_too_far")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        double dx = pos.x - player.getX();
        double dz = pos.z - player.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double dy = Math.abs(pos.y - player.getY());
        if ((cfg.photographerFrameMaxDistance > 0 && horiz > cfg.photographerFrameMaxDistance)
                || (cfg.photographerFrameMaxYDistance > 0 && dy > cfg.photographerFrameMaxYDistance)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.photographer.frame_too_far")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!isSafeDestination(targetLevel, pos)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.photographer.frame_blocked")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        float yaw = data.get(Frame.YAW).orElse(player.getYRot());
        float pitch = data.get(Frame.PITCH).orElse(player.getXRot());
        LAST_TELEPORT_TICK.put(player.getUUID(), now);
        frameState.sre$setTeleportCount(frameState.sre$getTeleportCount() + 1);
        player.teleportTo(targetLevel, pos.x, pos.y, pos.z, yaw, pitch);
        player.fallDistance = 0.0F;
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,
                cfg.photographerFrameBlindSeconds * 20, 0, false, false, true));
        targetLevel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.0f);
        player.displayClientMessage(Component.translatable("message.noellesroles.photographer.frame_teleport")
                        .withStyle(ChatFormatting.AQUA), true);
        return true;
    }
    private static boolean isSafeDestination(ServerLevel level, Vec3 pos) {
        if (pos.y < level.getMinBuildHeight() + 1 || pos.y > level.getMaxBuildHeight() - 1) { return false; }
        BlockPos feet = BlockPos.containing(pos.x, pos.y, pos.z);
        if (!level.isLoaded(feet) || !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) { return false; }
        BlockPos head = feet.above();
        return level.isLoaded(head) && level.getBlockState(head).getCollisionShape(level, head).isEmpty();
    }
}
