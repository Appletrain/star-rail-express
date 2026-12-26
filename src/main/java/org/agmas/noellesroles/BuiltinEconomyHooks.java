// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;

import io.wifi.starrailexpress.api.SwallowEvents;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.item.CrowbarItem;
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.contract.economy.EconomyEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.block.scene.TrainTargetBlock;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.content.item.AlarmTrapItem;
import org.agmas.noellesroles.content.item.ReinforcementItem;
import org.agmas.noellesroles.content.item.SheriffRevolverItem;
import org.agmas.noellesroles.events.OnShopPurchase;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.game.modifier.taxed.TaxedModifier;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.jetbrains.annotations.Nullable;

final class BuiltinEconomyHooks implements BuiltinRoleModuleHooks {
    static void install() {
        BuiltinRoleModuleHooks.install(new BuiltinEconomyHooks());
        SwallowEconomyAudit.register();
        SwallowEvents.SWALLOW_CHANGED.register((player, host, phase) -> {
            SREPlayerShopComponent.KEY.get(player).onSwallowChanged();
            SREPlayerMoodComponent.KEY.get(player).sync();
        });
        WeaponUsePredicates.ALLOW_GUN_PICKUP.register((player, stack) ->
                !SREItemUtils.hasItem(player, ModItems.SHERIFF_REVOLVER));
        EconomyEvents.MODIFY_BALANCE_MUTATION.register(EconomyEvents.PHASE_MODIFIER, (ctx, plan) -> {
            if (plan.adjustedDelta() <= 0 || !ctx.sourceId().equals(EconomyEvents.ADDITION)
                    || ctx.category() == EconomyEvents.LedgerCategory.INITIAL_GRANT
                    || ctx.category() == EconomyEvents.LedgerCategory.THEFT_OR_ROBBERY
                    || !TaxedModifier.shouldApplyTax(ctx.player())) return plan;
            return plan.withDelta(TaxedModifier.applyTax(plan.adjustedDelta()));
        });
        EconomyEvents.PURCHASE_COMMITTED.register((ctx, price) -> {
            ServerPlayer player = ctx.buyer();
            var game = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
            if (game != null && game.isRunning() && game.getRole(player) != null
                    && GameUtils.isPlayerAliveAndSurvival(player) && ctx.offer() instanceof ShopEntry entry) {
                OnShopPurchase.EVENT.invoker().onPurchase(player, entry, price);
            }
        });
        BuiltinCombatHooks.install();
    }

