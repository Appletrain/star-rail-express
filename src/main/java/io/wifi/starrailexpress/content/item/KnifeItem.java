// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.MeleeActionKind;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.NotNull;
public class KnifeItem extends SkinableItem implements TrainWeapon {
    public KnifeItem(Properties settings) { super(settings); }
    public static final ResourceLocation ITEM_ID = SRE.TMMId("knife");
    @Override public InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        if (!world.isClientSide) {
            boolean durabilityKnife = KillerKnifeDurability.isDurabilityModeEnabled(user.level())
                    && KillerKnifeDurability.isMarkedKnife(itemStack);
            if (durabilityKnife && KillerKnifeDurability.isDepleted(itemStack)) {
                user.displayClientMessage(
                        Component.translatable("message.sre.knife.depleted").withStyle(ChatFormatting.DARK_RED), true);
                return InteractionResultHolder.fail(itemStack);
            }
        } else {
            if (itemStack.getMaxDamage() > 0 && itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
                return InteractionResultHolder.fail(itemStack);
            }
        }
        if (user instanceof net.minecraft.server.level.ServerPlayer player
                && ServerWeaponPipeline.melee(player, hand, MeleeActionKind.KNIFE_CHARGE_START, null, 0) == null) {
            return InteractionResultHolder.fail(itemStack);
        }
        if (WeaponUsePredicates.PLAY_KNIFE_PREPARE.invoker().allow(user, itemStack)) {
            user.playSound(TMMSounds.ITEM_KNIFE_PREPARE, 1.0f, 1.0f);
        }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(itemStack);
    }
    @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (user.isSpectator()) { return; }
        int chargeTicks = user.hasEffect(org.agmas.noellesroles.init.ModEffects.TWO_DIMENSIONAL_CAMERA) ? 4 : 8;
        if (user instanceof Player p) {
            var chargeable = io.wifi.starrailexpress.api.ChargeableItemRegistry.getChargeable(stack.getItem());
            if (chargeable != null) {
                int maxCharge = chargeable.getMaxChargeTime(stack, p);
                if (maxCharge > 0) {
                    chargeTicks = maxCharge;
                }
            }
        }
        if (remainingUseTicks >= this.getUseDuration(stack, user) - chargeTicks || !(user instanceof Player attacker)
                || !world.isClientSide)
            return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        final var role = game.getRole(attacker);
        if (role != null) {
            if (!role.onUseKnife(attacker)) { return; }
        }
        HitResult collision = getKnifeTarget(attacker);
        if (collision instanceof EntityHitResult entityHitResult) {
            Entity target = entityHitResult.getEntity();
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(user.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
            ClientPlayNetworking.send(new KnifeStabPayload(target.getId()));
            CrosshairaddonsCompat.onAttack(target);
        }
    }
    public static HitResult getKnifeTarget(Player user) {
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(user, entity ->
                entity instanceof Player player && GameUtils.isPlayerAliveAndSurvival(player), 4f);
        if (!(hit instanceof EntityHitResult)) {
            var body = ProjectileUtil.getHitResultOnViewVector(user, entity ->
                    entity instanceof org.agmas.noellesroles.content.entity.PuppeteerBodyEntity && !entity.isRemoved(), 4f);
            if (body instanceof EntityHitResult) hit = body;
        }
        return WeaponRaycastUtils.includeExtraTargets(user, hit, 4, false);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.SPEAR; }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 110; }
    @Override public String getItemSkinType() { return "knife"; }
}
