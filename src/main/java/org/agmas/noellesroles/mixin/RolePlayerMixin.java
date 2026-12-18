// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.mortuusars.exposure.world.item.PhotographFrameItem;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerFrameEvents;
import org.agmas.noellesroles.game.roles.killer.dio.DIOPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class RolePlayerMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void noellesroles$handleFakeBatAttack(Entity target, CallbackInfo ci) {
        Player player = (Player) (Object) this;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        var magicianRole = TMMRoles.ROLES.get(ModRoles.MAGICIAN_ID);
        if (magicianRole != null && gameWorld.isRole(player, magicianRole) && player.getMainHandItem().is(ModItems.FAKE_BAT) &&
                target instanceof Player) {
            if (player.getCooldowns().isOnCooldown(ModItems.FAKE_BAT)) {
                ci.cancel();
                return;
            }
            player.getCooldowns().addCooldown(ModItems.FAKE_BAT, 20);
            Player targetPlayer = (Player) target;
            double knockbackStrength = 0.3;
            double dx = targetPlayer.getX() - player.getX();
            double dy = targetPlayer.getY() - player.getY();
            double dz = targetPlayer.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 0) {
                dx /= distance;
                dy /= distance;
                dz /= distance;
                targetPlayer.setDeltaMovement(targetPlayer.getDeltaMovement().x() + dx * knockbackStrength,
                        targetPlayer.getDeltaMovement().y() + dy * knockbackStrength + 0.2,
                        targetPlayer.getDeltaMovement().z() + dz * knockbackStrength
                );
                targetPlayer.hurtMarked = true;
            }
            ci.cancel();
        }
    }

    @Inject(
            method = {"eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;"},
            at = {@At(value = "INVOKE",
                    target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V",
                    shift = At.Shift.AFTER
            )}
    )
    private void onVegetarianEat(Level level, ItemStack stack, FoodProperties foodProperties, CallbackInfoReturnable<ItemStack> cir) {
        if (level.isClientSide) return;
        Player player = (Player) (Object) this;
        if (!(player instanceof ServerPlayer)) return;
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        if (!modifiers.isModifier(player.getUUID(), TraitorAndModifiers.VEGETARIAN)) return;
        if (TraitorAndModifiers.isMeat(stack)) {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 5, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, false, false));
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("modifier.noellesroles.vegetarian.meat_effect"), true);
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, 0, false, false, false));
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("modifier.noellesroles.vegetarian.plant_effect"), true);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void noellesroles$checkRiptideCollision(CallbackInfo ci) {
        if (SRE.isLobby)
            return;
        Player player = (Player) (Object) this;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        ServerLevel serverLevel = serverPlayer.serverLevel();
        var role = SREGameWorldComponent.KEY.get(serverLevel).getRole(player.getUUID());
        boolean canTridentKill = role != null && role.canKillWithTrident();
        boolean isSeaKing = SREGameWorldComponent.KEY.get(serverLevel).isRole(player.getUUID(), ModRoles.SEA_KING);
        boolean isWaterGhost = SREGameWorldComponent.KEY.get(serverLevel).isRole(player.getUUID(), ModRoles.WATER_GHOST);
        boolean isUsingRiptide = player.isAutoSpinAttack();
        if (isSeaKing && (player.isInWater() || player.isUnderWater())) {
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 40, 0, true, false, true));
        }
        ItemStack feetItem = player.getItemBySlot(EquipmentSlot.FEET);
        if (feetItem.is(ModItems.DIVING_BOOTS)) {
            boolean hasDepthStrider = false;
            for (java.util.Map.Entry<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>, Integer> entry : feetItem
                    .getEnchantments().entrySet()) {
                String enchantmentId = entry.getKey().unwrapKey().map(key -> key.location().toString()).orElse("");
                if (enchantmentId.contains("minecraft:depth_strider")) {
                    hasDepthStrider = true;
                    if (entry.getValue() != 3) {
                        feetItem.remove(DataComponents.ENCHANTMENTS);
                        hasDepthStrider = false;
                    }
                    break;
                }
            }
            if (!hasDepthStrider) {
                feetItem.enchant(serverLevel.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                        .filter(holder -> {
                            return holder.is((Enchantments.DEPTH_STRIDER));
                        }).findFirst().get(), 3);
            }
        }
        if (!canTridentKill)
            return;
        ItemStack mainHandItem = player.getMainHandItem();
        if (!mainHandItem.is(Items.TRIDENT))
            return;
        if (isSeaKing) {
            boolean hasLoyalty = false;
            for (java.util.Map.Entry<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>, Integer> entry : mainHandItem
                    .getEnchantments().entrySet()) {
                String enchantmentId = entry.getKey().unwrapKey().map(key -> key.location().toString()).orElse("");
                if (enchantmentId.contains("minecraft:loyalty")) {
                    hasLoyalty = true;
                    break;
                }
            }
            if (!hasLoyalty) {
                mainHandItem.enchant(serverLevel.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                        .filter(holder -> {
                            return holder.is((Enchantments.LOYALTY));
                        }).findFirst().get(), 3);
            }
        } else if (isWaterGhost) {
            boolean hasRiptide = false;
            for (java.util.Map.Entry<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>, Integer> entry : mainHandItem
                    .getEnchantments().entrySet()) {
                String enchantmentId = entry.getKey().unwrapKey().map(key -> key.location().toString()).orElse("");
                if (enchantmentId.contains("minecraft:riptide")) {
                    hasRiptide = true;
                    if (entry.getValue() != 2) {
                        EnchantmentHelper.updateEnchantments(mainHandItem,
                                mutable -> mutable.removeIf(holder -> holder.is(Enchantments.RIPTIDE)));
                        hasRiptide = false;
                    }
                    break;
                }
            }
            if (!hasRiptide) {
                mainHandItem.enchant(serverLevel.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                        .filter(holder -> {
                            return holder.is((Enchantments.RIPTIDE));
                        }).findFirst().get(), 2);
            }
        }
        boolean hasRiptide = false;
        for (java.util.Map.Entry<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>, Integer> entry : mainHandItem
                .getEnchantments().entrySet()) {
            String enchantmentId = entry.getKey().unwrapKey().map(key -> key.location().toString()).orElse("");
            if (enchantmentId.contains("minecraft:riptide")) {
                hasRiptide = true;
                break;
            }
        }
        if (!hasRiptide)
            return;
        boolean isInWaterOrRain = player.isInWaterOrRain();
        if (!isInWaterOrRain)
            return;
        if (!isUsingRiptide)
            return;
        double inflateAmount = isWaterGhost ? 1.0 : 1.5;
        AABB hitBox = player.getBoundingBox().inflate(inflateAmount);
        List<ServerPlayer> nearbyPlayers = serverLevel.getEntitiesOfClass(ServerPlayer.class, hitBox);
        for (ServerPlayer target : nearbyPlayers) {
            if (target != player && !target.isSpectator() && !target.isCreative()) {
                double distance = player.position().distanceTo(target.position());
                double riptideRange = isWaterGhost ? 2.0 : 2.5;
                if (distance < riptideRange && GameUtils.isPlayerAliveAndSurvival(target) && player.hasLineOfSight(target)) {
                    GameUtils.killPlayer(target, true, serverPlayer, SRE.id("trident"));
                    if (isWaterGhost) { player.getCooldowns().addCooldown(Items.TRIDENT, 20 * 30); }
                }
            }
        }
    }

    @Inject(at = @At("HEAD"), method = "die", cancellable = true)
    public void onDeath(DamageSource damageSource, CallbackInfo ci) {
        final var player = (Player) (Object) this;
        if (GameUtils.isPlayerAliveAndSurvival(player)) {
            final var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent != null) {
                if (gameWorldComponent.isRunning()) {
                    ci.cancel();
                    player.setHealth(20.0F);
                    Player killerPlayer = player.getLastAttacker() instanceof Player kp ? kp : null;
                    if (killerPlayer != null && killerPlayer != player
                            && player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                        if (killerPlayer.hasEffect(org.agmas.noellesroles.init.ModEffects.SAFE_TIME)
                                || gameWorldComponent.getModeRuntime().isInOpeningSafeTime(sl)) {
                            return;
                        }
                    }
                    GameUtils.killPlayer(player, false, killerPlayer, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                }
            }
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void noellesroles$hunterBowPowerEnchant(CallbackInfo ci) {
        if (SRE.isLobby) return;
        Player player = (Player) (Object) this;
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        ServerLevel serverLevel = serverPlayer.serverLevel();
        if (!SREGameWorldComponent.KEY.get(serverLevel).isRole(player.getUUID(), ModRoles.HUNTER)) return;
        ItemStack mainHandItem = player.getMainHandItem();
        if (!mainHandItem.is(Items.BOW)) return;
        boolean hasPower = false;
        for (var entry : mainHandItem.getEnchantments().entrySet()) {
            String enchantmentId = entry.getKey().unwrapKey().map(key -> key.location().toString()).orElse("");
            if (enchantmentId.contains("minecraft:power")) {
                hasPower = true;
                if (entry.getValue() != 5) {
                    mainHandItem.remove(DataComponents.ENCHANTMENTS);
                    hasPower = false;
                }
                break;
            }
        }
        if (!hasPower) {
            mainHandItem.enchant(serverLevel.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                    .filter(holder -> holder.is(Enchantments.POWER)).findFirst().get(), 5);
        }
    }

    @ModifyReturnValue(method = "getDefaultDimensions", at = @At("RETURN"))
    private EntityDimensions noellesroles$lowerEyeToPig(EntityDimensions dimensions, Pose pose) {
        Player self = (Player) (Object) this;
        if (!LeatherPigPlayerComponent.isDisguised(self)) { return dimensions; }
        float eyeHeight = Math.min(dimensions.eyeHeight(), LeatherPigPlayerComponent.PIG_EYE_HEIGHT);
        return dimensions.withEyeHeight(eyeHeight);
    }

    @Inject(method = "mayUseItemAt", at = @At("HEAD"), cancellable = true)
    private void noe$allowPhotographerFramePlacement(BlockPos pos, Direction direction, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() instanceof PhotographFrameItem && PhotographerFrameEvents.isPhotographer((Player) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getMainArm", at = @At("RETURN"), cancellable = true)
    private void mainHand(CallbackInfoReturnable<HumanoidArm> cir) {
        final Player player = (Player) (Object) this;
        if (player != null) {
            if (player.getMainHandItem().getItem() == ModItems.STALKER_KNIFE_OFFHAND) {
                if (cir.getReturnValue() == HumanoidArm.RIGHT) {
                    cir.setReturnValue(HumanoidArm.LEFT);
                } else { cir.setReturnValue(HumanoidArm.RIGHT); }
            }
        }
    }

    @Inject(method = "isSwimming",at = @At("HEAD"), cancellable = true)
    public void isSwim(CallbackInfoReturnable<Boolean> cir){
        Player player = (Player) (Object)this;
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIO)){
            if (DIOPlayerComponent.KEY.get(player).isFeeding){
                cir.setReturnValue(true);
                cir.cancel();
            }
        }
    }
}
