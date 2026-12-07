// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.camera;
import com.google.gson.*;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
public final class AdvancedCameraSequence {
    private static final Gson GSON = new Gson();
    public final List<AdvancedCameraNode> nodes;
    public final boolean blackBars;
    public final boolean restore;
    public final boolean loop;
    public AdvancedCameraSequence(List<AdvancedCameraNode> nodes, boolean blackBars, boolean restore, boolean loop) {
        this.nodes = nodes;
        this.blackBars = blackBars;
        this.restore = restore;
        this.loop = loop;
    }
    public int totalTicks() {
        int total = 0;
        for (AdvancedCameraNode node : nodes) { total += node.totalTicks(); }
        return total;
    }
    public boolean isEmpty() { return nodes.isEmpty(); }
    public static AdvancedCameraSequence fromJson(String json) {
        JsonElement root = JsonParser.parseString(json);
        JsonArray nodesArray;
        boolean blackBars = true;
        boolean restore = true;
        boolean loop = false;
        if (root.isJsonArray()) {
            nodesArray = root.getAsJsonArray();
        } else if (root.isJsonObject()) {
            JsonObject obj = root.getAsJsonObject();
            if (!obj.has("nodes") || !obj.get("nodes").isJsonArray()) {
                throw new JsonParseException("轨道 JSON 缺少 \"nodes\" 数组");
            }
            nodesArray = obj.getAsJsonArray("nodes");
            blackBars = getBool(obj, "blackBars", true);
            restore = getBool(obj, "restore", true);
            loop = getBool(obj, "loop", false);
        } else { throw new JsonParseException("轨道 JSON 必须是对象或数组"); }
        List<AdvancedCameraNode> nodes = new ArrayList<>();
        for (JsonElement element : nodesArray) {
            if (!element.isJsonObject()) { throw new JsonParseException("节点必须是 JSON 对象"); }
            nodes.add(parseNode(element.getAsJsonObject()));
        }
        if (nodes.isEmpty()) { throw new JsonParseException("轨道至少需要一个节点"); }
        return new AdvancedCameraSequence(nodes, blackBars, restore, loop);
    }
    private static AdvancedCameraNode parseNode(JsonObject obj) {
        int duration = getInt(obj, "duration", 0);
        int hold = getInt(obj, "hold", 0);
        Vec3 pos = getVec(obj, "pos");
        Vec3 lookAt = getVec(obj, "lookAt");
        Float yaw = obj.has("yaw") ? obj.get("yaw").getAsFloat() : null;
        Float pitch = obj.has("pitch") ? obj.get("pitch").getAsFloat() : null;
        float fov = obj.has("fov") ? obj.get("fov").getAsFloat() : 0f;
        return new AdvancedCameraNode(duration, hold, pos, lookAt, yaw, pitch, fov);
    }
    @Nullable
    private static Vec3 getVec(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) { return null; }
        JsonElement element = obj.get(key);
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.size() != 3) { throw new JsonParseException("\"" + key + "\" 数组必须包含 3 个数字 [x, y, z]"); }
            return new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
        }
        if (element.isJsonObject()) {
            JsonObject vecObj = element.getAsJsonObject();
            return new Vec3(vecObj.get("x").getAsDouble(), vecObj.get("y").getAsDouble(), vecObj.get("z").getAsDouble());
        }
        throw new JsonParseException("\"" + key + "\" 必须是 [x,y,z] 数组或 {x,y,z} 对象");
    }
    private static boolean getBool(JsonObject obj, String key, boolean def) {
        return obj.has(key) ? obj.get(key).getAsBoolean() : def;
    }
    private static int getInt(JsonObject obj, String key, int def) { return obj.has(key) ? obj.get(key).getAsInt() : def; }
    public String toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("blackBars", blackBars);
        root.addProperty("restore", restore);
        root.addProperty("loop", loop);
        JsonArray array = new JsonArray();
        for (AdvancedCameraNode node : nodes) {
            JsonObject obj = new JsonObject();
            obj.addProperty("duration", node.durationTicks);
            obj.addProperty("hold", node.holdTicks);
            if (node.pos != null) { obj.add("pos", vecToJson(node.pos)); }
            if (node.lookAt != null) { obj.add("lookAt", vecToJson(node.lookAt)); }
            if (node.yaw != null) { obj.addProperty("yaw", node.yaw); }
            if (node.pitch != null) { obj.addProperty("pitch", node.pitch); }
            if (node.fov > 0) { obj.addProperty("fov", node.fov); }
            array.add(obj);
        }
        root.add("nodes", array);
        return GSON.toJson(root);
    }
    private static JsonArray vecToJson(Vec3 vec) {
        JsonArray array = new JsonArray();
        array.add(vec.x);
        array.add(vec.y);
        array.add(vec.z);
        return array;
    }
}
