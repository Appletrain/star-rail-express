// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** One bottom-right plaque per HUD tick. Only the render thread submits rows. */
@Environment(EnvType.CLIENT)
public final class SkillHudPanel {
    public static final SkillHudPanel SKILLS = new SkillHudPanel();
    private static final int PAD = 6;
    private static final int GAP = 12;
    private static final int FACE = 12;
    private static final int FACE_SPACE = FACE + 4;
    private static final int RIGHT = 6;
    private static final int BOTTOM = 18 + CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;

    record Row(Component text, int color, @Nullable Component state, int stateColor,
               boolean selected, boolean passive, float progress, @Nullable ResourceLocation face) {
        int width(Font font) {
            return font.width(text) + (state == null ? 0 : GAP + font.width(state))
                    + (face == null ? 0 : FACE_SPACE);
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private int detailsStart;

    SkillHudPanel() {}

    void skill(Component name, Component state, int color, boolean selected, float progress) {
        int nameColor = selected ? TrainHudChrome.TEXT_PRIMARY
                : TrainHudChrome.lerpColor(TrainHudChrome.TEXT_PRIMARY, TrainHudChrome.TEXT_MUTED, 0.35F);
        rows.add(detailsStart++, new Row(name, nameColor, state, color, selected, false, progress, null));
    }

    void passive(Component text) {
        rows.add(detailsStart++, new Row(text, TrainHudChrome.TEXT_MUTED, null, 0, false, true, -1, null));
    }

    public void line(Component text, int color) {
        line(text, color, null);
    }

    public void line(Component text, int color, @Nullable ResourceLocation face) {
        rows.add(detail(text, color, face));
    }

    /** Insert above earlier role details, keeping the automatic skill rows at the top. */
    public void above(Component text, int color) {
        above(text, color, null);
    }

    public void above(Component text, int color, @Nullable ResourceLocation face) {
        rows.add(detailsStart, detail(text, color, face));
    }

    private static Row detail(Component text, int color, @Nullable ResourceLocation face) {
        // Legacy role colors include both RGB and ARGB. drawSafeString needs explicit alpha.
        int argb = (color >>> 24) == 0 ? color | 0xFF000000 : color;
        return new Row(text, argb, null, 0, false, false, -1, face);
    }

    void beginRole() {
        // A modifier can already have queued several related lines. Keep those together.
        detailsStart = rows.size();
    }

    void clear() {
        rows.clear();
        detailsStart = 0;
    }

    record Layout(int x, int y, int width, int height, int step) {}

    static Layout layout(int screenWidth, int screenHeight, int lineHeight, int contentWidth, int count) {
        int step = Math.max(FACE + 1, lineHeight + 4);
        int width = contentWidth + PAD * 2;
        int height = count * step + 2;
        return new Layout(screenWidth - RIGHT - width, screenHeight - BOTTOM - height, width, height, step);
    }

    void render(FakeGuiGraphics graphics, Font font) {
        if (rows.isEmpty()) return;
        int maxWidth = 0;
        for (Row row : rows) maxWidth = Math.max(maxWidth, row.width(font));
        Layout box = layout(graphics.guiWidth(), graphics.guiHeight(), font.lineHeight, maxWidth, rows.size());
        int brass = TrainHudChrome.activeBrass();
        TrainHudChrome.drawChamferPlaque(graphics, box.x, box.y, box.width, box.height,
                TrainHudChrome.activeSurfaceSubTop(), TrainHudChrome.activeSurfaceSubBottom(),
                TrainHudChrome.activeBrassDim(), brass);
        int left = box.x + PAD;
        int right = box.x + box.width - PAD;
        int y = box.y + 1;
        for (Row row : rows) {
            int textY = y + (box.step - font.lineHeight) / 2;
            if (row.passive) {
                if (y > box.y + 1) graphics.fill(left, y, right, y + 1, TrainHudChrome.STATUS_STRIP_DIVIDER);
            } else if (row.selected) {
                float pulse = SleeperModalChrome.isLowMotion() ? 1.0F
                        : 0.72F + 0.28F * Mth.sin((Util.getMillis() % 1600L) / 1600.0F * Mth.TWO_PI);
                graphics.fill(box.x + 2, y + 1, box.x + 4, y + box.step - 2,
                        TrainHudChrome.withAlpha(TrainHudChrome.activeBrassHi(), pulse));
            }
            int x = row.state != null || row.passive ? left : right - font.width(row.text);
            if (row.face != null) {
                graphics.drawPlayerFace(row.face, x - FACE_SPACE, y + (box.step - FACE) / 2, FACE);
            }
            TrainHudChrome.drawSafeString(graphics, font, row.text, x, textY, row.color, true);
            if (row.state != null) {
                TrainHudChrome.drawSafeString(graphics, font, row.state, right - font.width(row.state),
                        textY, row.stateColor, true);
            }
            if (row.progress >= 0) {
                int track = y + box.step - 2;
                graphics.fill(left, track, right, track + 1, TrainHudChrome.GROOVE_BG);
                int fill = Math.round((right - left) * row.progress);
                if (fill > 0) graphics.fill(left, track, left + fill, track + 1, brass);
            }
            y += box.step;
        }
    }
}
