// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.init.HSRConstants;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public class ToxinItem extends Item {
    private static final double RANGE = 15.0D;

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

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        int charge = getUseDuration(stack, user) - remainingUseTicks;
        if (!(user instanceof ServerPlayer shooter) || charge <= 6 || !shooter.isAlive() || shooter.isRemoved()
                || !ServerPacketPreconditions.canCombatAction(shooter, true)
                || !WeaponUsePredicates.ALLOW_WEAPON_USE.invoker().allow(shooter, stack)
                || shooter.getCooldowns().isOnCooldown(this) || ToxinDurability.isDepleted(stack)
                || stack.isEmpty() || shooter.getItemInHand(shooter.getUsedItemHand()) != stack) return;

        if (WeaponRaycastUtils.tracePlayers(shooter, RANGE) instanceof EntityHitResult hit
                && hit.getEntity() instanceof Player target && !target.hasEffect(ModEffects.SAFE_TIME)) {
            poison(shooter, target, stack);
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

    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
}
