// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.HallucinationAreaManager;
import org.jetbrains.annotations.NotNull;
import java.util.List;
public class HallucinationBottleItem extends Item {
    private static final double HALLUCINATION_RADIUS = 20.0;
    private static final int HALLUCINATION_DURATION_TICKS = 60;
    private static final int TRIGGER_INTERVAL_TICKS = 20;
    public HallucinationBottleItem(Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS,
                1.0F, 0.8F + (world.random.nextFloat() - 0.5f) / 5f);
        if (!world.isClientSide && world instanceof ServerLevel serverWorld) {
            Vec3 center = user.position();
            spawnInitialSmokeParticles(serverWorld, center);
            HallucinationAreaManager.createHallucinationArea(serverWorld, center, HALLUCINATION_RADIUS,
                HALLUCINATION_DURATION_TICKS, TRIGGER_INTERVAL_TICKS, user
            );
            applyInitialHallucinationEffect(serverWorld, user, center);
        }
        user.awardStat(Stats.ITEM_USED.get(this));
        if (itemStack.isDamageableItem()) {
            itemStack.hurtAndBreak(1, user, hand == InteractionHand.MAIN_HAND
                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                    : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        }
        return InteractionResultHolder.sidedSuccess(itemStack, world.isClientSide());
    }
    private void spawnInitialSmokeParticles(ServerLevel world, Vec3 center) {
        for (int i = 0; i < 100; i++) {
            double offsetX = (world.random.nextDouble() - 0.5) * HALLUCINATION_RADIUS * 2;
            double offsetY = world.random.nextDouble() * 4;
            double offsetZ = (world.random.nextDouble() - 0.5) * HALLUCINATION_RADIUS * 2;
            world.sendParticles(ParticleTypes.DRAGON_BREATH, center.x + offsetX, center.y + offsetY, center.z + offsetZ,
                    2, 0.15, 0.15, 0.15, 0.02);
            if (i % 2 == 0) {
                world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, center.x + offsetX, center.y + offsetY, center.z + offsetZ,
                        2, 0.2, 0.2, 0.2, 0.04);
            }
            if (i % 4 == 0) {
                world.sendParticles(ParticleTypes.WITCH, center.x + offsetX, center.y + offsetY, center.z + offsetZ,
                        1, 0.1, 0.1, 0.1, 0.03);
            }
        }
    }
    private void applyInitialHallucinationEffect(ServerLevel world, Player user, Vec3 center) {
        AABB area = new AABB(center.x - HALLUCINATION_RADIUS, center.y - 5, center.z - HALLUCINATION_RADIUS,
                center.x + HALLUCINATION_RADIUS, center.y + 10, center.z + HALLUCINATION_RADIUS
        );
        List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area,
                player -> GameUtils.isPlayerAliveAndSurvival(player) && player != user
        );
        for (ServerPlayer player : players) {
            double distance = player.position().distanceTo(center);
            if (distance <= HALLUCINATION_RADIUS) {
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, HALLUCINATION_DURATION_TICKS));
                HallucinationAreaManager.applyHallucinationToPlayer(player);
            }
        }
    }
}
