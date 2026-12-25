// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;
import io.wifi.starrailexpress.contract.combat.PsychoEvents;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.*;
import io.wifi.starrailexpress.event.OnGunHitEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.entity.*;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.gunfx.GunTracers;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;

import static org.agmas.noellesroles.content.item.StalkerKnifeItem.performDashOnHit;

final class BuiltinCombatHooks {
    private BuiltinCombatHooks() {}

    static void install() {
        PsychoEvents.STOPPED.register(player -> {
            var magician = TMMRoles.ROLES.get(ModRoles.MAGICIAN_ID);
            if (magician != null && SREGameWorldComponent.KEY.get(player.level()).isRole(player, magician)) {
                player.getInventory().clearOrCountMatchingItems(stack -> stack.is(ModItems.FAKE_BAT), Integer.MAX_VALUE,
                        player.inventoryMenu.getCraftSlots());
            }
        });
        WeaponCombatEvents.BEFORE_GUN_FIRE.register(WeaponCombatEvents.PHASE_ROLE_MECHANIC, BuiltinCombatHooks::gunFire);
        WeaponCombatEvents.AFTER_GUN_FIRED.register(WeaponCombatEvents.PHASE_ROLE_MECHANIC, (ctx, result, killed) -> {
            if (result.suppressTracer()) return;
            if (ctx.kind() == GunKind.SNIPER) GunTracers.broadcast(ctx.shooter(), result.resolvedTarget(), 200);
            if (ctx.kind() == GunKind.REVOLVER && ctx.weaponStack().is(TMMItemTags.GUNS)) {
                GunTracers.broadcast(ctx.shooter(), result.resolvedTarget(), 30);
            }
        });
        OnGunHitEntity.EVENT.register(BuiltinCombatHooks::hitEntity);
        WeaponCombatEvents.BEFORE_MELEE_COMBAT.register(WeaponCombatEvents.PHASE_ROLE_MECHANIC, BuiltinCombatHooks::knife);
    }

    private static FireVerdict gunFire(GunFireContext ctx, FireVerdict.Proceed current) {
        if (!(current.resolvedTarget() instanceof UndeadEntity undead) || undead.isRemoved()) {
            return current;
        }
        var shooter = ctx.shooter();
        var game = SREGameWorldComponent.KEY.getNullable(shooter.serverLevel());
        if (UndeadEntity.shouldWaiveGunCooldown(game, shooter, undead)) {
            return current.withCooldownMultiplier(0.0f);
        }
        return current;
    }

    private static boolean hitEntity(ServerPlayer player, Entity target, net.minecraft.world.item.ItemStack stack) {
        if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) return false;
        if ((!stack.is(TMMItemTags.GUNS) && !stack.is(TMMItems.SNIPER_RIFLE)) || target.isRemoved()) return false;
        if (target instanceof TripwireTrapEntity wire) {
            if (player.hasLineOfSight(wire) || player.level().clip(new ClipContext(
                    player.getEyePosition(), wire.getBoundingBox().getCenter(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
                wire.shotDown(player);
            }
        } else if (target instanceof UndeadEntity undead) {
            boolean sniper = stack.is(TMMItems.SNIPER_RIFLE);
            if (WeaponRaycastUtils.hasWeaponLineOfSight(player.level(), player, undead, sniper ? 200.0D : 65.0D, sniper)) {
                undead.shotByGun(player);
            }
        } else if (player.hasLineOfSight(target)) {
            if (target instanceof PuppeteerBodyEntity body) body.playerHurt(player, GameConstants.DeathReasons.PUPPETEER_GUN);
            else if (target instanceof PigeonEntity || target instanceof MorphlingKnifeDummyEntity) {
                target.hurt(player.damageSources().playerAttack(player), 20.0F);
            }
        }
        return false;
    }

    private static StabVerdict knife(MeleeCombatContext ctx, StabVerdict.Proceed result) {
        if (ctx.actionKind() != MeleeActionKind.KNIFE_STAB) return result;
        var player = ctx.attacker();
        var game = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
        if (game == null || !game.isRunning()) return result;
        if (result.resolvedTarget() instanceof ServerPlayer target && !result.bypassMeleeImmunity()) {
            var nostalgist = NostalgistPlayerComponent.KEY.getNullable(target);
            if (nostalgist != null && nostalgist.isActiveBackWorld()) return new StabVerdict.Cancel(false, 0, null);
        }
        int cooldown = result.resolvedCooldownTicks();
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(player.serverLevel());
        if (modifiers != null && modifiers.isModifier(player.getUUID(), TraitorAndModifiers.DESPERATE_FAITH)
                && TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.contains(player.getUUID())) {
            cooldown = Math.max(1, cooldown / 2);
        }
        if (result.resolvedTarget() instanceof PuppeteerBodyEntity body) {
            stabBody(ctx, body, game, cooldown);
            return new StabVerdict.Cancel(false, 0, null);
        }
        return new StabVerdict.Proceed(result.resolvedTarget(), cooldown, result.consumeWeaponStack(), result.bypassMeleeImmunity());
    }

    private static void stabBody(MeleeCombatContext ctx, PuppeteerBodyEntity body, SREGameWorldComponent game, int cooldown) {
        var player = ctx.attacker();
        var knife = ctx.weaponStack();
        if (body.isRemoved() || BuiltinRoleModuleHooks.get().combatBlocked(player)) return;
        boolean durability = KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                && KillerKnifeDurability.isMarkedKnife(knife);
        if (durability && KillerKnifeDurability.isDepleted(knife)) {
            player.displayClientMessage(Component.translatable("message.sre.knife.depleted").withStyle(ChatFormatting.DARK_RED), true);
            return;
        }
        var role = game.getRole(player);
        if (role == null || !role.onUseKnife(player) || body.distanceTo(player) > 4.25 || !player.hasLineOfSight(body)) return;
        body.playerHurt(player, GameConstants.DeathReasons.PUPPETEER_KNIFE);
        body.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
        if (durability && KillerKnifeDurability.consumeOne(knife, player)) {
            player.displayClientMessage(Component.translatable("message.sre.knife.broken").withStyle(ChatFormatting.DARK_RED), true);
        }
        player.swing(ctx.hand());
        if (!player.isCreative() && !game.isRole(player, TMMRoles.LOOSE_END)
                && !game.isRole(player, SpecialGameModeRoles.SUPER_LOOSE_END)) {
            player.getCooldowns().addCooldown(TMMItems.KNIFE, cooldown);
            knifeCooldown(player, body, ctx.baseCooldownTicks());
        }
    }

    static void knifeCooldown(ServerPlayer player, Entity target, int baseCooldown) {
        Item mainItem = player.getMainHandItem().getItem();
        boolean body = target instanceof PuppeteerBodyEntity;
        if (!body || mainItem == ModItems.THROWING_KNIFE) player.getCooldowns().addCooldown(ModItems.THROWING_KNIFE, baseCooldown);
        if (mainItem != ModItems.STALKER_KNIFE_OFFHAND && mainItem != ModItems.STALKER_KNIFE) return;
        var game = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
        var stalker = StalkerPlayerComponent.KEY.getNullable(player);
        boolean thirdPhase = game != null && game.isRole(player, ModRoles.STALKER) && stalker != null && stalker.phase == 3;
        player.getCooldowns().addCooldown(mainItem, thirdPhase ? baseCooldown : Math.max(1, baseCooldown - 200));
        if (!body) {
            player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 15, 0));
            performDashOnHit(player.serverLevel(), player, target);
        }
    }
}
