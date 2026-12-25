// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.original;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.HorseDamageUtil;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.TrueFalseResult;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
public record GunShootPayload(int target) implements CustomPacketPayload {
    public static final Type<GunShootPayload> ID = new Type<>(SRE.id("gunshoot"));
    public static final StreamCodec<FriendlyByteBuf, GunShootPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT,
            GunShootPayload::target, GunShootPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<GunShootPayload> {
        @Override public void receive(@NotNull GunShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            var hooks = BuiltinRoleModuleHooks.get();
            if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return;
            ItemStack mainHandStack = player.getMainHandItem();
            if (!mainHandStack.is(TMMItemTags.GUNS) && !hooks.sheriff(mainHandStack) && !mainHandStack.is(TMMItems.DERRINGER)) return;
            // Both have dedicated use paths. The ordinary revolver packet must not bypass their restrictions.
            if (hooks.fakeRevolver(mainHandStack) || hooks.executioner(mainHandStack)) return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            if (!player.isCreative()) {
                if (game == null || !game.isRunning()) return;
                if (hooks.combatBlocked(player)) {
                    return;
                }
            }
            if (player.getCooldowns().isOnCooldown(mainHandStack.getItem())) return;
            if (hooks.sheriff(mainHandStack)) {
                if (!hooks.loaded(mainHandStack)) { return; }
            }
            boolean isOnceRevolver = hooks.onceRevolver(mainHandStack);
            boolean isGamblerModeStarter = hooks.gamblerModeStarter(mainHandStack);
            if (isGamblerModeStarter && !hooks.allowGamblerModeStarterShot(player, mainHandStack)) {
                return;
            }
            if (isOnceRevolver && mainHandStack.isDamageableItem()
                    && mainHandStack.getDamageValue() >= mainHandStack.getMaxDamage()) {
                return;
            }
            if (mainHandStack.is(TMMItems.DERRINGER) && Boolean.TRUE.equals(mainHandStack.getOrDefault(SREDataComponentTypes.USED, false))) return;
            int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(),
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0));
            var shot = ServerWeaponPipeline.begin(player, mainHandStack, GunKind.REVOLVER,
                    player.serverLevel().getEntity(payload.target()), baseCooldown, 0);
            if (shot == null) return;
            if (hooks.sheriff(mainHandStack) && !player.isCreative() && shot.verdict().consumeAmmoOrDurability()) {
                hooks.consumeRound(mainHandStack);
            }
            if (!shot.verdict().suppressSound()) player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f, 1f + player.getRandom().nextFloat() * .1f - .05f);
            if (mainHandStack.is(TMMItems.DERRINGER) && shot.verdict().consumeAmmoOrDurability()) {
                if (!player.isCreative()) { mainHandStack.set(SREDataComponentTypes.USED, true); }
            }
            Entity hitEntity = shot.verdict().resolvedTarget();
            if (mainHandStack.is(TMMItemTags.GUNS) && hitEntity instanceof ServerPlayer target
                    && target != player && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)
                    && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, target, 30.0D, false)) {
                Item revolver = TMMItems.REVOLVER;
                boolean isDerringer = mainHandStack.is(TMMItems.DERRINGER);
                ResourceLocation deathReason = isDerringer ? GameConstants.DeathReasons.DERRINGER
                        : GameConstants.DeathReasons.REVOLVER;
                boolean backfire = false;
                final var role = game.getRole(player);
                if (role != null) {
                    if (!role.onGunHit(player, target)) {
                        if (isOnceRevolver && !player.isCreative() && shot.verdict().consumeAmmoOrDurability()) {
                            mainHandStack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
                        }
                        return;
                    }
                }
                backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                boolean shouldDropRevolver = game.isInnocent(target) && !player.isCreative()
                        && mainHandStack.is(TMMItemTags.GUNS) && !mainHandStack.is(TMMItems.DERRINGER)
                        && !isGamblerModeStarter;
                var dropresult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                dropresult = io.wifi.starrailexpress.game.ProductionBalance.gunDrop(player, target, dropresult);
                if (isGamblerModeStarter) {
                    shouldDropRevolver = false;
                } else if (dropresult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropresult.equals(TrueFalseResult.TRUE)) { shouldDropRevolver = true; }
                boolean shouldDropBrokenKillerGun = !isGamblerModeStarter && !dropresult.equals(TrueFalseResult.FALSE)
                        && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver || shouldDropBrokenKillerGun) {
                    {
                        Scheduler.schedule(() -> {
                            {
                                boolean flag = false;
                                if (player.getMainHandItem().is(TMMItemTags.GUNS)) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, TMMItems.REVOLVER, 1) >= 1) {
                                    flag = true;
                                } else if (hooks.clearBandit(player)) { flag = true; }
                                if (flag) {
                                    ItemEntity item = shouldDropBrokenKillerGun
                                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                                            : player.drop(revolver.getDefaultInstance(), false, false);
                                    if (item != null) {
                                        if (!shouldDropBrokenKillerGun) { item.setPickUpDelay(10); }
                                        item.setThrower(player);
                                    }
                                    PacketTracker.sendToClient(player, new GunDropPayload());
                                    SREPlayerMoodComponent.KEY.get(player).setMood(0);
                                }
                            }
                        }, 1);
                    }
                }
                if (!backfire) { GameUtils.killPlayer(target, true, player, deathReason); }
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, target);
            } else if (!(hitEntity instanceof io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunTarget)) {
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, null);
                HorseDamageUtil.tryDamageHorse(hitEntity, player, 8.0F, 30.0);
                if (hitEntity != null && !hitEntity.isRemoved()
                        && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, hitEntity, 65.0D, false)) {
                    io.wifi.starrailexpress.event.OnGunHitEntity.EVENT.invoker().onGunHit(player, hitEntity, mainHandStack);
                }
            }
            if (!shot.verdict().suppressSound()) player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS,
                    hitEntity instanceof io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunTarget ? 5f : 2.2f, 1f + player.getRandom().nextFloat() * .1f - .05f);
            if (!shot.verdict().suppressMuzzleFlash()) {
                for (ServerPlayer tracking : PlayerLookup.tracking(player))
                    PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
            }
            if (!player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                int cooldownTicks = shot.cooldown(baseCooldown);
                var cooldowns = player.getCooldowns();
                if (cooldownTicks > 0 && !cooldowns.isOnCooldown(mainHandStack.getItem())) {
                    cooldowns.addCooldown(mainHandStack.getItem(), cooldownTicks);
                }
            }
            shot.finish();
            if (isOnceRevolver && !player.isCreative() && shot.verdict().consumeAmmoOrDurability()) {
                mainHandStack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
        }
    }
}
