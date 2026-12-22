// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;

import net.minecraft.ChatFormatting;
import org.junit.jupiter.api.Test;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;

import static org.junit.jupiter.api.Assertions.*;

class SplitPersonalityPanelTest {

    @Test
    void standardLayoutIsHorizontallySymmetricAndWithinBounds() {
        var layout = SplitPersonalityPanel.solveLayout(640, 360, 196);
        assertFalse(layout.compact());
        int leftDist = layout.centerX() - layout.sacrificeX();
        int rightDist = (layout.betrayX() + layout.choiceButtonWidth()) - layout.centerX();
        assertEquals(leftDist, rightDist);
        assertEquals(SplitPersonalityPanel.STANDARD_BUTTON_GAP,
                layout.betrayX() - (layout.sacrificeX() + layout.choiceButtonWidth()));
        assertTrue(layout.titleY() >= 196);
        assertTrue(layout.bottomY() <= 360 - SplitPersonalityPanel.BOTTOM_MARGIN);
    }

    @Test
    void lowHeightViewportNeverClipsBelowScreen() {
        var layout = SplitPersonalityPanel.solveLayout(427, 240, 136);
        assertTrue(layout.bottomY() <= 240 - SplitPersonalityPanel.BOTTOM_MARGIN);
        assertTrue(layout.titleY() >= SplitPersonalityPanel.TOP_MARGIN);
    }

    @Test
    void ticketInventoryWithPlayerStripSwitchesToCompactRowWithoutOverlap() {
        var layout = SplitPersonalityPanel.solveLayout(640, 360, 278);
        assertTrue(layout.compact());
        assertTrue(layout.titleY() >= 278);
        assertTrue(layout.bottomY() <= 360 - SplitPersonalityPanel.BOTTOM_MARGIN);
        assertEquals(layout.choiceButtonY(), layout.hideY());
        int totalLeft = layout.sacrificeX();
        int totalRight = layout.hideX() + layout.hideWidth();
        assertEquals(layout.centerX() - totalLeft, totalRight - layout.centerX());
    }

    @Test
    void choiceFormattingAndTranslationHandleNoneExplicitly() {
        assertEquals("hud.stupid_express.split_personality.sacrifice",
                SplitPersonalityPanel.choiceTranslationKey(ChoiceType.SACRIFICE));
        assertEquals(ChatFormatting.DARK_GREEN, SplitPersonalityPanel.choiceFormatting(ChoiceType.SACRIFICE));
        assertEquals("hud.stupid_express.split_personality.betray",
                SplitPersonalityPanel.choiceTranslationKey(ChoiceType.BETRAY));
        assertEquals(ChatFormatting.DARK_RED, SplitPersonalityPanel.choiceFormatting(ChoiceType.BETRAY));
        assertEquals("hud.stupid_express.split_personality.choice_none",
                SplitPersonalityPanel.choiceTranslationKey(ChoiceType.NONE));
        assertEquals(ChatFormatting.GRAY, SplitPersonalityPanel.choiceFormatting(ChoiceType.NONE));
        assertEquals("hud.stupid_express.split_personality.choice_none",
                SplitPersonalityPanel.choiceTranslationKey(null));
    }

    @Test
    void displayGuardsMatchServerEditableState() {
        assertFalse(SplitPersonalityPanel.shouldDisplay(true, false, null));
        assertTrue(SplitPersonalityPanel.shouldDisplay(true, false, true, true, false, -1));
        assertTrue(SplitPersonalityPanel.shouldDisplay(true, false, true, true, false, 0));
        assertFalse(SplitPersonalityPanel.shouldDisplay(false, false, true, true, false, -1));
        assertFalse(SplitPersonalityPanel.shouldDisplay(true, true, true, true, false, -1));
        assertFalse(SplitPersonalityPanel.shouldDisplay(true, false, false, true, false, -1));
        assertFalse(SplitPersonalityPanel.shouldDisplay(true, false, true, false, false, -1));
        assertFalse(SplitPersonalityPanel.shouldDisplay(true, false, true, true, true, -1));
        assertFalse(SplitPersonalityPanel.shouldDisplay(true, false, true, true, false, 1200));
    }
}
