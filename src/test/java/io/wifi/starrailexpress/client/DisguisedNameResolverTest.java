// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DisguisedNameResolverTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void prefersDecoratedEntityDisplayNameForInRangeTarget() {
        Scoreboard scoreboard = new Scoreboard();
        PlayerTeam team = scoreboard.addPlayerTeam("Alice");
        team.setPlayerPrefix(Component.literal("【列车长】").withStyle(ChatFormatting.GOLD));
        team.setColor(ChatFormatting.AQUA);

        Component entityName = Component.literal("[Custom] ")
                .withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.literal("Alice").withStyle(ChatFormatting.WHITE));
        Component tabName = Component.literal("[Tab] Alice").withStyle(ChatFormatting.GREEN);

        Component resolved = DisguisedNameResolver.resolveComponent(entityName, tabName, team, "Alice");
        assertNotNull(resolved);
        assertEquals("[Custom] Alice", resolved.getString());
    }

    @Test
    void upgradesPlainEntityNameWithVanillaClickMetadataToTabOrTeamPrefix() {
        Component plainEntityWithClickMetadata = Component.literal("Alice")
                .withStyle(Style.EMPTY
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tell Alice "))
                        .withInsertion("Alice"));
        assertTrue(DisguisedNameResolver.isPlainUnstyledMatchingName(plainEntityWithClickMetadata, "Alice"));

        Component tabPrefix = Component.literal("[VIP] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("Alice"));
        Component resolvedFromTab = DisguisedNameResolver.resolveComponent(
                plainEntityWithClickMetadata, tabPrefix, null, "Alice");
        assertNotNull(resolvedFromTab);
        assertEquals("[VIP] Alice", resolvedFromTab.getString());

        Scoreboard scoreboard = new Scoreboard();
        PlayerTeam team = scoreboard.addPlayerTeam("Alice");
        team.setPlayerPrefix(Component.literal("【星夜】").withStyle(ChatFormatting.GOLD));
        team.setColor(ChatFormatting.YELLOW);

        Component resolvedFromTeam = DisguisedNameResolver.resolveComponent(
                plainEntityWithClickMetadata, null, team, "Alice");
        assertNotNull(resolvedFromTeam);
        assertEquals("【星夜】Alice", resolvedFromTeam.getString());
        assertEquals(ChatFormatting.YELLOW.getColor(), resolvedFromTeam.getStyle().getColor().getValue());
    }

    @Test
    void formatsScoreboardTeamPrefixWhenOutOfTrackingRangeOrSpectator() {
        Scoreboard scoreboard = new Scoreboard();
        PlayerTeam team = scoreboard.addPlayerTeam("Mike");
        MutableComponent complexPrefix = Component.empty()
                .append(Component.literal("【").withStyle(ChatFormatting.GOLD))
                .append(Component.literal("星").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("夜").withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal("】").withStyle(ChatFormatting.GOLD));
        team.setPlayerPrefix(complexPrefix);
        team.setColor(ChatFormatting.GREEN);

        // Bare tab name without prefix or styling must not shadow System B scoreboard prefix.
        Component bareTabName = Component.literal("Mike");
        Component resolved = DisguisedNameResolver.resolveComponent(null, bareTabName, team, "Mike");
        assertNotNull(resolved);
        assertEquals("【星夜】Mike", resolved.getString());
        assertEquals(ChatFormatting.GREEN.getColor(), resolved.getStyle().getColor().getValue());
    }

    @Test
    void usesDecoratedTabDisplayNameWhenTargetIsOutOfRangeWithoutTeamPrefix() {
        Scoreboard scoreboard = new Scoreboard();
        PlayerTeam gameTeam = scoreboard.addPlayerTeam("harpymodloader_game");

        Component tabWithPrefix = Component.literal("§6[Admin] §fBob");
        assertFalse(DisguisedNameResolver.isPlainUnstyledMatchingName(tabWithPrefix, "Bob"));

        Component resolved = DisguisedNameResolver.resolveComponent(null, tabWithPrefix, gameTeam, "Bob");
        assertNotNull(resolved);
        assertEquals("§6[Admin] §fBob", resolved.getString());
    }

    @Test
    void preservesColoredEntityNameWithoutPrefix() {
        Component coloredName = Component.literal("Carol").withStyle(ChatFormatting.AQUA);
        assertFalse(DisguisedNameResolver.isPlainUnstyledMatchingName(coloredName, "Carol"));

        Component resolved = DisguisedNameResolver.resolveComponent(coloredName, null, null, "Carol");
        assertNotNull(resolved);
        assertEquals("Carol", resolved.getString());
        assertEquals(ChatFormatting.AQUA.getColor(), resolved.getStyle().getColor().getValue());
    }

    @Test
    void handlesPlainAndEmptyFallbacksSafely() {
        Component literalFallback = DisguisedNameResolver.resolveComponent(null, null, null, "Dave");
        assertNotNull(literalFallback);
        assertEquals("Dave", literalFallback.getString());

        assertNull(DisguisedNameResolver.resolveComponent(null, null, null, null));
        assertNull(DisguisedNameResolver.resolveComponent(Component.empty(), Component.literal("   "), null, " "));
    }

    @Test
    void sreClientEventsRoutesAllDisguiseRolesThroughDisguisedNameResolver() throws Exception {
        String source = Files.readString(
                Path.of("src/main/java/io/wifi/starrailexpress/client/SREClientEvents.java"),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("private static Component getDisplayName(PlayerInfo"),
                "SREClientEvents must not retain the legacy PlayerInfo-only getDisplayName helper");
        assertTrue(source.contains("DisguisedNameResolver.resolve(target, disguiseTarget)"),
                "Amon disguise nameplate must route through DisguisedNameResolver");
        assertTrue(source.contains("DisguisedNameResolver.resolve(target, stolenTarget)"),
                "Skincrawler disguise nameplate must route through DisguisedNameResolver");
        assertTrue(source.contains("DisguisedNameResolver.resolve(target, embalmerTarget)"),
                "Embalmer disguise nameplate must route through DisguisedNameResolver");
        assertTrue(source.contains("DisguisedNameResolver.resolve(target, mocca.disguise)"),
                "Morphling disguise nameplate must route through DisguisedNameResolver");
    }
}
