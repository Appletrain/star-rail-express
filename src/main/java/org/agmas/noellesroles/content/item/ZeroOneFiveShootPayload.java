// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
public record ZeroOneFiveShootPayload(int target, boolean isAutoSecondShot) implements CustomPacketPayload {
    public static final Type<ZeroOneFiveShootPayload> ID = new Type<>(SRE.id("zero_one_five_shoot"));
    public static final StreamCodec<FriendlyByteBuf, ZeroOneFiveShootPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, ZeroOneFiveShootPayload::target, ByteBufCodecs.BOOL, ZeroOneFiveShootPayload::isAutoSecondShot,
            ZeroOneFiveShootPayload::new
    );
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<ZeroOneFiveShootPayload> {
        @Override public void receive(@NotNull ZeroOneFiveShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return;
            if (payload.isAutoSecondShot()) return;
            ItemStack mainHandStack = player.getMainHandItem();
            ItemStack offHandStack = player.getOffhandItem();
            ItemStack gunStack = mainHandStack.is(ModItems.ZERO_ONE_FIVE_GUN) ? mainHandStack
                    : (offHandStack.is(ModItems.ZERO_ONE_FIVE_GUN) ? offHandStack : ItemStack.EMPTY);
            if (gunStack.isEmpty()) { return; }
            if (player.getCooldowns().isOnCooldown(gunStack.getItem())) { return; }
            var gameWorld = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
            if (!player.isCreative()) {
                if (gameWorld == null || !gameWorld.isRunning()) { return; }
                if (player.hasEffect(ModEffects.SAFE_TIME)
                        || player.hasEffect(ModEffects.USED_BANED)
                        || (player.hasEffect(ModEffects.TIME_STOP)
                                && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
                    return;
                }
                var role = gameWorld.getRole(player);
                if (role != null && !role.onUseGun(player)) { return; }
            } else if (gameWorld != null) {
                var role = gameWorld.getRole(player);
                if (role != null && !role.onUseGun(player)) { return; }
            }
            var shot = ServerWeaponPipeline.begin(player, gunStack, GunKind.ZERO_ONE_FIVE,
                    player.serverLevel().getEntity(payload.target()), 20, 0);
            if (shot == null) return;
            ServerPlayer validTarget = null;
            var hitEntity = shot.verdict().resolvedTarget();
            if (hitEntity instanceof ServerPlayer target
                    && target != player
                    && !target.isRemoved()
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)
                    && !target.hasEffect(ModEffects.SAFE_TIME)
                    && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, target, 30.0D, false)) {
                validTarget = target;
                ZeroOneFiveGunItem.onHit(player, target);
            } else if (hitEntity != null && !hitEntity.isRemoved()
                    && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, hitEntity, 65.0D, false)) {
                io.wifi.starrailexpress.event.OnGunHitEntity.EVENT.invoker().onGunHit(player, hitEntity, gunStack);
            }
            if (!player.isCreative() && shot.verdict().cooldownMultiplier() > 0.0f) {
                int cooldownTicks = shot.verdict().consumeAmmoOrDurability() ? ZeroOneFiveGunItem.consumeShotSlot(player.getUUID()) : 0;
                int appliedCooldown = shot.cooldown(cooldownTicks);
                if (appliedCooldown > 0) {
                    player.getCooldowns().addCooldown(ModItems.ZERO_ONE_FIVE_GUN, appliedCooldown);
                }
            }
            if (!shot.verdict().suppressSound()) player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f, 1f + player.getRandom().nextFloat() * .1f - .05f);
            if (!shot.verdict().suppressSound()) player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 2.2f, 1f + player.getRandom().nextFloat() * .1f - .05f);
            if (!shot.verdict().suppressTracer()) org.agmas.noellesroles.gunfx.GunTracers.broadcast(player, validTarget, 30.0D);
            if (!shot.verdict().suppressMuzzleFlash()) {
                for (ServerPlayer tracking : PlayerLookup.tracking(player)) {
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                }
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
            }
            shot.finish();
        }
    }
}
