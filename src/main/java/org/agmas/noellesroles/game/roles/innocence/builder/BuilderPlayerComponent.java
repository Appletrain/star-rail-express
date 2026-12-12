// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.builder;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.packet.BuilderRemoveWallS2CPacket;
import org.agmas.noellesroles.packet.BuilderWallS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
public class BuilderPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BuilderPlayerComponent> KEY = ModComponents.BUILDER;
    public static final int INITIAL_COOLDOWN = 2400;
    public static final int BUILD_COOLDOWN = 1800;
    public static final int WALL_DURATION = 400;
    public static final int WALL_LENGTH = 4;
    public static final int WALL_HEIGHT = 3;
    public static final int WALL_THICKNESS = 1;
    public enum BuildMode {
        BUILD, DEMOLISH
    }
    private final Player player;
    public int cooldown = 0;
    public BuildMode currentMode = BuildMode.BUILD;
    private final Map<UUID, WallData> builtWalls = new LinkedHashMap<>();
    private static volatile boolean eventsRegistered = false;
    static {
        registerEvents();
    }
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            BuilderPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null) {
                comp.clearAllWalls();
            }
        });
    }
    public BuilderPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.cooldown = INITIAL_COOLDOWN;
        this.currentMode = BuildMode.BUILD;
        this.builtWalls.clear();
        this.sync();
    }
    @Override public void clear() {
        clearAllWalls();
        this.init();
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void switchMode() { trySwitchMode(); }
    public boolean trySwitchMode() {
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.BUILDER)) { return false; }
        if (currentMode == BuildMode.BUILD) {
            currentMode = BuildMode.DEMOLISH;
        } else { currentMode = BuildMode.BUILD; }
        Component modeName = currentMode == BuildMode.BUILD
                ? Component.translatable("hud.noellesroles.builder.mode.build")
                : Component.translatable("hud.noellesroles.builder.mode.demolish");
        serverPlayer.displayClientMessage(Component.translatable("hud.noellesroles.builder.mode_switched", modeName)
                        .withStyle(ChatFormatting.YELLOW), true);
        this.sync();
        return true;
    }
    public boolean useBuildAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.BUILDER)) { return false; }
        if (cooldown > 0) {
            serverPlayer.displayClientMessage(Component.translatable("hud.noellesroles.builder.cooldown",
                                    String.format(Locale.ROOT, "%.1f", cooldown / 20.0f)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        List<BlockPos> wallPositions = calculateWallPositions();
        if (wallPositions.isEmpty()) { return false; }
        int minY = wallPositions.stream().mapToInt(BlockPos::getY).min().orElse(0);
        int cobwebY = minY + 2;
        List<BlockPos> brickPositions = new ArrayList<>();
        List<BlockPos> cobwebPositions = new ArrayList<>();
        for (BlockPos pos : wallPositions) {
            if (pos.getY() == cobwebY) {
                cobwebPositions.add(pos);
            } else { brickPositions.add(pos); }
        }
        UUID wallId = UUID.randomUUID();
        ServerLevel buildLevel = serverPlayer.serverLevel();
        WallData wallData = new WallData(wallId, buildLevel.dimension(), wallPositions, WALL_DURATION);
        builtWalls.put(wallId, wallData);
        BuilderWallPositions.addWall(buildLevel, new HashSet<>(wallPositions));
        this.cooldown = BUILD_COOLDOWN;
        sendWallToAllPlayers(buildLevel, wallId, brickPositions, cobwebPositions);
        buildLevel.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.0f, 1.0f);
        serverPlayer.displayClientMessage(Component.translatable("hud.noellesroles.builder.wall_built")
                        .withStyle(ChatFormatting.GREEN), true);
        this.sync();
        return true;
    }
    public boolean useDemolishAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.BUILDER)) { return false; }
        if (builtWalls.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("hud.noellesroles.builder.no_walls")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        UUID lastWallId = null;
        for (UUID id : builtWalls.keySet()) { lastWallId = id; }
        if (lastWallId != null) {
            WallData removed = builtWalls.remove(lastWallId);
            if (removed != null) {
                Level wallLevel = resolveWallLevel(removed.dimension);
                BuilderWallPositions.removeWall(wallLevel, new HashSet<>(removed.positions));
                sendRemoveWallToAllPlayers(wallLevel, lastWallId);
            }
            serverPlayer.displayClientMessage(Component.translatable("hud.noellesroles.builder.wall_demolished")
                            .withStyle(ChatFormatting.GREEN), true);
        }
        this.sync();
        return true;
    }
    private List<BlockPos> calculateWallPositions() {
        List<BlockPos> positions = new ArrayList<>();
        Direction facing = player.getDirection();
        BlockPos basePos = player.blockPosition().relative(facing);
        Direction wallNormal = facing;
        Direction wallExtend = facing.getCounterClockWise();
        for (int thickness = 0; thickness < WALL_THICKNESS; thickness++) {
            for (int length = 0; length < WALL_LENGTH; length++) {
                for (int height = 0; height < WALL_HEIGHT; height++) {
                    int halfLength = WALL_LENGTH / 2;
                    BlockPos pos = basePos.relative(wallExtend, length - halfLength).above(height)
                            .relative(wallNormal, thickness);
                    positions.add(pos);
                }
            }
        }
        return positions;
    }
    private Level resolveWallLevel(ResourceKey<Level> dimension) {
        if (dimension != null && player.getServer() != null) {
            ServerLevel resolved = player.getServer().getLevel(dimension);
            if (resolved != null) { return resolved; }
        }
        return player.level();
    }
    private void sendWallToAllPlayers(ServerLevel serverLevel, UUID wallId, List<BlockPos> brickPositions,
            List<BlockPos> cobwebPositions) {
        if (serverLevel == null)
            return;
        BuilderWallS2CPacket packet = new BuilderWallS2CPacket(wallId, brickPositions, cobwebPositions, WALL_DURATION);
        for (ServerPlayer serverPlayer : serverLevel.players()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(serverPlayer, packet);
        }
    }
    private void sendRemoveWallToAllPlayers(Level targetLevel, UUID wallId) {
        if (!(targetLevel instanceof ServerLevel serverLevel))
            return;
        BuilderRemoveWallS2CPacket packet = new BuilderRemoveWallS2CPacket(wallId);
        for (ServerPlayer serverPlayer : serverLevel.players()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(serverPlayer, packet);
        }
    }
    public void clearAllWalls() {
        for (Map.Entry<UUID, WallData> entry : builtWalls.entrySet()) {
            WallData wall = entry.getValue();
            Level wallLevel = resolveWallLevel(wall.dimension);
            BuilderWallPositions.removeWall(wallLevel, new HashSet<>(wall.positions));
            sendRemoveWallToAllPlayers(wallLevel, entry.getKey());
        }
        builtWalls.clear();
    }
    public BuildMode getCurrentMode() { return currentMode; }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public boolean isBuildMode() { return currentMode == BuildMode.BUILD; }
    @Override public Player getPlayer() { return player; }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.BUILDER)) {
            if (!builtWalls.isEmpty()) { clearAllWalls(); }
            return;
        }
        if (GameUtils.isPlayerAliveAndSurvival(player) && this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 200 == 0 || this.cooldown == 0) { this.sync(); }
        }
        Iterator<Map.Entry<UUID, WallData>> iterator = builtWalls.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, WallData> entry = iterator.next();
            WallData wall = entry.getValue();
            wall.remainingTicks--;
            if (wall.remainingTicks <= 0) {
                Level wallLevel = resolveWallLevel(wall.dimension);
                BuilderWallPositions.removeWall(wallLevel, new HashSet<>(wall.positions));
                sendRemoveWallToAllPlayers(wallLevel, entry.getKey());
                iterator.remove();
            }
        }
    }
    public void sync() { ModComponents.BUILDER.sync(this.player); }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("currentMode", this.currentMode.ordinal());
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        BuildMode[] modes = BuildMode.values();
        int modeIdx = tag.contains("currentMode") ? tag.getInt("currentMode") : 0;
        this.currentMode = (modeIdx >= 0 && modeIdx < modes.length) ? modes[modeIdx] : BuildMode.BUILD;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    public static class WallData {
        public final UUID wallId;
        public final ResourceKey<Level> dimension;
        public final List<BlockPos> positions;
        public int remainingTicks;
        public WallData(UUID wallId, ResourceKey<Level> dimension, List<BlockPos> positions, int durationTicks) {
            this.wallId = wallId;
            this.dimension = dimension;
            this.positions = positions;
            this.remainingTicks = durationTicks;
        }
    }
    @Override public void clientTick() {
        if (this.cooldown > 1) { this.cooldown--; }
    }
}
