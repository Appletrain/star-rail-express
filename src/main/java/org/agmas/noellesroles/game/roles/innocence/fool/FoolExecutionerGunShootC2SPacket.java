// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunTarget;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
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
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.gunfx.GunTracers;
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
            if (!shooter.isCreative() && !ServerPacketPreconditions.canCombatAction(shooter, true)) return;
            if (!game.isRole(shooter, ModRoles.THE_FOOL) || payload.targetId() < -1) return;
            var ray = ExecutionerGunItem.getGunTarget(shooter);
            var candidate = ray instanceof EntityHitResult hit ? hit.getEntity() : null;
            // The packet only confirms the intent. Never take a target from behind an obstruction.
            if (payload.targetId() >= 0 && (candidate == null || candidate.getId() != payload.targetId())) return;
            if (payload.targetId() == -1) candidate = null;
            if (candidate != null && !(candidate instanceof GunTarget)
                    && (!(candidate instanceof ServerPlayer target) || target == shooter
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)
                    || !WeaponRaycastUtils.hasWeaponLineOfSight(shooter.level(), shooter, target, 16.0D, false))) return;

            var shot = ServerWeaponPipeline.begin(shooter, gunStack, GunKind.EXECUTIONER, candidate, 100, 0);
            if (shot == null) return;
            if (!shooter.isCreative()) shooter.getCooldowns().addCooldown(ModItems.EXECUTIONER_GUN, shot.cooldown(100));
            var verdict = shot.verdict();
            if (!verdict.suppressSound()) {
                shooter.level().playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5f,
                        1f + shooter.getRandom().nextFloat() * .1f - .05f);
            }
            if (!verdict.suppressMuzzleFlash()) {
                for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) {
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(shooter.getId()));
                }
                PacketTracker.sendToClient(shooter, new ShootMuzzleS2CPayload(shooter.getId()));
            }

            // Killing the marked player clears the mark synchronously, so decide visuals first.
            var comp = FoolPlayerComponent.KEY.getNullable(shooter);
            var heretic = comp != null && comp.hasActiveHeretic(shooter.level().getGameTime())
                    ? shooter.serverLevel().getPlayerByUUID(comp.hereticTarget) : null;
            boolean active = heretic != null && heretic.isAlive() && !heretic.isRemoved()
                    && PlayerParticipation.isActive(heretic);
            if (active && !verdict.suppressTracer()) GunTracers.broadcastVisual(shooter, ray);
            if (active && verdict.resolvedTarget() == candidate && candidate instanceof ServerPlayer target
                    && ExecutionerGunItem.handleServerShoot(shooter, target)) {
                GameUtils.killPlayer(target, true, shooter, GameConstants.DeathReasons.EXECUTE);
            }
            shot.finish();
        }
    }
}
