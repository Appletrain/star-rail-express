// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SkillExecutionService.Result;
import io.wifi.starrailexpress.api.SkillExtensions;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.game.roles.innocence.jade_general.JadeGeneralPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.recaller.RecallerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wizard.WizardPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.game.roles.vigilante.ghost_eye.GhostEyePlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.ProblemScreenOpenC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role_data.vigilante.HoanMeirinRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;
import java.util.UUID;
public class AbilityHandler {
    static void registerExtensions() {
        var id = Noellesroles.id("skills");
        SkillExtensions.registerRestrictions(id, new SkillExtensions.Restrictions() {
            @Override public boolean blocksInput(ServerPlayer player, boolean possessed) {
                return player.hasEffect(ModEffects.SKILL_FREEZED)
                        || (!possessed && player.hasEffect(ModEffects.SKILL_BANED))
                        || (player.hasEffect(ModEffects.TIME_STOP) && !TimeStopEffect.canMovePlayers.contains(player.getUUID()));
            }

            @Override public boolean blocksCast(ServerPlayer player, boolean possessed) {
                return !possessed && player.hasEffect(ModEffects.SAFE_TIME);
            }

            @Override public boolean consumeFailure(ServerPlayer player) {
                return SpellbreakerPlayerComponent.consumePendingSkillFail(player);
            }
        });
        SkillExtensions.registerTarget(ModRoles.EXAMPLER_ID, AbilityHandler::executeTargeted);
        SkillExtensions.registerTarget(ModRoles.IMITATOR_ID, AbilityHandler::executeTargeted);
        SkillExtensions.registerFallback(id, AbilityHandler::executeFallback);
    }

