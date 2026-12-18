// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.util.NbtSerializer;
import net.fabricmc.api.EnvType;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
public class AreasWorldComponent implements AutoSyncedComponent {
    public static final ComponentKey<AreasWorldComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("areas"),
            AreasWorldComponent.class);
    private final Level world;
    public static enum ScrollAxis {
        X, Y, Z, NONE
    }
    public AreasSettings areasSettings = new AreasSettings();
    private ScrollAxis sceneScroll = ScrollAxis.NONE;
    private boolean sceneAreaConfigured = false;
    private String sceneId = "";
    private String sceneAssetHash = "";
    private String sceneAssetRemoteUrl = "";
    private boolean sceneAssetTrusted = false;
    private Vec3 sceneDisplayOffset = Vec3.ZERO;
    public HashSet<String> disabledTasks = new HashSet<>();
    public HashSet<String> getDisabledTasks() {
        if (this.disabledTasks == null)
            return new HashSet<>();
        return new HashSet<>(this.disabledTasks);
    }
    public HashSet<String> disabledRoles = new HashSet<>();
    public HashSet<String> disabledModifiers = new HashSet<>();
    public HashSet<String> enableSceneTask = new HashSet<>();
    public HashSet<String> getEnabledSceneTasks() {
        if (this.enableSceneTask == null)
            return new HashSet<>();
        return new HashSet<>(this.enableSceneTask);
    }
    public static class PosWithOrientation {
        public final Vec3 pos;
        public final float yaw;
        public final float pitch;
        public PosWithOrientation(Vec3 pos, float yaw, float pitch) {
            this.pos = pos;
            this.yaw = yaw;
            this.pitch = pitch;
        }
        public PosWithOrientation(double x, double y, double z, float yaw, float pitch) { this(new Vec3(x, y, z), yaw, pitch); }
    }
    public static Vec3 getVec3dFromNbt(CompoundTag ctag, String name) {
        if (ctag.contains(name)) {
            var tag = ctag.getCompound(name);
            return new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
        }
        return new Vec3(0, 0, 0);
    }
    public void writeVec3dToNbt(CompoundTag tag, Vec3 vec3d, String name) {
        CompoundTag ctag = new CompoundTag();
        ctag.putDouble("X", vec3d.x());
        ctag.putDouble("Y", vec3d.y());
        ctag.putDouble("Z", vec3d.z());
        tag.put(name, ctag);
    }
    public static PosWithOrientation getPosWithOrientationFromNbt(CompoundTag ctag, String name) {
        if (ctag.contains(name, CompoundTag.TAG_COMPOUND)) {
            var tag = ctag.getCompound(name);
            return new PosWithOrientation(tag.getDouble("X"), tag.getFloat("Y"), tag.getDouble("Z"),
                    tag.getFloat("Yaw"), tag.getFloat("Pitch"));
        }
        return new PosWithOrientation(0, 0, 0, 0, 0);
    }
    public void writePosWithOrientationToNbt(CompoundTag tag, PosWithOrientation posWithOrientation, String name) {
        CompoundTag ctag = new CompoundTag();
        ctag.putDouble("X", posWithOrientation.pos.x());
        ctag.putDouble("Y", posWithOrientation.pos.y());
        ctag.putDouble("Z", posWithOrientation.pos.z());
        ctag.putFloat("Yaw", posWithOrientation.yaw);
        ctag.putFloat("Pitch", posWithOrientation.pitch);
        tag.put(name, ctag);
    }
    public static AABB getBoxFromNbt(CompoundTag tag, String name) {
        if (tag.contains(name, CompoundTag.TAG_COMPOUND)) {
            var ctag = tag.getCompound(name);
            return new AABB(ctag.getDouble("MinX"), ctag.getDouble("MinY"), ctag.getDouble("MinZ"),
                    ctag.getDouble("MaxX"), ctag.getDouble("MaxY"), ctag.getDouble("MaxZ"));
        }
        return new AABB(0, 0, 0, 0, 0, 0);
    }
    public void writeBoxToNbt(CompoundTag ctag, AABB box, String name) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("MinX", box.minX);
        tag.putDouble("MinY", box.minY);
        tag.putDouble("MinZ", box.minZ);
        tag.putDouble("MaxX", box.maxX);
        tag.putDouble("MaxY", box.maxY);
        tag.putDouble("MaxZ", box.maxZ);
        ctag.put(name, tag);
    }
    PosWithOrientation spawnPos = null;
    PosWithOrientation spectatorSpawnPos = new PosWithOrientation(-68f, 133f, -535.5f, -90f, 15f);
    AABB readyArea = new AABB(0, 0, 0, 100, 10, 100);
    Vec3 playAreaOffset = new Vec3(0, 0, 0);
    AABB sceneArea = new AABB(0, 20, 0, 100, 30, 100);
    AABB playArea = new AABB(0, 0, 0, 100, 10, 100);
    AABB resetTemplateArea = new AABB(0, 0, 0, 0, 0, 0);
    AABB resetPasteArea = new AABB(0, 0, 0, 0, 0, 0);
    int roomCount = 1;
    Map<Integer, Vec3> roomPositions = new HashMap<>();
    // Distinguish successive edits even when loading or creating the same name.
    private long mapRevision;
    public long getMapRevision() { return mapRevision; }
    public String mapName = null;
    public String mapDisplayName = null;
    public final HashSet<String> availableMinigameIds = new HashSet<>();
    public final HashSet<String> sabotageMinigameIds = new HashSet<>();
    public java.util.List<String> gameModes = new java.util.ArrayList<>();
    public PosWithOrientation getSpawnPos() { return spawnPos; }
    public void setSpawnPos(PosWithOrientation spawnPos) { this.spawnPos = spawnPos; }
    public PosWithOrientation getSpectatorSpawnPos() { return spectatorSpawnPos; }
    public void setSpectatorSpawnPos(PosWithOrientation spectatorSpawnPos) { this.spectatorSpawnPos = spectatorSpawnPos; }
    public AABB getReadyArea() { return readyArea; }
    public void setSceneArea(AABB area) { this.sceneArea = area; }
    public ScrollAxis getSceneScroll() { return sceneScroll; }
    public void setSceneScroll(ScrollAxis sceneScroll) {
        this.sceneScroll = sceneScroll == null ? ScrollAxis.NONE : sceneScroll;
    }
    public boolean isSceneAreaConfigured() { return sceneAreaConfigured; }
    public void setSceneAreaConfigured(boolean sceneAreaConfigured) { this.sceneAreaConfigured = sceneAreaConfigured; }
    public String getSceneId() { return sceneId; }
    public void setSceneId(String sceneId) { this.sceneId = sceneId == null ? "" : sceneId.trim(); }
    public String getSceneAssetHash() { return sceneAssetHash; }
    public void setSceneAssetHash(String sceneAssetHash) { this.sceneAssetHash = sceneAssetHash == null ? "" : sceneAssetHash; }
    public String getSceneAssetRemoteUrl() { return sceneAssetRemoteUrl; }
    public void setSceneAssetRemoteUrl(String sceneAssetRemoteUrl) {
        this.sceneAssetRemoteUrl = sceneAssetRemoteUrl == null ? "" : sceneAssetRemoteUrl.trim();
    }
    public boolean isSceneAssetTrusted() { return sceneAssetTrusted; }
    public void setSceneAssetTrusted(boolean sceneAssetTrusted) { this.sceneAssetTrusted = sceneAssetTrusted; }
    public Vec3 getSceneDisplayOffset() { return sceneDisplayOffset; }
    public void setSceneDisplayOffset(Vec3 sceneDisplayOffset) {
        this.sceneDisplayOffset = sceneDisplayOffset == null ? Vec3.ZERO : sceneDisplayOffset;
    }
    public void setReadyArea(AABB readyArea) { this.readyArea = readyArea; }
    public Vec3 getPlayAreaOffset() { return playAreaOffset; }
    public void setPlayAreaOffset(Vec3 playAreaOffset) { this.playAreaOffset = playAreaOffset; }
    public AABB getSceneArea() { return sceneArea; }
    public AABB getPlayArea() { return playArea; }
    public void setPlayArea(AABB playArea) { this.playArea = playArea; }
    public AABB getResetTemplateArea() { return resetTemplateArea; }
    public void setResetTemplateArea(AABB resetTemplateArea) { this.resetTemplateArea = resetTemplateArea; }
    public AABB getResetPasteArea() { return resetPasteArea; }
    public void setResetPasteArea(AABB resetPasteArea) { this.resetPasteArea = resetPasteArea; }
    public int getRoomCount() { return roomCount; }
    public void setRoomCount(int roomCount) { this.roomCount = roomCount; }
    public Map<Integer, Vec3> getRoomPositions() { return roomPositions; }
    public void setRoomPositions(Map<Integer, Vec3> roomPositions) { this.roomPositions = roomPositions; }
    public Vec3 getRoomPosition(int roomNumber) { return roomPositions.get(roomNumber); }
    public void setRoomPosition(int roomNumber, Vec3 position) { this.roomPositions.put(roomNumber, position); }
    public AreasWorldComponent(Level world) {
        this.world = world;
        initializeDefaultRoomPositions();
    }
    public void copyMapFrom(AreasWorldComponent source) {
        mapRevision++;
        mapName = source.mapName;
        mapDisplayName = source.mapDisplayName;
        areasSettings = source.areasSettings;
        spawnPos = source.spawnPos;
        spectatorSpawnPos = source.spectatorSpawnPos;
        readyArea = source.readyArea;
        playArea = source.playArea;
        playAreaOffset = source.playAreaOffset;
        resetTemplateArea = source.resetTemplateArea;
        resetPasteArea = source.resetPasteArea;
        sceneArea = source.sceneArea;
        sceneAreaConfigured = source.sceneAreaConfigured;
        sceneId = source.sceneId;
        sceneScroll = source.sceneScroll;
        sceneAssetHash = source.sceneAssetHash;
        sceneAssetRemoteUrl = source.sceneAssetRemoteUrl;
        sceneAssetTrusted = source.sceneAssetTrusted;
        sceneDisplayOffset = source.sceneDisplayOffset;
        roomCount = source.roomCount;
        roomPositions.clear();
        roomPositions.putAll(source.roomPositions);
        disabledTasks.clear();
        disabledTasks.addAll(source.disabledTasks);
        disabledRoles.clear();
        disabledRoles.addAll(source.disabledRoles);
        disabledModifiers.clear();
        disabledModifiers.addAll(source.disabledModifiers);
        enableSceneTask.clear();
        enableSceneTask.addAll(source.enableSceneTask);
        gameModes.clear();
        gameModes.addAll(source.gameModes);
    }
    private void initializeDefaultRoomPositions() { roomPositions.put(1, new Vec3(0, 0, 0)); }
    public void sync() { KEY.sync(this.world); }
    public void loadReadyAreaFromFile() {
        try {
            Path readyAreaFilePath = Paths.get(world.getServer().getWorldPath(LevelResource.ROOT).toString(), "readyArea.json");
            File readyAreaFile = readyAreaFilePath.toFile();
            if (readyAreaFile.exists()) {
                FileReader reader = new FileReader(readyAreaFile);
                JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
                reader.close();
                if (jsonObject.has("readyArea")) {
                    JsonObject readyAreaObj = jsonObject.getAsJsonObject("readyArea");
                    this.readyArea = new AABB(readyAreaObj.get("minX").getAsDouble(), readyAreaObj.get("minY").getAsDouble(),
                            readyAreaObj.get("minZ").getAsDouble(), readyAreaObj.get("maxX").getAsDouble(),
                            readyAreaObj.get("maxY").getAsDouble(), readyAreaObj.get("maxZ").getAsDouble());
                    SRE.LOGGER.info("Successfully loaded readyArea from readyArea.json");
                }
            }
        } catch (Exception e) { SRE.LOGGER.error("Failed to load readyArea from readyArea.json", e); }
    }
    public void saveReadyAreaToFile() {
        try {
            Path areasDirPath = Paths.get(world.getServer().getWorldPath(LevelResource.ROOT).toString());
            File areasDir = areasDirPath.toFile();
            if (!areasDir.exists()) { areasDir.mkdirs(); }
            Path readyAreaFilePath = Paths.get(areasDirPath.toString(), "readyArea.json");
            File readyAreaFile = readyAreaFilePath.toFile();
            JsonObject jsonObject = new JsonObject();
            JsonObject readyAreaObj = new JsonObject();
            readyAreaObj.addProperty("minX", this.readyArea.minX);
            readyAreaObj.addProperty("minY", this.readyArea.minY);
            readyAreaObj.addProperty("minZ", this.readyArea.minZ);
            readyAreaObj.addProperty("maxX", this.readyArea.maxX);
            readyAreaObj.addProperty("maxY", this.readyArea.maxY);
            readyAreaObj.addProperty("maxZ", this.readyArea.maxZ);
            jsonObject.add("readyArea", readyAreaObj);
            FileWriter writer = new FileWriter(readyAreaFile);
            new Gson().toJson(jsonObject, writer);
            writer.close();
            SRE.LOGGER.info("Successfully saved readyArea to readyArea.json");
        } catch (IOException e) { SRE.LOGGER.error("Failed to save readyArea to readyArea.json", e); }
    }
    public void reloadReadyArea() {
        saveReadyAreaToFile();
        loadReadyAreaFromFile();
        sync();
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        if (tag.contains("readyArea")) { this.readyArea = getBoxFromNbt(tag, "readyArea"); }
        if (tag.contains("playArea")) { this.playArea = getBoxFromNbt(tag, "playArea"); }
        if (tag.contains("sceneArea")) { this.sceneArea = getBoxFromNbt(tag, "sceneArea"); }
        this.sceneAreaConfigured = tag.contains("sceneAreaConfigured") && tag.getBoolean("sceneAreaConfigured");
        this.sceneId = tag.contains("sceneId") ? tag.getString("sceneId") : "";
        this.sceneScroll = parseScrollAxis(tag.getString("sceneScroll"),
                this.sceneAreaConfigured ? ScrollAxis.X : ScrollAxis.NONE);
        this.sceneAssetHash = tag.contains("sceneAssetHash") ? tag.getString("sceneAssetHash") : "";
        this.sceneAssetRemoteUrl = tag.contains("sceneAssetRemoteUrl") ? tag.getString("sceneAssetRemoteUrl") : "";
        this.sceneAssetTrusted = tag.contains("sceneAssetTrusted") && tag.getBoolean("sceneAssetTrusted");
        this.sceneDisplayOffset = getVec3dFromNbt(tag, "sceneDisplayOffset");
        this.mapRevision = tag.getLong("mapRevision");
        if (tag.contains("roomCount")) { this.roomCount = tag.getInt("roomCount"); }
        this.mapName = tag.contains("mapName") && !tag.getString("mapName").isBlank()
                ? tag.getString("mapName")
                : null;
        this.mapDisplayName = tag.contains("displayName") && !tag.getString("displayName").isBlank()
                ? tag.getString("displayName")
                : null;
        this.disabledRoles = new HashSet<>();
        if (tag.contains("disabledRoles")) {
            var disabledRolesList = tag.getList("disabledRoles", net.minecraft.nbt.Tag.TAG_STRING);
            for (int i = 0; i < disabledRolesList.size(); i++) { this.disabledRoles.add(disabledRolesList.getString(i)); }
        }
        this.availableMinigameIds.clear();
        if (tag.contains("AvailableMinigameIds")) {
            var mgList = tag.getList("AvailableMinigameIds", net.minecraft.nbt.Tag.TAG_STRING);
            for (int i = 0; i < mgList.size(); i++) { this.availableMinigameIds.add(mgList.getString(i)); }
        }
        this.sabotageMinigameIds.clear();
        if (tag.contains("SabotageMinigameIds")) {
            var sabotageMgList = tag.getList("SabotageMinigameIds", net.minecraft.nbt.Tag.TAG_STRING);
            for (int i = 0; i < sabotageMgList.size(); i++) { this.sabotageMinigameIds.add(sabotageMgList.getString(i)); }
        }
        if (tag.contains("AreasSettings")) {
            CompoundTag settingsTag = tag.getCompound("AreasSettings");
            try {
                areasSettings = NbtSerializer.DEFAULT.deserializeFromTag(settingsTag, AreasSettings.class);
            } catch (Exception e) {
            }
        }
    }
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToSyncNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }
    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) { this.readFromSyncNbt(tag, buf.registryAccess()); }
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        if (this.readyArea != null) { writeBoxToNbt(tag, this.readyArea, "readyArea"); }
        if (this.playArea != null) { writeBoxToNbt(tag, this.playArea, "playArea"); }
        if (this.sceneArea != null) { writeBoxToNbt(tag, this.sceneArea, "sceneArea"); }
        tag.putString("sceneScroll", this.sceneScroll.name());
        tag.putBoolean("sceneAreaConfigured", this.sceneAreaConfigured);
        tag.putString("sceneId", this.sceneId);
        tag.putString("sceneAssetHash", this.sceneAssetHash);
        tag.putString("sceneAssetRemoteUrl", this.sceneAssetRemoteUrl);
        tag.putBoolean("sceneAssetTrusted", this.sceneAssetTrusted);
        writeVec3dToNbt(tag, this.sceneDisplayOffset, "sceneDisplayOffset");
        if (this.mapName != null) { tag.putString("mapName", this.mapName); }
        if (this.mapDisplayName != null) { tag.putString("displayName", this.mapDisplayName); }
        tag.putLong("mapRevision", this.mapRevision);
        tag.putInt("roomCount", this.roomCount);
        var disabledRolesList = new net.minecraft.nbt.ListTag();
        if (this.disabledRoles != null) {
            for (String role : this.disabledRoles) { disabledRolesList.add(net.minecraft.nbt.StringTag.valueOf(role)); }
        }
        var disabledModifiersList = new net.minecraft.nbt.ListTag();
        if (this.disabledModifiers != null) {
            for (String role : this.disabledModifiers) { disabledModifiersList.add(net.minecraft.nbt.StringTag.valueOf(role)); }
        }
        tag.put("disabledRoles", disabledRolesList);
        tag.put("disabledModifiers", disabledModifiersList);
        CompoundTag settingsTag = NbtSerializer.DEFAULT.serializeToTag(areasSettings);
        tag.put("AreasSettings", settingsTag);
    }
    @Override public void readFromNbt(CompoundTag tag, Provider registryLookup) {
        if (tag.contains("readyArea")) { this.readyArea = getBoxFromNbt(tag, "readyArea"); }
    }
    @Override public void writeToNbt(CompoundTag tag, Provider registryLookup) {
        if (this.readyArea != null) { writeBoxToNbt(tag, this.readyArea, "readyArea"); }
    }
    public static ScrollAxis parseScrollAxis(String value, ScrollAxis fallback) {
        if (value == null || value.isBlank()) { return fallback; }
        try {
            return ScrollAxis.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ignored) { return fallback; }
    }
    public static AreasWorldComponent getInstance(Level level) { return AreasWorldComponent.KEY.get(level); }
    public static AreasWorldComponent getInstance(Player player) { return AreasWorldComponent.KEY.get(player.level()); }
}
