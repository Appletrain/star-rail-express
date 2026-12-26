// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.rules.DropRules;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

public final class BuiltinKeyRestrictions {
    private BuiltinKeyRestrictions() {}

    public static boolean suppress(KeyMapping key) {
        return sre$shouldSuppressKey(key)
                || handcuffs$shouldSuppressKey(key)
                || mobeffect$shouldSuppressKey(key)
                || insane$shouldSuppressKey(key)
                || swapper$shouldSuppressKey(key)
                || timestop$shouldSuppressKey(key)
                || splitPersonality$shouldSuppressKey(key);
    }

    private static boolean sre$shouldSuppressKey(KeyMapping key) {
        final var instance = Minecraft.getInstance();
        if (instance == null)
            return false;
        if (instance.options == null)
            return false;
        final var player = instance.player;
        if (player == null)
            return false;
        final var options = instance.options;
        if (SREClient.isInLobby) { return false; }
        if (!SREClient.isPlayerCreative() && key.same(options.keyDrop)) {
            InteractionResult result = RoleMethodDispatcher.callOnDropItem(player, player.getMainHandItem());
            if (result == InteractionResult.CONSUME || result == InteractionResult.FAIL
                    || result == InteractionResult.CONSUME_PARTIAL) {
                return true;
            } else if (result == InteractionResult.SUCCESS || result == InteractionResult.SUCCESS_NO_ITEM_USED) {
                return false;
            }
            if (DropRules.isDroppableItemId(BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).toString())
                    || DropRules.canPlayerDrop(player)) {
                if (instance.screen == null) { return false; }
            }
            return true;
        }
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && SREClient.isPlayerAliveAndInSurvival()) {
            if (key.same(options.keyJump)) {
                if (SREClient.areaComponent.areasSettings.canSwim) {
                    if (SREClient.cached_player != null && SREClient.cached_player.isInWater()) {
                        if (!SREClient.gameComponent.isJumpAvailable()) { return false; }
                    }
                }
                if (SREClient.gameComponent.isJumpAvailable())
                    return false;
                return true;
            }
            return key.same(options.keySwapOffhand) || key.same(options.keyAdvancements)
                    || key == options.keySocialInteractions;
        }
        return false;
    }

    private static boolean handcuffs$shouldSuppressKey(KeyMapping key) {
        if (SRE.isLobby)
            return false;
        final var instance = Minecraft.getInstance();
        if (instance == null)
            return false;
        final var player = instance.player;
        if (player == null)
            return false;
        final var options = instance.options;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning()) {
            if (key.same(options.keySpectatorOutlines))
                return true;
            if (!SREClient.isPlayerAliveAndInSurvival()) { return false; }
            if (HandCuffsItem.hasHandCuff(player)) {
                return key.same(options.keySwapOffhand) || key.same(options.keyJump) ||
                        key.same(options.keyTogglePerspective) || key.same(options.keyDrop) || key.same(options.keyAttack) ||
                        key.same(options.keyUse) || key.same(options.keyAdvancements);
            }
        }
        return false;
    }

    private static boolean mobeffect$shouldSuppressKey(KeyMapping key) {
        if (SRE.isLobby)
            return false;
        final var instance = Minecraft.getInstance();
        if (instance == null)
            return false;
        final LocalPlayer player = instance.player;
        if (player == null)
            return false;
        if (player.isCreative())
            return false;
        final var options = instance.options;
        if (player.isSpectator()) {
            if (key.same(options.keySwapOffhand)) { return true; }
        }
        if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.OTHERWORLD_AURA)
                || player.hasEffect(ModEffects.TAROT_ASSEMBLY) || player.hasEffect(ModEffects.GHOST_CURSE)) {
            if (key.same(NoellesrolesClient.abilityBind) && !allowRestingSpectatorSkillKey(player)) {
                return true;
            }
        }
        if (player.hasEffect(ModEffects.MOVE_BANED) || player.hasEffect(ModEffects.GHOST_CURSE)) {
            if (key.same(options.keyJump) || key.same(options.keyLeft) || key.same(options.keyRight)
                    || key.same(options.keyUp) || key.same(options.keyShift) || key.same(options.keyDown))
                return true;
        }
        if (player.hasEffect(ModEffects.TAROT_ASSEMBLY) || player.hasEffect(ModEffects.INVENTORY_BANED)) {
            if (key.same(options.keyInventory))
                return true;
        }
        if (player.hasEffect(ModEffects.USED_BANED) || player.hasEffect(ModEffects.GHOST_CURSE)
                || player.hasEffect(ModEffects.TAROT_ASSEMBLY)) {
            if (key.same(options.keyAttack) || key.same(options.keyDrop))
                return true;
            if (key.same(options.keyUse)) {
                if (player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD) && mobeffect$isLookingAtBlock(instance)) { return false; }
                return true;
            }
        }
        return false;
    }

    private static boolean allowRestingSpectatorSkillKey(LocalPlayer player) {
        boolean isResting = PlayerEliminationEvents.IS_RESTING.invoker().matches(player);
        boolean hardBlocked = player.hasEffect(ModEffects.OTHERWORLD_AURA)
                || player.hasEffect(ModEffects.TAROT_ASSEMBLY)
                || player.hasEffect(ModEffects.GHOST_CURSE)
                || player.hasEffect(ModEffects.SKILL_FREEZED);
        SRERole role = SREClient.getCachedPlayerRole();
        return shouldAllowRestingSpectatorSkillKey(isResting, hardBlocked, role != null,
                role != null && role.canUseSkillWhileSpectator());
    }

    static boolean shouldAllowRestingSpectatorSkillKey(boolean isResting, boolean hasHardBlockingEffect,
            boolean roleKnown, boolean roleCanUseWhileSpectator) {
        if (!isResting || hasHardBlockingEffect) {
            return false;
        }
        // When resting in a different dimension (e.g. overworld lobby), client role cache may be null;
        // let the packet reach the server so the authoritative match-dimension role check decides.
        return !roleKnown || roleCanUseWhileSpectator;
    }
    private static boolean mobeffect$isLookingAtBlock(Minecraft instance) {
        final HitResult hit = instance.hitResult;
        return hit != null && hit.getType() == HitResult.Type.BLOCK;
    }

    private static boolean insane$shouldSuppressKey(KeyMapping key) {
        if (SRE.isLobby)
            return false;
        final var instance = Minecraft.getInstance();
        if (instance == null)
            return false;
        final var player = instance.player;
        if (player == null)
            return false;
        final var options = instance.options;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && SREClient.isPlayerAliveAndInSurvival()) {
            final var insaneKillerPlayerComponent = InsaneKillerPlayerComponent.KEY.getNullable(player);
            if (insaneKillerPlayerComponent != null && insaneKillerPlayerComponent.isActive) {
                if (key.same(options.keyUse)) { return true; }
                return key.same(options.keySwapOffhand) || key.same(options.keyJump) ||
                        key.same(options.keyTogglePerspective) || key.same(options.keyDrop) || key.same(options.keyAttack) ||
                        key.same(options.keyShift) || key.same(options.keyAdvancements);
            }
        }
        return false;
    }

    private static boolean swapper$shouldSuppressKey(KeyMapping key) {
        if (SRE.isLobby)
            return false;
        final var instance = Minecraft.getInstance();
        if (instance == null)
            return false;
        final var player = instance.player;
        if (player == null)
            return false;
        final var options = instance.options;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && SREClient.isPlayerAliveAndInSurvival() && SREClient.gameComponent.isRole(player, ModRoles.SWAPPER)) {
            if (instance.screen != null) {
                return key.same(options.keySwapOffhand) || key.same(options.keyJump) ||
                        key.same(options.keyTogglePerspective) || key.same(options.keyDrop) || key.same(options.keyAttack) ||
                        key.same(options.keyUse) || key.same(options.keyAdvancements);
            }
        }
        return false;
    }

    private static boolean timestop$shouldSuppressKey(KeyMapping key) {
        if (SRE.isLobby)
            return false;
        final var instance = Minecraft.getInstance();
        if (instance == null)
            return false;
        final LocalPlayer player = instance.player;
        if (player == null)
            return false;
        final var options = instance.options;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && SREClient.isPlayerAliveAndInSurvival()
                && player.hasEffect((ModEffects.TIME_STOP))) {
            if (TimeStopEffect.canMovePlayers.contains(player.getUUID())) { return false; }
            for (var hotbarSlot : options.keyHotbarSlots) {
                if (key.same(hotbarSlot)) { return true; }
            }
            return key.same(options.keySwapOffhand) || key.same(options.keyJump) || key.same(options.keyTogglePerspective) ||
                    key.same(options.keyDrop) || key.same(options.keyLeft) || key.same(options.keyUp) ||
                    key.same(options.keyDown) || key.same(options.keyRight) || key.same(options.keySprint) ||
                    key.same(NoellesrolesClient.abilityBind) ||
                    key.same(options.keyAttack) || key.same(options.keyShift) || key.same(options.keyInventory) ||
                    key.same(options.keyUse) || key.same(options.keyAdvancements);
        }
        return false;
    }

    private static boolean splitPersonality$shouldSuppressKey(KeyMapping key) {
        if (SRE.isLobby)
            return false;
        final var instance = Minecraft.getInstance();
        if (instance == null) { return false; }
        final var player = instance.player;
        if (player == null) { return false; }
        final var options = instance.options;
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning() && player.isSpectator()) {
            var worldModifier = WorldModifierComponent.KEY.getNullable(player.level());
            if (worldModifier == null || !worldModifier.isModifier(player, SEModifiers.SPLIT_PERSONALITY))
                return false;
            final var splitPersonalityComponent = SplitPersonalityComponent.KEY.getNullable(player);
            if (splitPersonalityComponent == null || splitPersonalityComponent.getMainPersonality() == null
                    || splitPersonalityComponent.getSecondPersonality() == null)
                return false;
            if (splitPersonalityComponent.getTemporaryRevivalStartTick() > 0)
                return false;
            if (splitPersonalityComponent.isCurrentlyActive())
                return false;
            return key.same(options.keySwapOffhand) || key.same(options.keyJump) || key.same(options.keyDrop) ||
                    key.same(options.keyUp) || key.same(options.keyRight) || key.same(options.keyPlayerList) ||
                    key.same(options.keyLeft) || key.same(options.keyDown) || key.same(options.keyUse) ||
                    key.same(options.keyShift) || key.same(options.keyAdvancements);
        }
        return false;
    }
}
