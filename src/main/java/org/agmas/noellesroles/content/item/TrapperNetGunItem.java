// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.TrapperNetEntity;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.List;
public class TrapperNetGunItem extends Item {
    public TrapperNetGunItem(Properties properties) { super(properties); }
    @Override public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user,
                                                           @NotNull InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(user)) {
            return InteractionResultHolder.pass(itemStack);
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(world);
        if (!user.isCreative()) {
            if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(user, ModRoles.TRAPPER)
                    || user.hasEffect(ModEffects.SAFE_TIME)
                    || user.hasEffect(ModEffects.USED_BANED)
                    || user.hasEffect(ModEffects.SKILL_BANED)
                    || (user.hasEffect(ModEffects.TIME_STOP)
                            && !TimeStopEffect.canMovePlayers.contains(user.getUUID()))) {
                return InteractionResultHolder.pass(itemStack);
            }
        }
        TrapperPlayerComponent comp = TrapperPlayerComponent.KEY.getNullable(user);
        if (!user.isCreative() && comp != null && comp.netGunCooldownTicks > 0) {
            if (!world.isClientSide()) {
                user.displayClientMessage(Component.translatable("message.noellesroles.trapper.on_cooldown",
                                        Math.max(1, (comp.netGunCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(itemStack);
        }
        if (world.isClientSide() || !(user instanceof ServerPlayer sp) || !(world instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.sidedSuccess(itemStack, world.isClientSide());
        }
        TrapperNetEntity net = new TrapperNetEntity(ModEntities.TRAPPER_NET, serverLevel);
        net.setOwner(sp);
        Vec3 eye = sp.getEyePosition();
        net.setPos(eye.x, eye.y - 0.2, eye.z);
        net.shootFromRotation(sp, sp.getXRot(), sp.getYRot(), 0.0f, 1.3f, 0.5f);
        serverLevel.addFreshEntity(net);
        serverLevel.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.2f, 0.7f);
        serverLevel.playSound(null, sp.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 0.7f);
        serverLevel.sendParticles(ParticleTypes.CLOUD, eye.x, eye.y, eye.z, 14, 0.2, 0.2, 0.2, 0.24);
        RandomSource random = sp.getRandom();
        float pitchRecoil = -6.0f - random.nextFloat() * 3.0f;
        float yawRecoil = (random.nextFloat() - 0.5f) * 5.0f;
        sp.turn(yawRecoil, pitchRecoil);
        Vec3 lookVec = sp.getLookAngle();
        double force = 1.8;
        sp.setDeltaMovement(sp.getDeltaMovement().add(lookVec.scale(-force)));
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
        if (!sp.isCreative() && comp != null) {
            comp.netGunCooldownTicks = TrapperPlayerComponent.NET_GUN_COOLDOWN_TICKS;
            comp.sync();
        }
        sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.net_fired")
                        .withStyle(ChatFormatting.GREEN), true);
        return InteractionResultHolder.sidedSuccess(itemStack, false);
    }
    @Override public void appendHoverText(@NotNull ItemStack stack, TooltipContext context,
            @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.trapper_net_gun.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
