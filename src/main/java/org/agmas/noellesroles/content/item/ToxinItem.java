// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import org.agmas.noellesroles.init.ModEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.HSRConstants;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public class ToxinItem extends Item {
    public ToxinItem(Item.Properties settings) { super(settings); }
    public InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        if (!world.isClientSide) {
            if (ToxinDurability.isDepleted(itemStack)) {
                user.displayClientMessage(
                        Component.translatable("message.noellesroles.toxin.depleted").withStyle(ChatFormatting.DARK_RED), true);
                return InteractionResultHolder.fail(itemStack);
            }
        } else if (itemStack.isDamageableItem() && itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
            return InteractionResultHolder.fail(itemStack);
        }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(itemStack);
    }
    private static final int FLIGHT_TICKS = 20;

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        int charge = getUseDuration(stack, user) - remainingUseTicks;
        if (!(user instanceof ServerPlayer shooter) || charge <= 6 || !canFire(shooter)
                || shooter.getCooldowns().isOnCooldown(this) || ToxinDurability.isDepleted(stack)) return;

        var dart = new Dart(shooter, stack);
        dart.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(), 0,
                2.0F * Math.min(charge / 10.0F, 1.0F), 0);
        // One dart in flight at a time. Only a successful hit starts the full cooldown.
        if (world.addFreshEntity(dart) && !shooter.isCreative()) {
            shooter.getCooldowns().addCooldown(this, FLIGHT_TICKS);
        }
    }

    private static boolean canFire(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && GameUtils.isPlayerAliveAndSurvival(player)
                && SREGameWorldComponent.KEY.get(player.level()).isRunning() && !player.hasEffect(ModEffects.SAFE_TIME);
    }

    // Use vanilla thrown-item tracking. Hits never invoke snowball damage or knockback.
    private static final class Dart extends Snowball {
        private final ItemStack weapon;

        Dart(ServerPlayer shooter, ItemStack weapon) {
            super(shooter.level(), shooter);
            this.weapon = weapon;
            setItem(weapon.copyWithCount(1));
        }

        @Override public boolean shouldBeSaved() { return false; }

        @Override public void tick() {
            if (tickCount >= FLIGHT_TICKS || !(getOwner() instanceof ServerPlayer shooter)
                    || shooter.level() != level() || !canFire(shooter)) {
                discard();
                return;
            }
            super.tick();
        }

        @Override protected boolean canHitEntity(Entity entity) {
            return entity instanceof Player player && player != getOwner()
                    && GameUtils.isPlayerAliveAndSurvival(player) && super.canHitEntity(entity);
        }

        @Override protected void onHit(HitResult hit) {
            if (hit instanceof EntityHitResult collision && collision.getEntity() instanceof Player target
                    && !target.hasEffect(ModEffects.SAFE_TIME) && getOwner() instanceof ServerPlayer shooter
                    && !weapon.isEmpty() && !ToxinDurability.isDepleted(weapon)
                    && (shooter.getOffhandItem() == weapon || shooter.getInventory().items.stream().anyMatch(i -> i == weapon))) {
                poison(shooter, target, weapon);
            }
            discard();
        }
    }

    private static void poison(ServerPlayer shooter, Player target, ItemStack stack) {
        SREPlayerPoisonComponent.KEY.get(target).setPoisonTicks(HSRConstants.toxinPoisonTime, shooter.getUUID());
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                NRSounds.SYRINGE_STAB, SoundSource.PLAYERS, 0.15F, 1.0F);
        if (ToxinDurability.consumeOne(stack)) {
            shooter.displayClientMessage(Component.translatable("message.noellesroles.toxin.depleted")
                    .withStyle(ChatFormatting.DARK_RED), true);
        }
        if (shooter.isCreative()) return;
        var game = SREGameWorldComponent.KEY.get(shooter.level());
        for (var other : shooter.serverLevel().players()) {
            if (other.distanceToSqr(shooter) <= 100 && game.isRole(other, ModRoles.DOCTOR)) {
                other.displayClientMessage(Component.translatable("message.noellesroles.doctor.someone_toxin")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
        }
        shooter.getCooldowns().addCooldown(ModItems.TOXIN, ModItems.ITEM_COOLDOWNS.get(ModItems.TOXIN));
    }

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
}
