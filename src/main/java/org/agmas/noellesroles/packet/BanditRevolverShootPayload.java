// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunDropPayload;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public record BanditRevolverShootPayload(int target) implements CustomPacketPayload {
    public static final Type<BanditRevolverShootPayload> ID = new Type<>(Noellesroles.id("banditgunshoot"));;
    public static final StreamCodec<FriendlyByteBuf, BanditRevolverShootPayload> CODEC;
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    static {
        CODEC = StreamCodec.composite(ByteBufCodecs.INT, BanditRevolverShootPayload::target, BanditRevolverShootPayload::new);
    }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<BanditRevolverShootPayload> {
        @Override
        public void receive(@NotNull BanditRevolverShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            final var player = context.player();
            extracted(player, player.serverLevel().getEntity(payload.target()));
        }
    }
    public static void extracted(ServerPlayer player, Entity var6) {
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return;
        ItemStack mainHandStack = player.getMainHandItem();
        if (mainHandStack.is(ModItems.BANDIT_REVOLVER)) {
            SREGameWorldComponent game = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
            if (!player.isCreative()) {
                if (game == null || !game.isRunning()) return;
                if (player.hasEffect(ModEffects.SAFE_TIME)
                        || player.hasEffect(ModEffects.USED_BANED)
                        || (player.hasEffect(ModEffects.TIME_STOP)
                            && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
                    return;
                }
            }
            if (!player.getCooldowns().isOnCooldown(mainHandStack.getItem())) {
                int baseCooldown = ShootingFrenzyPlayerComponent.isInFrenzy(player) ? 100 : GameConstants.getRevolverDefaultTicks();
                var shot = ServerWeaponPipeline.begin(player, mainHandStack, GunKind.BANDIT, var6, baseCooldown, 0);
                if (shot == null) return;
                var6 = shot.verdict().resolvedTarget();
                if (!shot.verdict().suppressSound()) player.level().playSound((Player) null, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5F,
                        1.0F + player.getRandom().nextFloat() * 0.1F - 0.05F);
                if (var6 instanceof Player) {
                    Player target = (Player) var6;
                    if (target != player && target.level() == player.level()
                            && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)
                            && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, target, 30.0D, false)) {
                        final var shooterRole = game != null ? game.getRole(player) : null;
                        if (shooterRole != null && !shooterRole.onGunHit(player, target)) return;
                        boolean backfire = false;
                        boolean shouldDrop = false;
                        if (game != null && game.isInnocent(target) && !player.isCreative()) {
                            if (game.isRole(player, ModRoles.BANDIT)) {
                                shouldDrop = player.getRandom().nextInt(100) < 80;
                            } else {
                                if (ShootingFrenzyPlayerComponent.isInFrenzy(player)) {
                                    shouldDrop = false;
                                } else { shouldDrop = player.getRandom().nextFloat() <= 0.2F; }
                            }
                        }
                        boolean shouldDropBrokenKillerGun = game != null
                                && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                        if (shouldDrop || shouldDropBrokenKillerGun) {
                            {
                                if (player.getMainHandItem().is(TMMItemTags.GUNS)) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                    ItemEntity item = shouldDropBrokenKillerGun
                                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                                            : player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
                                    if (item != null) {
                                        if (!shouldDropBrokenKillerGun) { item.setPickUpDelay(10); }
                                        item.setThrower(player);
                                    }
                                    ServerPlayNetworking.send(player, new GunDropPayload());
                                }
                            }
                        }
                        if (!backfire) { GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.REVOLVER); }
                    }
                } else if (var6 != null && !var6.isRemoved()
                        && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, var6, 65.0D, false)) {
                    io.wifi.starrailexpress.event.OnGunHitEntity.EVENT.invoker().onGunHit(player, var6, mainHandStack);
                }
                if (!shot.verdict().suppressSound()) player.level().playSound((Player) null, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 2.2F,
                        1.0F + player.getRandom().nextFloat() * 0.1F - 0.05F);
                int cooldownTicks = shot.cooldown(baseCooldown);
                if (!player.isCreative() && cooldownTicks > 0) {
                    player.getCooldowns().addCooldown(ModItems.BANDIT_REVOLVER, cooldownTicks);
                }
                if (!shot.verdict().suppressMuzzleFlash()) {
                    for (ServerPlayer tracking : PlayerLookup.tracking(player)) {
                        ServerPlayNetworking.send(tracking, new ShootMuzzleS2CPayload(player.getId()));
                    }
                    ServerPlayNetworking.send(player, new ShootMuzzleS2CPayload(player.getId()));
                }
                shot.finish();
            }
        }
    }
}
