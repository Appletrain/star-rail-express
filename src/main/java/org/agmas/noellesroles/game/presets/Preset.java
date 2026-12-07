// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.presets;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
public class Preset {
    private String description;
    private RoleSettings roles;
    private ModifierSettings modifiers;
    public Preset() {
        this.roles = new RoleSettings();
        this.modifiers = new ModifierSettings();
    }
    public Preset(String description) {
        this();
        this.description = description;
    }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public RoleSettings getRoles() { return roles; }
    public void setRoles(RoleSettings roles) { this.roles = roles; }
    public ModifierSettings getModifiers() { return modifiers; }
    public void setModifiers(ModifierSettings modifiers) { this.modifiers = modifiers; }
    public static class RoleSettings {
        private List<String> enabled = new ArrayList<>();
        private List<String> disabled = new ArrayList<>();
        public List<String> getEnabled() { return enabled; }
        public void setEnabled(List<String> enabled) { this.enabled = enabled; }
        public List<String> getDisabled() { return disabled; }
        public void setDisabled(List<String> disabled) { this.disabled = disabled; }
    }
    public static class ModifierSettings {
        private List<String> enabled = new ArrayList<>();
        private List<String> disabled = new ArrayList<>();
        public List<String> getEnabled() { return enabled; }
        public void setEnabled(List<String> enabled) { this.enabled = enabled; }
        public List<String> getDisabled() { return disabled; }
        public void setDisabled(List<String> disabled) { this.disabled = disabled; }
    }
    public static class PresetManager {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        private static final File PRESETS_DIR = new File("config/noellesroles/presets");
        private static final File CUSTOM_PRESETS_FILE = new File(PRESETS_DIR, "custom_presets.json");
        private static Map<String, Preset> defaultPresets = new HashMap<>();
        private static Map<String, Preset> customPresets = new HashMap<>();
        public static void loadPresets() {
            loadDefaultPresets();
            loadCustomPresets();
        }
        private static void loadDefaultPresets() {
            try {
                File configPresetsFile = new File("config/noellesroles/presets.json");
                if (configPresetsFile.exists()) {
                    FileReader reader = new FileReader(configPresetsFile);
                    defaultPresets = GSON.fromJson(reader, new TypeToken<Map<String, Preset>>(){}.getType());
                    reader.close();
                } else {
                    try (java.io.InputStream inputStream = Preset.class.getResourceAsStream("/assets/noellesroles/presets.json")) {
                        if (inputStream != null) {
                            java.io.InputStreamReader reader = new java.io.InputStreamReader(inputStream);
                            defaultPresets = GSON.fromJson(reader, new TypeToken<Map<String, Preset>>(){}.getType());
                        }
                    }
                }
            } catch (IOException e) { e.printStackTrace(); }
        }
        private static void loadCustomPresets() {
            try {
                if (!PRESETS_DIR.exists()) { PRESETS_DIR.mkdirs(); }
                if (CUSTOM_PRESETS_FILE.exists()) {
                    FileReader reader = new FileReader(CUSTOM_PRESETS_FILE);
                    customPresets = GSON.fromJson(reader, new TypeToken<Map<String, Preset>>(){}.getType());
                    reader.close();
                }
            } catch (IOException e) { e.printStackTrace(); }
        }
        public static void saveCustomPresets() {
            try {
                if (!PRESETS_DIR.exists()) { PRESETS_DIR.mkdirs(); }
                FileWriter writer = new FileWriter(CUSTOM_PRESETS_FILE);
                GSON.toJson(customPresets, writer);
                writer.close();
            } catch (IOException e) { e.printStackTrace(); }
        }
        public static Preset getPreset(String name) {
            Preset preset = customPresets.get(name);
            if (preset == null) { preset = defaultPresets.get(name); }
            return preset;
        }
        public static List<String> getAllPresetNames() {
            List<String> names = new ArrayList<>();
            names.addAll(defaultPresets.keySet());
            names.addAll(customPresets.keySet());
            return names;
        }
        public static Map<String, String> getAllPresetDescriptions() {
            Map<String, String> descriptions = new HashMap<>();
            for (Map.Entry<String, Preset> entry : defaultPresets.entrySet()) {
                descriptions.put(entry.getKey(), entry.getValue().getDescription());
            }
            for (Map.Entry<String, Preset> entry : customPresets.entrySet()) {
                descriptions.put(entry.getKey() + " (自定义)", entry.getValue().getDescription());
            }
            return descriptions;
        }
        public static boolean isDefaultPreset(String name) { return defaultPresets.containsKey(name); }
        public static void addCustomPreset(String name, Preset preset) {
            customPresets.put(name, preset);
            saveCustomPresets();
        }
        public static void removeCustomPreset(String name) {
            customPresets.remove(name);
            saveCustomPresets();
        }
    }
}