    @Override public void convertCoins(Player player, int amount) {
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.WIZARD)) {
            ModComponents.WIZARD.get(player).addMana(amount * NoellesRolesConfig.HANDLER.instance().wizardManaPerCoin);
        }
    }
    @Override public boolean safeTime(Player player) { return player.hasEffect(ModEffects.SAFE_TIME); }
    @Override public boolean shopBanned(Player player) { return player.hasEffect(ModEffects.SHOP_BANNED); }
    @Override public boolean canBuy(Player player) {
        return !SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.INSANE_KILLER)
                || !InsaneKillerPlayerComponent.KEY.get(player).inNearDeath();
    }
    @Override public boolean isInstantSkill(Item item) {
        return item == ModItems.LIGHTUP || item == ModItems.MONITOR_RECOVERY || item == ModItems.DREAM_MASK
                || item == ModItems.DREAM_BLACKOUT || item == ModItems.TAOMUDING || item == ModItems.SINGER_MUSIC_DISC;
    }
    @Override public boolean sharesShopCooldownAcrossAllOffers(Player player) {
        if (player == null || player.level() == null) return false;
        var game = SREGameWorldComponent.KEY.getNullable(player.level());
        return game != null && game.isRole(player, ModRoles.SINGER);
    }
    @Override public boolean sharesShopCooldown(Player player, Item item) {
        return sharesShopCooldownAcrossAllOffers(player) && isSingerSharedCooldownDisc(item);
    }
    @Override public int minimumSharedShopCooldownTicks(Player player, ItemStack purchased) {
        if (purchased == null || purchased.isEmpty() || !sharesShopCooldown(player, purchased.getItem())) {
            return 0;
        }
        if (purchased.is(ModItems.SINGER_MUSIC_DISC)) {
            return org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent.ABILITY_COOLDOWN;
        }
        return org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent.SHARED_SHOP_COOLDOWN_TICKS;
    }
    private static boolean isSingerSharedCooldownDisc(@Nullable Item item) {
        return item == ModItems.SINGER_MUSIC_DISC
                || (item != null && item.components().has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE));
    }
    @Override public int dedicatedCooldown(Item item) { return item == ModItems.SHORT_SHOTGUN ? 600 : -1; }
    @Override public int itemCooldown(Item item) { return ModItems.ITEM_COOLDOWNS.getOrDefault(item, 0); }
    @Override public void monitorSound(Player player) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                NRSounds.SHORT_CIRCUIT, SoundSource.MASTER, 5.0F, 1.0F);
    }
    @Override public void psychoStarted(Player player) {
        if (player.level().isClientSide()) return;
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (game.isRole(player, ModRoles.BLOOD_FEUDIST)) {
            player.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE,
                    Math.clamp(SREConfig.instance().bloodFeudistPsychoCooldown, 1, 3600) * 20);
            SREPlayerPsychoComponent.KEY.get(player).setPsychoTicks(20 * 22);
        }
        if (game.isRole(player, ModRoles.EXECUTIONER)) {
            var frenzy = ShootingFrenzyPlayerComponent.KEY.getNullable(player);
            if (frenzy != null && frenzy.inFrenzy) {
                var psycho = SREPlayerPsychoComponent.KEY.get(player);
                psycho.setArmour(1);
                psycho.type = 1;
                psycho.sync();
            }
        }
    }

    @Override public void refreshTask(SREPlayerTaskComponent task) {
        if (!(task.getPlayer() instanceof ServerPlayer player) || task.nextTaskTimer <= 1) return;
        if (!WorldModifierComponent.KEY.get(player.level()).isModifier(player.getUUID(), TraitorAndModifiers.WORKAHOLIC)) return;
        applyWorkaholicExtraTick(task);
    }

    static boolean applyWorkaholicExtraTick(SREPlayerTaskComponent task) {
        var step = io.wifi.starrailexpress.internal.TaskRefreshSchedule.stepWorkaholic(
                task.refreshStartTick, task.nextTaskTimer);
        task.refreshStartTick = step.nextPhase();
        task.nextTaskTimer = step.nextTimer();
        return step.accelerated();
    }

    @Override public boolean combatBlocked(Player player) {
        return safeTime(player) || player.hasEffect(ModEffects.USED_BANED)
                || (player.hasEffect(ModEffects.TIME_STOP) && !TimeStopEffect.canMovePlayers.contains(player.getUUID()));
    }
    @Override public boolean sheriff(ItemStack stack) { return stack.is(ModItems.SHERIFF_REVOLVER); }
    @Override public boolean fakeRevolver(ItemStack stack) { return stack.is(ModItems.FAKE_REVOLVER); }
    @Override public boolean loaded(ItemStack stack) { return SheriffRevolverItem.isLoaded(stack); }
    @Override public void consumeRound(ItemStack stack) { SheriffRevolverItem.markEmpty(stack); }
    @Override public boolean onceRevolver(ItemStack stack) { return stack.is(ModItems.ONCE_REVOLVER); }
    @Override public boolean gamblerModeStarter(ItemStack stack) {
        return io.wifi.starrailexpress.game.modes.SREGamblerGameMode.isStarterRevolver(stack);
    }
    @Override public boolean allowGamblerModeStarterShot(ServerPlayer player, ItemStack stack) {
        if (player.isCreative()) return true;
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (game != null && game.isRunning() && game.isRole(player, ModRoles.GAMBLER)) return true;
        io.wifi.starrailexpress.game.modes.SREGamblerGameMode.clearStarterRevolvers(player);
        return false;
    }
    @Override public boolean executioner(ItemStack stack) { return stack.is(ModItems.EXECUTIONER_GUN); }
    @Override public boolean clearBandit(Player player) { return SREItemUtils.clearItem(player, ModItems.BANDIT_REVOLVER, 1) >= 1; }
    @Override public boolean trainingTarget(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof TrainTargetBlock;
    }
    @Override public void hitTrainingTarget(ServerLevel level, BlockPos pos) { TrainTargetBlock.onHit(level, pos); }
    @Override public void knifeCooldown(ServerPlayer player, Entity target, int ticks) {
        BuiltinCombatHooks.knifeCooldown(player, target, ticks);
    }

    @Override public boolean delusionVial(ItemStack held) { return held.is(ModItems.DELUSION_VIAL); }
    @Override public int platterTakeLimit(Player player) {
        var modifiers = WorldModifierComponent.KEY.get(player.level());
        return modifiers != null && modifiers.isModifier(player, NRModifiers.HUNGRY) ? 2 : 1;
    }
    @Override public @Nullable String attachedPlayerId(NoteEntity note) {
        return note.getAttached(ModRoles.ENTITY_NOTE_MAKER);
    }

    @Override public @Nullable InteractionResult beforeCrowbarUse(UseOnContext context) {
        var world = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || world == null) return null;
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return InteractionResult.PASS;
        Item crowbar = context.getItemInHand().getItem();
        if (player.getCooldowns().isOnCooldown(crowbar)) return InteractionResult.FAIL;
        if (!player.isCreative()) {
            var game = SREGameWorldComponent.KEY.getNullable(world);
            if (game == null || !game.isRunning() || combatBlocked(player)) return InteractionResult.PASS;
        }
        var entity = world.getBlockEntity(context.getClickedPos());
        if (!(entity instanceof DoorBlockEntity)) entity = world.getBlockEntity(context.getClickedPos().below());
        if (!(entity instanceof DoorBlockEntity door) || door.isBlasted()) return null;
        if (world.isClientSide) return ReinforcementItem.isDoorReinforced(door) ? InteractionResult.SUCCESS : null;

        AlarmTrapItem.triggerAlarmTrap(door, world);
        if (!ReinforcementItem.consumeReinforcement(door)) {
            var locks = LockEntityManager.getInstance();
            var lock = locks.getNearByLockPos(door.getBlockPos().above(), world);
            if (lock != null) {
                locks.removeLockEntity(lock);
                LockEntityManager.lockNearByDoors(door, world, false);
            }
            return null;
        }
        world.playSound(null, context.getClickedPos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0f, 0.8f);
        player.displayClientMessage(Component.translatable("message.noellesroles.engineer.reinforcement_broken")
                .withStyle(ChatFormatting.YELLOW), true);
        if (!player.isCreative()) {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(crowbar));
            }
            player.getCooldowns().addCooldown(crowbar, CrowbarItem.getCooldownTicks(player));
        }
        return InteractionResult.SUCCESS;
    }
}
