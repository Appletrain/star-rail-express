// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init.events;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.StandardRevolverItem;
import io.wifi.starrailexpress.event.*;
import org.agmas.noellesroles.CustomWinnerClass;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.rules.*;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.events.OnShopPurchase;
import org.agmas.noellesroles.events.OnVendingMachinesBuyItems;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerComponent;
import org.agmas.noellesroles.game.roles.killer.conspirator.ConspiratorKilledPlayer;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHandler;
import org.agmas.noellesroles.game.roles.neutral.cupid.CupidPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent;
import org.agmas.noellesroles.TrueKillerFinder;
import org.agmas.noellesroles.game.roles.neutral.mafia.GodfatherComponent;
import org.agmas.noellesroles.handler.THEventHandler;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.EntityClearUtils;
import org.agmas.noellesroles.utils.MapScanner;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.PlayerStatsBeforeRefugee;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import java.util.*;
public class NRInteractionEvents {
    public static void register() {
        registerUseEntityCallbacks();
        registerUseItemCallback();
        registerShopEvents();
        registerChatEvents();
        registerDropRules();
        registerMiscRules();
        registerRoleComponentEvents();
        registerOtherEvents();
    }
    private static void registerUseEntityCallbacks() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide || hand != InteractionHand.MAIN_HAND)
                return InteractionResult.PASS;
            if (CakeMakerComponent.isSmokerInteractionEntity(entity)) {
                UUID ownerId = CakeMakerComponent.getSmokerOwner(entity);
                if (ownerId != null && ownerId.equals(player.getUUID())) {
                    if (ModComponents.CAKE_MAKER.get(player).addIngredient(player, entity)) {
                        return InteractionResult.SUCCESS;
                    }
                }
            }
            if (CakeMakerComponent.isCakeInteractionEntity(entity)) {
                if (player.isSpectator())
                    return InteractionResult.PASS;
                UUID ownerId = CakeMakerComponent.getCakeOwner(entity);
                if (ownerId != null) {
                    ServerPlayer cakeOwner = world.getServer().getPlayerList().getPlayer(ownerId);
                    if (cakeOwner != null) {
                        if (ModComponents.CAKE_MAKER.get(cakeOwner).eat(entity, (ServerPlayer) player)) {
                            return InteractionResult.SUCCESS;
                        }
                    }
                }
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, interactionHand, entity, entityHitResult) -> {
            if (interactionHand != InteractionHand.MAIN_HAND)
                return InteractionResult.PASS;
            if (player.isSpectator())
                return InteractionResult.PASS;
            var gameC = SREGameWorldComponent.KEY.getNullable(level);
            var playerRole = gameC == null ? null : gameC.getRole(player);
            if (playerRole == null || !playerRole.isVigilanteTeam())
                return InteractionResult.PASS;
            if (HandCuffsItem.hasHandCuff(player))
                return InteractionResult.PASS;
            if (entity instanceof Player target && HandCuffsItem.hasHandCuff(target)) {
                if (!player.getMainHandItem().isEmpty())
                    return InteractionResult.PASS;
                if (level.isClientSide)
                    return InteractionResult.SUCCESS;
                var fkit = HandCuffsItem.putOffHandCuff(target);
                if (fkit == null || fkit.isEmpty())
                    return InteractionResult.FAIL;
                RoleUtils.insertStackInFreeSlot(player, fkit.copy());
                if (!player.isCreative()) {
                    player.getCooldowns().addCooldown(ModItems.HANDCUFFS, 20);
                }
                player.displayClientMessage(Component.translatable("item.noellesroles.handcuffs.put_off", target.getName())
                                .withStyle(ChatFormatting.GREEN), true);
                target.displayClientMessage(Component
                        .translatable("item.noellesroles.handcuffs.reciever_put_off", player.getName())
                        .withStyle(ChatFormatting.GREEN), true);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }
    private static void registerUseItemCallback() {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (!RoleShopHandler.isOldmanEasterEggRod(stack)) { return InteractionResultHolder.pass(stack); }
            if (RoleShopHandler.hasUsedOldmanEasterEggRod(stack)) { return InteractionResultHolder.pass(stack); }
            if (world.isClientSide()) { return InteractionResultHolder.success(stack); }
            var pig = EntityType.PIG.create(world);
            if (pig == null) { return InteractionResultHolder.fail(stack); }
            pig.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0f);
            if (pig instanceof net.minecraft.world.entity.Saddleable saddleable) {
                saddleable.equipSaddle(ItemStack.EMPTY, null);
            }
            var pigStepHeight = pig.getAttribute(Attributes.STEP_HEIGHT);
            if (pigStepHeight != null) { pigStepHeight.setBaseValue(0.5D); }
            var pigJumpStrength = pig.getAttribute(Attributes.JUMP_STRENGTH);
            if (pigJumpStrength != null) { pigJumpStrength.setBaseValue(0.0D); }
            pig.addTag(RoleShopHandler.OLDMAN_EASTER_EGG_PIG_NO_STEP_TAG);
            io.wifi.starrailexpress.api.WorldInteractionRules.protectRoleEntity(pig);
            world.addFreshEntity(pig);
            RoleShopHandler.markOldmanEasterEggRodUsed(stack);
            return InteractionResultHolder.success(stack);
        });
    }
    private static void registerShopEvents() {
        OnShopPurchase.EVENT.register((player, entry, price) -> {
            org.agmas.noellesroles.role.ModifierEffects.onStingyPurchase((ServerPlayer) player, price);
        });
        OnVendingMachinesBuyItems.EVENT.register((player, itemStack) -> {
            var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (itemStack.stack().is(ModItems.ONCE_REVOLVER)) {
                var role = gameWorldComponent.getRole(player);
                if (role != null) {
                    if (role.isInnocent() && role.canPickUpRevolver() && !role.isNeutrals()) {
                        return true;
                    } else { return false; }
                }
            }
            return true;
        });
    }
    private static void registerChatEvents() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            if (!WorldModifierComponent.KEY.get(serverPlayer.level()).isModifier(serverPlayer, SEModifiers.SPLIT_PERSONALITY))
                return true;
            var spc = SplitPersonalityComponent.KEY.get(serverPlayer);
            if (!spc.isDeath()) {
                ServerPlayer mainP = serverPlayer.server.getPlayerList().getPlayer(spc.getMainPersonality());
                ServerPlayer secondP = serverPlayer.server.getPlayerList().getPlayer(spc.getSecondPersonality());
                if (mainP == null || secondP == null)
                    return true;
                var broadcastMessage = Component.translatable("message.split_personality.broadcast_prefix",
                                Component.literal("").append(serverPlayer.getDisplayName()).withStyle(ChatFormatting.AQUA),
                                Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                        .withStyle(ChatFormatting.GOLD);
                BroadcastCommand.BroadcastMessage(mainP, broadcastMessage);
                BroadcastCommand.BroadcastMessage(secondP, broadcastMessage);
            }
            return true;
        });
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            if (serverPlayer.hasEffect(ModEffects.CHAT_BAN)) { return false; }
            return true;
        });
    }
    private static void registerDropRules() {
        DropRules.canDrop.add((player) -> {
            var mainHandItem = player.getMainHandItem();
            if (mainHandItem.is(ModItems.NEWSPAPER)) {
                if (mainHandItem.has(SREDataComponentTypes.WRITTEN_BOOK_CONTENT))
                    return true;
            }
            var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent.isRole(player, RedHouseRoles.BAKA)) {
                if (mainHandItem.is(FunnyItems.PROBLEM_SET))
                    return true;
            }
            if (gameWorldComponent.isRole(player, ModRoles.CHEF)) {
                if (mainHandItem.get(ModDataComponentTypes.COOKED) != null)
                    return true;
            }
            if (mainHandItem.is(ModItems.RADIO))
                return true;
            if (RoleShopHandler.isOldmanEasterEggRod(mainHandItem))
                return true;
            return false;
        });
    }
    private static void registerMiscRules() {
        ReplayRules.cantSendReplay.add(player -> {
            DeathPenaltyComponent component = ModComponents.DEATH_PENALTY.getNullable(player);
            if (component != null && component.hasPenalty())
                return true;
            return false;
        });
        ArmorRules.canStickArmor.add((deathInfo -> {
            String path = deathInfo.deathReason().getPath();
            return path.equals("ignited") || path.equals("broken_heart") || path.equals("hoan_meirin_lonely")
                    || path.equals("voodoo") || path.equals("shot_innocent");
        }));
        ChatHudRules.cantUseChatHud.add((p) -> {
            var deathPenalty = ModComponents.DEATH_PENALTY.getNullable(p);
            if (deathPenalty != null && deathPenalty.hasPenalty() && !deathPenalty.chatEnabled)
                return true;
            return false;
        });
        CanSeePoison.EVENT.register((player) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent.isRole((Player) player, ModRoles.BARTENDER))
                return true;
            if (gameWorldComponent.isRole((Player) player, ModRoles.POISONER))
                return true;
            return false;
        });
    }
    private static void registerRoleComponentEvents() {
        DoomedSinnerPlayerComponent.registerEvents();
        GodfatherComponent.registerEvents();
        StandardRevolverItem.registerEvents();
        RefugeeComponent.register();
        THEventHandler.registerEvents();
        NinjaPlayerComponent.registerEvents();
        org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistPlayerComponent.registerEvents();
        org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent.registerEvents();
        StalkerPlayerComponent.registerEvents();
        org.agmas.noellesroles.game.roles.killer.delayer.DelayerPlayerComponent.registerEvents();
        CupidPlayerComponent.registerEvents();
        CommanderHandler.registerChatEvent();
        InsaneKillerPlayerComponent.registerEvent();
        ConspiratorKilledPlayer.registerEvents();
        EntityClearUtils.registerResetEvent();
        org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerFrameEvents.register();
        MapScanner.registerMapScanEvent();
        CustomWinnerClass.registerCustomWinners();
        XiaoNaoHandler.registerEvent();
        org.agmas.noellesroles.game.roles.innocence.awesome_binglus.AwesomePlayerComponent.registerEvents();
        org.agmas.noellesroles.game.roles.innocence.return_traveler.ReturnTravelerPlayerComponent.registerEvents();
        TrueKillerFinder.registerEvents();
        PlayerStatsBeforeRefugee.beforeLoadFunc = (player) -> {
            ModComponents.DEATH_PENALTY.get(player).init();
        };
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (role != null && role.identifier().equals(ModRoles.INSANE_KILLER.identifier())) {
                var insaneKiller = InsaneKillerPlayerComponent.KEY.getNullable(player);
                if (insaneKiller != null) { insaneKiller.clear(); }
            }
        });
        ModRolesInitialEventRegister.register();
    }
    private static void registerOtherEvents() {
        org.agmas.noellesroles.game.roles.neutral.wayfarer.WayfarerPlayerComponent.registerEvents();
    }
}