    public static void handler(ServerPlayer player) { handler(player, false); }
    private static ServerPlayer findKickTarget(ServerPlayer player, double range) {
        net.minecraft.world.phys.Vec3 self = player.position();
        float yawRad = (float) Math.toRadians(player.getYRot());
        net.minecraft.world.phys.Vec3 forward = new net.minecraft.world.phys.Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
        ServerPlayer best = null;
        double bestDist = Double.MAX_VALUE;
        for (ServerPlayer p : player.serverLevel().players()) {
            if (p == player || !GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            double dx = p.getX() - self.x;
            double dz = p.getZ() - self.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > range)
                continue;
            if (Math.abs(p.getY() - self.y) > 2.0)
                continue;
            if (dist > 1.0e-4) {
                double dot = (forward.x * dx + forward.z * dz) / dist;
                if (dot < 0.25D)
                    continue;
            }
            if (dist < bestDist) {
                bestDist = dist;
                best = p;
            }
        }
        return best;
    }
    private static net.minecraft.world.phys.Vec3 horizontalLookDirection(ServerPlayer player, ServerPlayer target) {
        net.minecraft.world.phys.Vec3 look = player.getLookAngle();
        double dx = look.x;
        double dz = look.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0e-4) {
            dx = target.getX() - player.getX();
            dz = target.getZ() - player.getZ();
            len = Math.sqrt(dx * dx + dz * dz);
        }
        if (len < 1.0e-4) { return new net.minecraft.world.phys.Vec3(0, 0, 1); }
        return new net.minecraft.world.phys.Vec3(dx / len, 0, dz / len);
    }
    public static void handler(ServerPlayer player, boolean possessed) {
        tryHandle(player, possessed);
    }
    private static boolean canUse(ServerPlayer player, boolean possessed) {
        if (RoleSkill.blockForSpectator(player, possessed)) return false;
        var game = SREGameWorldComponent.KEY.get(player.level());
        return game.isSkillAvailable && game.getRole(player) != null
                && (possessed || !player.hasEffect(ModEffects.SAFE_TIME))
                && !SpellbreakerPlayerComponent.consumePendingSkillFail(player);
    }
    public static boolean tryHandle(ServerPlayer player, boolean possessed) {
        return canUse(player, possessed) && executeFallback(player).succeeded();
    }
    @org.jetbrains.annotations.ApiStatus.Internal
    public static Result executeFallback(ServerPlayer player) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        var abilityPlayerComponent = SREAbilityPlayerComponent.KEY.get(player);
        if (gameWorldComponent.isRole(player, RedHouseRoles.HOAN_MEIRIN)) {
            var cca = RoleData.getOrCreate(HoanMeirinRoleData.class, player);
            if (cca != null) {
                if (player.hasEffect(MobEffects.LEVITATION)) {
                    player.removeEffect(MobEffects.LEVITATION);
                    player.displayClientMessage(
                            Component.translatable("hud.hoan_meirin.ability_stop").withStyle(ChatFormatting.AQUA), true);
                    return Result.SUCCESS;
                }
                if (cca.cooldown > 0) { return Result.COOLDOWN; }
                player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10 * 20, 1, true, false, true));
                player.displayClientMessage(
                        Component.translatable("hud.hoan_meirin.ability_activated").withStyle(ChatFormatting.GREEN), true);
                cca.setCooldown(60 * 20);
                return Result.SUCCESS;
            }
            return Result.BLOCKED;
        }
        if (gameWorldComponent.isRole(player, ModRoles.EXAMPLER)) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) { return Result.BLOCKED; }
            if (abilityPlayerComponent.hasCooldown()) { return Result.COOLDOWN; }
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            if (shop.balance < 300) {
                player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", 300)
                                .withStyle(ChatFormatting.RED), true);
                return Result.INSUFFICIENT_RESOURCES;
            }
            List<ServerPlayer> targets = player.serverLevel().players().stream()
                    .filter(sp -> GameUtils.isPlayerAliveAndSurvival(sp) && !sp.hasEffect(ModEffects.SAFE_TIME))
                    .toList();
            if (targets.isEmpty()) { return Result.INVALID_TARGET; }
            shop.award(-300, LedgerCategory.MODIFIER_EFFECT);
            long now = player.serverLevel().getGameTime();
            for (ServerPlayer sp : targets) {
                io.wifi.starrailexpress.network.ServerPacketPreconditions.issueForcedProblemSet(sp.getUUID(), now, 20L * 90L);
                org.agmas.noellesroles.packet.MinigameSessions.open(sp, org.agmas.noellesroles.packet.MinigameChallenge.Kind.FORCED, net.minecraft.core.BlockPos.ZERO, null, 3);
                ServerPlayNetworking.send(sp, new ProblemScreenOpenC2SPacket(true, 3));
            }
            abilityPlayerComponent.setCooldown(180 * 20);
            return Result.SUCCESS;
        }
        if (gameWorldComponent.isRole(player, ModRoles.GLITCH_ROBOT)) {
            if (!RoleUtils.isPlayerHasFreeSlot(player)) {
                player.displayClientMessage(Component.translatable("message.hotbar.full").withStyle(ChatFormatting.RED), true);
                return Result.INSUFFICIENT_RESOURCES;
            }
            if (!player.getSlot(103).get().is(ModItems.NIGHT_VISION_GLASSES)) {
                player.displayClientMessage(
                        Component.translatable("info.glitch_robot.noglasses_on_head").withStyle(ChatFormatting.RED), true);
                return Result.REJECTED;
            }
            if (!RoleUtils.insertStackInFreeSlot(player, player.getSlot(103).get().copy())) return Result.INSUFFICIENT_RESOURCES;
            player.getInventory().armor.set(3, ItemStack.EMPTY);
            player.displayClientMessage(Component.translatable("info.glitch_robot.take_off_glasses.success")
                            .withStyle(ChatFormatting.GREEN), true);
            player.removeEffect(MobEffects.NIGHT_VISION);
            return Result.SUCCESS;
        }
        if (gameWorldComponent.isRole(player, ModRoles.DIVER)) {
            boolean removedAny = false;
            ItemStack headItem = player.getSlot(103).get();
            if (!headItem.isEmpty()) {
                ItemStack copy = headItem.copy();
                if (!RoleUtils.insertStackInFreeSlot(player, copy)) {
                    player.drop(copy, false);
                }
                player.getInventory().armor.set(3, ItemStack.EMPTY);
                removedAny = true;
            }
            ItemStack feetItem = player.getSlot(100).get();
            if (!feetItem.isEmpty()) {
                ItemStack copy = feetItem.copy();
                if (!RoleUtils.insertStackInFreeSlot(player, copy)) {
                    player.drop(copy, false);
                }
                player.getInventory().armor.set(0, ItemStack.EMPTY);
                removedAny = true;
            }
            if (removedAny) {
                player.displayClientMessage(Component.translatable("info.diver.remove_equipment.success")
                                .withStyle(ChatFormatting.GREEN), true);
                player.removeEffect(MobEffects.WATER_BREATHING);
                player.removeEffect(MobEffects.DOLPHINS_GRACE);
            } else {
                player.displayClientMessage(Component.translatable("info.diver.no_equipment").withStyle(ChatFormatting.RED),
                        true);
            }
            return Result.handled(removedAny);
        }
        if (gameWorldComponent.isRole(player, ModRoles.LEON)) {
            if (abilityPlayerComponent.hasCooldown()) return Result.COOLDOWN;
            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            ServerPlayer victim = findKickTarget(player, cfg.leonKickRange);
            if (victim != null) {
                net.minecraft.world.phys.Vec3 dir = horizontalLookDirection(player, victim);
                victim.knockback(cfg.leonKickKnockback, -dir.x, -dir.z);
                net.minecraft.world.phys.Vec3 kickVel = victim.getDeltaMovement();
                victim.setDeltaMovement(kickVel.x, kickVel.y * 0.4D, kickVel.z);
                victim.hurtMarked = true;
                victim.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(victim));
                int slowTicks = (int) (cfg.leonKickSlowSeconds * 20);
                victim.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, 2));
                player.level().playSound(null, victim.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                abilityPlayerComponent.setCooldown(GameConstants.getInTicks(0, cfg.leonKickCooldown));
                player.displayClientMessage(Component.translatable("message.noellesroles.leon.kick_hit")
                                .withStyle(ChatFormatting.AQUA), true);
            } else {
                player.displayClientMessage(Component.translatable("message.noellesroles.leon.kick_miss")
                                .withStyle(ChatFormatting.GRAY), true);
            }
            return victim == null ? Result.INVALID_TARGET : Result.SUCCESS;
        }
        if (gameWorldComponent.isRole(player, ModRoles.MORPHLING)) {
            if (abilityPlayerComponent.hasCooldown()) return Result.COOLDOWN;
            if (!GameUtils.isPlayerAliveAndSurvival(player)) { return Result.BLOCKED; }
            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
            net.minecraft.server.level.ServerLevel level = player.serverLevel();
            org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent morphComp = org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent.KEY
                    .get(player);
            List<ServerPlayer> aliveOthers = level.players().stream()
                    .filter(p -> GameUtils.isPlayerAliveAndSurvival(p) && !p.getUUID().equals(player.getUUID())).toList();
            UUID skin;
            if (!aliveOthers.isEmpty()) {
                skin = aliveOthers.get(level.random.nextInt(aliveOthers.size())).getUUID();
            } else {
                skin = (morphComp.morphTicks > 0 && morphComp.disguise != null)
                        ? morphComp.disguise
                        : player.getUUID();
            }
            float yaw = player.getYRot();
            double rad = Math.toRadians(yaw);
            double dx = -Math.sin(rad);
            double dz = Math.cos(rad);
            org.agmas.noellesroles.content.entity.MorphlingKnifeDummyEntity dummy = new org.agmas.noellesroles.content.entity.MorphlingKnifeDummyEntity(
                    org.agmas.noellesroles.init.ModEntities.MORPHLING_KNIFE_DUMMY, level);
            dummy.setPos(player.getX() + dx * 1.5D, player.getY(), player.getZ() + dz * 1.5D);
            dummy.setup(player, skin, GameConstants.getInTicks(0, cfg.morphlingDummyLifetime), yaw);
            if (!level.addFreshEntity(dummy)) return Result.REJECTED;
            level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.2f);
            abilityPlayerComponent.setCooldown(GameConstants.getInTicks(0, cfg.morphlingDummyCooldown));
            player.displayClientMessage(Component.translatable("message.noellesroles.morphling.dummy_spawned")
                            .withStyle(ChatFormatting.GREEN), true);
            return Result.SUCCESS;
        }
        if (gameWorldComponent.isRole(player, ModRoles.RECALLER)) {
            if (abilityPlayerComponent.hasCooldown()) { return Result.COOLDOWN; }
            RecallerPlayerComponent recallerPlayerComponent = RecallerPlayerComponent.KEY.get(player);
            SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(player);
            if (!recallerPlayerComponent.placed) {
                if (!recallerPlayerComponent.trySetPosition()) return Result.REJECTED;
                abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
                        NoellesRolesConfig.HANDLER.instance().recallerMarkCooldown);
                abilityPlayerComponent.sync();
            } else if (playerShopComponent.balance >= 100) {
                if (!recallerPlayerComponent.tryTeleport()) return Result.INVALID_TARGET;
                playerShopComponent.mutateBalance(-100, LedgerCategory.ROLE_SKILL_COST,
                        org.agmas.noellesroles.Noellesroles.id("skill"), null);
                abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
                        NoellesRolesConfig.HANDLER.instance().recallerTeleportCooldown);
                abilityPlayerComponent.sync();
            } else {
                player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", 100)
                                .withStyle(ChatFormatting.RED), true);
                return Result.INSUFFICIENT_RESOURCES;
            }
            return Result.SUCCESS;
        }
        if (gameWorldComponent.isRole(player, ModRoles.JADE_GENERAL)) {
            if (abilityPlayerComponent.hasCooldown()) return Result.COOLDOWN;
            JadeGeneralPlayerComponent jadeGeneral = ModComponents.JADE_GENERAL.get(player);
            if (jadeGeneral.useSkill()) {
                abilityPlayerComponent.cooldown = GameConstants.getInTicks(0, 35);
                abilityPlayerComponent.sync();
                return Result.SUCCESS;
            }
            return Result.REJECTED;
        }
        if (isGhostEyeRole(gameWorldComponent, player)) {
            if (abilityPlayerComponent.hasCooldown()) return Result.COOLDOWN;
            GhostEyePlayerComponent ghostEye = ModComponents.GHOST_EYE.get(player);
            if (ghostEye.deployDomain()) {
                abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
                        NoellesRolesConfig.HANDLER.instance().ghostEyeDomainCooldown);
                abilityPlayerComponent.sync();
                player.displayClientMessage(Component.translatable("message.noellesroles.ghost_eye.domain_deployed")
                                .withStyle(ChatFormatting.DARK_AQUA), true);
                return Result.SUCCESS;
            }
            return Result.REJECTED;
        }
        if (gameWorldComponent.isRole(player, ModRoles.WIZARD)) {
            WizardPlayerComponent wizard = ModComponents.WIZARD.get(player);
            return Result.handled(wizard.quickCast(wizard.selectedSpell));
        }
        if (gameWorldComponent.isRole(player, ModRoles.RAVEN)) {
            RavenPlayerComponent raven = ModComponents.RAVEN.get(player);
            if (raven.isHunting()) {
                raven.returnFromHunt();
                return Result.SUCCESS;
            }
            return Result.handled(raven.useAbility());
        }
        if (gameWorldComponent.isRole(player, ModRoles.CAKE_MAKER)) {
            return Result.handled(ModComponents.CAKE_MAKER.get(player).useSmoker());
        }
        if (gameWorldComponent.isRole(player, ModRoles.ADVENTURER)) {
            return Result.handled(ModComponents.ADVENTURER.get(player).tryUseWaypointAbility());
        }
        if (gameWorldComponent.isRole(player, ModRoles.OLDMAN)) {
            if (player.getVehicle() != null && player.getVehicle() instanceof WheelchairEntity we) {
                if (player.getCooldowns().isOnCooldown(ModItems.WHEELCHAIR)) { return Result.COOLDOWN; }
                var chairDurability = Math.max(1, we.getDurability());
                var safePos = we.position().add(0, 0.25, 0);
                we.stopBoost();
                player.stopRiding();
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.hurtMarked = true;
                player.teleportTo(player.serverLevel(), safePos.x, safePos.y, safePos.z, player.getYRot(), player.getXRot());
                we.discard();
                var it = ModItems.WHEELCHAIR.getDefaultInstance();
                it.setDamageValue(Math.max(0, it.getMaxDamage() - chairDurability));
                RoleUtils.giveOrDropItem(player, it);
                player.getCooldowns().addCooldown(ModItems.WHEELCHAIR, 40);
                player.displayClientMessage(
                        Component.translatable("message.oldman.get_back").withStyle(ChatFormatting.GOLD), true);
                return Result.SUCCESS;
            }
            return Result.REJECTED;
        }
        if (gameWorldComponent.isRole(player, ModRoles.NOSTALGIST)) {
            return Result.handled(ModComponents.NOSTALGIST.get(player).beginManualCollapse(player));
        }
        return Result.UNHANDLED;
    }
    public static void handlerWithTarget(ServerPlayer player, UUID targetUUID) { handlerWithTarget(player, targetUUID, false); }
    public static void handlerWithTarget(ServerPlayer player, UUID targetUUID, boolean possessed) {
        tryHandleWithTarget(player, targetUUID, possessed);
    }
    public static boolean tryHandleWithTarget(ServerPlayer player, UUID targetUUID, boolean possessed) {
        return canUse(player, possessed) && executeTargeted(player, targetUUID).succeeded();
    }
    @org.jetbrains.annotations.ApiStatus.Internal
    public static Result executeTargeted(ServerPlayer player, UUID targetUUID) {
        if (RoleCatalogBridgeSpi.isBlocked(player, targetUUID, Noellesroles.id("ability"))) return Result.INVALID_TARGET;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        var abilityPlayerComponent = SREAbilityPlayerComponent.KEY.get(player);
        if (gameWorldComponent.isRole(player, ModRoles.EXAMPLER)) {
            if (targetUUID == null || targetUUID.equals(player.getUUID()))
                return Result.INVALID_TARGET;
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                return Result.BLOCKED;
            if (abilityPlayerComponent.hasCooldown()) { return Result.COOLDOWN; }
            Player target = player.serverLevel().getPlayerByUUID(targetUUID);
            if (!(target instanceof ServerPlayer sp) || sp == player || sp.level() != player.level()
                    || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SAFE_TIME))
                return Result.INVALID_TARGET;
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            if (shop.balance < 100) {
                player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds")
                                .withStyle(ChatFormatting.RED), true);
                return Result.INSUFFICIENT_RESOURCES;
            }
            shop.award(-100, LedgerCategory.MODIFIER_EFFECT);
            long now = player.serverLevel().getGameTime();
            io.wifi.starrailexpress.network.ServerPacketPreconditions.issueForcedProblemSet(player.getUUID(), now, 20L * 90L);
            io.wifi.starrailexpress.network.ServerPacketPreconditions.issueForcedProblemSet(sp.getUUID(), now, 20L * 90L);
            org.agmas.noellesroles.packet.MinigameSessions.open(player, org.agmas.noellesroles.packet.MinigameChallenge.Kind.FORCED, net.minecraft.core.BlockPos.ZERO, null, 2);
            ServerPlayNetworking.send(player, new ProblemScreenOpenC2SPacket(true, 2));
            org.agmas.noellesroles.packet.MinigameSessions.open(sp, org.agmas.noellesroles.packet.MinigameChallenge.Kind.FORCED, net.minecraft.core.BlockPos.ZERO, null, 2);
            ServerPlayNetworking.send(sp, new ProblemScreenOpenC2SPacket(true, 2));
            abilityPlayerComponent.setCooldown(90 * 20);
            return Result.SUCCESS;
        }
        return Result.UNHANDLED;
    }
    private static boolean isGhostEyeRole(SREGameWorldComponent gameWorldComponent, Player player) {
        if (gameWorldComponent == null || player == null)
            return false;
        var role = gameWorldComponent.getRole(player);
        return role != null && role.identifier().equals(ModRoles.GHOST_EYE_ID);
    }
}
