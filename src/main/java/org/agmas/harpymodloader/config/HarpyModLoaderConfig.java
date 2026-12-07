// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.config;
import io.wifi.ConfigCompact.ConfigClassHandler;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Gui.Tooltip;
import java.util.ArrayList;
import java.util.HashMap;
@Config(name = "harpymodloader")
public class HarpyModLoaderConfig implements ConfigData {
    public static final ConfigClassHandler<HarpyModLoaderConfig> HANDLER = new ConfigClassHandler<>(HarpyModLoaderConfig.class);
    public ArrayList<String> disabled = new ArrayList<>();
    public ArrayList<String> disabledModifiers = new ArrayList<>();
    public int modifierMaximum = 4;
    @Tooltip
    public double modifierMultiplier = 0.5;
    public HashMap<String, Float> roleWeights = new HashMap<>();
    public boolean useCustomRoleWeights = true;
    public int neutralMinPlayerCount = 10;
    public boolean enableCivilianInPool = false;
    public ArrayList<String> getDisabled() {
        if (disabled != null)
            return new ArrayList<>(disabled);
        return new ArrayList<>();
    }
    public void setDisabled(ArrayList<String> disabled) { this.disabled = disabled; }
    public ArrayList<String> getDisabledModifiers() {
        if (disabledModifiers != null)
            return new ArrayList<>(disabledModifiers);
        return new ArrayList<>();
    }
    public static HarpyModLoaderConfig instance() { return HANDLER.instance(); }
}
