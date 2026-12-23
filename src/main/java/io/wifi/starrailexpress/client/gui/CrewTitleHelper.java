// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.StringUtil;
import net.minecraft.world.scores.PlayerTeam;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Resolves and formats player titles from the vanilla scoreboard {@link PlayerTeam} prefix
 * (System B) for client dossier UIs ({@code GuessRoleScreen}, {@code PlayerStatsScreen}).
 */
@Environment(EnvType.CLIENT)
public final class CrewTitleHelper {

    private record StyledRun(Style style, String text) {
    }

    private CrewTitleHelper() {
    }

    /**
     * Resolves the raw {@link PlayerTeam#getPlayerPrefix()} for a passenger on the client,
     * preferring the live tab-list entry before falling back to a cached {@link PlayerInfo}
     * snapshot and the client {@link net.minecraft.world.scores.Scoreboard}.
     */
    public static @Nullable Component resolveRawTeamPrefix(
            @Nullable PlayerInfo cachedInfo,
            @Nullable UUID uuid,
            @Nullable String fallbackName
    ) {
        try {
            Minecraft mc = safeMinecraft();
            UUID effectiveUuid = uuid != null
                    ? uuid
                    : (cachedInfo != null && cachedInfo.getProfile() != null ? cachedInfo.getProfile().getId() : null);

            PlayerInfo liveInfo = null;
            PlayerTeam team = null;
            if (mc != null && mc.getConnection() != null && effectiveUuid != null) {
                liveInfo = mc.getConnection().getPlayerInfo(effectiveUuid);
                if (liveInfo != null) {
                    team = liveInfo.getTeam();
                }
            }
            if (team == null && cachedInfo != null) {
                team = cachedInfo.getTeam();
            }
            if (team == null && mc != null && mc.level != null) {
                String playerName = resolvePlayerName(liveInfo, cachedInfo, fallbackName, mc, effectiveUuid);
                if (playerName != null && !playerName.isBlank()) {
                    team = mc.level.getScoreboard().getPlayersTeam(playerName);
                }
            }
            return team != null ? team.getPlayerPrefix() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Resolves and normalizes the passenger's scoreboard team title, or returns {@code null}
     * when the player has no active non-blank team prefix.
     */
    public static @Nullable Component resolveTeamTitle(
            @Nullable PlayerInfo cachedInfo,
            @Nullable UUID uuid,
            @Nullable String fallbackName
    ) {
        return normalizeTitleComponent(resolveRawTeamPrefix(cachedInfo, uuid, fallbackName));
    }

    /**
     * Trims outer whitespace from a team prefix while preserving per-segment {@link Style}
     * colors and formatting. Returns {@code null} when the visible text is blank.
     */
    public static @Nullable Component normalizeTitleComponent(@Nullable Component rawPrefix) {
        if (rawPrefix == null) {
            return null;
        }
        List<StyledRun> runs = new ArrayList<>();
        rawPrefix.visit((style, text) -> {
            if (text != null && !text.isEmpty()) {
                runs.add(new StyledRun(style, text));
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (runs.isEmpty()) {
            return null;
        }

        // Trim leading whitespace across leading runs while keeping any leading § formatting codes intact
        int firstIdx = 0;
        while (firstIdx < runs.size()) {
            StyledRun r = runs.get(firstIdx);
            String trimmed = trimLeadingWhitespacePreservingLegacyCodes(r.text());
            if (StringUtil.stripColor(trimmed).isEmpty()) {
                firstIdx++;
            } else {
                runs.set(firstIdx, new StyledRun(r.style(), trimmed));
                break;
            }
        }
        if (firstIdx >= runs.size()) {
            return null;
        }

        // Trim trailing whitespace across trailing runs
        int lastIdx = runs.size() - 1;
        while (lastIdx >= firstIdx) {
            StyledRun r = runs.get(lastIdx);
            String trimmed = trimTrailingWhitespace(r.text());
            if (StringUtil.stripColor(trimmed).isEmpty()) {
                lastIdx--;
            } else {
                runs.set(lastIdx, new StyledRun(r.style(), trimmed));
                break;
            }
        }
        if (lastIdx < firstIdx) {
            return null;
        }

        MutableComponent out = Component.empty();
        StringBuilder plainCheck = new StringBuilder();
        for (int i = firstIdx; i <= lastIdx; i++) {
            StyledRun r = runs.get(i);
            if (!r.text().isEmpty()) {
                out.append(Component.literal(r.text()).withStyle(r.style()));
                plainCheck.append(r.text());
            }
        }
        if (StringUtil.stripColor(plainCheck.toString()).trim().isEmpty()) {
            return null;
        }
        return out;
    }

    /**
     * Lifts dark explicit {@link TextColor} segments via {@link NocturnalUiMotion#liftColorHsl}
     * so dark System B colors (such as {@code black}, {@code dark_blue}, {@code dark_red}) remain
     * crisp and legible on dark Midnight Morocco Leather surfaces without altering bright colors.
     */
    public static @Nullable Component liftForDarkSurface(@Nullable Component title) {
        Component normalized = normalizeTitleComponent(title);
        if (normalized == null) {
            return null;
        }
        MutableComponent out = Component.empty();
        normalized.visit((style, text) -> {
            if (text != null && !text.isEmpty()) {
                Style effective = style;
                TextColor color = style.getColor();
                if (color != null) {
                    int lifted = NocturnalUiMotion.liftColorHsl(0xFF000000 | color.getValue(), 0.54f, 0.25f, 1.0f);
                    effective = style.withColor(TextColor.fromRgb(lifted & 0x00FFFFFF));
                }
                out.append(Component.literal(text).withStyle(effective));
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /**
     * Extracts color-stripped trimmed plain text from a title component (for search/plain headers).
     */
    public static String extractPlainText(@Nullable Component title) {
        if (title == null) {
            return "";
        }
        String stripped = StringUtil.stripColor(title.getString());
        return stripped == null ? "" : stripped.trim();
    }

    /**
     * Joins a plain title prefix with a player name using natural spacing:
     * bracketed prefixes (such as {@code 【列车长】} or {@code [VIP]}) attach directly
     * like vanilla chat/tab, while unbracketed prefixes insert a single space.
     */
    public static String joinPlainTitleAndName(@Nullable String titlePlain, String playerName) {
        String safeName = playerName == null ? "" : playerName;
        if (titlePlain == null || titlePlain.isBlank()) {
            return safeName;
        }
        String trimmed = titlePlain.trim();
        return needsSeparatorAfter(trimmed) ? (trimmed + " " + safeName) : (trimmed + safeName);
    }

    /**
     * Joins a styled title component with a styled player name component using natural spacing.
     */
    public static MutableComponent joinStyledTitleAndName(@Nullable Component styledTitle, Component nameComponent) {
        if (styledTitle == null) {
            return nameComponent.copy();
        }
        String plain = extractPlainText(styledTitle);
        if (plain.isEmpty()) {
            return nameComponent.copy();
        }
        MutableComponent out = Component.empty().append(styledTitle.copy());
        if (needsSeparatorAfter(plain)) {
            out.append(Component.literal(" "));
        }
        out.append(nameComponent.copy());
        return out;
    }

    /**
     * Truncates a styled {@link Component} to {@code maxWidth} pixels with {@code ".."}
     * while preserving per-segment colors and styles.
     */
    public static Component truncateStyled(Font font, @Nullable Component styled, int maxWidth) {
        if (styled == null || maxWidth <= 0) {
            return Component.empty();
        }
        if (font.width(styled) <= maxWidth) {
            return styled;
        }
        String ellipsis = "..";
        int ew = font.width(ellipsis);
        if (maxWidth <= ew) {
            FormattedText head = font.getSplitter().headByWidth(styled, maxWidth, Style.EMPTY);
            return rebuildFormatted(head, null);
        }
        FormattedText head = font.getSplitter().headByWidth(styled, maxWidth - ew, Style.EMPTY);
        return rebuildFormatted(head, ellipsis);
    }

    private static Component rebuildFormatted(FormattedText text, @Nullable String trailingEllipsis) {
        MutableComponent out = Component.empty();
        Style[] lastStyle = {Style.EMPTY};
        text.visit((style, seg) -> {
            if (seg != null && !seg.isEmpty()) {
                out.append(Component.literal(seg).withStyle(style));
                lastStyle[0] = style;
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (trailingEllipsis != null && !trailingEllipsis.isEmpty()) {
            out.append(Component.literal(trailingEllipsis).withStyle(lastStyle[0]));
        }
        return out;
    }

    private static boolean needsSeparatorAfter(String trimmedPrefix) {
        if (trimmedPrefix.isEmpty()) {
            return false;
        }
        char last = trimmedPrefix.charAt(trimmedPrefix.length() - 1);
        return last != '】' && last != ']' && last != ')' && last != '）' && last != '>' && last != '》';
    }

    private static String trimLeadingWhitespacePreservingLegacyCodes(String input) {
        int len = input.length();
        int i = 0;
        StringBuilder prefixCodes = null;
        while (i < len) {
            char ch = input.charAt(i);
            if (ch == '§' && i + 1 < len) {
                if (prefixCodes == null) {
                    prefixCodes = new StringBuilder();
                }
                prefixCodes.append(ch).append(input.charAt(i + 1));
                i += 2;
            } else if (Character.isWhitespace(ch)) {
                i++;
            } else {
                break;
            }
        }
        if (i >= len) {
            return "";
        }
        String tail = input.substring(i);
        return prefixCodes != null ? prefixCodes.append(tail).toString() : tail;
    }

    private static String trimTrailingWhitespace(String input) {
        int end = input.length();
        while (end > 0 && Character.isWhitespace(input.charAt(end - 1))) {
            end--;
        }
        return end == input.length() ? input : input.substring(0, end);
    }

    private static @Nullable String resolvePlayerName(
            @Nullable PlayerInfo liveInfo,
            @Nullable PlayerInfo cachedInfo,
            @Nullable String fallbackName,
            Minecraft mc,
            @Nullable UUID uuid
    ) {
        if (liveInfo != null && liveInfo.getProfile() != null && liveInfo.getProfile().getName() != null) {
            return liveInfo.getProfile().getName();
        }
        if (cachedInfo != null && cachedInfo.getProfile() != null && cachedInfo.getProfile().getName() != null) {
            return cachedInfo.getProfile().getName();
        }
        if (fallbackName != null && !fallbackName.isBlank()) {
            return fallbackName;
        }
        if (mc.player != null && uuid != null && mc.player.getUUID().equals(uuid)) {
            return mc.player.getScoreboardName();
        }
        return null;
    }

    private static @Nullable Minecraft safeMinecraft() {
        try {
            return Minecraft.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
