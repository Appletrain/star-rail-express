// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.rules;

import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.gui.CustomInventoryMenu;
import io.wifi.starrailexpress.contract.client.PlayerDimensionsAndRenderApi;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.screen.DetectiveInspectScreenHandler;
import org.agmas.noellesroles.client.screen.PostmanScreenHandler;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderWallPositions;
import org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.photographer.FrameState;
import org.agmas.noellesroles.game.roles.killer.dio.DIOPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.scene.MapStatusBarRuntime;
import pro.fazeclan.river.stupid_express.modifier.allergist.AllergistConsumption;

/** Installs the built-in world and modifier policies during the same bootstrap as role components. */
public final class BuiltinWorldRules implements RoleWorldRules {
    private BuiltinWorldRules() {}

    public static Map<ResourceLocation, RoleInteractionHooks.Interaction> interactions() {
        return BuiltinInteractions.handlers();
    }

    public static Map<ResourceLocation, RoleInteractionHooks.ProjectileRule> projectiles() {
        return BuiltinProjectiles.handlers();
    }

    public static RoleWorldRules activate() {
        FrameState.initialize();
        RoleBehaviorEvents.INPUT_FROZEN.register(player -> {
            var split = SplitPersonalityComponent.KEY.getNullable(player);
            return split != null && split.getMainPersonality() != null
                    && split.getCurrentActivePerson() != null
                    && split.getTemporaryRevivalStartTick() <= 0
                    && !split.isDeath()
                    && !split.isCurrentlyActive();
        });
        PlayerDimensionsAndRenderApi.DIMENSIONS.register((player, pose, dimensions) -> {
            if (!LeatherPigPlayerComponent.isDisguised(player)) return dimensions;
            return dimensions.withEyeHeight(Math.min(dimensions.eyeHeight(), LeatherPigPlayerComponent.PIG_EYE_HEIGHT));
        });
        return new BuiltinWorldRules();
    }

