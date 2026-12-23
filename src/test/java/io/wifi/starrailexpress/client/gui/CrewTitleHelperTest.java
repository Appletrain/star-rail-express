// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrewTitleHelperTest {

    @Test
    void normalizeTitleRejectsBlankAndPreservesMultiSegmentSystemBColors() {
        assertNull(CrewTitleHelper.normalizeTitleComponent(null));
        assertNull(CrewTitleHelper.normalizeTitleComponent(Component.empty()));
        assertNull(CrewTitleHelper.normalizeTitleComponent(Component.literal("   \t ")));
        assertNull(CrewTitleHelper.normalizeTitleComponent(Component.literal("§6  §r")));

        MutableComponent complex = Component.empty()
                .append(Component.literal("  【").withStyle(ChatFormatting.GOLD))
                .append(Component.literal("星").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("夜").withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal("】  ").withStyle(ChatFormatting.GOLD));

        Component normalized = CrewTitleHelper.normalizeTitleComponent(complex);
        assertNotNull(normalized);
        assertEquals("【星夜】", CrewTitleHelper.extractPlainText(normalized));

        List<TextColor> colors = new ArrayList<>();
        normalized.visit((style, text) -> {
            if (!text.isEmpty()) {
                colors.add(style.getColor());
            }
            return Optional.empty();
        }, Style.EMPTY);
        assertEquals(4, colors.size());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GOLD), colors.get(0));
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.AQUA), colors.get(1));
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE), colors.get(2));
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GOLD), colors.get(3));

        Component legacy = CrewTitleHelper.normalizeTitleComponent(Component.literal(" §6  【列车长】 "));
        assertNotNull(legacy);
        assertEquals("【列车长】", CrewTitleHelper.extractPlainText(legacy));
        assertTrue(legacy.getString().startsWith("§6"));
    }

    @Test
    void liftForDarkSurfaceBrightensDarkColorsWithoutWashingOutBrightOrUnstyledText() {
        MutableComponent mixed = Component.empty()
                .append(Component.literal("【").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("暗蓝").withStyle(ChatFormatting.DARK_BLUE))
                .append(Component.literal("明青").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("白").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("】"));

        Component lifted = CrewTitleHelper.liftForDarkSurface(mixed);
        assertNotNull(lifted);
        assertEquals("【暗蓝明青白】", CrewTitleHelper.extractPlainText(lifted));

        List<TextColor> colors = new ArrayList<>();
        lifted.visit((style, text) -> {
            if (!text.isEmpty()) {
                colors.add(style.getColor());
            }
            return Optional.empty();
        }, Style.EMPTY);
        assertEquals(5, colors.size());

        // Black & dark_blue must be lifted to >= 0.54 lightness for readability on navy cards
        float blackL = NocturnalUiMotion.rgbToHsl(colors.get(0).getValue())[2];
        float darkBlueL = NocturnalUiMotion.rgbToHsl(colors.get(1).getValue())[2];
        assertTrue(blackL >= 0.53f, "Black title color must be lifted, got L=" + blackL);
        assertTrue(darkBlueL >= 0.53f, "Dark blue title color must be lifted, got L=" + darkBlueL);

        // Aqua & white stay vivid/untouched
        assertEquals(0x55FFFF, colors.get(2).getValue());
        assertEquals(0xFFFFFF, colors.get(3).getValue());

        // Unstyled trailing bracket keeps null color so caller fallback applies
        assertNull(colors.get(4));
    }

    @Test
    void joinsBracketedAndUnbracketedTitlesNaturallyAndSupportsPinyinSearch() {
        assertEquals("Mike", CrewTitleHelper.joinPlainTitleAndName(null, "Mike"));
        assertEquals("Mike", CrewTitleHelper.joinPlainTitleAndName("   ", "Mike"));
        assertEquals("【列车长】Mike", CrewTitleHelper.joinPlainTitleAndName("【列车长】", "Mike"));
        assertEquals("[VIP]Mike", CrewTitleHelper.joinPlainTitleAndName("[VIP]", "Mike"));
        assertEquals("Captain Mike", CrewTitleHelper.joinPlainTitleAndName("Captain", "Mike"));

        Component styledBracketed = CrewTitleHelper.joinStyledTitleAndName(
                Component.literal("【星夜列车长】").withStyle(ChatFormatting.GOLD),
                Component.literal("Mike"));
        assertEquals("【星夜列车长】Mike", styledBracketed.getString());

        Component styledPlain = CrewTitleHelper.joinStyledTitleAndName(
                Component.literal("VIP").withStyle(ChatFormatting.AQUA),
                Component.literal("Mike"));
        assertEquals("VIP Mike", styledPlain.getString());

        String extracted = CrewTitleHelper.extractPlainText(
                Component.literal("【星夜列车长】").withStyle(ChatFormatting.GOLD));
        assertTrue(PinYinUtils.matches("lcz", "Mike", extracted, null));
        assertTrue(PinYinUtils.matches("xingye", "Mike", extracted, null));
        assertTrue(PinYinUtils.matches("列车长", "Mike", extracted, null));
    }

    @Test
    void tooltipTitleKeyExistsInAllThreeNoellesrolesLocales() throws Exception {
        Path langDir = Path.of("src/main/resources/assets/noellesroles/lang");
        for (String file : List.of("zh_cn.json", "en_us.json", "zh_tw.json")) {
            JsonObject obj = JsonParser.parseString(
                    Files.readString(langDir.resolve(file), StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(obj.has("screen.noellesroles.modal.tooltip.title"),
                    file + " missing screen.noellesroles.modal.tooltip.title");
            String val = obj.get("screen.noellesroles.modal.tooltip.title").getAsString();
            assertTrue(val.contains("%s"), file + " tooltip.title must contain %s placeholder: " + val);
        }
    }
}
