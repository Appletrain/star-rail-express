// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Resolves the crosshair display name for disguised players (Morphling, Amon,
 * Skincrawler, Embalmer) while preserving target prefixes and name colors across
 * entity {@link Player#getDisplayName()} hooks, {@link PlayerInfo#getTabListDisplayName()},
 * and vanilla scoreboard {@link PlayerTeam} prefixes.
 */
@Environment(EnvType.CLIENT)
public final class DisguisedNameResolver {
    private DisguisedNameResolver() {
    }

    /**
     * Resolves the display name component of {@code disguiseUuid} for rendering over
     * {@code target}, returning {@code null} only when no identity source is available.
     */
    public static @Nullable Component resolve(@Nullable Player target, @Nullable UUID disguiseUuid) {
        if (disguiseUuid == null) {
            return null;
        }
        if (target != null && disguiseUuid.equals(target.getUUID())) {
            return target.getDisplayName();
        }

        Minecraft mc = safeMinecraft();
        PlayerInfo liveInfo = (mc != null && mc.getConnection() != null)
                ? mc.getConnection().getPlayerInfo(disguiseUuid)
                : null;
        PlayerInfo cachedInfo = ClientSkinCache.getCachedPlayerInfo(disguiseUuid);
        Player disguisedEntity = (mc != null && mc.level != null)
                ? mc.level.getPlayerByUUID(disguiseUuid)
                : null;

        String playerName = resolvePlayerName(liveInfo, disguisedEntity, cachedInfo);

        Component entityDisplayName = null;
        if (disguisedEntity != null && !disguisedEntity.isSpectator()) {
            entityDisplayName = disguisedEntity.getDisplayName();
        }

        Component tabDisplayName = resolveTabDisplayName(liveInfo, cachedInfo);
        PlayerTeam team = resolveTeam(mc, liveInfo, cachedInfo, playerName);

        return resolveComponent(entityDisplayName, tabDisplayName, team, playerName);
    }

    /**
     * Pure resolution logic separated for headless unit testing.
     *
     * <p>Priority:
     * <ol>
     *   <li>Decorated non-spectator entity {@code getDisplayName()} (matches undisguised
     *       {@code RoleNameRenderer} behavior for both {@link PlayerTeam} and {@code Player#getDisplayName} mixins).</li>
     *   <li>Decorated {@code tabListDisplayName} (covers out-of-tracking-range targets and
     *       server-side {@code UPDATE_DISPLAY_NAME} prefix mods).</li>
     *   <li>Vanilla scoreboard {@link PlayerTeam} formatting ({@code playerPrefix + name + playerSuffix}
     *       and team color) resolved from live tab info, cached info, or client scoreboard.</li>
     *   <li>Undecorated entity / tab / literal name fallback.</li>
     * </ol>
     */
    static @Nullable Component resolveComponent(
            @Nullable Component entityDisplayName,
            @Nullable Component tabDisplayName,
            @Nullable PlayerTeam team,
            @Nullable String playerName
    ) {
        boolean hasEntity = !isBlank(entityDisplayName);
        boolean hasTab = !isBlank(tabDisplayName);
        boolean hasName = playerName != null && !playerName.isBlank();

        if (hasEntity && !isPlainUnstyledMatchingName(entityDisplayName, playerName)) {
            return entityDisplayName.copy();
        }
        if (hasTab && !isPlainUnstyledMatchingName(tabDisplayName, playerName)) {
            return tabDisplayName.copy();
        }
        if (team != null && hasName) {
            return PlayerTeam.formatNameForTeam(team, Component.literal(playerName));
        }
        if (hasEntity) {
            return entityDisplayName.copy();
        }
        if (hasTab) {
            return tabDisplayName.copy();
        }
        if (hasName) {
            return Component.literal(playerName);
        }
        return null;
    }

    static boolean isPlainUnstyledMatchingName(@Nullable Component component, @Nullable String playerName) {
        if (isBlank(component)) {
            return true;
        }
        String raw = component.getString();
        if (playerName == null || !raw.equals(playerName) || raw.indexOf('§') >= 0) {
            return false;
        }
        return !hasVisualFormatting(component);
    }

    private static boolean hasVisualFormatting(Component component) {
        if (hasVisualStyle(component.getStyle())) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            if (hasVisualFormatting(sibling)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasVisualStyle(Style style) {
        if (style == null) {
            return false;
        }
        return style.getColor() != null
                || style.isBold()
                || style.isItalic()
                || style.isUnderlined()
                || style.isStrikethrough()
                || style.isObfuscated();
    }

    private static boolean isBlank(@Nullable Component component) {
        return component == null || component.getString().isBlank();
    }

    private static @Nullable String resolvePlayerName(
            @Nullable PlayerInfo liveInfo,
            @Nullable Player disguisedEntity,
            @Nullable PlayerInfo cachedInfo
    ) {
        String name = profileName(liveInfo);
        if (name != null) {
            return name;
        }
        if (disguisedEntity != null) {
            String scoreboardName = disguisedEntity.getScoreboardName();
            if (scoreboardName != null && !scoreboardName.isBlank()) {
                return scoreboardName;
            }
        }
        return profileName(cachedInfo);
    }

    private static @Nullable String profileName(@Nullable PlayerInfo info) {
        if (info == null || info.getProfile() == null) {
            return null;
        }
        String name = info.getProfile().getName();
        return (name == null || name.isBlank()) ? null : name;
    }

    private static @Nullable Component resolveTabDisplayName(
            @Nullable PlayerInfo liveInfo,
            @Nullable PlayerInfo cachedInfo
    ) {
        if (liveInfo != null) {
            Component liveTab = liveInfo.getTabListDisplayName();
            if (!isBlank(liveTab)) {
                return liveTab;
            }
        }
        if (cachedInfo != null) {
            Component cachedTab = cachedInfo.getTabListDisplayName();
            if (!isBlank(cachedTab)) {
                return cachedTab;
            }
        }
        return null;
    }

    private static @Nullable PlayerTeam resolveTeam(
            @Nullable Minecraft mc,
            @Nullable PlayerInfo liveInfo,
            @Nullable PlayerInfo cachedInfo,
            @Nullable String playerName
    ) {
        PlayerTeam team = null;
        if (liveInfo != null) {
            team = safeTeam(liveInfo);
        }
        if (team == null && cachedInfo != null) {
            team = safeTeam(cachedInfo);
        }
        if (team == null && mc != null && mc.level != null && playerName != null && !playerName.isBlank()) {
            team = mc.level.getScoreboard().getPlayersTeam(playerName);
        }
        return team;
    }

    private static @Nullable PlayerTeam safeTeam(PlayerInfo info) {
        try {
            return info.getTeam();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static @Nullable Minecraft safeMinecraft() {
        try {
            return Minecraft.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
