// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.rules;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks.ProjectileRule;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.cupid.CupidPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

final class BuiltinProjectiles {
    private BuiltinProjectiles() {}

    static Map<ResourceLocation, ProjectileRule> handlers() {
        return Map.of(
                ModRoles.CUPID.identifier(), new ProjectileRule() {
                    @Override public boolean arrowHit(ServerPlayer shooter, ServerPlayer victim, Arrow arrow) {
                        return CupidPlayerComponent.handleArrowHit(arrow, shooter, victim);
                    }
                },
                ModRoles.ELF.identifier(), new ProjectileRule() {
                    @Override public boolean arrowHit(ServerPlayer shooter, ServerPlayer victim, Arrow arrow) {
                        GameUtils.killPlayer(victim, true, shooter, SRE.id("arrow"));
                        arrow.discard();
                        return true;
                    }
                    @Override public boolean canUsePoisonArrow() { return true; }
                    @Override public void spectralImpact(ServerPlayer shooter, SpectralArrow arrow, BlockPos pos) {
                        var nearby = shooter.serverLevel().getEntitiesOfClass(ServerPlayer.class,
                                new AABB(pos).inflate(8), GameUtils::isPlayerAliveAndSurvival);
                        shooter.sendSystemMessage(Component.translatable("message.arrow.near_by_players", nearby.size())
                                .withStyle(ChatFormatting.GREEN), true);
                        arrow.discard();
                    }
                },
                ModRoles.HUNTER.identifier(), new ProjectileRule() {
                    @Override public boolean arrowHit(ServerPlayer shooter, ServerPlayer victim, Arrow arrow) {
                        GameUtils.killPlayer(victim, true, shooter, SRE.id("arrow"));
                        var hunter = ModComponents.HUNTER.getNullable(shooter);
                        if (hunter != null) hunter.onKill();
                        arrow.discard();
                        return true;
                    }
                    @Override public boolean canUsePoisonArrow() { return true; }
                    @Override public void prepareEquipment(ServerPlayer player) { ensurePower(player); }
                },
                ModRoles.SEA_KING.identifier(), new ProjectileRule() {
                    @Override public boolean grantLoyalty() { return true; }
                },
                ModRoles.WATER_GHOST.identifier(), new ProjectileRule() {
                    @Override public boolean grantRiptide() { return true; }
                });
    }

