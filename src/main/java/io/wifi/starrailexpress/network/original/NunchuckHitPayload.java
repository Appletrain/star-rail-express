// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.api.RoundRules;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerNunchuckComponent;
import io.wifi.starrailexpress.content.item.NunchuckItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
public record NunchuckHitPayload(int targetId, int direction) implements CustomPacketPayload {
    public static final int MOVE_COOLDOWN_TICKS = 7 * 20;
    public static final int COMBO_COOLDOWN_TICKS = 5 * 20;
    public static final int KILL_COOLDOWN_TICKS = 5 * 20;
    public static final Type<NunchuckHitPayload> ID = new Type<>(SRE.id("nunchuck_hit"));
    public static final StreamCodec<FriendlyByteBuf, NunchuckHitPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT,
            NunchuckHitPayload::targetId, ByteBufCodecs.INT, NunchuckHitPayload::direction, NunchuckHitPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static void onHurt(ServerPlayer attacker, Player target, int direction_) {
        if (!RoundRules.active().allowNunchuck(target)) return;
        if (direction_ < 0 || direction_ > 3) { return; }
        if (!io.wifi.starrailexpress.network.ServerPacketPreconditions.canCombatAction(attacker, true, true)) return;
        if (attacker.getCooldowns().isOnCooldown(TMMItems.NUNCHUCK)) { return; }
        if (!attacker.getMainHandItem().is(TMMItems.NUNCHUCK) && !attacker.getOffhandItem().is(TMMItems.NUNCHUCK)) { return; }
        if (target == null || target == attacker) { return; }
        double distance = attacker.distanceTo(target);
        if (distance > NunchuckItem.ATTACK_RANGE || !attacker.hasLineOfSight(target)) { return; }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(attacker.level());
        final var role = game.getRole(attacker);
        if (role != null && !role.onGunHit(attacker, target)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) { return; }
        SREPlayerNunchuckComponent attackerComponent = SREPlayerNunchuckComponent.KEY.get(attacker);
        SREPlayerNunchuckComponent.AttackRecord attackRecord = attackerComponent.getAttackRecord();
        if (attackerComponent.isMoveOnCooldown(direction_, MOVE_COOLDOWN_TICKS)) { return; }
        boolean shouldApplyCooldown = false;
        int cooldownTicks = 0;
        if (attackRecord != null) {
            if (attackRecord.attackCount >= 2) {
                shouldApplyCooldown = true;
                cooldownTicks = COMBO_COOLDOWN_TICKS;
                attackerComponent.resetAttackRecord();
            } else { attackerComponent.incrementAttackCount(); }
        } else { attackerComponent.recordAttack(); }
        attackerComponent.recordMoveUse(direction_);
        attacker.level().playSound(null, attacker.getX(), attacker.getEyeY(), attacker.getZ(),
                TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 1.0f, 1.0f);
        Vec3 knockbackDir = NunchuckItem.getKnockbackDirection(attacker, direction_);
        double knockbackStrength = (direction_ == 2) ? 1.5 : 0.5;
        target.setDeltaMovement(knockbackDir.scale(knockbackStrength));
        target.hurtMarked = true;
        target.hurt(attacker.level().damageSources().playerAttack(attacker), 1.0f);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
        boolean targetNearBlock = NunchuckItem.hitsWall(target, knockbackDir);
        SREPlayerNunchuckComponent targetComponent = SREPlayerNunchuckComponent.KEY.get(target);
        SREPlayerNunchuckComponent.HitRecord record = targetComponent.getHitRecord(attacker.getUUID());
        if (!targetNearBlock && record == null) {
            targetComponent.recordHit(attacker.getUUID(), direction_, false);
        } else if (!targetNearBlock && record.hitCount < 2) {
            targetComponent.incrementHitCount(attacker.getUUID());
        } else {
            GameUtils.killPlayer(target, true, attacker, GameConstants.DeathReasons.NUNCHUCK);
            targetComponent.clearHitRecord(attacker.getUUID());
            if (!attacker.isCreative()) { attacker.getCooldowns().addCooldown(TMMItems.NUNCHUCK, KILL_COOLDOWN_TICKS); }
            return;
        }
        if (!attacker.isCreative() && shouldApplyCooldown) {
            attacker.getCooldowns().addCooldown(TMMItems.NUNCHUCK, cooldownTicks);
        }
    }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<NunchuckHitPayload> {
        @Override public void receive(@NotNull NunchuckHitPayload payload, ServerPlayNetworking.@NotNull Context context) {
            var target = context.player().serverLevel().getEntity(payload.targetId());
            if (target instanceof Player targetP) { onHurt(context.player(), targetP, payload.direction); }
        }
    }
}
