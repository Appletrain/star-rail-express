// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.content.item.component.SREWritableBookContent;
import io.wifi.starrailexpress.content.item.component.SREWrittenBookContent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.network.packet.EditNewspaperPacket;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.block_entity.LotteryMachineBlockEntity;
import org.agmas.noellesroles.content.block_entity.VendingMachinesBlockEntity;
import org.agmas.noellesroles.content.entity.ThrowingKnifeEntity;
import org.agmas.noellesroles.content.item.ChefFoodItem;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.content.item.ThrowingKnife;
import org.agmas.noellesroles.content.item.ZeroOneFiveShootPayload;
import org.agmas.noellesroles.events.OnVendingMachinesBuyItems;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.pilot.PilotPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.creeper.CreeperPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.party.PartyPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.shadow_falcon.ShadowFalconPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.swapper.SwapperPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mortician.MorticianBodyMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.MountainRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
public class ModPacketsReciever {
  public static void registerPackets() {
    ServerPlayNetworking.registerGlobalReceiver(YouluCamPosC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        ServerPlayer player = context.player();
        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.YOULU)
            || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        org.agmas.noellesroles.game.roles.killer.youlu.YouluPlayerComponent.KEY.get(player).reportCamPos(player, payload.pos());
      });
    });
    ServerPlayNetworking.registerGlobalReceiver(YouluFreeCamCancelC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        ServerPlayer player = context.player();
        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.YOULU)
            || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        org.agmas.noellesroles.game.roles.killer.youlu.YouluPlayerComponent.KEY.get(player).cancelFreeCam(player);
      });
    });
    ServerPlayNetworking.registerGlobalReceiver(VendingMachinesBuyC2SPacket.TYPE, (payload, context) -> {
      context.server().execute(() -> {
        try {
          ServerPlayer player = context.player();
          VendingMachinesBlockEntity vendingMachinesBlockEntity = io.wifi.starrailexpress.network.ServerPacketPreconditions
              .requireLoadedReachableBlockEntity(player, payload.blockPos(), 64.0, true, VendingMachinesBlockEntity.class);
          if (vendingMachinesBlockEntity != null) {
            List<ShopEntry> shops = vendingMachinesBlockEntity.getShops();
            Optional<ShopEntry> selectedEntry = Optional.empty();
            if (payload.slot() >= 0 && payload.slot() < shops.size()) {
              selectedEntry = Optional.of(shops.get(payload.slot()));
            }
            if (selectedEntry.isEmpty()) {
              selectedEntry = shops.stream()
                  .filter(a -> BuiltInRegistries.ITEM.getKey(a.stack().getItem()).toString().equals(payload.item())).findFirst();
            }
            selectedEntry.ifPresent(entry -> {
              if (!entry.hasEnoughCurrency(player)) {
                String messageKey = entry.currency() == ShopEntry.Currency.MINIGAME_TOKEN
                    ? "noellesroles.not_enough_minigame_token"
                    : "noellesroles.not_enough_money";
                player.displayClientMessage(Component.translatable(messageKey).withStyle(ChatFormatting.RED), true);
                ServerPlayNetworking.send(player, new VendingBuyMessageCallBackS2CPacket(messageKey));
                player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                    0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                return;
              } else {
                if (OnVendingMachinesBuyItems.EVENT.invoker().allowBuy(player, entry)) {
                  if (entry.onBuy(player)) {
                    entry.spendCurrency(player);
                    player.displayClientMessage(Component.translatable("noellesroles.bought_item")
                        .withStyle(ChatFormatting.GREEN), true);
                    ServerPlayNetworking.send(player, new VendingBuyMessageCallBackS2CPacket("noellesroles.bought_item"));
                    player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                        0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                    SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(), BuiltInRegistries.ITEM.getKey(entry.stack().getItem()),
                        entry.stack().getCount(), entry.price());
                  } else {
                    player.displayClientMessage(Component.translatable("noellesroles.cant_buy_item")
                        .withStyle(ChatFormatting.RED), true);
                    ServerPlayNetworking.send(player, new VendingBuyMessageCallBackS2CPacket("noellesroles.cant_buy_item"));
                    player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                        0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                  }
                } else {
                  player.displayClientMessage(Component.translatable("noellesroles.cant_buy_item_event")
                      .withStyle(ChatFormatting.RED), true);
                  ServerPlayNetworking.send(player, new VendingBuyMessageCallBackS2CPacket("noellesroles.cant_buy_item_event"));
                  player.connection.send(new ClientboundSoundPacket(
                      BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                      SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                      0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                }
              }
            });
          }
        } catch (Exception e) { Noellesroles.LOGGER.error("Failed to handle VendingMachinesBuyC2SPacket", e); }
      });
    });
    ServerPlayNetworking.registerGlobalReceiver(LotteryMachineDrawC2SPacket.TYPE, (payload, context) -> {
        ServerPlayer player = context.player();
        BlockPos pos = payload.blockPos();
        LotteryMachineBlockEntity lottery = io.wifi.starrailexpress.network.ServerPacketPreconditions
                .requireLoadedReachableBlockEntity(player, pos, 64.0, true, LotteryMachineBlockEntity.class);
        if (lottery == null) { return; }
        if (!lottery.hasPrizes()) {
            ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
                    pos, false, "noellesroles.lottery.empty", ItemStack.EMPTY));
            return;
        }
        if (!lottery.canAfford(player)) {
            ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
                    pos, false, "noellesroles.not_enough_money", ItemStack.EMPTY));
            return;
        }
        Optional<ShopEntry> result = lottery.draw(player.getRandom());
        if (result.isEmpty()) {
            ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
                    pos, false, "noellesroles.lottery.empty", ItemStack.EMPTY));
            return;
        }
        lottery.spendDrawCost(player);
        ShopEntry entry = result.get();
        ItemStack prize = entry.stack().copy();
        if (!player.getInventory().add(prize)) { player.drop(prize, false); }
        ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(pos, true, "noellesroles.lottery.won", prize));
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PLAYER_LEVELUP),
                SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F, 1.2F, player.getRandom().nextLong()));
    });
    ServerPlayNetworking.registerGlobalReceiver(ProblemSetEventC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (player.hasEffect(ModEffects.SAFE_TIME)
          || !ServerPacketPreconditions.isInRunningMatchAlive(player)) { return; }
      boolean isForced = payload.forced();
      if (isForced) {
        if (!ServerPacketPreconditions.consumeForcedProblemSet(
            player.getUUID(), player.serverLevel().getGameTime())) { return; }
      } else {
        if (player.hasEffect(ModEffects.USED_BANED)
            || (player.hasEffect(ModEffects.TIME_STOP)
                && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
          return;
        }
        var mainHandItem = player.getMainHandItem();
        var offHandItem = player.getOffhandItem();
        if (mainHandItem.is(FunnyItems.PROBLEM_SET)) {
          mainHandItem.shrink(1);
        } else if (offHandItem.is(FunnyItems.PROBLEM_SET)) {
          offHandItem.shrink(1);
        } else { return; }
      }
      var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (payload.success()) {
        var psc = SREPlayerShopComponent.KEY.get(player);
        if (isForced) {
          player.displayClientMessage(
              Component.translatable("death_reason.noellesroles.success").withStyle(ChatFormatting.GREEN), true);
        } else {
          if (gameWorldComponent.isRole(player, RedHouseRoles.BAKA)) {
            player.displayClientMessage(
                Component.translatable("message.baka.problem_set.success").withStyle(ChatFormatting.GREEN), true);
            psc.addToBalance(200);
          } else {
            player.displayClientMessage(
                Component.translatable("message.baka.not_baka.problem_set.success").withStyle(ChatFormatting.GREEN), true);
            psc.addToBalance(100);
          }
        }
      } else {
        if (gameWorldComponent.isRole(player, RedHouseRoles.BAKA)) {
          player.displayClientMessage(
              Component.translatable("message.baka.problem_set.failed").withStyle(ChatFormatting.YELLOW), true);
          var pmc = SREPlayerMoodComponent.KEY.get(player);
          pmc.setMood(pmc.getMood() * 0.3f);
          return;
        }
        if (!gameWorldComponent.isRunning())
          return;
        if (isForced) {
          player.displayClientMessage(
              Component.translatable("message.exampler.problem_set.failed").withStyle(ChatFormatting.YELLOW), true);
          List<ServerPlayer> allExamplers = player.serverLevel().players().stream()
              .filter(p -> GameUtils.isPlayerAliveAndSurvival(p) && gameWorldComponent.isRole(p, ModRoles.EXAMPLER))
              .toList();
          ServerPlayer firstKiller = allExamplers.isEmpty() ? null : allExamplers.getFirst();
          for (ServerPlayer killer : allExamplers) {
            var abpc = SREAbilityPlayerComponent.KEY.get(killer);
            abpc.status++;
            if (abpc.status >= 3) {
              if (RoleUtils.insertStackInFreeSlot(killer, ModItems.ExamplerPsychoItemStack.copy())) {
                killer.displayClientMessage(
                    Component.translatable("message.exampler.get_test_psycho").withStyle(ChatFormatting.GOLD), true);
                abpc.status -= 3;
              }
            }
            abpc.sync();
          }
          if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            var psc = SREPlayerShopComponent.KEY.get(player);
            if (psc.balance >= 100) {
              psc.addToBalance(-100);
              player.displayClientMessage(Component.translatable("message.exampler.xiaozai", 100).withStyle(ChatFormatting.GREEN,
                      ChatFormatting.BOLD), true);
            } else { GameUtils.killPlayer(player, true, firstKiller, Noellesroles.id("fail_exam")); }
          }
        } else {
          player.displayClientMessage(
              Component.translatable("message.baka.not_baka.problem_set.failed").withStyle(ChatFormatting.YELLOW), true);
          if (GameUtils.isPlayerAliveAndSurvival(player)) { GameUtils.killPlayer(player, true, null, Noellesroles.id("baka")); }
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ChefCookC2SPacket.ID, (payload, context) -> {
      final var player = context.player();
      if (!player.isCreative()) {
        if (!ServerPacketPreconditions.canCombatAction(player, true)) return;
        if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)) return;
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.CHEF)) return;
      }
      if (payload.cookInfo() == null || payload.cookInfo().isEmpty()) return;
      if (SREItemUtils.countItem(player, ModPacketsReciever::isChefCookableFood) < 1
          || SREItemUtils.countItem(player, ModItems.FOOD_STUFF) < 2) {
        player.displayClientMessage(Component.translatable("screen.noellesroles.chef.not_enough_food_stuff")
            .withStyle(ChatFormatting.RED), true);
        return;
      }
      shrinkMatchingItems(player, ModPacketsReciever::isChefCookableFood, 1);
      shrinkMatchingItems(player, foodStuff -> foodStuff.is(ModItems.FOOD_STUFF), 2);
      var cooked_food = ModItems.COOKED_FOOD.getDefaultInstance();
      cooked_food.set(ModDataComponentTypes.COOKED, ModDataComponentTypes.cookedFood(payload.cookInfo()));
      ChefFoodItem.randomModel(cooked_food);
      RoleUtils.giveOrDropItem(player, cooked_food);
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORPH_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, null, true, true))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (payload.player() == null || payload.player().equals(player.getUUID()))
        return;
      Player target = player.serverLevel().getPlayerByUUID(payload.player());
      if (target == null || target.level() != player.level() || target.getUUID().equals(player.getUUID()))
        return;
      if (gameWorldComponent.isRole(player, ModRoles.VOODOO)
          || gameWorldComponent.isRole(player, BounsRoles.LENGXIAO)) {
        if (!GameUtils.isPlayerAliveAndSurvival(target))
          return;
        SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY.get(player);
        if (abilityPlayerComponent.cooldown > 0)
          return;
        abilityPlayerComponent.cooldown = 15 * 20;
        abilityPlayerComponent.sync();
        VoodooPlayerComponent voodooPlayerComponent = VoodooPlayerComponent.KEY.get(player);
        voodooPlayerComponent.setTarget(payload.player());
      } else if (gameWorldComponent.isRole(player, ModRoles.MORPHLING)) {
        MorphlingPlayerComponent morphlingPlayerComponent = MorphlingPlayerComponent.KEY.get(player);
        if (morphlingPlayerComponent.getMorphTicks() != 0)
          return;
        morphlingPlayerComponent.startMorph(payload.player());
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(EditNewspaperPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!GameUtils.isPlayerAliveAndSurvival(player) && !player.isCreative()) return;
      SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
      if (!player.isCreative()) {
        if (gameWorld == null || !gameWorld.isRunning()) return;
        if (player.hasEffect(ModEffects.SAFE_TIME) || player.hasEffect(ModEffects.USED_BANED)
            || (player.hasEffect(ModEffects.TIME_STOP)
                && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
          return;
        }
        boolean canEditRole = player.hasPermissions(2)
            || gameWorld.isRole(player, MountainRoles.AYA)
            || gameWorld.isRole(player, MountainRoles.HATATE)
            || gameWorld.isRole(player, THMiscRoles.RINNOSUKE)
            || gameWorld.isRole(player, MountainRoles.NITORI);
        if (!canEditRole) return;
      }
      var mainHandItem = player.getMainHandItem();
      if (mainHandItem.is(ModItems.NEWSPAPER) && !mainHandItem.has(SREDataComponentTypes.WRITTEN_BOOK_CONTENT)) {
        if (payload.pages() == null || payload.pages().size() > 50) return;
        var titOpt = payload.title();
        if (titOpt.isPresent()) {
          String rawTitle = titOpt.get();
          if (rawTitle == null || rawTitle.isBlank()) return;
          var list = new ArrayList<Filterable<Component>>(payload.pages().size());
          for (var p : payload.pages()) { String pg = p == null ? "" : (p.length() > 1024 ? p.substring(0, 1024) : p); list.add(Filterable.passThrough(Component.literal(pg))); }
          String title = rawTitle.trim();
          if (title.length() >= SREWrittenBookContent.TITLE_MAX_LENGTH) {
            title = title.substring(0, SREWrittenBookContent.TITLE_MAX_LENGTH);
          }
          String shortTitle = title;
          if (shortTitle.length() >= 10) { shortTitle = shortTitle.substring(0, 8) + "..."; }
          mainHandItem.set(SREDataComponentTypes.WRITTEN_BOOK_CONTENT,
              new SREWrittenBookContent(Filterable.passThrough(title), player.getScoreboardName(), list, true));
          mainHandItem.set(DataComponents.ITEM_NAME, Component.translatable("item.noellesroles.newspaper.name",
                  Component.translatable("item.noellesroles.newspaper.title.warp", shortTitle)
                      .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
          if (mainHandItem.has(SREDataComponentTypes.WRITABLE_BOOK_CONTENT)) {
            mainHandItem.remove(SREDataComponentTypes.WRITABLE_BOOK_CONTENT);
          }
        } else {
          var list = new ArrayList<Filterable<String>>(payload.pages().size());
          for (var p : payload.pages()) { String pg = p == null ? "" : (p.length() > 1024 ? p.substring(0, 1024) : p); list.add(Filterable.passThrough(pg)); }
          mainHandItem.set(DataComponents.ITEM_NAME, Component.translatable("item.noellesroles.newspaper.draft",
                  Component.translatable("item.noellesroles.newspaper.draft.warp", player.getName()).withStyle(
                      ChatFormatting.ITALIC, ChatFormatting.GRAY)));
          mainHandItem.set(SREDataComponentTypes.WRITABLE_BOOK_CONTENT, new SREWritableBookContent(list));
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(SilencerC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SILENCER, true, true))
        return;
      if (payload.targetPlayer() == null || payload.targetPlayer().equals(player.getUUID()))
        return;
      Player target = player.serverLevel().getPlayerByUUID(payload.targetPlayer());
      if (target == null || target.level() != player.level() || !GameUtils.isPlayerAliveAndSurvival(target))
        return;
      org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent silencerComponent = org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY
          .get(player);
      if (silencerComponent != null) { silencerComponent.startSkill(payload.targetPlayer()); }
    });
    ServerPlayNetworking.registerGlobalReceiver(SilencerHelpC2SPacket.ID, (payload, context) -> {
      ServerPlayer helper = context.player();
      if (payload.targetPlayer() == null || !ServerPacketPreconditions.canCombatAction(helper, true))
        return;
      ServerPlayer targetPlayer = helper.serverLevel().getServer().getPlayerList().getPlayer(payload.targetPlayer());
      if (targetPlayer == null || helper == targetPlayer || targetPlayer.level() != helper.level()
          || helper.distanceToSqr(targetPlayer) > 36.0)
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(targetPlayer))
        return;
      SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(helper.level());
      if (gw == null || !gw.isRunning())
        return;
      for (ServerPlayer sp : helper.serverLevel().players()) {
        if (GameUtils.isPlayerAliveAndSurvival(sp) && gw.isRole(sp, ModRoles.SILENCER)) {
          org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent sc = org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY
              .get(sp);
          if (sc != null && sc.phase == 2 && targetPlayer.getUUID().equals(sc.targetUUID)) {
            sc.helpTarget();
            helper.displayClientMessage(Component.translatable("message.noellesroles.silencer.help_success"), true);
          }
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(NinjaAbilityC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.NINJA, true, false))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      NinjaPlayerComponent comp = NinjaPlayerComponent.KEY.get(player);
      if (comp != null)
        comp.useAbility();
    });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.WizardShieldC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.WIZARD, true, true))
        return;
      if (payload.player() == null)
        return;
      var wizard = org.agmas.noellesroles.component.ModComponents.WIZARD.get(player);
      if (wizard.selectedSpell != org.agmas.noellesroles.game.roles.killer.wizard.WizardPlayerComponent.Spell.ARMOR)
        return;
      var target = player.serverLevel().getPlayerByUUID(payload.player());
      if (target instanceof ServerPlayer stp && stp.level() == player.level()
          && GameUtils.isPlayerAliveAndSurvival(stp)) {
        wizard.grantShieldTo(player, stp);
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(WizardSwitchSpellC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.WIZARD, true, true))
        return;
      ModComponents.WIZARD.get(player).cycleSpell();
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MANIPULATOR_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.MANIPULATOR, true, true))
        return;
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(player);
      if (payload.player() == null || payload.player().equals(player.getUUID()))
        return;
      if (abilityPlayerComponent.cooldown > 0)
        return;
      Player target = player.serverLevel().getPlayerByUUID(payload.player());
      if (target == null || target.level() != player.level() || !GameUtils.isPlayerAliveAndSurvival(target))
        return;
      ManipulatorPlayerComponent manipulatorPlayerComponent = (ManipulatorPlayerComponent) ManipulatorPlayerComponent.KEY
          .get(player);
      manipulatorPlayerComponent.setTarget(payload.player());
    });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.WarlockDomainC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.WARLOCK, true, true))
        return;
      if (payload.target() == null || payload.target().equals(player.getUUID()))
        return;
      Player target = player.serverLevel().getPlayerByUUID(payload.target());
      if (target == null || target.level() != player.level() || !GameUtils.isPlayerAliveAndSurvival(target))
        return;
      org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY
          .get(player).tryOpenDomainOn(payload.target());
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.AMON_SELECT_TARGET_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.AMON, true, true))
        return;
      if (payload.player() == null || payload.player().equals(player.getUUID()))
        return;
      org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent.KEY
          .get(player).setPossessTarget(payload.player());
    });
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.ID, (payload, context) -> {
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (gameWorld == null || !gameWorld.isRunning()
              || !gameWorld.isRole(player, ModRoles.MANIPULATOR)
              || !GameUtils.isPlayerAliveAndSurvival(player))
            return;
          if (player.hasEffect(ModEffects.TIME_STOP)
              && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))
            return;
          ManipulatorPlayerComponent manipulatorPlayerComponent = (ManipulatorPlayerComponent) ManipulatorPlayerComponent.KEY
              .get(player);
          if (!manipulatorPlayerComponent.isControlling || manipulatorPlayerComponent.target == null)
            return;
          if (payload.stop()) {
            manipulatorPlayerComponent.stopControl(false);
            return;
          }
          if (!Float.isFinite(payload.yaw()) || !Float.isFinite(payload.pitch()))
            return;
          var targetPlayer = player.serverLevel().getPlayerByUUID(manipulatorPlayerComponent.target);
          if (!(targetPlayer instanceof ServerPlayer targetSp) || targetSp.level() != player.level()
              || !GameUtils.isPlayerAliveAndSurvival(targetSp))
            return;
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetSp);
          if (!player.getUUID().equals(inControlCCA.controller))
            return;
          inControlCCA.applyControlInput(payload.movementBits(), payload.yaw(), payload.pitch());
        });
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ManipulatorAbilityC2SPacket.ID, (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.MANIPULATOR, true, true))
            return;
          ManipulatorPlayerComponent manipulatorPlayerComponent = (ManipulatorPlayerComponent) ManipulatorPlayerComponent.KEY
              .get(player);
          if (!manipulatorPlayerComponent.isControlling || manipulatorPlayerComponent.target == null)
            return;
          var targetPlayer = player.serverLevel().getPlayerByUUID(manipulatorPlayerComponent.target);
          if (!(targetPlayer instanceof ServerPlayer targetServerPlayer)
              || targetServerPlayer.level() != player.level()
              || !GameUtils.isPlayerAliveAndSurvival(targetServerPlayer))
            return;
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetServerPlayer);
          if (!player.getUUID().equals(inControlCCA.controller))
            return;
          RoleSkill.beginUsePossessed(targetServerPlayer);
        });
    ServerPlayNetworking.registerGlobalReceiver(TryThrowItemPacket.ID, (payload, context) -> {
      final var player = context.player();
      if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player))
        return;
      if (!player.isCreative() && !ServerPacketPreconditions.canCombatAction(player, true))
        return;
      ItemStack mainHandItem = player.getMainHandItem();
      if (mainHandItem.getItem() instanceof ThrowingKnife tk) {
        ItemCooldowns cooldowns1 = player.getCooldowns();
        if (GameUtils.isPlayerAliveAndSurvival(player) && cooldowns1.isOnCooldown(tk))
          return;
        boolean isThrowingKnifeSound = mainHandItem.is(ModItems.THROWING_KNIFE);
        if (!player.isCreative())
          mainHandItem.shrink(1);
        if (!cooldowns1.isOnCooldown(tk)) { cooldowns1.addCooldown(tk, 20); }
        ThrowingKnifeEntity entity = new ThrowingKnifeEntity(ModEntities.THROWING_KNIFE, player, player.level(),
            tk.getDefaultInstance());
        entity.setPos(player.getEyePosition());
        entity.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.3f, 1.0f);
        entity.setOwner(player);
        player.level().addFreshEntity(entity);
        player.swing(InteractionHand.MAIN_HAND);
        if (isThrowingKnifeSound) {
          player.serverLevel().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.TRIDENT_THROW,
              SoundSource.PLAYERS, 1.0f, 1.0f);
        }
      }
      if (player.getMainHandItem().getItem() instanceof StalkerKnifeItem stalkerKnifeItem) {
        if (ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.STALKER, true, true)) {
          StalkerPlayerComponent stalkerPlayerComponent = StalkerPlayerComponent.KEY.get(player);
          if (stalkerPlayerComponent.phase == 3 && !stalkerPlayerComponent.isDashOnCooldown()) {
            if (stalkerKnifeItem.tryDashAttack(player, player.getMainHandItem(), player.serverLevel())) {
              stalkerPlayerComponent.dashCooldown = 50;
            }
          }
        }
      }
      if (player.getMainHandItem().getItem() instanceof org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem) {
        if (ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.MONOKUMA, true, true)) {
          var comp = org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent.KEY.maybeGet(player)
              .orElse(null);
          if (comp != null && comp.phase == 2) {
            org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem.performDashAttack(player);
          }
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.VULTURE_PACKET, (payload, context) -> {
      final var player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.VULTURE, true, false))
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      if (payload.playerBody() == null)
        return;
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(player);
      if (abilityPlayerComponent.cooldown > 0)
        return;
      List<PlayerBodyEntity> playerBodyEntities = player.level().getEntities(
          EntityTypeTest.forExactClass(PlayerBodyEntity.class), player.getBoundingBox().inflate(5), (playerBodyEntity ->
              playerBodyEntity.getUUID().equals(payload.playerBody())
                  && !org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(playerBodyEntity)));
      if (!playerBodyEntities.isEmpty()) {
        PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY.get(playerBodyEntities.getFirst());
        if (!bodyDeathReasonComponent.vultured) {
          abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
              NoellesRolesConfig.HANDLER.instance().vultureEatCooldown);
          abilityPlayerComponent.sync();
          VulturePlayerComponent vulturePlayerComponent = VulturePlayerComponent.KEY.get(player);
          vulturePlayerComponent.bodiesEaten++;
          vulturePlayerComponent.sync();
          player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
          if (vulturePlayerComponent.bodiesEaten >= vulturePlayerComponent.bodiesRequired) {
            ArrayList<SRERole> shuffledKillerRoles = new ArrayList<>(Noellesroles.getEnableKillerRoles());
            shuffledKillerRoles.removeIf(role -> role.identifier().equals(ModRoles.EXECUTIONER_ID)
                || role.identifier().equals(ModRoles.POISONER_ID) || role.identifier().equals(ModRoles.WATER_GHOST_ID)
                || role.identifier().equals(ModRoles.DIO_ID)
                || Harpymodloader.VANNILA_ROLES.contains(role) || !role.canUseKiller()
                || HarpyModLoaderConfig.HANDLER.instance().getDisabled().contains(role.identifier().getPath()));
            if (shuffledKillerRoles.isEmpty())
              shuffledKillerRoles.add(TMMRoles.KILLER);
            Collections.shuffle(shuffledKillerRoles);
            SREPlayerShopComponent playerShopComponent = (SREPlayerShopComponent) SREPlayerShopComponent.KEY.get(player);
            int originalBalance = playerShopComponent.balance;
            final var first = shuffledKillerRoles.getFirst();
            RoleUtils.changeRole(player, first);
            playerShopComponent.setBalance((int) ((float) originalBalance * 0.4));
            playerShopComponent.addToBalance(100);
            player.level().playSound(null, player.blockPosition(), SoundEvents.HOGLIN_CONVERTED_TO_ZOMBIFIED,
                SoundSource.MASTER, 2.0F, 1.0F);
            RoleUtils.sendWelcomeAnnouncement(player);
          }
          bodyDeathReasonComponent.vultured = true;
          bodyDeathReasonComponent.sync();
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.SWAP_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SWAPPER, true, true))
        return;
      SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY.get(player);
      if (!abilityPlayerComponent.canUseAbility())
        return;
      if (payload.player() != null && payload.player2() != null && !payload.player().equals(payload.player2())) {
        Player p1 = player.serverLevel().getPlayerByUUID(payload.player());
        Player p2 = player.serverLevel().getPlayerByUUID(payload.player2());
        if (p1 != null && p2 != null && p1.level() == player.level() && p2.level() == player.level()
            && GameUtils.isPlayerAliveAndSurvival(p1) && GameUtils.isPlayerAliveAndSurvival(p2)) {
          SwapperPlayerComponent swapperComponent = ModComponents.SWAPPER.get(player);
          if (!swapperComponent.isSwapping) { swapperComponent.startSwap(payload.player(), payload.player2()); }
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.EXECUTIONER_SELECT_TARGET_PACKET, (payload, context) -> {
      if (!NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) { return; }
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.EXECUTIONER, false, true))
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
      ExecutionerPlayerComponent executionerPlayerComponent = ExecutionerPlayerComponent.KEY.get(player);
      if (executionerPlayerComponent.targetSelected)
        return;
      if (payload.target() != null) {
        Player targetPlayer = player.serverLevel().getPlayerByUUID(payload.target());
        if (targetPlayer != null && targetPlayer != player && targetPlayer.level() == player.level()
            && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
          var targetRole = gameWorldComponent.getRole(targetPlayer);
          if (targetRole != null && targetRole.isInnocent()) {
            executionerPlayerComponent.setTarget(payload.target());
          } else {
            player.displayClientMessage(
                Component.translatable("message.error.executioner.invalid_target"), true);
          }
        } else {
          player.displayClientMessage(
              Component.translatable("message.error.executioner.target_not_found"), true);
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(GamblerSelectRoleC2SPacket.ID, new GamblerSelectRoleC2SPacket.Receiver());
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BroadcasterC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!GameUtils.isPlayerAliveAndSurvival(player)) {
        player.displayClientMessage(Component.translatable("message.noellesroles.fuck_death_send"), true);
        return;
      }
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (gameWorldComponent == null || !gameWorldComponent.isRunning()) {
        return;
      }
      if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)
          || (player.hasEffect(ModEffects.TIME_STOP)
              && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
        return;
      }
      String message = payload.message();
      if (message == null || message.length() > 256) {
        return;
      }
      SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY.get(player);
      SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(player);
      if (gameWorldComponent.isRole(player, ModRoles.IMITATOR)) {
        if (!gameWorldComponent.isSkillAvailable || player.hasEffect(ModEffects.SAFE_TIME)) {
          return;
        }
        org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent imitComp = org.agmas.noellesroles.component.ModComponents.IMITATOR
            .get(player);
        if (!payload.onlySave()) {
          if (message.isBlank()) {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.broadcaster.empty").withStyle(ChatFormatting.RED), true);
            return;
          }
          imitComp.useMessageAbility(player, message);
        }
        return;
      }
      if (gameWorldComponent.isRole(player, ModRoles.BROADCASTER)) {
        BroadcasterPlayerComponent comp = BroadcasterPlayerComponent.KEY.get(player);
        boolean onlySave = payload.onlySave();
        if (onlySave) {
          comp.setStoredStr(message);
          return;
        }
        if (!gameWorldComponent.isSkillAvailable || player.hasEffect(ModEffects.SAFE_TIME)) {
          return;
        }
        if (comp.remainingUses <= 0) {
          player.displayClientMessage(
              Component.translatable("message.noellesroles.broadcaster.no_uses").withStyle(ChatFormatting.RED), true);
          return;
        }
        if (message.isBlank()) {
          player.displayClientMessage(
              Component.translatable("message.noellesroles.broadcaster.empty").withStyle(ChatFormatting.RED), true);
          return;
        }
        if (playerShopComponent.balance < 50) {
          player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds"), true);
          comp.setStoredStr(message);
          player.connection.send(new ClientboundSoundPacket(
              BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
              SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
              0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
          return;
        }
        comp.remainingUses--;
        comp.setStoredStr("");
        playerShopComponent.balance -= 50;
        playerShopComponent.sync();
        Noellesroles.LOGGER.info("[Broadcaster] {} sent broadcast: {}", player.getName().getString(), message);
        for (ServerPlayer targetPlayer : Objects.requireNonNull(player.getServer()).getPlayerList().getPlayers()) {
          org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
              Component.translatable("message.noellesroles.broadcaster.general",
                  Component.literal(message).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GREEN));
          net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(targetPlayer, packet);
        }
        abilityPlayerComponent.cooldown = 0;
        abilityPlayerComponent.sync();
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.ABILITY_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))
        return;
      RoleSkill.beginUseShifted(context.player());
    });
    ServerPlayNetworking.registerGlobalReceiver(UnifiedSkillInputC2SPacket.ID, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME)) { return; }
      RoleSkill.beginUse(context.player(), payload.target(), payload.slot(), payload.phase(), payload.forceShifted());
    });
    ServerPlayNetworking.registerGlobalReceiver(UnifiedSkillSelectC2SPacket.ID,
        (payload, context) -> RoleSkill.selectSkill(context.player(), payload.slot()));
    ServerPlayNetworking.registerGlobalReceiver(AbilityWithTargetC2SPacket.ID, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME)) { return; }
      RoleSkill.beginUseShiftedWithTarget(context.player(), payload.target());
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.INSANE_KILLER_ABILITY_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.INSANE_KILLER, true, false))
        return;
      var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      if (!RoleSkill.beforeUse(player, ModRoles.INSANE_KILLER))
        return;
      InsaneKillerPlayerComponent component = InsaneKillerPlayerComponent.KEY.get(player);
      if (component.cooldown > 0 && !component.isActive)
        return;
      component.toggleAbility();
      component.sync();
      RoleSkill.afterUse(player, ModRoles.INSANE_KILLER);
    });
    ServerPlayNetworking.registerGlobalReceiver(RecorderC2SPacket.TYPE, RecorderC2SPacket::handle);
    ServerPlayNetworking.registerGlobalReceiver(MercenaryContractSignC2SPacket.TYPE, MercenaryContractSignC2SPacket::handle);
    ServerPlayNetworking.registerGlobalReceiver(FireAxeStabPayload.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(player))
        return;
      if (!player.isCreative() && !ServerPacketPreconditions.canCombatAction(player, true))
        return;
      if (!(player.serverLevel().getEntity(payload.target()) instanceof ServerPlayer target)
          || target == player || target.level() != player.level())
        return;
      if (target.distanceToSqr(player) > 9.0 || !player.hasLineOfSight(target))
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(target)) {
        player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.target_dead")
                .withStyle(ChatFormatting.RED), true);
        return;
      }
      var stack = player.getMainHandItem();
      if (!stack.is(ModItems.FIRE_AXE)) { return; }
      if (stack.getDamageValue() > 0) {
        player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.not_full_durability")
                .withStyle(ChatFormatting.RED), true);
        return;
      }
      if (player.getCooldowns().isOnCooldown(ModItems.FIRE_AXE)) {
        player.displayClientMessage(Component.translatable("item.noellesroles.fire_axe.on_cooldown")
                .withStyle(ChatFormatting.RED), true);
        return;
      }
      if (!player.isCreative()) { stack.hurtAndBreak(3, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND); }
      if (!player.isCreative()) { player.getCooldowns().addCooldown(ModItems.FIRE_AXE, 60 * 20); }
      GameUtils.killPlayer(target, true, player, org.agmas.noellesroles.content.item.FireAxeItem.DEATH_REASON_FIRE_AXE);
      target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
      player.swing(InteractionHand.MAIN_HAND);
      if (SRE.REPLAY_MANAGER != null) {
        SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(),
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ModItems.FIRE_AXE));
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MONITOR_MARK_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.MONITOR, true, true))
        return;
      MonitorPlayerComponent monitorComponent = MonitorPlayerComponent.KEY.get(player);
      if (monitorComponent.canUseAbility()) {
        if (payload.target() != null && !payload.target().equals(player.getUUID())) {
          Player targetPlayer = player.serverLevel().getPlayerByUUID(payload.target());
          if (targetPlayer != null && targetPlayer.level() == player.level()
              && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
            if (monitorComponent.markTarget(payload.target())) {
              player.displayClientMessage(Component.translatable("message.noellesroles.monitor.marked",
                  targetPlayer.getName().getString()).withStyle(ChatFormatting.AQUA), true);
            } else {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.monitor.target_not_found"), true);
            }
          } else {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.monitor.target_not_found"), true);
          }
        }
      } else {
        player.displayClientMessage(Component.translatable("message.noellesroles.monitor.cooldown",
            String.format("%.1f", monitorComponent.getCooldownSeconds())), true);
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.WATER_GHOST_SKILL_PACKET,
        org.agmas.noellesroles.packet.WaterGhostUseSkillC2SPacket::handle);
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.CREEPER_ABILITY_PACKET,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canUseRoleSkill(player, BounsRoles.CREEPER, true, false))
            return;
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          CreeperPlayerComponent creeperComponent = CreeperPlayerComponent.KEY.get(player);
          creeperComponent.ignite();
        });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SwapperFrontSwapC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SWAPPER, true, false))
            return;
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          ModComponents.SWAPPER.get(player).frontSwap(player);
        });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.SHADOW_FALCON_ABILITY_PACKET,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SHADOW_FALCON, true, false))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          ShadowFalconPlayerComponent shadowFalconComponent = ShadowFalconPlayerComponent.KEY.get(player);
          if (player.isShiftKeyDown()) {
            shadowFalconComponent.removeJetpack();
            return;
          }
          shadowFalconComponent.useAbility();
        });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.PILOT_REMOVE_JETPACK_PACKET,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canUseRoleSkill(player, null, true, false))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (gameWorldComponent.isRole(player, ModRoles.PILOT)) {
            PilotPlayerComponent pilotComponent = PilotPlayerComponent.KEY.get(player);
            pilotComponent.removeJetpack();
          } else if (gameWorldComponent.isRole(player, ModRoles.SHADOW_FALCON)) {
            ShadowFalconPlayerComponent shadowFalconComponent = ShadowFalconPlayerComponent.KEY.get(player);
            shadowFalconComponent.removeJetpack();
          }
        });
    ServerPlayNetworking.registerGlobalReceiver(PartyKillerC2SPacket.TYPE, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.PARTY_KILLER, true, false))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(
            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      if (payload.targetPlayer() == null) {
        player.displayClientMessage(Component.translatable("message.noellesroles.party.no_target"), true);
        return;
      }
      Player target = player.serverLevel().getPlayerByUUID(payload.targetPlayer());
      if (target == null || target == player || target.level() != player.level()
          || !GameUtils.isPlayerAliveAndSurvival(target)) {
        player.displayClientMessage(Component.translatable("message.noellesroles.party.target_not_found"), true);
        return;
      }
      SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
      if (!ability.canUseAbility()) {
        player.displayClientMessage(
            Component.translatable("message.noellesroles.ability_cooldown").withStyle(ChatFormatting.RED), true);
        return;
      }
      ability.setCooldown(35 * 20);
      ability.sync();
      PartyPlayerComponent pc = PartyPlayerComponent.KEY.get(player);
      int threshold = pc.getThreshold();
      HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(target);
      buzz.apply(4 * 60 * 20, 1);
      pc.addAffectedTarget(target.getUUID());
      pc.schedulePartySound(6 * 20);
      pc.sync();
      if (pc.getCount() >= threshold) {
        PartyPlayerComponent.triggerPartyTime((ServerLevel) player.level(), player);
        pc.clearCount();
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(PelicanEatC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.PELICAN, true, false))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(
            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent comp = org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent.KEY
          .get(player);
      if (player.isShiftKeyDown()) {
        comp.releaseLast();
      } else {
        ServerPlayer target = null;
        double closest = 2.15D * 2.15D;
        for (ServerPlayer p : player.serverLevel().getPlayers(p -> p != player && GameUtils.isPlayerAliveAndSurvival(p))) {
          double dist = player.distanceToSqr(p);
          if (dist < closest && player.hasLineOfSight(p)) {
            closest = dist;
            target = p;
          }
        }
        if (target != null) {
          comp.tryEat(target);
        } else {
          player.displayClientMessage(
              Component.translatable("message.noellesroles.pelican.no_target").withStyle(ChatFormatting.RED), true);
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canCombatAction(player, true))
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED))
            return;
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isSkillAvailable)
            return;
          org.agmas.noellesroles.game.roles.innocence.fool.PrayerHandler.startPrayer(player);
        });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.memberLeaveMeeting(player);
        });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.submitVote(player, payload.votedFor());
        });
    ServerPlayNetworking.registerGlobalReceiver(ShortShotgunEquipPayload.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (player.level().isClientSide || !GameUtils.isPlayerAliveAndSurvival(player)) return;
      if (!player.getMainHandItem().is(ModItems.SHORT_SHOTGUN) && !player.getOffhandItem().is(ModItems.SHORT_SHOTGUN)) return;
      if (!io.wifi.starrailexpress.network.ServerPacketPreconditions.allowRateLimited(player.getUUID(), "short_shotgun_equip", 300L)) return;
      player.level().playSound(null, player.blockPosition(), NRSounds.SHOTGUNU_COCK, SoundSource.PLAYERS, 1.0F, 1.0F);
    });
    ServerPlayNetworking.registerGlobalReceiver(ZeroOneFiveShootPayload.ID, new ZeroOneFiveShootPayload.Receiver());
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.BUILDER_ABILITY_PACKET,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.BUILDER, true, false))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          org.agmas.noellesroles.game.roles.innocence.builder.BuilderPlayerComponent builderComponent = org.agmas.noellesroles.component.ModComponents.BUILDER
              .get(player);
          if (payload.shiftDown()) {
            builderComponent.switchMode();
            return;
          }
          boolean used = builderComponent.isBuildMode()
              ? builderComponent.useBuildAbility()
              : builderComponent.useDemolishAbility();
          if (used) {
            ConfigWorldComponent.onPlayerUsedSkill(player);
          }
        });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORTICIAN_TOGGLE_MODE_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.MORTICIAN_BODYMAKER, true, true))
        return;
      MorticianBodyMakerPlayerComponent morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
      if (morticianComponent != null) { morticianComponent.toggleMode(); }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.IMITATOR_SWITCH_SLOT_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.IMITATOR, true, true))
        return;
      org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent imitatorComponent = org.agmas.noellesroles.component.ModComponents.IMITATOR
          .get(player);
      if (imitatorComponent != null) { imitatorComponent.switchSlot(); }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORTICIAN_CREATE_BODY_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!GameUtils.isPlayerAliveAndSurvival(player)) return;
      if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)
          || (player.hasEffect(ModEffects.TIME_STOP)
              && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
        return;
      }
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (gameWorldComponent == null || !gameWorldComponent.isRunning())
        return;
      if (gameWorldComponent.isRole(player, ModRoles.MORTICIAN_BODYMAKER)) {
        MorticianBodyMakerPlayerComponent morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
        if (morticianComponent == null)
          return;
        if (player.hasEffect(ModEffects.SAFE_TIME)) {
          morticianComponent.bodyCreationCooldown = MorticianBodyMakerPlayerComponent.BODY_CREATION_COOLDOWN;
          morticianComponent.sync();
          return;
        }
        if (!gameWorldComponent.isSkillAvailable) { return; }
        if (!morticianComponent.canCreateBody()) {
          player.displayClientMessage(Component.translatable("message.noellesroles.mortician_bodymaker.cooldown",
                      (morticianComponent.bodyCreationCooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
          return;
        }
        if (payload.targetUuid() == null || payload.deathReason() == null || payload.deathReason().isBlank()) {
          return;
        }
        net.minecraft.resources.ResourceLocation parsedReason = net.minecraft.resources.ResourceLocation
            .tryParse(payload.deathReason());
        if (parsedReason == null || !GameConstants.DeathReasons.getAllDeathReasons().contains(parsedReason)) {
          return;
        }
        Player targetPlayer = player.serverLevel().getPlayerByUUID(payload.targetUuid());
        if (!(targetPlayer instanceof ServerPlayer targetSp) || targetSp.level() != player.level()) {
          player.displayClientMessage(
              Component.translatable("message.noellesroles.mortician_bodymaker.create_body.target_not_found")
                  .withStyle(ChatFormatting.RED), true);
          return;
        }
        morticianComponent.createBody(targetSp, parsedReason.toString());
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.EmbalmerC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.EMBALMER, true, true))
        return;
      var comp = org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPlayerComponent.KEY.get(player);
      if (comp.masqueradeCooldown > 0) {
        player.displayClientMessage(
            Component.translatable("message.noellesroles.embalmer.cooldown", (comp.masqueradeCooldown + 19) / 20)
                .withStyle(ChatFormatting.RED), true);
        return;
      }
      java.util.List<ServerPlayer> players = player.serverLevel().getPlayers(
          p2 -> !p2.isSpectator() && !WorldModifierComponent.KEY.get(p2.level()).isModifier(p2, SEModifiers.JEB_));
      if (players.size() < 2) {
        player.displayClientMessage(
            Component.translatable("message.noellesroles.embalmer.need_at_least_2_players")
                .withStyle(ChatFormatting.RED), true);
        return;
      }
      java.util.Map<UUID, UUID> swaps = new java.util.LinkedHashMap<>();
      java.util.Map<UUID, Float> pitches = new java.util.HashMap<>();
      java.util.List<UUID> uuids = new java.util.ArrayList<>();
      for (var p : players)
        uuids.add(p.getUUID());
      java.util.Collections.shuffle(uuids, new java.util.Random());
      for (int i = 0; i < uuids.size(); i++) {
        UUID from = players.get(i).getUUID();
        UUID to = uuids.get(i);
        if (from.equals(to))
          to = uuids.get((i + 1) % uuids.size());
        swaps.put(from, to);
        pitches.put(from, 0.7F + (new java.util.Random().nextFloat() * 0.6F));
      }
      comp.skinSwaps = swaps;
      comp.voicePitches = new ConcurrentHashMap<>(pitches);
      comp.masqueradeActive = true;
      comp.masqueradeTicksLeft = org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPlayerComponent.MASQUERADE_DURATION;
      comp.masqueradeCooldown = org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPlayerComponent.MASQUERADE_COOLDOWN;
      comp.sync();
      for (ServerPlayer p : player.serverLevel().getPlayers(p2 -> true)) {
        p.playNotifySound(SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.MASTER, 1.0F, 1.0F);
      }
      EmbalmerSkinSwapS2CPacket swapPacket = new EmbalmerSkinSwapS2CPacket(swaps, pitches,
          org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPlayerComponent.MASQUERADE_DURATION);
      for (ServerPlayer p : player.serverLevel().getPlayers(p2 -> true)) { ServerPlayNetworking.send(p, swapPacket); }
      player.displayClientMessage(
          Component.translatable("message.noellesroles.embalmer.activated").withStyle(ChatFormatting.DARK_PURPLE), true);
    });
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SkincrawlerC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SKINCRAWLER, true, true))
        return;
      var comp = org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent.KEY.get(player);
          if (comp.stealCooldown > 0) {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.cooldown", (comp.stealCooldown + 19) / 20)
                    .withStyle(ChatFormatting.RED), true);
            return;
          }
          io.wifi.starrailexpress.content.entity.PlayerBodyEntity body = null;
          for (io.wifi.starrailexpress.content.entity.PlayerBodyEntity b : player.serverLevel().getEntitiesOfClass(
              io.wifi.starrailexpress.content.entity.PlayerBodyEntity.class, player.getBoundingBox().inflate(3.0D))) {
            if (b.getPlayerUuid() != null && !b.getPlayerUuid().equals(player.getUUID())) {
              body = b;
              break;
            }
          }
          if (body != null) {
            UUID prev = comp.stolenSkin != null ? comp.stolenSkin : player.getUUID();
            comp.stolenSkin = body.getPlayerUuid();
            body.getComponent().setSkinUuid(prev);
            comp.stealCooldown = org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent.STEAL_COOLDOWN;
            for (ServerPlayer p : player.serverLevel().getPlayers(p2 -> true)) {
              ServerPlayNetworking.send(p,
                  new org.agmas.noellesroles.packet.SkincrawlerSkinS2CPacket(player.getUUID(), comp.stolenSkin));
            }
            comp.sync();
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.0f);
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.stolen").withStyle(ChatFormatting.GOLD), true);
          } else {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.no_body").withStyle(ChatFormatting.RED), true);
          }
        });
  }
  private static boolean isChefCookableFood(ItemStack food) {
    if (food.is(ModItems.FOOD_STUFF))
      return false;
    if (food.getItem() instanceof CocktailItem)
      return false;
    if (food.has(ModDataComponentTypes.COOKED))
      return false;
    return food.has(DataComponents.FOOD);
  }
  private static int shrinkMatchingItems(Player player, Predicate<ItemStack> predicate, int count) {
    int remaining = count;
    for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
      ItemStack stack = player.getInventory().getItem(i);
      if (stack.isEmpty() || !predicate.test(stack))
        continue;
      int toShrink = Math.min(remaining, stack.getCount());
      stack.shrink(toShrink);
      remaining -= toShrink;
      if (stack.isEmpty()) { player.getInventory().setItem(i, ItemStack.EMPTY); }
    }
    player.containerMenu.broadcastChanges();
    player.inventoryMenu.slotsChanged(player.getInventory());
    return count - remaining;
  }
}
