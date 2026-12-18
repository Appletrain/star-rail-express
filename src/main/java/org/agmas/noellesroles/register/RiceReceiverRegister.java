// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.register;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.screen.DetectiveInspectScreenHandler;
import org.agmas.noellesroles.client.screen.PostmanScreenHandler;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ayayaya.AyayayaPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.locksmith_inspiration.LocksmithInspirationComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.telegrapher.TelegrapherPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.killer.conspirator.ConspiratorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.GreatDetectiveRevealC2SPacket;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import static org.agmas.noellesroles.RicesRoleRhapsody.*;
public class RiceReceiverRegister {
    private static final int VETERAN_DASH_COOLDOWN_TICKS = 60 * 20;
    private static final double VETERAN_DASH_SPEED = 1.25D;
    public static void registerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(LOCK_GAME_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!GameUtils.isPlayerAliveAndSurvival(player) && !player.isCreative()) return;
            if (!player.isCreative() && !ServerPacketPreconditions.canCombatAction(player, true)) return;
            Level world = player.level();
            if (payload.pos() == null || !world.isLoaded(payload.pos()) || !world.isLoaded(payload.pos().below())) return;
            if (payload.pos().distToCenterSqr(player.position()) > 64.0) return;
            if (LockEntityManager.getInstance().getLockEntity(payload.pos()) == null) return;
            if (!(world.getEntity(payload.entityId()) instanceof LockEntity lockEntity)
                    || !lockEntity.isAlive()
                    || lockEntity.blockPosition().distSqr(payload.pos()) > 9.0) {
                return;
            }
            ItemStack lockPick = player.getItemInHand(InteractionHand.MAIN_HAND);
            boolean isLockPick = false;
            for (var item : LockEntityManager.getInstance().getCanBeUsedToUnLock()) {
                if (lockPick.is(item)) { isLockPick = true; break; }
            }
            if (!isLockPick) return;
            if (payload.result()) {
                player.displayClientMessage(Component.translatable("message.lock.unlock").withStyle(ChatFormatting.GREEN), true);
                context.server().execute(() -> player.playNotifySound(SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5f, 2f));
                LockEntityManager.getInstance().removeLockEntity(payload.pos(), payload.entityId());
                BlockEntity blockEntity = world.getBlockEntity(payload.pos().below());
                if (blockEntity instanceof DoorBlockEntity door) { LockEntityManager.lockNearByDoors(door, world, false); }
            } else {
                boolean broke = !lockPick.is(ModItems.MASTER_KEY) && !player.isCreative()
                        && player.getRandom().nextFloat() < 0.30f;
                if (broke) {
                    lockPick.shrink(1);
                    context.server().execute(() -> {
                        player.playNotifySound(SoundEvents.ANVIL_DESTROY, SoundSource.BLOCKS, 0.5f, 1f);
                    });
                    player.displayClientMessage(
                            Component.translatable("message.lock.failed").withStyle(ChatFormatting.RED), true);
                } else {
                    context.server().execute(() -> {
                        player.playNotifySound(SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.5f, 0.8f);
                    });
                    player.displayClientMessage(
                            Component.translatable("message.lock.failed_not_broken").withStyle(ChatFormatting.RED), true);
                }
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(KEY_FORGE_GAME_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!GameUtils.isPlayerAliveAndSurvival(player) && !player.isCreative()) return;
            if (!player.isCreative() && !ServerPacketPreconditions.canCombatAction(player, true)) return;
            int difficulty = payload.difficulty();
            if (difficulty < 1 || difficulty > 6) { return; }
            int inspirationCost;
            switch (difficulty) {
                case 1:
                    inspirationCost = 2;
                    break;
                case 2:
                    inspirationCost = 3;
                    break;
                case 3:
                    inspirationCost = 4;
                    break;
                case 4:
                    inspirationCost = 7;
                    break;
                case 5:
                    inspirationCost = 8;
                    break;
                case 6:
                    inspirationCost = 9;
                    break;
                default:
                    inspirationCost = 0;
                    break;
            }
            ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack offHand = player.getItemInHand(InteractionHand.OFF_HAND);
            InteractionHand consumeHand = null;
            if (mainHand.is(ModItems.NOELL_KEY_BLANK)) {
                consumeHand = InteractionHand.MAIN_HAND;
            } else if (offHand.is(ModItems.NOELL_KEY_BLANK)) { consumeHand = InteractionHand.OFF_HAND; }
            if (consumeHand == null) { return; }
            LocksmithInspirationComponent inspirationComponent = ModComponents.LOCKSMITH_INSPIRATION.get(player);
            if (!player.isCreative() && !inspirationComponent.consumeInspiration(inspirationCost)) {
                player.displayClientMessage(Component.translatable("message.noellesroles.locksmith.inspiration_insufficient",
                                inspirationCost, inspirationComponent.getInspirationPoints()).withStyle(ChatFormatting.RED),
                        true);
                return;
            }
            ItemStack keyBlank = player.getItemInHand(consumeHand);
            if (!player.isCreative()) { keyBlank.shrink(1); }
            if (!payload.success()) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.key_forge.failed").withStyle(ChatFormatting.RED), true);
                return;
            }
            ItemStack reward = switch (difficulty) {
                case 1 -> ModItems.MASTER_KEY_P.getDefaultInstance();
                case 2 -> TMMItems.IRON_DOOR_KEY.getDefaultInstance();
                case 3 -> TMMItems.CROWBAR.getDefaultInstance();
                case 4 -> ModItems.MASTER_KEY.getDefaultInstance();
                case 5 -> TMMItems.LOCKPICK.getDefaultInstance();
                case 6 -> ModItems.NOELL_ARTISAN_KEY.getDefaultInstance();
                default -> ItemStack.EMPTY;
            };
            if (reward.isEmpty()) { return; }
            if (!player.addItem(reward)) { player.drop(reward, false); }
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.key_forge.success").withStyle(ChatFormatting.GREEN), true);
        });
        ServerPlayNetworking.registerGlobalReceiver(CONSPIRATOR_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.CONSPIRATOR, true, true))
                return;
            if (payload.targetPlayer() == null || payload.targetPlayer().equals(player.getUUID()))
                return;
            Player target = player.serverLevel().getPlayerByUUID(payload.targetPlayer());
            if (target == null || target == player || target.level() != player.level()
                    || !GameUtils.isPlayerAliveAndSurvival(target))
                return;
            if (payload.roleId() == null || payload.roleId().isEmpty())
                return;
            ResourceLocation roleId = ResourceLocation.tryParse(payload.roleId());
            if (roleId == null)
                return;
            ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack offHand = player.getItemInHand(InteractionHand.OFF_HAND);
            boolean hasPage = mainHand.is(ModItems.CONSPIRACY_PAGE) || offHand.is(ModItems.CONSPIRACY_PAGE);
            if (!hasPage)
                return;
            ConspiratorPlayerComponent component = ModComponents.CONSPIRATOR.get(player);
            component.makeGuess(payload.targetPlayer(), roleId);
            if (mainHand.is(ModItems.CONSPIRACY_PAGE)) {
                mainHand.shrink(1);
            } else if (offHand.is(ModItems.CONSPIRACY_PAGE)) { offHand.shrink(1); }
        });
        ServerPlayNetworking.registerGlobalReceiver(TELEGRAPHER_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, null, true, true))
                return;
            if (payload.message() == null || payload.message().length() > 256)
                return;
            String message = payload.message().trim();
            if (message.isEmpty())
                return;
            if (message.length() > 15) {
                message = message.substring(0, 15);
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld.isRole(player, ModRoles.IMITATOR)) {
                org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent imitComp =
                        org.agmas.noellesroles.component.ModComponents.IMITATOR.get(player);
                imitComp.useMessageAbility(player, message);
                return;
            }
            if (!gameWorld.isRole(player, BounsRoles.TELEGRAPHER))
                return;
            TelegrapherPlayerComponent telegrapherComp = ModComponents.TELEGRAPHER.get(player);
            telegrapherComp.sendAnonymousMessage(message);
        });
        ServerPlayNetworking.registerGlobalReceiver(POSTMAN_PACKET, (payload, context) -> {
            ServerPlayer sender = context.player();
            if (!ServerPacketPreconditions.canCombatAction(sender, true))
                return;
            AyayayaPlayerComponent postmanComp = ModComponents.AYAYAYA.get(sender);
            switch (payload.action()) {
                case OPEN_DELIVERY -> {
                    if (!sender.getMainHandItem().is(ModItems.DELIVERY_BOX)
                            && !sender.getOffhandItem().is(ModItems.DELIVERY_BOX))
                        return;
                    if (sender.getCooldowns().isOnCooldown(ModItems.DELIVERY_BOX))
                        return;
                    if (payload.targetPlayer() == null || payload.targetPlayer().equals(sender.getUUID()))
                        return;
                    Player target = sender.serverLevel().getPlayerByUUID(payload.targetPlayer());
                    if (!(target instanceof ServerPlayer serverTarget) || serverTarget == sender
                            || serverTarget.level() != sender.level()
                            || !GameUtils.isPlayerAliveAndSurvival(serverTarget)
                            || serverTarget.hasEffect(ModEffects.SAFE_TIME)
                            || io.wifi.starrailexpress.api.TargetSelectionFilter.isServerTargetBlocked(sender, serverTarget.getUUID()))
                        return;
                    if (sender.distanceToSqr(serverTarget) > 36.0)
                        return;
                    AyayayaPlayerComponent targetComp = ModComponents.AYAYAYA.get(serverTarget);
                    if (postmanComp.isDeliveryActive() || targetComp.isDeliveryActive())
                        return;
                    postmanComp.startDelivery(payload.targetPlayer(), serverTarget.getName().getString());
                    targetComp.receiveDelivery(sender.getUUID(), sender.getName().getString());
                    sender.openMenu(
                            new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<java.util.UUID>() {
                                @Override public Component getDisplayName() {
                                    return Component.translatable("screen.noellesroles.postman.title");
                                }
                                @Override public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId,
                                        net.minecraft.world.entity.player.Inventory playerInventory, Player player) {
                                    return new PostmanScreenHandler(syncId, playerInventory, payload.targetPlayer());
                                }
                                @Override public java.util.UUID getScreenOpeningData(ServerPlayer player) {
                                    return payload.targetPlayer();
                                }
                            });
                    final java.util.UUID postmanUuid = sender.getUUID();
                    serverTarget.openMenu(
                            new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<java.util.UUID>() {
                                @Override public Component getDisplayName() {
                                    return Component.translatable("screen.noellesroles.postman.title");
                                }
                                @Override public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId,
                                        net.minecraft.world.entity.player.Inventory playerInventory, Player player) {
                                    return new PostmanScreenHandler(syncId, playerInventory, postmanUuid);
                                }
                                @Override public java.util.UUID getScreenOpeningData(ServerPlayer player) {
                                    return postmanUuid;
                                }
                            });
                }
                case SET_ITEM -> {
                    // Server container TradeSlot syncs item changes directly; ignore untrusted client ItemStack payloads
                }
                case CONFIRM -> {
                    if (!postmanComp.isDeliveryActive())
                        return;
                    if (postmanComp.deliveryTarget == null) {
                        closeAndCancelDelivery(sender, postmanComp, null, null);
                        return;
                    }
                    Player target = sender.serverLevel().getPlayerByUUID(postmanComp.deliveryTarget);
                    if (!(target instanceof ServerPlayer serverTarget) || serverTarget.level() != sender.level()
                            || !GameUtils.isPlayerAliveAndSurvival(serverTarget)) {
                        closeAndCancelDelivery(sender, postmanComp, null, null);
                        return;
                    }
                    AyayayaPlayerComponent targetComp = ModComponents.AYAYAYA.get(serverTarget);
                    if (!targetComp.isDeliveryActive() || !sender.getUUID().equals(targetComp.deliveryTarget)) {
                        closeAndCancelDelivery(sender, postmanComp, serverTarget, null);
                        return;
                    }
                    boolean isPostman = !postmanComp.isReceiver;
                    if (isPostman) {
                        postmanComp.senderConfirmed = true;
                        targetComp.senderConfirmed = true;
                    } else {
                        postmanComp.targetConfirmed = true;
                        targetComp.targetConfirmed = true;
                    }
                    postmanComp.sync();
                    targetComp.sync();
                    if (postmanComp.senderConfirmed && postmanComp.targetConfirmed) {
                        ServerPlayer postmanPlayer = isPostman ? sender : serverTarget;
                        ServerPlayer receiverPlayer = isPostman ? serverTarget : sender;
                        if (!(postmanPlayer.containerMenu instanceof PostmanScreenHandler pmMenu)
                                || !(receiverPlayer.containerMenu instanceof PostmanScreenHandler rcMenu)) {
                            closeAndCancelDelivery(sender, postmanComp, serverTarget, targetComp);
                            return;
                        }
                        if (!SREItemUtils.hasItem(postmanPlayer, ModItems.DELIVERY_BOX)) {
                            closeAndCancelDelivery(sender, postmanComp, serverTarget, targetComp);
                            return;
                        }
                        ItemStack postmanItem = pmMenu.takeTradeItem();
                        ItemStack targetItem = rcMenu.takeTradeItem();
                        consumeDeliveryBox(postmanPlayer);
                        postmanComp.init();
                        targetComp.init();
                        if (!targetItem.isEmpty()) postmanPlayer.getInventory().placeItemBackInInventory(targetItem);
                        if (!postmanItem.isEmpty()) receiverPlayer.getInventory().placeItemBackInInventory(postmanItem);
                        sender.closeContainer();
                        serverTarget.closeContainer();
                    }
                }
                case CANCEL -> {
                    if (!postmanComp.isDeliveryActive())
                        return;
                    ServerPlayer serverTarget = postmanComp.deliveryTarget != null
                            && sender.serverLevel().getPlayerByUUID(postmanComp.deliveryTarget) instanceof ServerPlayer sp
                                    ? sp
                                    : null;
                    AyayayaPlayerComponent targetComp = serverTarget != null
                            ? ModComponents.AYAYAYA.get(serverTarget)
                            : null;
                    closeAndCancelDelivery(sender, postmanComp, serverTarget, targetComp);
                }
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(DETECTIVE_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.AGENT, true, true))
                return;
            AgentPlayerComponent component = ModComponents.AGENT.get(player);
            if (!component.canUseAbility()) {
                player.displayClientMessage(Component.translatable("message.noellesroles.detective.on_cooldown",
                                String.format("%.1f", component.getCooldownSeconds())), true);
                return;
            }
            SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
            if (shopComponent.balance < AgentPlayerComponent.INSPECT_COST) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.detective.insufficient_funds"), true);
                return;
            }
            if (payload.targetUuid() == null) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.detective.invalid_target"), true);
                return;
            }
            if (payload.targetUuid().equals(player.getUUID())) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.detective.cannot_inspect_self"), true);
                return;
            }
            Player target = player.serverLevel().getPlayerByUUID(payload.targetUuid());
            if (!(target instanceof ServerPlayer serverTarget) || serverTarget.level() != player.level()
                    || !GameUtils.isPlayerAliveAndSurvival(serverTarget)
                    || player.distanceToSqr(serverTarget) > 25.0
                    || io.wifi.starrailexpress.api.TargetSelectionFilter.isServerTargetBlocked(player, serverTarget.getUUID())) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.detective.invalid_target"), true);
                return;
            }
            shopComponent.award(-AgentPlayerComponent.INSPECT_COST, LedgerCategory.MODIFIER_EFFECT);
            component.setCooldown(AgentPlayerComponent.INSPECT_COOLDOWN);
            component.startInspecting(serverTarget);
            player.openMenu(
                    new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<java.util.UUID>() {
                        @Override public Component getDisplayName() {
                            return Component.translatable("container.noellesroles.detective.inspect", serverTarget.getName());
                        }
                        @Override public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId,
                                net.minecraft.world.entity.player.Inventory playerInventory, Player menuPlayer) {
                            return new DetectiveInspectScreenHandler(syncId, playerInventory, serverTarget);
                        }
                        @Override public java.util.UUID getScreenOpeningData(ServerPlayer opener) {
                            return serverTarget.getUUID();
                        }
                    });
        });
        ServerPlayNetworking.registerGlobalReceiver(GreatDetectiveRevealC2SPacket.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.GREAT_DETECTIVE, true, true))
                return;
            if (payload.killer() == null
                    || io.wifi.starrailexpress.api.TargetSelectionFilter.isServerTargetBlocked(player, payload.killer()))
                return;
            GreatDetectivePlayerComponent comp = GreatDetectivePlayerComponent.KEY.get(player);
            if (comp.clueCount(payload.killer()) < 3)
                return;
            if (comp.hasRevealedDistance(payload.killer()))
                return;
            int distance = -1;
            Player killer = player.serverLevel().getPlayerByUUID(payload.killer());
            if (killer != null && killer.level() == player.level() && GameUtils.isPlayerAliveAndSurvival(killer)) {
                distance = (int) Math.round(player.distanceTo(killer));
            }
            comp.setRevealedDistance(payload.killer(), distance);
            player.displayClientMessage(Component.translatable("message.noellesroles.great_detective.target_locked")
                            .withStyle(ChatFormatting.AQUA), true);
        });
        ServerPlayNetworking.registerGlobalReceiver(BOXER_ABILITY_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.FIGHTER, true, true))
                return;
            BoxerPlayerComponent boxerComponent = ModComponents.FIGHTER.get(player);
            if (boxerComponent.useAbility()) {
                ConfigWorldComponent.onPlayerUsedSkill(player);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(STALKER_GAZE_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (payload.gazing()) {
                if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.STALKER, true, true))
                    return;
            } else if (!ServerPacketPreconditions.isInRunningMatchAlive(player)) {
                return;
            }
            StalkerPlayerComponent stalkerComp = ModComponents.STALKER.get(player);
            if (!stalkerComp.isActiveStalker() || stalkerComp.phase > 2)
                return;
            if (payload.gazing()) {
                boolean started = !stalkerComp.isGazing;
                stalkerComp.startGazing();
                if (started && stalkerComp.isGazing) {
                    ConfigWorldComponent.onPlayerUsedSkill(player);
                }
            } else { stalkerComp.stopGazing(); }
        });
        ServerPlayNetworking.registerGlobalReceiver(STALKER_DASH_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (payload.charging()) {
                if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.STALKER, true, true))
                    return;
            } else if (!ServerPacketPreconditions.isInRunningMatchAlive(player)) {
                return;
            }
            StalkerPlayerComponent stalkerComp = ModComponents.STALKER.get(player);
            if (!stalkerComp.isActiveStalker() || stalkerComp.phase != 3 || !stalkerComp.dashModeActive)
                return;
            if (payload.charging()) {
                if (!stalkerComp.isCharging && !stalkerComp.isDashing && stalkerComp.dashCooldown <= 0) {
                    stalkerComp.startCharging();
                    if (stalkerComp.isCharging) {
                        ConfigWorldComponent.onPlayerUsedSkill(player);
                    }
                }
            } else { stalkerComp.releaseCharge(); }
        });
        ServerPlayNetworking.registerGlobalReceiver(ATHLETE_ABILITY_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.ATHLETE, true, true))
                return;
            AthletePlayerComponent athleteComponent = ModComponents.ATHLETE.get(player);
            if (athleteComponent.useAbility()) {
                ConfigWorldComponent.onPlayerUsedSkill(player);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(ADMIRER_GAZE_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (payload.gazing()) {
                if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.ADMIRER, true, true))
                    return;
            } else if (!ServerPacketPreconditions.isInRunningMatchAlive(player)) {
                return;
            }
            AdmirerPlayerComponent admirerComp = ModComponents.ADMIRER.get(player);
            if (!admirerComp.isActiveAdmirer())
                return;
            if (payload.gazing()) {
                boolean started = !admirerComp.isGazing;
                admirerComp.startGazing();
                if (started && admirerComp.isGazing) {
                    ConfigWorldComponent.onPlayerUsedSkill(player);
                }
            } else { admirerComp.stopGazing(); }
        });
        ServerPlayNetworking.registerGlobalReceiver(TRAPPER_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.TRAPPER, true, true))
                return;
            TrapperPlayerComponent trapperComp = ModComponents.TRAPPER.get(player);
            if (trapperComp.tryPlaceTrap()) {
                ConfigWorldComponent.onPlayerUsedSkill(player);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(TRAPPER_SWITCH_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.TRAPPER, true, true))
                return;
            TrapperPlayerComponent trapperComp = ModComponents.TRAPPER.get(player);
            trapperComp.switchTrapType();
        });
        ServerPlayNetworking.registerGlobalReceiver(STAR_ABILITY_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SUPERSTAR, true, true))
                return;
            SuperStarPlayerComponent starComp = ModComponents.STAR.get(player);
            if (starComp.useAbility()) {
                ConfigWorldComponent.onPlayerUsedSkill(player);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(SINGER_ABILITY_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.SINGER, true, true))
                return;
            SingerPlayerComponent singerComp = ModComponents.SINGER.get(player);
            singerComp.useAbility();
        });
        ServerPlayNetworking.registerGlobalReceiver(VETERAN_DASH_PACKET, (payload, context) -> {
            handleVeteranDash(context.player());
        });
        ServerPlayNetworking.registerGlobalReceiver(PSYCHOLOGIST_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.PSYCHOLOGIST, true, true))
                return;
            if (payload.targetUuid() == null) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.psychologist.invalid_target"), true);
                return;
            }
            Player target = player.serverLevel().getPlayerByUUID(payload.targetUuid());
            if (target == null || target.level() != player.level()
                    || (!target.getUUID().equals(player.getUUID())
                        && io.wifi.starrailexpress.api.TargetSelectionFilter.isServerTargetBlocked(player, target.getUUID()))) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.psychologist.invalid_target"), true);
                return;
            }
            PsychologistPlayerComponent psychComp = ModComponents.PSYCHOLOGIST.get(player);
            if (target.getUUID().equals(player.getUUID()) && psychComp.isHealing) {
                psychComp.stopHealing("message.noellesroles.psychologist.cancelled");
                return;
            }
            if (psychComp.startHealing(target)) {
                ConfigWorldComponent.onPlayerUsedSkill(player);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(PUPPETEER_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!ServerPacketPreconditions.canUseRoleSkill(player, null, true, true))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.get(player);
            boolean isPuppeteer = gameWorld.isRole(player, ModRoles.PUPPETEER);
            boolean isActivePuppeteer = puppeteerComp.isActivePuppeteer();
            if (!isPuppeteer && !isActivePuppeteer) { return; }
            switch (payload.action()) {
                case USE_PUPPET -> {
                    if (puppeteerComp.phase == 2 && puppeteerComp.canUsePuppetAbility()) {
                        puppeteerComp.usePuppetAbility();
                        ConfigWorldComponent.onPlayerUsedSkill(player);
                    }
                }
                case RETURN_TO_BODY -> {
                    if (puppeteerComp.isControllingPuppet) { puppeteerComp.returnToBody(false); }
                }
            }
        });
    }
    private static void handleVeteranDash(ServerPlayer player) {
        if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.VETERAN, true, true)) { return; }
        if (!VeteranKnifeHandler.isHeldKnife(player.getMainHandItem())
                && !VeteranKnifeHandler.isHeldKnife(player.getOffhandItem())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.veteran_dash.no_knife")
                            .withStyle(ChatFormatting.RED), true);
            return;
        }
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
        if (ability.cooldown > 0) {
            player.displayClientMessage(Component.translatable("message.noellesroles.veteran_dash.cooldown",
                            String.format("%.1f", ability.cooldown / 20.0F)).withStyle(ChatFormatting.RED), true);
            return;
        }
        Vec3 direction = getVeteranDashDirection(player);
        if (direction.lengthSqr() < 1.0E-4D) { return; }
        Vec3 current = player.getDeltaMovement();
        Vec3 dashMotion = new Vec3(direction.x * VETERAN_DASH_SPEED, current.y, direction.z * VETERAN_DASH_SPEED);
        player.setDeltaMovement(dashMotion);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), dashMotion));
        player.level().playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
        ability.setCooldown(VETERAN_DASH_COOLDOWN_TICKS);
        ConfigWorldComponent.onPlayerUsedSkill(player);
    }
    private static Vec3 getVeteranDashDirection(ServerPlayer player) {
        Vec3 movement = player.getDeltaMovement();
        Vec3 horizontal = new Vec3(movement.x, 0.0D, movement.z);
        if (horizontal.lengthSqr() < 0.0025D) {
            Vec3 look = player.getLookAngle();
            horizontal = new Vec3(look.x, 0.0D, look.z);
        }
        if (horizontal.lengthSqr() < 1.0E-4D) { return Vec3.ZERO; }
        return horizontal.normalize();
    }
    private static void closeAndCancelDelivery(ServerPlayer player, AyayayaPlayerComponent comp,
            @Nullable ServerPlayer partner, @Nullable AyayayaPlayerComponent partnerComp) {
        if (player.containerMenu instanceof PostmanScreenHandler pmMenu) {
            ItemStack held = pmMenu.takeTradeItem();
            if (!held.isEmpty()) {
                player.getInventory().placeItemBackInInventory(held);
            }
            player.closeContainer();
        }
        if (partner != null && partner.containerMenu instanceof PostmanScreenHandler partnerMenu) {
            ItemStack held = partnerMenu.takeTradeItem();
            if (!held.isEmpty()) {
                partner.getInventory().placeItemBackInInventory(held);
            }
            partner.closeContainer();
        }
        if (partnerComp != null && partnerComp.isDeliveryActive()) {
            partnerComp.init();
        }
        if (comp.isDeliveryActive()) {
            comp.init();
        }
    }
    private static void consumeDeliveryBox(Player postmanPlayer) {
        SREItemUtils.clearItem(postmanPlayer, ModItems.DELIVERY_BOX, 1);
    }
}
