// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public record FoolExecutionerGunShootC2SPacket(int targetId) implements CustomPacketPayload {
    public static final Type<FoolExecutionerGunShootC2SPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "fool_executioner_gun_shoot"));
    public static final StreamCodec<FriendlyByteBuf, FoolExecutionerGunShootC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, FoolExecutionerGunShootC2SPacket::targetId, FoolExecutionerGunShootC2SPacket::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<FoolExecutionerGunShootC2SPacket> {
        @Override
        public void receive(@NotNull FoolExecutionerGunShootC2SPacket payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer shooter = context.player();
            if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(shooter)) return;
            ItemStack gunStack = shooter.getMainHandItem();
            if (!gunStack.is(ModItems.EXECUTIONER_GUN)) {
                gunStack = shooter.getOffhandItem();
                if (!gunStack.is(ModItems.EXECUTIONER_GUN)) { return; }
            }
            if (shooter.getCooldowns().isOnCooldown(gunStack.getItem())) { return; }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(shooter.level());
            if (game == null) { return; }
            if (!shooter.isCreative() && !game.isRunning()) { return; }
            if (!game.isRole(shooter, ModRoles.THE_FOOL)) { return; }
            if (payload.targetId() < 0) { return; }
            var candidate = shooter.serverLevel().getEntity(payload.targetId());
            boolean trainingTarget = candidate instanceof io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunTarget;
            if (!trainingTarget && (!(candidate instanceof ServerPlayer foundTarget)
                    || foundTarget == shooter || foundTarget.level() != shooter.level()
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(foundTarget)
                    || !WeaponRaycastUtils.hasWeaponLineOfSight(shooter.level(), shooter, foundTarget, 16.0D, false))) {
                return;
            }
            var shot = ServerWeaponPipeline.begin(shooter, gunStack, GunKind.EXECUTIONER, candidate, 100, 0);
            if (shot == null) return;
            if (trainingTarget) {
                if (shot.verdict().resolvedTarget() == candidate) shot.finish();
                return;
            }
            if (!(shot.verdict().resolvedTarget() instanceof ServerPlayer resolved)) return;
            if (!shooter.isCreative()) { shooter.getCooldowns().addCooldown(ModItems.EXECUTIONER_GUN, shot.cooldown(100)); }
            // This packet always represents the executioner gun, even with another gun in the main hand.
            if (ExecutionerGunItem.handleServerShoot(shooter, resolved)) {
                if (!shot.verdict().suppressSound()) shooter.level().playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                        TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f,
                        1f + shooter.getRandom().nextFloat() * .1f - .05f);
                GameUtils.killPlayer(resolved, true, shooter, GameConstants.DeathReasons.EXECUTE);
                if (!shot.verdict().suppressSound()) shooter.level().playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                        1f + shooter.getRandom().nextFloat() * .1f - .05f);
                if (!shot.verdict().suppressMuzzleFlash()) {
                    for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) {
                        PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(shooter.getId()));
                    }
                    PacketTracker.sendToClient(shooter, new ShootMuzzleS2CPayload(shooter.getId()));
                }
                shot.finish();
            }
        }
    }
}
