// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Synchronizes renderer-only skin overrides ({@code jeb_}, low-mood shuffle,
 * split personality, morphling, fixed role skins, and psycho skins) into
 * {@link OnGettingPlayerSkin#EVENT} so {@link AbstractClientPlayer#getSkin()}
 * matches {@code PlayerRenderer#getTextureLocation}.
 *
 * <p>Without this, mods that read {@code player.getSkin()} directly—such as
 * 3D Skin Layers ({@code skinlayers3d}), slim/wide renderer selection, and
 * ETF—render the original skin's outer layer over the disguised inner layer.</p>
 */
@Environment(EnvType.CLIENT)
public final class ClientDisguiseSkinSync {

    static final ResourceLocation EARLY_PHASE =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "legacy_renderer_skin_sync");

    private static final ThreadLocal<Boolean> IN_CALLBACK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static boolean registered;

    private ClientDisguiseSkinSync() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        OnGettingPlayerSkin.EVENT.addPhaseOrdering(EARLY_PHASE, Event.DEFAULT_PHASE);
        OnGettingPlayerSkin.EVENT.register(EARLY_PHASE, ClientDisguiseSkinSync::onGetPlayerSkin);
    }

    private static PlayerSkinResult onGetPlayerSkin(AbstractClientPlayer player, PlayerSkin originalSkin) {
        if (player == null || originalSkin == null || IN_CALLBACK.get()) {
            return PlayerSkinResult.SKIP;
        }
        IN_CALLBACK.set(Boolean.TRUE);
        try {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.level == null) {
                return PlayerSkinResult.SKIP;
            }
            Level level = player.level();
            if (level == null || level != client.level || SRE.isLobby || SREClient.isInLobby) {
                return PlayerSkinResult.SKIP;
            }
            if (player.hasEffect(ModEffects.DISGUISE)) {
                return PlayerSkinResult.SKIP;
            }
            UUID effectiveUuid = effectivePlayerUuid(player);
            if (isLooseEndVisual(player, effectiveUuid)) {
                return PlayerSkinResult.SKIP;
            }

            OverrideInputs inputs = collectInputs(player, level, originalSkin);
            PlayerSkin resolved = resolvePlayerSkin(inputs, originalSkin,
                    targetUuid -> lookupCachedPlayerSkin(client, targetUuid),
                    () -> JebBuiltInSkins.getOrAssign(effectiveUuid));
            if (resolved != null && resolved.texture() != null) {
                return PlayerSkinResult.playerSkin(resolved);
            }
            return PlayerSkinResult.SKIP;
        } catch (RuntimeException | LinkageError ignored) {
            return PlayerSkinResult.SKIP;
        } finally {
            IN_CALLBACK.set(Boolean.FALSE);
        }
    }

    private static UUID effectivePlayerUuid(AbstractClientPlayer player) {
        return player instanceof MirrorPlayerCopy mirror ? mirror.getSourceId() : player.getUUID();
    }

    private static boolean isLooseEndVisual(AbstractClientPlayer player, UUID playerUuid) {
        if (SREClient.gameComponent != null && SREClient.gameComponent.isPublicLooseEndVisual(playerUuid)) {
            return true;
        }
        return RoleUtils.isPlayerTheJob(player, TMMRoles.LOOSE_END)
                || RoleUtils.isPlayerTheJob(player, SpecialGameModeRoles.SUPER_LOOSE_END);
    }

    private static OverrideInputs collectInputs(AbstractClientPlayer player, Level level, PlayerSkin originalSkin) {
        UUID playerUuid = effectivePlayerUuid(player);
        boolean isSlim = originalSkin.model() == PlayerSkin.Model.SLIM;

        ResourceLocation roleNormalSkin = null;
        ResourceLocation psychoSkin = null;
        if (SREClient.gameComponent != null) {
            SRERole role = SREClient.gameComponent.getRole(playerUuid);
            SRERole skinRole = role != null ? role : SREClient.gameComponent.getPublicSkinRole(playerUuid);
            if (skinRole != null) {
                roleNormalSkin = skinRole.getNormalSkin(player, isSlim);
            }
            if (roleNormalSkin == null && SREClient.PLAYER_PSYCHO_CACHE.getOrDefault(playerUuid, false)) {
                SRERole psychoRole = role;
                io.wifi.starrailexpress.cca.SREPlayerPsychoComponent psychoComp =
                        io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY.getNullable(player);
                if (psychoComp != null && psychoComp.psychoSkinRoleId != null) {
                    SRERole syncedRole = io.wifi.starrailexpress.api.TMMRoles.ROLES.get(psychoComp.psychoSkinRoleId);
                    if (syncedRole != null) { psychoRole = syncedRole; }
                }
                ResourceLocation customPsycho = psychoRole == null ? null : psychoRole.getPsychoSkin(player, isSlim);
                psychoSkin = customPsycho != null
                        ? customPsycho
                        : SRE.watheId("textures/entity/psycho" + (isSlim ? "_thin" : "") + ".png");
            }
        }

        boolean hasJebModifier = false;
        UUID jebTarget = null;
        boolean concealedByLooseEnd = SREClient.getLooseEndPenalty()
                || isLooseEndVisual(player, playerUuid);
        WorldModifierComponent worldModifiers = concealedByLooseEnd ? null : WorldModifierComponent.KEY.getNullable(level);
        if (worldModifiers != null && worldModifiers.isModifier(playerUuid, SEModifiers.JEB_)) {
            hasJebModifier = true;
            Map<UUID, UUID> jebCache = NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE;
            if (jebCache != null) {
                UUID candidate = jebCache.get(playerUuid);
                if (candidate != null && !candidate.equals(playerUuid)) {
                    jebTarget = candidate;
                }
            }
        }

        UUID insaneShuffleTarget = null;
        if (!hasJebModifier && SREClient.moodComponent != null) {
            Map<UUID, UUID> insaneCache = NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE;
            if (insaneCache != null && insaneCache.containsKey(playerUuid)) {
                ConfigWorldComponent config = ConfigWorldComponent.KEY.getNullable(level);
                if (config != null && config.insaneSeesMorphs && SREClient.moodComponent.isLowerThanDepressed()) {
                    insaneShuffleTarget = insaneCache.get(playerUuid);
                }
            }
        }

        UUID splitPersonalityTarget = null;
        SkinSplitPersonalityComponent splitPersonality = SkinSplitPersonalityComponent.KEY.getNullable(player);
        if (splitPersonality != null) {
            splitPersonalityTarget = splitPersonality.getSkinToAppearAs();
        }

        UUID morphlingTarget = null;
        MorphlingPlayerComponent morphling = MorphlingPlayerComponent.KEY.getNullable(player);
        if (morphling != null && morphling.getMorphTicks() > 0) {
            morphlingTarget = morphling.disguise;
        }

        return new OverrideInputs(
                roleNormalSkin,
                psychoSkin,
                hasJebModifier,
                jebTarget,
                insaneShuffleTarget,
                splitPersonalityTarget,
                morphlingTarget
        );
    }

    private static PlayerSkin lookupCachedPlayerSkin(Minecraft client, UUID targetUuid) {
        if (targetUuid == null) {
            return null;
        }
        PlayerInfo info = ClientSkinCache.getCachedPlayerInfo(targetUuid);
        if (info == null && client.getConnection() != null) {
            info = client.getConnection().getPlayerInfo(targetUuid);
        }
        if (info == null) {
            return null;
        }
        PlayerSkin skin = info.getSkin();
        return skin != null && skin.texture() != null ? skin : null;
    }

    static PlayerSkin resolvePlayerSkin(
            OverrideInputs inputs,
            PlayerSkin originalSkin,
            Function<UUID, PlayerSkin> targetSkinLookup
    ) {
        return resolvePlayerSkin(inputs, originalSkin, targetSkinLookup, null);
    }

    static PlayerSkin resolvePlayerSkin(
            OverrideInputs inputs,
            PlayerSkin originalSkin,
            Function<UUID, PlayerSkin> targetSkinLookup,
            java.util.function.Supplier<PlayerSkin> jebBuiltInFallback
    ) {
        if (inputs == null || originalSkin == null) {
            return null;
        }
        if (inputs.roleNormalSkin() != null) {
            return new PlayerSkin(inputs.roleNormalSkin(), null, null, null, originalSkin.model(), true);
        }
        if (inputs.psychoSkin() != null) {
            return new PlayerSkin(inputs.psychoSkin(), null, null, null, originalSkin.model(), true);
        }

        if (inputs.hasJebModifier()) {
            if (inputs.jebTarget() != null) {
                PlayerSkin onlineTarget = targetSkinLookup == null
                        ? null
                        : validSkin(targetSkinLookup.apply(inputs.jebTarget()));
                if (onlineTarget != null) {
                    return onlineTarget;
                }
                return jebBuiltInFallback == null ? null : validSkin(jebBuiltInFallback.get());
            }
            if (jebBuiltInFallback != null) {
                return validSkin(jebBuiltInFallback.get());
            }
        }

        if (!inputs.hasJebModifier()) {
            UUID shuffledTarget = inputs.insaneShuffleTarget();
            if (shuffledTarget != null) {
                return validSkin(targetSkinLookup == null ? null : targetSkinLookup.apply(shuffledTarget));
            }
        }

        if (inputs.splitPersonalityTarget() != null) {
            return validSkin(targetSkinLookup == null ? null : targetSkinLookup.apply(inputs.splitPersonalityTarget()));
        }

        if (inputs.morphlingTarget() != null) {
            return validSkin(targetSkinLookup == null ? null : targetSkinLookup.apply(inputs.morphlingTarget()));
        }

        return null;
    }

    private static PlayerSkin validSkin(PlayerSkin skin) {
        return skin != null && skin.texture() != null ? skin : null;
    }

    record OverrideInputs(
            ResourceLocation roleNormalSkin,
            ResourceLocation psychoSkin,
            boolean hasJebModifier,
            UUID jebTarget,
            UUID insaneShuffleTarget,
            UUID splitPersonalityTarget,
            UUID morphlingTarget
    ) {
    }
}