    static boolean isPoisonArrow(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.TIPPED_ARROW)) {
            return false;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) {
            return false;
        }
        if (contents.potion().filter(Potions.POISON::equals).isPresent()) {
            return true;
        }
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.is(MobEffects.POISON)) {
                return true;
            }
        }
        return false;
    }

    static boolean canUsePoisonArrow(@Nullable Player shooter, @Nullable ItemStack arrowStack) {
        if (shooter == null || !isPoisonArrow(arrowStack)) {
            return true;
        }
        if (SRE.isLobby || shooter.isCreative()) {
            return true;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.getNullable(shooter.level());
        if (game == null || !game.isRunning()) {
            return true;
        }
        if (RoleInteractionHooks.projectile(shooter).canUsePoisonArrow()
                || game.isRole(shooter, ModRoles.ELF)
                || game.isRole(shooter, ModRoles.HUNTER)) {
            return true;
        }
        return WeaponCombatEvents.ALLOW_POISON_ARROW.invoker().allow(shooter, arrowStack);
    }

    static ItemStack findAllowedProjectileAmmo(Player player, ItemStack weaponStack) {
        if (player == null || weaponStack == null || !(weaponStack.getItem() instanceof ProjectileWeaponItem weapon)) {
            return ItemStack.EMPTY;
        }
        Predicate<ItemStack> heldPredicate = weapon.getSupportedHeldProjectiles();
        ItemStack offhand = player.getItemInHand(InteractionHand.OFF_HAND);
        if (heldPredicate.test(offhand) && canUsePoisonArrow(player, offhand)) {
            return offhand;
        }
        ItemStack mainhand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (heldPredicate.test(mainhand) && canUsePoisonArrow(player, mainhand)) {
            return mainhand;
        }
        Predicate<ItemStack> allPredicate = weapon.getAllSupportedProjectiles();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack candidate = inventory.getItem(i);
            if (allPredicate.test(candidate) && canUsePoisonArrow(player, candidate)) {
                return candidate;
            }
        }
        return player.getAbilities().instabuild ? new ItemStack(Items.ARROW) : ItemStack.EMPTY;
    }

    static boolean blockRestrictedWeaponUse(ServerPlayer player, ItemStack weaponStack) {
        if (player == null || weaponStack == null || weaponStack.isEmpty()) {
            return false;
        }
        ChargedProjectiles charged = weaponStack.get(DataComponents.CHARGED_PROJECTILES);
        if (charged != null && !charged.isEmpty()) {
            for (ItemStack projectile : charged.getItems()) {
                if (!canUsePoisonArrow(player, projectile)) {
                    notifyPoisonArrowRestricted(player);
                    return true;
                }
            }
            return false;
        }
        if (weaponStack.getItem() instanceof ProjectileWeaponItem weapon
                && findAllowedProjectileAmmo(player, weaponStack).isEmpty()
                && hasRestrictedPoisonArrow(player, weapon)) {
            notifyPoisonArrowRestricted(player);
            return true;
        }
        return false;
    }

    private static boolean hasRestrictedPoisonArrow(Player player, ProjectileWeaponItem weapon) {
        Predicate<ItemStack> heldPredicate = weapon.getSupportedHeldProjectiles();
        ItemStack offhand = player.getItemInHand(InteractionHand.OFF_HAND);
        if (heldPredicate.test(offhand) && !canUsePoisonArrow(player, offhand)) {
            return true;
        }
        ItemStack mainhand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (heldPredicate.test(mainhand) && !canUsePoisonArrow(player, mainhand)) {
            return true;
        }
        Predicate<ItemStack> allPredicate = weapon.getAllSupportedProjectiles();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack candidate = inventory.getItem(i);
            if (allPredicate.test(candidate) && !canUsePoisonArrow(player, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static void notifyPoisonArrowRestricted(ServerPlayer player) {
        player.displayClientMessage(
                Component.translatable("message.starrailexpress.poison_arrow.role_only").withStyle(ChatFormatting.RED),
                true);
    }

    static boolean hit(AbstractArrow arrow, EntityHitResult entityHitResult) {
        if (SRE.isLobby)
            return false;
        if (arrow.level().isClientSide() || arrow.isRemoved())
            return false;
        if (entityHitResult.getEntity() instanceof PlayerBodyEntity) {
            arrow.discard();
            return true;
        }
        if (entityHitResult.getEntity() instanceof ServerPlayer player) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
            if (gameWorld == null || !gameWorld.isRunning()) {
                arrow.discard();
                return true;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player) || player.hasEffect(ModEffects.SAFE_TIME)) {
                arrow.discard();
                return true;
            }
            if (arrow.getOwner() != null && arrow.getOwner().getUUID().equals(player.getUUID())) {
                arrow.discard();
                return true;
            }
            if (arrow instanceof SpectralArrow) {
                player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 20, 0, false, false, true));
                arrow.discard();
                return true;
            }
            if (arrow instanceof Arrow) {
                ItemStack pickupItem = arrow.getPickupItemStackOrigin();
                boolean poisonArrow = isPoisonArrow(pickupItem);
                PotionContents potionContents = pickupItem.get(DataComponents.POTION_CONTENTS);
                if (potionContents != null) {
                    for (MobEffectInstance instance : potionContents.getAllEffects()) {
                        if (instance.is(MobEffects.HARM)) {
                            ServerPlayer shooter = arrow.getOwner() instanceof ServerPlayer sp ? sp : null;
                            if (shooter == null || (GameUtils.isPlayerAliveAndSurvivalOrCreative(shooter)
                                    && !shooter.hasEffect(ModEffects.SAFE_TIME)
                                    && !shooter.hasEffect(ModEffects.USED_BANED))) {
                                GameUtils.killPlayer(player, true, shooter, SRE.id("arrow"));
                            }
                            arrow.discard();
                            return true;
                        }
                    }
                }
                if (arrow.getOwner() instanceof ServerPlayer serverPlayer) {
                    if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(serverPlayer)
                            || serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                            || serverPlayer.hasEffect(ModEffects.USED_BANED)) {
                        arrow.discard();
                        return true;
                    }
                    if (poisonArrow && !canUsePoisonArrow(serverPlayer, pickupItem)) {
                        arrow.discard();
                        return true;
                    }
                    if (RoleInteractionHooks.projectile(serverPlayer).arrowHit(serverPlayer, player, (Arrow) arrow)) {
                        return true;
                    }
                    if (WeaponCombatEvents.ARROW_HIT.invoker()
                            .handle(serverPlayer, player, (Arrow) arrow)) {
                        arrow.discard();
                        return true;
                    }
                }
                if (poisonArrow) {
                    arrow.discard();
                    return true;
                }
            }
        }
        return false;
    }

    static void landed(AbstractArrow arrow, BlockHitResult hit) {
        if (SRE.isLobby || arrow.level().isClientSide() || arrow.isRemoved()) return;
        if (!(arrow instanceof SpectralArrow spectral)) {
            arrow.discard();
            return;
        }
        if (arrow.getOwner() instanceof ServerPlayer shooter && shooter.level() == arrow.level()) {
            var game = SREGameWorldComponent.KEY.getNullable(shooter.serverLevel());
            if (game != null && game.isRunning()) {
                RoleInteractionHooks.projectile(shooter).spectralImpact(shooter, spectral, hit.getBlockPos());
            }
        }
    }

    static void tick(ServerPlayer serverPlayer) {
        Player player = serverPlayer;
        ServerLevel serverLevel = serverPlayer.serverLevel();
        var role = SREGameWorldComponent.KEY.get(serverLevel).getRole(player.getUUID());
        boolean canTridentKill = role != null && role.canKillWithTrident();
        var rule = RoleInteractionHooks.projectile(player);
        rule.prepareEquipment(serverPlayer);
        boolean isSeaKing = rule.grantLoyalty();
        boolean isWaterGhost = rule.grantRiptide();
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

    private static void ensurePower(ServerPlayer serverPlayer) {
        Player player = serverPlayer;
        ServerLevel serverLevel = serverPlayer.serverLevel();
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
}