    @Override public boolean blockContainer(AbstractContainerMenu menu, Player player) {
        if (SRE.isLobby || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        return !(menu instanceof CustomInventoryMenu || menu instanceof InventoryMenu
                || menu instanceof PostmanScreenHandler || menu instanceof DetectiveInspectScreenHandler
                || menu.getClass().getPackageName().contains("supplementaries"));
    }

    @Override public Boolean invisibleTo(Player viewee, Player viewer) {
        if (viewee.level().isClientSide()
                && PlayerDimensionsAndRenderApi.HIDE_PLAYER.invoker().test(viewee)) {
            return true;
        }
        if (SRE.isLobby)
            return null;
        if (viewer.isCreative() && viewer.hasPermissions(2)) {
            return false;
        }
        var gamecca = SREGameWorldComponent.getInstance(viewer.level());
        if (!gamecca.isRunning())
            return null;
        if (viewee != viewer && !viewer.isSpectator() && viewee.hasEffect(ModEffects.WRAITH_DIMENSION)) {
            if (viewee.hasEffect(ModEffects.WRAITH_MANIFEST)
                    || org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent
                            .canPerceiveWraith(viewer)) {
                return false;
            }
            return true;
        }
        if (!viewee.isInvisible())
            return null;
        if (!viewer.isSpectator()) {
            if (gamecca.isKillerTeam(viewee) && gamecca.isKillerTeam(viewer) && gamecca.canSeeKillerTeammate(viewer)) {
                return false;
            } else { return true; }
        }
        var deathPenaltyComponent = ModComponents.DEATH_PENALTY.getNullable(viewer);
        if (deathPenaltyComponent != null && deathPenaltyComponent.hasPenalty()) {
            return true;
        }
        return null;
    }

    @Override public boolean invisible(Player player) {
        if (player.level().isClientSide() && PlayerDimensionsAndRenderApi.HIDE_PLAYER.invoker().test(player)) return true;
        var state = GhostStateComponent.KEY.getNullable(player);
        return state != null && state.isGhost;
    }

    @Override public boolean seeInvisible(Player player) {
        var state = GhostStateComponent.KEY.getNullable(player);
        return state != null && state.isGhost;
    }

    @Override public boolean hideSteps(Player player) {
        if (SRE.isLobby) return false;
        if (player.hasEffect(ModEffects.FOOTSTEP_VANISH)) return true;
        if (!player.isInvisible()) return false;
        var role = CollisionRuntimeCache.getPlayerRole(player);
        return role == ModRoles.WIND_YAOSE || role == ModRoles.NOSTALGIST;
    }

    @Override public boolean frozen(ServerPlayer player) {
        return TimeStopEffect.isPlayerFrozen(player);
    }

    @Override public void onFrozenMovePacket(ServerPlayer player,
            net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet) {
        TimeStopEffect.onFrozenMovePacket(player, packet);
    }

    @Override public boolean swapHands(Player player) {
        return player.getMainHandItem().is(ModItems.STALKER_KNIFE_OFFHAND);
    }

    @Override public boolean swimming(Player player) {
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIO)) return false;
        var dio = DIOPlayerComponent.KEY.getNullable(player);
        return dio != null && dio.isFeeding;
    }

    @Override public void consumed(Player player, ItemStack stack) {
        vegetarian(player, stack);
        AllergistConsumption.consume(player);
    }

    private static void vegetarian(Player player, ItemStack stack) {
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

    @Override public boolean interceptDeath(Player player) {
        if (GameUtils.isPlayerAliveAndSurvival(player)) {
            final var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent != null) {
                if (gameWorldComponent.isRunning()) {
                    player.setHealth(20.0F);
                    Player killerPlayer = player.getLastAttacker() instanceof Player kp ? kp : null;
                    if (killerPlayer != null && killerPlayer != player
                            && player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                        if (killerPlayer.hasEffect(org.agmas.noellesroles.init.ModEffects.SAFE_TIME)
                                || gameWorldComponent.getModeRuntime().isInOpeningSafeTime(sl)) {
                            return true;
                        }
                    }
                    GameUtils.killPlayer(player, false, killerPlayer, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                    return true;
                }
            }
        }
        return false;
    }

    @Override public void playerTick(ServerPlayer player) {
        if (SRE.isLobby) return;
        BuiltinProjectiles.tick(player);
    }

    @Override public boolean blockAttack(ServerPlayer attacker, Entity target) {
        if (!SRE.isLobby && ProductionBalance.stalkerAttack(attacker, target)) return true;
        if (RoleInteractionHooks.of(attacker).serverAttack(attacker, target)) return true;
        if (!SRE.isLobby && !attacker.isCreative() && !attacker.isSpectator()
                && attacker.getMainHandItem().is(org.agmas.noellesroles.init.ModItems.SP_KNIFE)) {
            return true;
        }
        Entity resolvedTarget = target;
        if (!attacker.isCreative() && target instanceof org.agmas.noellesroles.content.entity.WheelchairEntity wc
                && wc.getRider() != null) {
            resolvedTarget = wc.getRider();
        }
        if (!(resolvedTarget instanceof Player victim) || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(victim)) return false;
        var role = SREGameWorldComponent.KEY.get(attacker.level()).getRole(attacker);
        return role != null && role.cannotKnifeLeftClick()
                && (attacker.getMainHandItem().is(TMMItems.KNIFE)
                        || attacker.getMainHandItem().is(org.agmas.noellesroles.init.ModItems.SP_KNIFE));
    }

    @Override public boolean arrowHit(AbstractArrow arrow, EntityHitResult hit) {
        return BuiltinProjectiles.hit(arrow, hit);
    }

    @Override public void arrowLanded(AbstractArrow arrow, BlockHitResult hit) {
        BuiltinProjectiles.landed(arrow, hit);
    }

    @Override public boolean allowProjectileAmmo(Player player, ItemStack weaponStack, ItemStack ammoStack) {
        return BuiltinProjectiles.canUsePoisonArrow(player, ammoStack);
    }

    @Override public ItemStack findAllowedProjectileAmmo(Player player, ItemStack weaponStack) {
        return BuiltinProjectiles.findAllowedProjectileAmmo(player, weaponStack);
    }

    @Override public boolean blockRestrictedWeaponUse(ServerPlayer player, ItemStack weaponStack) {
        return BuiltinProjectiles.blockRestrictedWeaponUse(player, weaponStack);
    }

    @Override public void snowballHit(ServerPlayer player) {
        MapStatusBarRuntime.addWarmth(player, -2);
    }

    @Override public void checkBarriers(Projectile self) {
        Level level = self.level();
        if (level.isClientSide) return;
        if (self.isRemoved() || !BuilderWallPositions.hasWallsInLevel(level)) return;
        Vec3 currentPos = self.position();
        Vec3 delta = self.getDeltaMovement();
        Vec3 nextPos = currentPos.add(delta);
        double steps = Math.max(1, Math.ceil(currentPos.distanceTo(nextPos) * 2));
        double invSteps = 1.0 / steps;
        for (int i = 0; i <= steps; i++) {
            double t = i * invSteps;
            double x = currentPos.x + (nextPos.x - currentPos.x) * t;
            double y = currentPos.y + (nextPos.y - currentPos.y) * t;
            double z = currentPos.z + (nextPos.z - currentPos.z) * t;
            BlockPos checkPos = BlockPos.containing(x, y, z);
            if (BuilderWallPositions.isWallAt(level, checkPos)) {
                self.discard();
                return;
            }
        }
    }

    @Override public void saveFrame(Entity frame, CompoundTag tag) { FrameState.save(frame, tag); }

    @Override public void loadFrame(Entity frame, CompoundTag tag) { FrameState.load(frame, tag); }
}
