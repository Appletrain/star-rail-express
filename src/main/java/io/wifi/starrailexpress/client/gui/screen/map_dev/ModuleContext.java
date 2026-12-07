// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.map_dev;
import net.minecraft.client.gui.screens.Screen;
public interface ModuleContext {
    double ax();
    double ay();
    double az();
    float playerYaw();
    float playerPitch();
    void sendOnly(String cmd);
    void sendAndClose(String cmd);
    double getOffsetX();
    double getOffsetY();
    double getOffsetZ();
    void setOffsetX(double v);
    void setOffsetY(double v);
    void setOffsetZ(double v);
    void resetOffsets();
    void refreshScreen();
    String quoteCommandArgument(String value);
    void requestModuleRefresh();
    Screen screen();
    void registerCloseHook(Runnable runner);
}
