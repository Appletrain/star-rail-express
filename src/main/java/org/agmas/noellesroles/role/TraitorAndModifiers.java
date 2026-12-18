// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.CoinOperationApi;
import io.wifi.starrailexpress.api.CoinOperationApi.Operation;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
public class TraitorAndModifiers {
    public static final ResourceLocation TRAITOR_ID = Noellesroles.id("traitor");
    public static SRERole TRAITOR = TMMRoles.registerBuiltin(new SRERole(TRAITOR_ID, new Color(139, 0, 0).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ) {}).setDefaultMax(0).setCanBeRandomedByOtherRoles(false);
    public static SREModifier SNEAKY = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("sneaky"),
            new Color(75, 0, 130).getRGB(), null, null, false, true)).setDefaultEnableChance(800);
    public static SREModifier BUTTER_FINGERS = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("butter_fingers"),
            new Color(255, 215, 0).getRGB(), null, null, false, false)).setDefaultEnableChance(1500);
    private static final AttributeModifier STRONG_KNOCKBACK_RESIST_MODIFIER = new AttributeModifier(
            Noellesroles.id("strong_knockback_resist_modifier"), 0.35, AttributeModifier.Operation.ADD_VALUE);
    public static SREModifier STRONG = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("strong"),
            new Color(139, 69, 19).getRGB(), null, null, false, false)).setDefaultEnableChance(8000);
    public static SREModifier NIGHT_OWL = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("night_owl"),
            new Color(25, 25, 112).getRGB(), null, null, false, true)).setDefaultEnableChance(1500);
    public static SREModifier GENEROUS = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("generous"),
            new Color(255, 182, 193).getRGB(), null, null, false, false)).setDefaultEnableChance(1000);
    public static SREModifier BRAVE = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("brave"),
            new Color(255, 165, 0).getRGB(), null, null, false, true)).setDefaultEnableChance(1500);
    public static SREModifier WORKAHOLIC = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("workaholic"),
            new Color(128, 128, 128).getRGB(), null, null, false, false)).setDefaultEnableChance(2000);
    public static SREModifier BIG_EATER = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("big_eater"),
            new Color(255, 99, 71).getRGB(), null, null, false, true)).setDefaultEnableChance(1000);
    public static SREModifier MANIC = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("manic"),
            new Color(220, 20, 60).getRGB(), null, null, false, true)).setDefaultEnableChance(500);
    public static SREModifier LAST_GASP = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("last_gasp"),
            new Color(192, 192, 192).getRGB(), null, null, false, false)).setDefaultEnableChance(500);
    public static SREModifier REBEL = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("rebel"),
            new Color(0, 100, 0).getRGB(), null, null, false, true)).setDefaultEnableChance(2500).setHidden(true);
    public static SREModifier HEMOPHOBIA = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("hemophobia"),
            new Color(139, 0, 0).getRGB(), null, null, false, true)).setDefaultEnableChance(500);
    public static SREModifier MONEY_GRUBBER = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("money_grubber"),
            new Color(184, 134, 11).getRGB(), null, null, false, false)).setDefaultEnableChance(500);
    public static SREModifier VEGETARIAN = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("vegetarian"),
            new Color(34, 139, 34).getRGB(), null, null, false, false)).setDefaultEnableChance(2000);
    public static final AttributeModifier DWARF_MODIFIER = new AttributeModifier(Noellesroles.id("dwarf_modifier"),
            -0.33, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    public static SREModifier DWARF = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("dwarf"),
            new Color(205, 133, 63).getRGB(), Set.of(THMiscRoles.IBUKI_SUIKA), null, false, false)).setDefaultEnableChance(300);
    public static SREModifier DESPERATE_FAITH = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("desperate_faith"),
            new Color(128, 0, 128).getRGB(), null, null, true, false)).setDefaultEnableChance(1800);
    public static SREModifier STINGY = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("stingy"),
            new Color(85, 107, 47).getRGB(), null, null, false, false)).setDefaultEnableChance(1000);
    public static SREModifier CORRUPTED = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("corrupted"),
            new Color(47, 79, 79).getRGB(), null, null, false, false)).setDefaultEnableChance(1000);
    private static final AttributeModifier FLEXIBLE_SNEAK_MODIFIER = new AttributeModifier(
            Noellesroles.id("flexible_sneak_modifier"), 0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    public static SREModifier FLEXIBLE = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("flexible"),
            new Color(0, 255, 255).getRGB(), null, null, false, false)).setDefaultEnableChance(4000);
    private static final AttributeModifier ANTI_NEWTON_GRAVITY_MODIFIER = new AttributeModifier(
            Noellesroles.id("anti_newton_gravity_modifier"), -0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    public static SREModifier ANTI_NEWTON = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("anti_newton"),
            new Color(135, 206, 250).getRGB(), null, null, false, false)).setDefaultEnableChance(3000);
    public static final Set<UUID> LAST_GASP_TRIGGERED = ConcurrentHashMap.newKeySet();
    public static final Set<UUID> LAST_GASP_USED = ConcurrentHashMap.newKeySet();
    public static final Map<UUID, Long> LAST_GASP_TRIGGER_GAME_TIME = new ConcurrentHashMap<>();
    public static final Map<UUID, UUID> LAST_GASP_KILLER = new ConcurrentHashMap<>();
    public static final Map<UUID, ResourceLocation> LAST_GASP_DEATH_REASON = new ConcurrentHashMap<>();
    public static final Set<UUID> REBEL_TRIGGERED = ConcurrentHashMap.newKeySet();
    public static final Set<UUID> REBEL_PUNISHING = ConcurrentHashMap.newKeySet();
    public static final Set<UUID> DESPERATE_FAITH_ACTIVATED = ConcurrentHashMap.newKeySet();
    public static final Set<UUID> DESPERATE_FAITH_HAD_TEAMMATE = ConcurrentHashMap.newKeySet();
    public static final Map<UUID, Long> LAST_GIVE_COIN_TIME = new ConcurrentHashMap<>();
    public static final Map<UUID, Long> LAST_APPLE_TIME = new ConcurrentHashMap<>();
    public static final Set<UUID> CORRUPTED_BODIES = ConcurrentHashMap.newKeySet();
    public static final Map<UUID, Long> LAST_STINGY_REFUND_TIME = new ConcurrentHashMap<>();
    public static final Map<UUID, Long> LAST_MANIC_TRIGGER_TIME = new ConcurrentHashMap<>();
    public static final Map<UUID, Set<UUID>> MANIC_TASK_COMPLETERS = new ConcurrentHashMap<>();

    public static void clearLastGaspEffects(ServerPlayer sp) {
        sp.removeEffect(ModEffects.MOVE_BANED);
        sp.removeEffect(ModEffects.SAFE_TIME);
        sp.removeEffect(ModEffects.SKILL_BANED);
        sp.removeEffect(ModEffects.TURN_BANED);
        sp.removeEffect(ModEffects.USED_BANED);
        sp.removeEffect(ModEffects.INVENTORY_BANED);
        sp.removeEffect(MobEffects.DARKNESS);
        sp.removeEffect(ModEffects.INVINCIBLE);
    }

    public static void clearAllRuntimeState() {
        LAST_GASP_TRIGGERED.clear();
        LAST_GASP_USED.clear();
        LAST_GASP_TRIGGER_GAME_TIME.clear();
        LAST_GASP_KILLER.clear();
        LAST_GASP_DEATH_REASON.clear();
        REBEL_TRIGGERED.clear();
        REBEL_PUNISHING.clear();
        DESPERATE_FAITH_ACTIVATED.clear();
        DESPERATE_FAITH_HAD_TEAMMATE.clear();
        LAST_GIVE_COIN_TIME.clear();
        LAST_APPLE_TIME.clear();
        CORRUPTED_BODIES.clear();
        LAST_STINGY_REFUND_TIME.clear();
        LAST_MANIC_TRIGGER_TIME.clear();
        MANIC_TASK_COMPLETERS.clear();
    }
    public static void init() {
        REBEL.cannotBeAppliedTo = new HashSet<>(List.of(ModRoles.VOODOO));
        registerModifierEvents();
        registerDeathEvents();
        registerGameEvents();
        registerTaskEvents();
    }
    private static void registerModifierEvents() {
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!(player instanceof ServerPlayer))
                return;
            WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(player.level());
            if (modifier.equals(MANIC)) {
                if (worldModifierComponent.isModifier(player.getUUID(), SEModifiers.TASKMASTER)) {
                    worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.TASKMASTER);
                }
                if (worldModifierComponent.isModifier(player.getUUID(), WORKAHOLIC)) {
                    worldModifierComponent.removeModifier(player.getUUID(), WORKAHOLIC);
                }
            }
            if (modifier.equals(SEModifiers.TASKMASTER) || modifier.equals(WORKAHOLIC)) {
                if (worldModifierComponent.isModifier(player.getUUID(), MANIC)) {
                    worldModifierComponent.removeModifier(player.getUUID(), MANIC);
                }
            }
            if (modifier.equals(STRONG)) {
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).removeModifier(STRONG_KNOCKBACK_RESIST_MODIFIER);
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).addPermanentModifier(STRONG_KNOCKBACK_RESIST_MODIFIER);
            }
            if (modifier.equals(DWARF)) {
                if (worldModifierComponent.isModifier(player.getUUID(), SEModifiers.TALL)) {
                    worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.TALL);
                    player.getAttribute(Attributes.SCALE).removeModifier(SEModifiers.TALL_MODIFIER);
                }
                if (worldModifierComponent.isModifier(player.getUUID(), SEModifiers.TINY)) {
                    worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.TINY);
                    player.getAttribute(Attributes.SCALE).removeModifier(SEModifiers.TINY_MODIFIER);
                }
                player.getAttribute(Attributes.SCALE).removeModifier(DWARF_MODIFIER);
                player.getAttribute(Attributes.SCALE).addPermanentModifier(DWARF_MODIFIER);
            }
            if (modifier.equals(FLEXIBLE)) {
                player.getAttribute(Attributes.SNEAKING_SPEED).removeModifier(FLEXIBLE_SNEAK_MODIFIER);
                player.getAttribute(Attributes.SNEAKING_SPEED).addPermanentModifier(FLEXIBLE_SNEAK_MODIFIER);
            }
            if (modifier.equals(ANTI_NEWTON)) {
                player.getAttribute(Attributes.GRAVITY).removeModifier(ANTI_NEWTON_GRAVITY_MODIFIER);
                player.getAttribute(Attributes.GRAVITY).addPermanentModifier(ANTI_NEWTON_GRAVITY_MODIFIER);
            }
            if (modifier.equals(REBEL)) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                if (gameWorld != null && gameWorld.isRunning()) {
                    if (gameWorld.getRole(player) == ModRoles.VOODOO) {
                        worldModifierComponent.removeModifier(player.getUUID(), REBEL);
                    } else if (!gameWorld.isInnocent(player)) {
                        worldModifierComponent.removeModifier(player.getUUID(), REBEL);
                    }
                }
            }
            long gameTime = player.level().getGameTime();
            LAST_GIVE_COIN_TIME.put(player.getUUID(), gameTime);
            LAST_APPLE_TIME.put(player.getUUID(), gameTime);
        });
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(STRONG)) {
                var attr = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                if (attr != null) { attr.removeModifier(STRONG_KNOCKBACK_RESIST_MODIFIER); }
            }
            if (modifier.equals(DWARF)) {
                var attr = player.getAttribute(Attributes.SCALE);
                if (attr != null) { attr.removeModifier(DWARF_MODIFIER); }
            }
            if (modifier.equals(FLEXIBLE)) {
                var attr = player.getAttribute(Attributes.SNEAKING_SPEED);
                if (attr != null) { attr.removeModifier(FLEXIBLE_SNEAK_MODIFIER); }
            }
            if (modifier.equals(ANTI_NEWTON)) {
                var attr = player.getAttribute(Attributes.GRAVITY);
                if (attr != null) { attr.removeModifier(ANTI_NEWTON_GRAVITY_MODIFIER); }
            }
        });
        ResetPlayerEvent.EVENT.register(player -> {
            UUID uuid = player.getUUID();
            LAST_GASP_TRIGGERED.remove(uuid);
            LAST_GASP_USED.remove(uuid);
            LAST_GASP_TRIGGER_GAME_TIME.remove(uuid);
            LAST_GASP_KILLER.remove(uuid);
            LAST_GASP_DEATH_REASON.remove(uuid);
            REBEL_TRIGGERED.remove(uuid);
            REBEL_PUNISHING.remove(uuid);
            DESPERATE_FAITH_ACTIVATED.remove(uuid);
            DESPERATE_FAITH_HAD_TEAMMATE.remove(uuid);
            LAST_GIVE_COIN_TIME.remove(uuid);
            LAST_APPLE_TIME.remove(uuid);
            CORRUPTED_BODIES.remove(uuid);
            LAST_STINGY_REFUND_TIME.remove(uuid);
            LAST_MANIC_TRIGGER_TIME.remove(uuid);
            MANIC_TASK_COMPLETERS.remove(uuid);
        });
    }
    private static void registerDeathEvents() {
        OnDeathWithBody.EVENT.register((victim, killer, deathReason, body) -> {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(victim.level());
            if (modifiers != null && modifiers.isModifier(victim.getUUID(), TraitorAndModifiers.CORRUPTED)) {
                body.setCorrupted(true);
            }
        });
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (LAST_GASP_TRIGGERED.contains(victim.getUUID()))
                return false;
            return true;
        });
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReasonId) -> {
            if (LAST_GASP_TRIGGERED.contains(player.getUUID()))
                return false;
            if (!(player instanceof ServerPlayer sp))
                return true;
            if (!GameUtils.isPlayerAliveAndSurvival(sp))
                return true;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(sp.serverLevel());
            if (gameWorld == null || !gameWorld.isRunning())
                return true;
            if (deathReasonId != null && (deathReasonId.getPath().equals("death_afk")
                    || deathReasonId.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN))) {
                return true;
            }
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(sp.serverLevel());
            if (modifiers != null && modifiers.isModifier(sp.getUUID(), LAST_GASP)
                    && !LAST_GASP_USED.contains(sp.getUUID())) {
                UUID uuid = sp.getUUID();
                LAST_GASP_USED.add(uuid);
                LAST_GASP_TRIGGERED.add(uuid);
                modifiers.removeModifier(uuid, LAST_GASP);
                long gameTime = sp.serverLevel().getGameTime();
                LAST_GASP_TRIGGER_GAME_TIME.put(uuid, gameTime);
                if (killer != null) {
                    LAST_GASP_KILLER.put(uuid, killer.getUUID());
                } else {
                    LAST_GASP_KILLER.remove(uuid);
                }
                if (deathReasonId != null) {
                    LAST_GASP_DEATH_REASON.put(uuid, deathReasonId);
                } else {
                    LAST_GASP_DEATH_REASON.remove(uuid);
                }
                final boolean testFlag = false;
                sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 100, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 3 * 20, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 100, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, 100, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 100, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, 100, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false, testFlag));
                sp.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 100, 0, false, false, testFlag));
                sp.displayClientMessage(Component.translatable("modifier.noellesroles.last_gasp.trigger"), true);
                sp.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.PLAYERS, 0.8f, 0.5f);
                sp.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH,
                        sp.getX(), sp.getY() + 1.0, sp.getZ(), 30, 0.8, 1.0, 0.8, 0.05);
                return false;
            }
            return true;
        });
        OnPlayerDeathWithKiller.EVENT.register((player, killer, deathReasonId) -> {
            if (!(player instanceof ServerPlayer sp))
                return;
            UUID uuid = sp.getUUID();
            boolean wasLastGaspTriggered = LAST_GASP_TRIGGERED.remove(uuid);
            LAST_GASP_TRIGGER_GAME_TIME.remove(uuid);
            LAST_GASP_KILLER.remove(uuid);
            LAST_GASP_DEATH_REASON.remove(uuid);
            if (wasLastGaspTriggered) {
                clearLastGaspEffects(sp);
            }
        });
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return true;
            if (killer == null)
                return true;
            if (deathReason != null && deathReason.getPath().equals("shot_innocent"))
                return true;
            if (REBEL_TRIGGERED.contains(player.getUUID()))
                return true;
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(player.level());
            if (modifiers != null && modifiers.isModifier(player.getUUID(), REBEL)) {
                if (!gameWorld.isInnocent(player))
                    return true;
                LoversComponent lovers = LoversComponent.KEY.getNullable(player);
                if (lovers != null && lovers.isLover())
                    return true;
                if (gameWorld.isInnocent(killer)) {
                    REBEL_TRIGGERED.add(player.getUUID());
                    if (!(player instanceof ServerPlayer sp))
                        return true;
                    if (!(player.level() instanceof ServerLevel serverLevel))
                        return true;
                    double triggerX = player.getX();
                    double triggerY = player.getY();
                    double triggerZ = player.getZ();
                    Integer roomId = GameUtils.roomToPlayer.get(player.getUUID());
                    AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(serverLevel);
                    Vec3 pos = (roomId != null && areas != null) ? GameUtils.getSpawnPos(areas, roomId) : null;
                    if (pos != null) { sp.teleportTo(pos.x(), pos.y() + 1, pos.z()); }
                    RoleUtils.changeRole(player, TraitorAndModifiers.TRAITOR);
                    RoleUtils.sendWelcomeAnnouncement(sp, TraitorAndModifiers.TRAITOR);
                    modifiers.removeModifier(player.getUUID(), REBEL);
                    for (ServerPlayer targetPlayer : serverLevel.getServer().getPlayerList().getPlayers()) {
                        BroadcastMessageS2CPacket packet = new BroadcastMessageS2CPacket(
                                Component.translatable("modifier.noellesroles.rebel.trigger")
                                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
                        ServerPlayNetworking.send(targetPlayer, packet);
                    }
                    serverLevel.playSound(null, triggerX, triggerY, triggerZ,
                            SoundEvents.WARDEN_AGITATED, SoundSource.MASTER, 1.0f, 1.0f);
                    return false;
                }
            }
            return true;
        });
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim.level().isClientSide)
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return;
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(victim.level());
            if (modifiers != null && modifiers.isModifier(victim.getUUID(), MONEY_GRUBBER)) {
                if (killer != null && !CoinOperationApi.isBlocked(Operation.FORCED_DEBIT, killer, victim)) {
                    SREPlayerShopComponent killerShop = SREPlayerShopComponent.KEY.get(killer);
                    int killerCurrentCoins = killerShop.balance;
                    int coinsToTake = (int) (killerCurrentCoins * 0.4);
                    if (coinsToTake > 0) {
                        killerShop.replaceBalance(killerCurrentCoins - coinsToTake, LedgerCategory.MODIFIER_EFFECT);
                        killerShop.sync();
                        if (killer instanceof ServerPlayer) {
                            ((ServerPlayer) killer).displayClientMessage(
                                    Component.translatable("modifier.noellesroles.money_grubber.taken", coinsToTake), true);
                        }
                    }
                }
            }
        });
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(victim.level());
            if (modifiers != null && modifiers.isModifier(victim.getUUID(), CORRUPTED)) {
                CORRUPTED_BODIES.add(victim.getUUID());
            }
        });
        OnPlayerKilledPlayerIdentifier.EVENT.register((victim, killer, reason) -> {
            if (victim.level().isClientSide || killer == null)
                return;
            if (REBEL_PUNISHING.contains(victim.getUUID()))
                return;
            if (reason != null && reason.getPath().equals("shot_innocent"))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(victim.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return;
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(victim.level());
            if (modifiers != null && modifiers.isModifier(victim.getUUID(), REBEL)) {
                if (!gameWorld.isInnocent(victim))
                    return;
                LoversComponent lovers = LoversComponent.KEY.getNullable(victim);
                if (lovers != null && lovers.isLover())
                    return;
                if (gameWorld.isInnocent(killer)) {
                    REBEL_PUNISHING.add(killer.getUUID());
                    try {
                        GameUtils.killPlayer(killer, true, victim, Noellesroles.id("shot_innocent"));
                    } finally { REBEL_PUNISHING.remove(killer.getUUID()); }
                }
            }
        });
    }
    private static void resetGameTimers(ServerLevel level) {
        long gameTime = level.getGameTime();
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(level);
        if (modifiers == null)
            return;
        for (ServerPlayer player : level.players()) {
            UUID uuid = player.getUUID();
            if (modifiers.isModifier(uuid, GENEROUS)) {
                LAST_GIVE_COIN_TIME.put(uuid, gameTime);
            }
            if (modifiers.isModifier(uuid, BIG_EATER)) {
                LAST_APPLE_TIME.put(uuid, gameTime);
            }
        }
    }
    private static void registerGameEvents() {
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> clearAllRuntimeState());
        OnGameStarted.EVENT.register(TraitorAndModifiers::resetGameTimers);
        OnGameTrueStarted.EVENT.register(TraitorAndModifiers::resetGameTimers);
        OnGameEnd.EVENT.register((level, gameWorldComponent) -> clearAllRuntimeState());
    }
    private static void registerTaskEvents() {
    }
    public static boolean isMeat(ItemStack stack) {
        if (stack.isEmpty())
            return false;
        var item = stack.getItem();
        if (item == net.minecraft.world.item.Items.BEEF || item == net.minecraft.world.item.Items.PORKCHOP ||
                item == net.minecraft.world.item.Items.CHICKEN || item == net.minecraft.world.item.Items.RABBIT ||
                item == net.minecraft.world.item.Items.MUTTON || item == net.minecraft.world.item.Items.COD ||
                item == net.minecraft.world.item.Items.SALMON || item == net.minecraft.world.item.Items.TROPICAL_FISH ||
                item == net.minecraft.world.item.Items.PUFFERFISH) { return true; }
        if (item == net.minecraft.world.item.Items.COOKED_BEEF || item == net.minecraft.world.item.Items.COOKED_PORKCHOP
                || item == net.minecraft.world.item.Items.COOKED_CHICKEN
                || item == net.minecraft.world.item.Items.COOKED_RABBIT || item == net.minecraft.world.item.Items.COOKED_MUTTON
                || item == net.minecraft.world.item.Items.COOKED_COD || item == net.minecraft.world.item.Items.COOKED_SALMON) {
            return true;
        }
        if (item == net.minecraft.world.item.Items.ROTTEN_FLESH || item == net.minecraft.world.item.Items.SPIDER_EYE) {
            return true;
        }
        if (item == net.minecraft.world.item.Items.RABBIT_STEW) { return true; }
        return false;
    }
    public static boolean isBodyCorrupted(UUID victimUUID) { return CORRUPTED_BODIES.contains(victimUUID); }
    public static int calculateStingyRefund(int originalPrice) { return (int) (originalPrice * 0.2); }
}
