// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;
import java.util.HashMap;
import java.util.LinkedHashMap;
import io.wifi.ConfigCompact.ConfigClassHandler;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Category;
@Config(name = "starrailexpress-client")
public class SREClientConfig implements ConfigData {
    public static ConfigClassHandler<SREClientConfig> HANDLER = new ConfigClassHandler<>(SREClientConfig.class);
    @ConfigEntry.Gui.Tooltip
    public boolean ultraPerfMode = false;
    @ConfigEntry.Gui.Excluded
    public HashMap<Integer, Boolean> taskStatus = new LinkedHashMap<>();
    public enum StaminaStyle {
        DEFAULT, OLD_STYLE, SPLIT_STYLE, MINECRAFT_STYLE, NONE
    }
    @Category("style")
    public StaminaStyle staminaStyle = StaminaStyle.DEFAULT;
    @Category("style")
    public int moodTopOffset = 0;
    @Category("style")
    public int moodLeftOffset = 0;
    @Category("style")
    public float playerHudScale = 0.6f;
    @Category("style")
    public float bodyHudScale = 0.6f;
    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showInfoLinesInInventory = false;
    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showInfoLinesInHud = true;
    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean useLegacyMapSelector = false;
    @Category("style")
    public boolean showItemCooldownOverlayNum = false;
    @Category("style")
    public boolean showHotbarCooldown = true;
    @Category("style")
    public boolean showMainhandCooldown = true;
    public int broadcasterMessageDuration = 10;
    public boolean disableTitleScreenSound = false;
    public boolean disableTitleScreenVideoBackground = false;
    public boolean disableCustomTitleScreen = false;
    public boolean disableCustomLoadingScreen = false;
    public boolean disableScreenShake = false;
    public boolean disableWaypoints = false;
    @ConfigEntry.Gui.Tooltip
    public boolean enableMovingScenes = true;
    public boolean enableRandomSkinForStreaming = false;
    public boolean disableStaminaBarSmoothing = false;
    public boolean enableSecurityCameraHUD = true;
    public boolean welcome_voice = false;
    public boolean autoSortVotes = false;
    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean hideAllHats = false;
    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean showOwnHatOnly = false;
    public boolean isUltraPerfMode() { return ultraPerfMode; }
    public void reload() { HANDLER.load(); }
    public void reset() { HANDLER.reset(); }
    public void init() {
    }
    public static SREClientConfig instance() { return HANDLER.instance(); }
}
