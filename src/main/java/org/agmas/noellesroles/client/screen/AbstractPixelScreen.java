// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
public class AbstractPixelScreen extends Screen {
    protected AbstractPixelScreen(Component component) { super(component); }
    @Override protected void init()
    {
        super.init();
        centerX = width / 2;
        centerY = height / 2;
    }
    protected int centerX = 0;
    protected int centerY = 0;
    protected int pixelSize = 1;
}
