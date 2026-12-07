// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.map_dev;
import net.minecraft.client.gui.components.AbstractWidget;
public class WidgetPlacement {
    public final AbstractWidget widget;
    public final int relativeY;
    public WidgetPlacement(AbstractWidget widget, int relativeY) {
        this.widget = widget;
        this.relativeY = relativeY;
    }
}
