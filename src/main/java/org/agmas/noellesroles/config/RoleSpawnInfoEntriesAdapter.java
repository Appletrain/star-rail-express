// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.config;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.config.SpawnInfoConfig.RoleSpawnInfoEntries;
import java.lang.reflect.Type;
import java.util.HashMap;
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
        JsonArray array = entriesElement.getAsJsonArray();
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
            if (resultMap.containsKey(rl)) {
                JsonElement valueElement = obj.get("value");
                if (valueElement == null)
                    continue;
                SpawnInfo spawnInfo = context.deserialize(valueElement, SPAWN_INFO_TYPE);
                resultMap.put(rl, spawnInfo);
            }
        }
        RoleSpawnInfoEntries result = new RoleSpawnInfoEntries();
        result.type = type;
        result.maps = resultMap;
        return result;
    }
}
