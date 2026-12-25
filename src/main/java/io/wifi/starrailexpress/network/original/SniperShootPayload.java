// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.original;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.util.HorseDamageUtil;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.TrueFalseResult;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
public record SniperShootPayload(Action action, int targetOrShooterId, @Nullable BlockPos hitBlockPos)
        implements CustomPacketPayload {
    public static final Type<SniperShootPayload> TYPE = new Type<>(SRE.id("sniper_shoot"));
    public static final StreamCodec<FriendlyByteBuf, SniperShootPayload> STREAM_CODEC = StreamCodec.ofMember(
            SniperShootPayload::write, SniperShootPayload::new);
    public SniperShootPayload(Action action, int targetOrShooterId) { this(action, targetOrShooterId, null); }
    private SniperShootPayload(FriendlyByteBuf buf) {
        this(buf.readEnum(Action.class), buf.readInt(), buf.readBoolean() ? buf.readBlockPos() : null);
    }
    private void write(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeInt(targetOrShooterId);
        buf.writeBoolean(hitBlockPos != null);
        if (hitBlockPos != null) { buf.writeBlockPos(hitBlockPos); }
    }
    public enum Action {
        SHOOT, RELOAD, INSTALL_SCOPE, UNINSTALL_SCOPE
    }
    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<SniperShootPayload> {
        @Override public void receive(@NotNull SniperShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            var hooks = BuiltinRoleModuleHooks.get();
            if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player))
                return;
            ItemStack mainHandStack = player.getMainHandItem();
            if (!mainHandStack.is(TMMItems.SNIPER_RIFLE))
                return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            if (!player.isCreative()) {
                if (game == null || !game.isRunning())
                    return;
                if (hooks.combatBlocked(player)) {
                    return;
                }
            }
            if (payload.action() != Action.SHOOT && !WeaponUsePredicates.ALLOW_WEAPON_USE.invoker().allow(player, mainHandStack)) return;
            switch (payload.action()) {
                case SHOOT -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.getAmmoCount(mainHandStack) <= 0)
                        return;
                    int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 0);
                    var shot = ServerWeaponPipeline.begin(player, mainHandStack, GunKind.SNIPER,
                            player.serverLevel().getEntity(payload.targetOrShooterId()), baseCooldown, 0);
                    if (shot == null) return;
                    int cooldownTicks = shot.cooldown(baseCooldown);
                    if (!player.isCreative() && cooldownTicks > 0) {
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), cooldownTicks);
                    }
                    if (shot.verdict().consumeAmmoOrDurability()) SniperRifleItem.consumeAmmo(mainHandStack);
                    player.inventoryMenu.broadcastChanges();
                    if (!shot.verdict().suppressSound()) player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, SoundSource.PLAYERS, 3.5f,
                            1f + player.getRandom().nextFloat() * .1f - .05f);
                    if (!shot.verdict().suppressMuzzleFlash()) for (ServerPlayer tracking : PlayerLookup.tracking(player))
                        PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
                    if (payload.hitBlockPos() != null && player.serverLevel() != null
                            && player.serverLevel().isLoaded(payload.hitBlockPos())
                            && payload.hitBlockPos().distToCenterSqr(player.position()) <= 210.0 * 210.0
                            && hooks.trainingTarget(player.serverLevel(), payload.hitBlockPos())) {
                        BlockHitResult targetLos = player.level().clip(new ClipContext(
                                player.getEyePosition(), Vec3.atCenterOf(payload.hitBlockPos()),
                                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
                        if (targetLos.getType() == HitResult.Type.MISS
                                || targetLos.getBlockPos().equals(payload.hitBlockPos())) {
                            hooks.hitTrainingTarget(player.serverLevel(), payload.hitBlockPos());
                        }
                    }
                    Entity hitEntity = shot.verdict().resolvedTarget();
                    if (hitEntity instanceof Player target && target != player
                            && target.level() == player.level()
                            && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)
                            && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, target, 200.0D, true)) {
                        final var role = game != null ? game.getRole(player) : null;
                        if (role != null) {
                            if (!role.onGunHit(player, target)) { shot.finish(); return; }
                        }
                        double distance = player.distanceTo(target);
                        boolean longRangeKill = distance >= 50.0;
                        if (longRangeKill) {
                            var bartenderComponent = io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY.get(target);
                            if (bartenderComponent != null && bartenderComponent.getArmor() > 0) {
                                bartenderComponent.armor = 0;
                                bartenderComponent.sync();
                                io.wifi.starrailexpress.event.OnShieldBroken.EVENT.invoker().onShieldBroken(target, player);
                            }
                        }
                        boolean backfire = false;
                        backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                        boolean shouldDropRevolver = game != null && game.isInnocent(target) && !player.isCreative()
                                && mainHandStack.is(TMMItems.SNIPER_RIFLE);
                        var dropresult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                        if (dropresult.equals(TrueFalseResult.FALSE)) {
                            shouldDropRevolver = false;
                        } else if (dropresult.equals(TrueFalseResult.TRUE)) { shouldDropRevolver = true; }
                        if (backfire) {
                            GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.SNIPER_RIFLE_BACKFIRE);
                        } else if (shouldDropRevolver) {
                            Scheduler.schedule(() -> {
                                {
                                    boolean flag = false;
                                    if (player.getMainHandItem().is(TMMItems.SNIPER_RIFLE)) {
                                        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                        flag = true;
                                    } else if (SREItemUtils.clearItem(player, TMMItems.SNIPER_RIFLE, 1) >= 1) { flag = true; }
                                    if (flag) {
                                        ItemEntity item = player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
                                        if (item != null) {
                                             {
                                                item.setPickUpDelay(10);
                                            }
                                            item.setThrower(player);
                                        }
                                        PacketTracker.sendToClient(player, new GunDropPayload());
                                        SREPlayerMoodComponent.KEY.get(player).setMood(0);
                                    }
                                }
                            }, 1);
                        }
                        if (!backfire) { GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.SNIPER_RIFLE); }
                    } else if (hitEntity != null && !hitEntity.isRemoved()
                            && WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, hitEntity, 200.0D, true)) {
                        HorseDamageUtil.tryDamageHorse(hitEntity, player, 20.0F, 200.0);
                        io.wifi.starrailexpress.event.OnGunHitEntity.EVENT.invoker().onGunHit(player, hitEntity, mainHandStack);
                    }
                    shot.finish();
                }
                case RELOAD -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.getAmmoCount(mainHandStack) >= SniperRifleItem.MAX_AMMO)
                        return;
                    boolean hasBullet = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(TMMItems.MAGNUM_BULLET)) {
                            hasBullet = true;
                            invStack.shrink(1);
                            break;
                        }
                    }
                    if (!hasBullet)
                        return;
                    int currentAmmo = SniperRifleItem.getAmmoCount(mainHandStack);
                    SniperRifleItem.setAmmoCount(mainHandStack, currentAmmo + 1);
                    player.inventoryMenu.broadcastChanges();
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SNIPER_RIFLE_RELOAD, SoundSource.PLAYERS, 0.5f, 1f);
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), SniperRifleItem.RELOAD_COOLDOWN_TICKS);
                }
                case INSTALL_SCOPE -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.hasScopeAttached(mainHandStack))
                        return;
                    boolean hasScope = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(TMMItems.SCOPE)) {
                            hasScope = true;
                            invStack.shrink(1);
                            break;
                        }
                    }
                    if (!hasScope)
                        return;
                    SniperRifleItem.setScopeAttached(mainHandStack, true);
                    PacketTracker.sendToClient(player, new SniperScopeStateS2CPayload(true));
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SCOPE_ATTACH, SoundSource.PLAYERS, 0.5f, 1f);
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                }
                case UNINSTALL_SCOPE -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (!SniperRifleItem.hasScopeAttached(mainHandStack))
                        return;
                    SniperRifleItem.setScopeAttached(mainHandStack, false);
                    PacketTracker.sendToClient(player, new SniperScopeStateS2CPayload(false));
                    ItemStack detachedScope = TMMItems.SCOPE.getDefaultInstance();
                    if (!player.getInventory().add(detachedScope)) {
                        player.drop(detachedScope, false);
                    }
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SCOPE_DETACH, SoundSource.PLAYERS, 0.5f, 1f);
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                }
            }
        }
    }
}
