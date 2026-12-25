// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.split_personality;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;
import pro.fazeclan.river.stupid_express.network.SplitBackCamera;
import java.util.UUID;
public class SplitPersonalityHandler {
    public static final ResourceLocation AFTER_SHIELD_PHASE =
            ResourceLocation.fromNamespaceAndPath("stupid_express", "split_personality_after_shield");
    public static final int TEMPORARY_REVIVAL_TICKS = 1200;
    private static boolean initialized = false;

    public enum PersonalityOutcome {
        DIE,
        SURVIVE_PERMANENT,
        SURVIVE_TEMPORARY_60S
    }

    public record Resolution(
            PersonalityOutcome victimOutcome,
            PersonalityOutcome partnerOutcome,
            @Nullable String victimMessageKey,
            @Nullable ChatFormatting victimMessageColor,
            @Nullable String partnerMessageKey,
            @Nullable ChatFormatting partnerMessageColor
    ) {}

    private record ReviveAnchor(
            ServerLevel level,
            double x,
            double y,
            double z,
            float yRot,
            float xRot,
            float yHeadRot,
            boolean forcedFallback
    ) {}

    public static void init() {
        if (initialized) { return; }
        initialized = true;
        AfterShieldAllowPlayerDeathWithKiller.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, AFTER_SHIELD_PHASE);
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register(AFTER_SHIELD_PHASE,
                (victim, killer, deathReason) -> handleNormalDeath(victim, deathReason));
    }

    public static Resolution resolveChoices(
            @Nullable ChoiceType rawVictimChoice,
            @Nullable ChoiceType rawPartnerChoice,
            boolean disconnected,
            boolean refugeeActive,
            boolean victimForcedDeath) {
        if (refugeeActive) {
            return new Resolution(PersonalityOutcome.DIE, PersonalityOutcome.DIE, null, null, null, null);
        }
        ChoiceType victimChoice = disconnected ? ChoiceType.SACRIFICE
                : (rawVictimChoice == null ? ChoiceType.NONE : rawVictimChoice);
        ChoiceType partnerChoice = rawPartnerChoice == null ? ChoiceType.NONE : rawPartnerChoice;

        if (victimChoice == ChoiceType.SACRIFICE && partnerChoice == ChoiceType.SACRIFICE) {
            return new Resolution(
                    victimForcedDeath ? PersonalityOutcome.DIE : PersonalityOutcome.SURVIVE_TEMPORARY_60S,
                    PersonalityOutcome.SURVIVE_TEMPORARY_60S,
                    victimForcedDeath ? null : "msg.stupid_express.split_personality.reviveboth",
                    null,
                    "msg.stupid_express.split_personality.reviveboth",
                    null
            );
        }
        if (victimChoice == ChoiceType.BETRAY && partnerChoice == ChoiceType.BETRAY) {
            return new Resolution(
                    PersonalityOutcome.DIE,
                    PersonalityOutcome.DIE,
                    "msg.stupid_express.split_personality.liebothdie",
                    ChatFormatting.RED,
                    "msg.stupid_express.split_personality.liebothdie",
                    ChatFormatting.RED
            );
        }
        if (victimChoice == ChoiceType.BETRAY && partnerChoice == ChoiceType.SACRIFICE) {
            return new Resolution(
                    victimForcedDeath ? PersonalityOutcome.DIE : PersonalityOutcome.SURVIVE_PERMANENT,
                    PersonalityOutcome.DIE,
                    victimForcedDeath ? null : "msg.stupid_express.split_personality.revive",
                    victimForcedDeath ? null : ChatFormatting.GREEN,
                    "msg.stupid_express.split_personality.donatedied",
                    ChatFormatting.RED
            );
        }
        if (victimChoice == ChoiceType.SACRIFICE && partnerChoice == ChoiceType.BETRAY) {
            return new Resolution(
                    PersonalityOutcome.DIE,
                    PersonalityOutcome.SURVIVE_PERMANENT,
                    "msg.stupid_express.split_personality.donatedied",
                    ChatFormatting.RED,
                    "msg.stupid_express.split_personality.revive",
                    ChatFormatting.GREEN
            );
        }
        return new Resolution(PersonalityOutcome.DIE, PersonalityOutcome.DIE, null, null, null, null);
    }

    private static boolean handleNormalDeath(Player victim, @Nullable ResourceLocation deathReason) {
        if (!(victim instanceof ServerPlayer serverVictim)) { return true; }
        var worldModifierComponent = WorldModifierComponent.KEY.get(serverVictim.level());
        if (!worldModifierComponent.isModifier(serverVictim, SEModifiers.SPLIT_PERSONALITY)) { return true; }
        var component = SplitPersonalityComponent.KEY.getNullable(serverVictim);
        if (component == null || component.getMainPersonality() == null || component.getSecondPersonality() == null) {
            detachCameraAndNotify(serverVictim);
            resetSplitComponent(serverVictim, null);
            ensureSpectatorVictimCanFinalizeDeath(serverVictim);
            return true;
        }
        UUID partnerUuid = resolvePartnerUuid(serverVictim, component);
        if (component.getTemporaryRevivalStartTick() > 0) {
            detachCameraAndNotify(serverVictim);
            resetSplitComponent(serverVictim, partnerUuid);
            ensureSpectatorVictimCanFinalizeDeath(serverVictim);
            return true;
        }
        return resolveDeathSeparation(serverVictim, component, deathReason, false);
    }

    /**
     * Fallback invoked from {@code OnPlayerDeath} for forced kills ({@code forceKillPlayer}) that
     * bypass {@code AfterShieldAllowPlayerDeathWithKiller}. Keeps {@code serverVictim} dead while
     * running the same choice-based separation logic for the surviving/paired personality.
     */
    public static void onPostDeathFallback(ServerPlayer serverVictim, @Nullable ResourceLocation deathReason) {
        var worldModifierComponent = WorldModifierComponent.KEY.get(serverVictim.level());
        if (!worldModifierComponent.isModifier(serverVictim, SEModifiers.SPLIT_PERSONALITY)) { return; }
        var component = SplitPersonalityComponent.KEY.getNullable(serverVictim);
        if (component == null || component.getMainPersonality() == null || component.getSecondPersonality() == null) {
            detachCameraAndNotify(serverVictim);
            resetSplitComponent(serverVictim, null);
            return;
        }
        UUID partnerUuid = resolvePartnerUuid(serverVictim, component);
        if (component.getTemporaryRevivalStartTick() > 0) {
            detachCameraAndNotify(serverVictim);
            resetSplitComponent(serverVictim, partnerUuid);
            return;
        }
        resolveDeathSeparation(serverVictim, component, deathReason, true);
    }

    public static boolean handleDeathChoicesPublic(ServerPlayer player, SplitPersonalityComponent component) {
        return resolveDeathSeparation(player, component, null, false);
    }

    private static boolean resolveDeathSeparation(
            ServerPlayer victim,
            SplitPersonalityComponent component,
            @Nullable ResourceLocation deathReason,
            boolean victimForcedDeath) {
        UUID mainUuid = component.getMainPersonality();
        UUID secondUuid = component.getSecondPersonality();
        if (mainUuid == null || secondUuid == null) {
            detachCameraAndNotify(victim);
            resetSplitComponent(victim, null);
            if (!victimForcedDeath) { ensureSpectatorVictimCanFinalizeDeath(victim); }
            return true;
        }
        boolean victimIsMain = mainUuid.equals(victim.getUUID());
        boolean victimIsSecond = secondUuid.equals(victim.getUUID());
        if (!victimIsMain && !victimIsSecond) {
            detachCameraAndNotify(victim);
            resetSplitComponent(victim, null);
            if (!victimForcedDeath) { ensureSpectatorVictimCanFinalizeDeath(victim); }
            return true;
        }
        UUID partnerUuid = victimIsMain ? secondUuid : mainUuid;
        ServerPlayer partner = resolveOnlinePlayer(victim, partnerUuid);
        if (partner == null || partner == victim) {
            detachCameraAndNotify(victim);
            resetSplitComponent(victim, partnerUuid);
            if (!victimForcedDeath) { ensureSpectatorVictimCanFinalizeDeath(victim); }
            return true;
        }
        WorldModifierComponent partnerModifiers = WorldModifierComponent.KEY.get(partner.level());
        SplitPersonalityComponent partnerComp = SplitPersonalityComponent.KEY.getNullable(partner);
        if (!partnerModifiers.isModifier(partner, SEModifiers.SPLIT_PERSONALITY)
                || partnerComp == null || partnerComp.getTemporaryRevivalStartTick() > 0) {
            detachCameraAndNotify(victim);
            resetSplitComponent(victim, partnerUuid);
            if (!victimForcedDeath) { ensureSpectatorVictimCanFinalizeDeath(victim); }
            return true;
        }

        ChoiceType mainChoice = component.getMainPersonalityChoice();
        ChoiceType secondChoice = component.getSecondPersonalityChoice();
        ChoiceType victimChoice = victimIsMain ? mainChoice : secondChoice;
        ChoiceType partnerChoice = victimIsMain ? secondChoice : mainChoice;
        boolean disconnected = isDisconnectReason(deathReason);
        boolean refugeeActive = isRefugeeActive(victim.serverLevel());
        Resolution resolution = resolveChoices(victimChoice, partnerChoice, disconnected, refugeeActive, victimForcedDeath);

        UUID activeUuid = component.getCurrentActivePerson();
        ServerPlayer activeBody = (activeUuid != null && activeUuid.equals(partner.getUUID())) ? partner : victim;
        ReviveAnchor anchor = buildAnchor(activeBody, deathReason);

        boolean victimSurvives = resolution.victimOutcome() != PersonalityOutcome.DIE;
        boolean partnerSurvives = resolution.partnerOutcome() != PersonalityOutcome.DIE;

        // 1. Apply state/component updates for both personalities before triggering any secondary killPlayer
        //    so re-entrant OnPlayerDeath listeners cannot double-process the pair.
        if (partnerSurvives) {
            separateAndRevive(
                    partner,
                    victim.getUUID(),
                    resolveTargetAnchor(partner, anchor),
                    resolution.partnerOutcome() == PersonalityOutcome.SURVIVE_TEMPORARY_60S,
                    false
            );
        } else {
            detachCameraAndNotify(partner);
            resetSplitComponent(partner, victim.getUUID());
        }

        if (victimSurvives) {
            rollbackDefibrillatorIfTriggered(victim);
            separateAndRevive(
                    victim,
                    partner.getUUID(),
                    resolveTargetAnchor(victim, anchor),
                    resolution.victimOutcome() == PersonalityOutcome.SURVIVE_TEMPORARY_60S,
                    true
            );
        } else {
            detachCameraAndNotify(victim);
            resetSplitComponent(victim, partner.getUUID());
            if (!victimForcedDeath) {
                ensureSpectatorVictimCanFinalizeDeath(victim);
            }
        }

        // 2. Display outcome messages to both personalities.
        displayChoiceMessage(partner, resolution.partnerMessageKey(), resolution.partnerMessageColor());
        displayChoiceMessage(victim, resolution.victimMessageKey(), resolution.victimMessageColor());

        // 3. Force-kill the partner when their choice requires death so shields/protections cannot leave
        //    a sacrificing/betraying partner alive in ADVENTURE mode.
        if (!partnerSurvives) {
            if (partner.isSpectator()) {
                partner.setGameMode(GameType.ADVENTURE);
            }
            partner.setCamera(partner);
            GameUtils.forceKillPlayer(partner, false, null, StupidExpress.id("split_personality"));
        }

        return !victimSurvives;
    }

    private static void separateAndRevive(
            ServerPlayer survivor,
            UUID formerPartnerUuid,
            ReviveAnchor anchor,
            boolean temporary60s,
            boolean isVictim) {
        if (temporary60s) {
            SplitPersonalityComponent comp = SplitPersonalityComponent.KEY.get(survivor);
            comp.setDeath(false);
            comp.setCurrentActivePerson(survivor.getUUID());
            comp.setTemporaryRevivalStartTick(TEMPORARY_REVIVAL_TICKS);
            clearOwnedSplitSkin(survivor, formerPartnerUuid);
            SRERoleDataPlayerComponent roleData = SRERoleDataPlayerComponent.KEY.getNullable(survivor);
            if (roleData != null) {
                roleData.flushDirtySlots();
            }
        } else {
            resetSplitComponent(survivor, formerPartnerUuid);
        }

        survivor.stopRiding();
        survivor.setCamera(survivor);

        boolean needsTeleport = anchor.forcedFallback()
                || survivor.serverLevel() != anchor.level()
                || survivor.isSpectator()
                || survivor.distanceToSqr(anchor.x(), anchor.y(), anchor.z()) > 0.25D;
        if (needsTeleport) {
            survivor.teleportTo(anchor.level(), anchor.x(), anchor.y(), anchor.z(), anchor.yRot(), anchor.xRot());
            survivor.setYHeadRot(anchor.yHeadRot());
            survivor.setYBodyRot(anchor.yRot());
        }

        survivor.setGameMode(GameType.ADVENTURE);
        survivor.setCamera(survivor);
        ServerPlayNetworking.send(survivor, new SplitBackCamera());

        survivor.setHealth(survivor.getMaxHealth());
        survivor.removeAllEffects();
        survivor.setRemainingFireTicks(0);
        if (isVictim) {
            SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.maybeGet(survivor).orElse(null);
            if (poison != null && poison.poisonTicks > 0) {
                poison.clear();
            }
        }
        CollisionRuntimeCache.invalidateEntity(survivor);
    }

    private static void rollbackDefibrillatorIfTriggered(ServerPlayer player) {
        DefibrillatorComponent defib = DefibrillatorComponent.KEY.getNullable(player);
        if (defib != null && defib.isDead) {
            defib.isDead = false;
            defib.resurrectionTime = 0;
            defib.corpseEntityId = null;
            defib.deathPos = null;
            ModComponents.DEFIBRILLATOR.sync(player);
            DeathPenaltyComponent penalty = DeathPenaltyComponent.KEY.getNullable(player);
            if (penalty != null && penalty.hasPenalty()) {
                penalty.init();
            }
        }
    }

    private static void ensureSpectatorVictimCanFinalizeDeath(ServerPlayer victim) {
        if (victim.isSpectator()) {
            victim.setGameMode(GameType.ADVENTURE);
            victim.setCamera(victim);
        }
    }

    private static void detachCameraAndNotify(ServerPlayer player) {
        player.setCamera(player);
        ServerPlayNetworking.send(player, new SplitBackCamera());
    }

    private static void displayChoiceMessage(
            ServerPlayer player,
            @Nullable String translationKey,
            @Nullable ChatFormatting color) {
        if (translationKey == null) { return; }
        MutableComponent msg = Component.translatable(translationKey);
        if (color != null) { msg = msg.withStyle(color); }
        player.displayClientMessage(msg, true);
    }

    private static boolean isDisconnectReason(@Nullable ResourceLocation deathReason) {
        return deathReason != null
                && ("disconnected".equals(deathReason.getPath()) || GameConstants.DeathReasons.DISCONNECT.equals(deathReason));
    }

    private static boolean isRefugeeActive(ServerLevel level) {
        RefugeeComponent refugee = RefugeeComponent.KEY.getNullable(level);
        return refugee != null && refugee.isAnyRevivals;
    }

    private static @Nullable UUID resolvePartnerUuid(ServerPlayer player, SplitPersonalityComponent component) {
        UUID main = component.getMainPersonality();
        UUID second = component.getSecondPersonality();
        if (main != null && main.equals(player.getUUID())) { return second; }
        if (second != null && second.equals(player.getUUID())) { return main; }
        return null;
    }

    private static @Nullable ServerPlayer resolveOnlinePlayer(ServerPlayer reference, UUID targetUuid) {
        if (reference.getServer() != null) {
            ServerPlayer online = reference.getServer().getPlayerList().getPlayer(targetUuid);
            if (online != null) { return online; }
        }
        Player local = reference.level().getPlayerByUUID(targetUuid);
        return local instanceof ServerPlayer sp ? sp : null;
    }

    private static ReviveAnchor buildAnchor(ServerPlayer activeBody, @Nullable ResourceLocation deathReason) {
        ServerLevel level = activeBody.serverLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(level);
        boolean unsafe = isEnvironmentalHazardPosition(activeBody, areas, deathReason);
        return new ReviveAnchor(
                level,
                activeBody.getX(),
                activeBody.getY(),
                activeBody.getZ(),
                activeBody.getYRot(),
                activeBody.getXRot(),
                activeBody.getYHeadRot(),
                unsafe
        );
    }

    private static ReviveAnchor resolveTargetAnchor(ServerPlayer survivor, ReviveAnchor baseAnchor) {
        if (!baseAnchor.forcedFallback()) { return baseAnchor; }
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(baseAnchor.level());
        if (areas != null) {
            Vec3 roomPos = GameUtils.getSpawnPos(areas, GameUtils.roomToPlayer.getOrDefault(survivor.getUUID(), 1));
            if (roomPos == null) {
                roomPos = GameUtils.getSpawnPos(areas, 1);
            }
            if (roomPos != null) {
                return new ReviveAnchor(
                        baseAnchor.level(),
                        roomPos.x(),
                        roomPos.y() + 1.0D,
                        roomPos.z(),
                        baseAnchor.yRot(),
                        baseAnchor.xRot(),
                        baseAnchor.yHeadRot(),
                        true
                );
            }
        }
        return baseAnchor;
    }

    private static boolean isEnvironmentalHazardPosition(
            ServerPlayer player,
            @Nullable AreasWorldComponent areas,
            @Nullable ResourceLocation deathReason) {
        if (deathReason != null
                && (GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)
                        || GameConstants.DeathReasons.CANNOT_SWIM.equals(deathReason)
                        || GameConstants.DeathReasons.INCINERATOR_PUSHED.equals(deathReason))) {
            return true;
        }
        if (areas != null) {
            var playArea = areas.getPlayArea();
            if (playArea != null && (player.getY() < playArea.minY || player.getY() > playArea.maxY)) {
                return true;
            }
            if (!areas.areasSettings.canUnderWater && player.isUnderWater()) {
                return true;
            }
        }
        return false;
    }

    public static void resetSplitComponent(ServerPlayer player, @Nullable UUID formerPartnerUuid) {
        WorldModifierComponent.KEY.get(player.level()).removeModifier(player.getUUID(), SEModifiers.SPLIT_PERSONALITY);
        SplitPersonalityComponent.KEY.remove(player);
        clearOwnedSplitSkin(player, formerPartnerUuid);
        CollisionRuntimeCache.invalidateEntity(player);
    }

    public static void clearOwnedSplitSkin(ServerPlayer player, @Nullable UUID formerPartnerUuid) {
        SkinSplitPersonalityComponent skin = SkinSplitPersonalityComponent.KEY.getNullable(player);
        if (skin == null) { return; }
        UUID appearAs = skin.getSkinToAppearAs();
        if (appearAs == null || (formerPartnerUuid != null && formerPartnerUuid.equals(appearAs))) {
            SkinSplitPersonalityComponent.KEY.remove(player);
        }
    }

    public static ServerPlayer getOtherPersonality(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.getNullable(player);
        if (component == null || component.getMainPersonality() == null)
            return null;
        UUID otherPersonalityUUID = resolvePartnerUuid(player, component);
        if (otherPersonalityUUID == null) { return null; }
        return resolveOnlinePlayer(player, otherPersonalityUUID);
    }

    public static boolean isObserver(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.getNullable(player);
        if (component == null || component.getTemporaryRevivalStartTick() > 0 || component.isDeath())
            return false;
        return !component.isCurrentlyActive();
    }
}
