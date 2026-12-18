// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillHudPanelTest {
    private final SkillHudPanel panel = new SkillHudPanel();
    private final Font font = new Font(id -> null, false) {
        @Override public int width(FormattedText text) { return text.getString().length() * 6; }
    };

    @Test
    void pelicanCooldownAndProgressShareOneAnchoredFrame() {
        Capture hud = new Capture();
        panel.line(Component.literal("31s"), 0xFF5555);
        panel.line(Component.literal("3/11"), 0xFF6F8A24);
        panel.render(hud, font);
        assertEquals(1, hud.frames);
        assertEquals(List.of("31s", "3/11"), hud.text);
        assertEquals(List.of(0xFFFF5555, 0xFF6F8A24), hud.colors);
        assertEquals(hud.right - 6, hud.ends.getFirst());
        assertEquals(hud.ends.getFirst(), hud.ends.getLast());
        assertTrue(hud.ys.getFirst() + font.lineHeight < hud.ys.getLast());

        panel.clear();
        Capture ready = new Capture();
        panel.line(Component.literal("3/11"), 0xFF6F8A24);
        panel.render(ready, font);
        assertEquals(List.of("3/11"), ready.text);
        assertEquals(hud.bottom, ready.bottom);
        assertEquals(hud.right, ready.right);
        assertTrue(hud.top < ready.top);
        assertEquals(ready.guiHeight() - 18 - CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT, ready.bottom);
        panel.clear();
        Capture empty = new Capture();
        panel.render(empty, font);
        assertEquals(0, empty.frames);
    }

    @Test
    void automaticRowsModifiersAndRoleDetailsDoNotOverlap() {
        Capture hud = new Capture();
        panel.skill(Component.literal("Skill"), Component.literal("1s"), 0xFF123456, false, 0.5f);
        panel.passive(Component.literal("Passive"));
        panel.line(Component.literal("Modifier"), 0xFFFFFF);
        panel.beginRole();
        panel.line(Component.literal("Target"), 0xFFFFFF, ResourceLocation.withDefaultNamespace("skin"));
        panel.above(Component.literal("Status"), 0xFFFFFF);
        panel.render(hud, font);
        assertEquals(1, hud.frames);
        assertEquals(List.of("Skill", "1s", "Passive", "Modifier", "Status", "Target"), hud.text);
        assertEquals(hud.ys.get(0), hud.ys.get(1));
        for (int i = 2; i < hud.ys.size(); i++) {
            assertTrue(hud.ys.get(i) >= hud.ys.get(i - 1) + font.lineHeight);
        }
        assertEquals(1, hud.faces);
        assertTrue(hud.bar);
    }

    @Test
    void preservesCoreDroneMixinEntryPoint() throws ReflectiveOperationException {
        assertNotNull(UnifiedSkillHud.class.getDeclaredMethod("lambda$register$1", FakeGuiGraphics.class, DeltaTracker.class));
    }

    private static final class Capture extends FakeGuiGraphics {
        final List<String> text = new ArrayList<>();
        final List<Integer> colors = new ArrayList<>(), ys = new ArrayList<>(), ends = new ArrayList<>();
        int frames, faces, left, right, top, bottom;
        boolean bar;

        Capture() { super(null); }
        @Override public int guiWidth() { return 320; }
        @Override public int guiHeight() { return 240; }

        @Override public void fillGradient(int x1, int y1, int x2, int y2, int a, int b) {
            frames++;
            left = x1;
            right = x2;
            top = y1 - 1;
            bottom = y2 + 1;
        }

        @Override public void fill(int x1, int y1, int x2, int y2, int color) {
            if (frames > 0 && x1 == left + 6 && x2 == (left + right) / 2 && y2 == y1 + 1) bar = true;
        }

        @Override public int drawString(Font font, Component line, int x, int y, int color, boolean shadow) {
            assertTrue(x > left && x + font.width(line) < right && y > top && y + font.lineHeight < bottom);
            text.add(line.getString());
            colors.add(color);
            ys.add(y);
            ends.add(x + font.width(line));
            return x + font.width(line);
        }

        @Override public void drawPlayerFace(ResourceLocation skin, int x, int y, int size) {
            assertTrue(x > left && y > top && y + size <= bottom);
            faces++;
        }
    }
}
