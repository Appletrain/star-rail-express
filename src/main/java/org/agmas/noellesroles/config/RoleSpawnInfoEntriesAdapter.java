// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.config;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.config.SpawnInfoConfig.RoleSpawnInfoEntries;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
public class RoleSpawnInfoEntriesAdapter
        implements JsonSerializer<RoleSpawnInfoEntries>, JsonDeserializer<RoleSpawnInfoEntries> {
    private static final Type SPAWN_INFO_TYPE = new TypeToken<SpawnInfo>() {
    }.getType();
    @Override public JsonElement serialize(RoleSpawnInfoEntries src, Type typeOfSrc, JsonSerializationContext context) {
        JsonObject result = new JsonObject();
        result.addProperty("type", src.type);
        JsonArray array = new JsonArray();
        for (Map.Entry<ResourceLocation, SpawnInfo> entry : src.maps.entrySet()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("key", entry.getKey().toString());
            obj.add("value", context.serialize(entry.getValue()));
            array.add(obj);
        }
        result.add("entries", array);
        return result;
    }
    @Override public RoleSpawnInfoEntries deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
            throws JsonParseException {
        if (!json.isJsonObject()) { return new RoleSpawnInfoEntries(); }
        JsonObject root = json.getAsJsonObject();
        int type = 0;
        JsonElement typeElement = root.get("type");
        if (typeElement != null && typeElement.isJsonPrimitive()) { type = typeElement.getAsInt(); }
        RoleSpawnInfoEntries defaultObj;
        if (type == 1) {
            defaultObj = RoleSpawnInfoEntries.createDefaultRoleInfo();
        } else if (type == 2) {
            defaultObj = RoleSpawnInfoEntries.createDefaultModifierInfo();
        } else { return null; }
        HashMap<ResourceLocation, SpawnInfo> resultMap = new HashMap<>(defaultObj.maps);
        JsonElement entriesElement = root.get("entries");
        if (entriesElement == null || !entriesElement.isJsonArray()) {
            RoleSpawnInfoEntries result = new RoleSpawnInfoEntries();
            result.type = type;
            result.maps = resultMap;
            return result;
        }
        applyEntries(entriesElement.getAsJsonArray(), resultMap, legacyIds(type), context);
        RoleSpawnInfoEntries result = new RoleSpawnInfoEntries();
        result.type = type;
        result.maps = resultMap;
        return result;
    }

    // Addons can migrate their own spawn settings across a namespace change.
    // Only listed legacy paths are considered. The destination always belongs to that addon.
    private static Map<ResourceLocation, ResourceLocation> legacyIds(int type) {
        Map<ResourceLocation, ResourceLocation> aliases = new HashMap<>();
        for (var mod : FabricLoader.getInstance().getAllMods()) {
            var metadata = mod.getMetadata();
            var declared = metadata.getCustomValue("starrailexpress:legacy_spawn_ids");
            if (declared == null || declared.getType() != CustomValue.CvType.OBJECT) continue;
            var ids = declared.getAsObject().get(type == 1 ? "roles" : "modifiers");
            if (ids == null || ids.getType() != CustomValue.CvType.ARRAY) continue;
            for (var id : ids.getAsArray()) {
                if (id.getType() != CustomValue.CvType.STRING) continue;
                var legacy = ResourceLocation.tryParse(id.getAsString());
                if (legacy != null) {
                    aliases.put(legacy, ResourceLocation.fromNamespaceAndPath(metadata.getId(), legacy.getPath()));
                }
            }
        }
        return aliases;
    }

    static void applyEntries(JsonArray array, Map<ResourceLocation, SpawnInfo> resultMap,
                             Map<ResourceLocation, ResourceLocation> aliases, JsonDeserializationContext context) {
        var explicit = new HashSet<ResourceLocation>();
        for (JsonElement element : array) {
            if (!element.isJsonObject())
                continue;
            JsonObject obj = element.getAsJsonObject();
            JsonElement keyElement = obj.get("key");
            if (keyElement == null || !keyElement.isJsonPrimitive())
                continue;
            String keyStr = keyElement.getAsString();
            ResourceLocation rl = ResourceLocation.tryParse(keyStr);
            if (rl == null)
                continue;
            JsonElement value = obj.get("value");
            if (value == null) continue;
            // Never redirect a registered role. Explicit settings beat migrated values in either order.
            if (resultMap.containsKey(rl)) {
                explicit.add(rl);
            } else {
                rl = aliases.get(rl);
                if (rl == null || !resultMap.containsKey(rl) || explicit.contains(rl)) continue;
            }
            resultMap.put(rl, context.deserialize(value, SPAWN_INFO_TYPE));
        }
    }
}
