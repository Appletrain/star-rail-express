// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init.events;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.game.roles.innocence.hoan_meirin.HoanMeirinFistPunchHandler;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooDeathHandler;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuEventHandler;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerHandler;
import org.agmas.noellesroles.game.roles.vigilante.guard.GuardPlayerHandler;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.utils.MCItemsUtils;
import java.util.ArrayList;
public class NRCombatEvents {
    public static void register() {
        registerAllowPlayerPunching();
        registerAllowShootRevolverDrop();
        registerOnRevolverUsed();
        registerOnPlayerUsedSkill();
        registerWeaponHandlers();
        registerCombatRoleEvents();
    }
    private static void registerAllowPlayerPunching() {
        AllowPlayerPunching.EVENT.register(player -> {
            if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.RAVEN))
                return false;
            RavenPlayerComponent raven = ModComponents.RAVEN.getNullable(player);
            return raven != null && raven.isHunting();
        });
    }
    private static void registerAllowShootRevolverDrop() {
        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            ItemStack mainHandStack = player.getMainHandItem();
            if (!mainHandStack.is(TMMItems.DERRINGER) && gameWorldComponent.isRole(target, ModRoles.WATCHER)) {
                var watcher = WatcherPlayerComponent.KEY.getNullable(target);
                if (watcher != null && watcher.isInCalmStance())
                    return TrueFalseResult.TRUE;
            }
            return TrueFalseResult.PASS;
        });
    }
    private static void registerOnRevolverUsed() {
        OnRevolverUsed.EVENT.register((player, target) -> {
            handleUniversalGunCooldown(player);
            handleJojoDoubleCooldown(player);
            handleButterFingersCooldown(player);
        });
    }
    private static void handleUniversalGunCooldown(Player player) {
        if (player.isCreative() || !(player instanceof ServerPlayer sp))
            return;
        var cooldowns = sp.getCooldowns();
        ItemStack mainHandStack = sp.getMainHandItem();
        var items = new ArrayList<>(MCItemsUtils.getItemsByTag(sp.serverLevel(), TMMItemTags.GUNS));
        int REVOLVER_COOLDOWN = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0);
        items.remove(ModItems.FAKE_REVOLVER);
        if (mainHandStack.is(ModItems.ONCE_REVOLVER)) { items.remove(ModItems.ONCE_REVOLVER); }
        items.remove(ModItems.PATROLLER_REVOLVER);
        if (mainHandStack.is(ModItems.PATROLLER_REVOLVER)) {
            cooldowns.addCooldown(ModItems.PATROLLER_REVOLVER, REVOLVER_COOLDOWN / 3);
        }
        var game = SREGameWorldComponent.KEY.get(sp.level());
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other == sp || !game.isRole(other, ModRoles.PATROLLER)
                    || !GameUtils.isPlayerAliveAndSurvival(other)) continue;
            var tracker = other.getCooldowns();
            var current = tracker.cooldowns.get(ModItems.PATROLLER_REVOLVER);
            if (current == null || current.endTime - tracker.tickCount < 20) {
                tracker.addCooldown(ModItems.PATROLLER_REVOLVER, 20);
            }
        }
        items.forEach((item) -> {
            cooldowns.addCooldown(item, (Integer) GameConstants.ITEM_COOLDOWNS.getOrDefault(item, REVOLVER_COOLDOWN));
        });
    }
    private static void handleJojoDoubleCooldown(Player player) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        ItemStack mainHandStack = player.getMainHandItem();
        if (mainHandStack.is(TMMItemTags.GUNS)) {
            if (gameWorldComponent.isRole(player, ModRoles.JOJO)) {
                player.getCooldowns().addCooldown(mainHandStack.getItem(),
                        (Integer) GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 0) * 2);
            }
        }
    }
    private static void handleButterFingersCooldown(Player player) {
        if (!(player instanceof ServerPlayer))
            return;
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        ItemStack mainHandStack = player.getMainHandItem();
        if (mainHandStack.is(TMMItemTags.GUNS) && modifiers.isModifier(player.getUUID(), TraitorAndModifiers.BUTTER_FINGERS)) {
            int roll = player.getRandom().nextInt(100);
            int baseCooldown = (Integer) GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 400);
            int newCooldown = baseCooldown;
            if (roll < 33) {
                newCooldown = baseCooldown + 60;
                player.displayClientMessage(Component.translatable("modifier.noellesroles.butter_fingers.cooldown_up"), true);
            } else if (roll < 66) {
                newCooldown = Math.max(0, baseCooldown - 60);
                player.displayClientMessage(Component.translatable("modifier.noellesroles.butter_fingers.cooldown_down"), true);
            } else if (roll < 99) {
            } else {
                newCooldown = 0;
                player.displayClientMessage(Component.translatable("modifier.noellesroles.butter_fingers.reset"), true);
            }
            if (newCooldown != baseCooldown) { player.getCooldowns().addCooldown(mainHandStack.getItem(), newCooldown); }
        }
    }
    private static void registerOnPlayerUsedSkill() {
        OnPlayerUsedSkill.EVENT.register((player) -> {
            NoellesRolesConfig config = NoellesRolesConfig.HANDLER != null ? NoellesRolesConfig.HANDLER.instance() : null;
            if (config == null || !config.skillEchoEventEnabled)
                return false;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorld.isRunning())
                return false;
            var role = gameWorld.getRole(player);
            if (role == null)
                return false;
            if (Math.random() <= 0.6)
                return false;
            int delayTicks = (int) ((Math.random() * 4 + 3) * 20);
            if (player.level() instanceof ServerLevel serverLevel) {
                GameUtils.serverAsynTaskLists.add(new ServerTaskInfoClasses.SchedulerTask(delayTicks, () -> {
                    if (SREGameWorldComponent.KEY.get(serverLevel).isRunning()) {
                        ConfigWorldComponent.KEY.get(serverLevel).announceSkillEchoForRole(role);
                    }
                }));
            }
            return false;
        });
    }
    private static void registerWeaponHandlers() {
        MaChenXuEventHandler.register();
        VeteranKnifeHandler.register();
        GamblerHandler.register();
        HoanMeirinFistPunchHandler.register();
        BatonHandler.register();
        BoneStaffHandler.register();
        RiotShieldHandler.register();
        BenevolenceSwordHandler.register();
        CuckooEggHandler.register();
        GuardPlayerHandler.register();
        GroselleJourneyManager.register();
    }
    private static void registerCombatRoleEvents() {
        ShootingFrenzyPlayerComponent.registerGunNoDropEvent();
        ExecutionerPlayerComponent.registerBackfireEvent();
        ShootingFrenzyPlayerComponent.registerFrenzyCooldownEvent();
        org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent.registerEvents();
        VoodooDeathHandler.registerEvents();
    }
}
