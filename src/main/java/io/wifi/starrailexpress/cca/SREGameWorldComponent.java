// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import org.agmas.noellesroles.game.roles.neutral.musician_phantom.PhantomMusicianPlayerComponent;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.api.RoundCleanup;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SREPlayerUtils;
import net.fabricmc.api.EnvType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.item.GroselleJourneyManager;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import java.util.*;
public class SREGameWorldComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREGameWorldComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("game"),
            SREGameWorldComponent.class);
    private final Level world;
    public SRERoleWorldComponent roleWorldComponent = null;
    private boolean canJump = false;
    private boolean haveOutsideSounds = false;
    private String sceneOutsideSoundType = "train";
    private boolean lockedToSupporters = false;
    private boolean enableWeights = false;
    private HashMap<UUID, Integer> perPlayerKills = new HashMap<>();
    public static HashMap<UUID, Integer> perPlayerDarknessTime = new HashMap<>();
    private Set<Integer> drawnCategories = new HashSet<>();
    private Set<UUID> draggedCorpseOwners = new HashSet<>();
    public static class PlayerBannedBlockTimeInfo {
        public long standonTick = 0;
        public String blockId = null;
        public PlayerBannedBlockTimeInfo(String blockId, long standonTick) {
            this.standonTick = standonTick;
            this.blockId = blockId;
        }
    }
    public HashMap<UUID, PlayerBannedBlockTimeInfo> playerBannedBlockTime = new HashMap<>();
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        writeState(tag, buf.registryAccess(), recipient);
        buf.writeNbt(tag);
    }
    @CheckEnvironment(EnvType.CLIENT)
    @Override public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) { this.readFromNbt(tag, buf.registryAccess()); }
    }
    public int getPlayerKills(UUID playerUuid) { return perPlayerKills.getOrDefault(playerUuid, 0); }
    public void addPlayerKill(UUID playerUuid) { perPlayerKills.merge(playerUuid, 1, Integer::sum); }
    public void resetPerPlayerKills() { perPlayerKills.clear(); }
    /** Round rewind must also retain participants disconnected since the checkpoint. */
    public java.util.Map<UUID, Integer> snapshotPlayerKills() { return java.util.Map.copyOf(perPlayerKills); }
    public void restorePlayerKills(java.util.Map<UUID, Integer> checkpoint) {
        var restored = new HashMap<>(checkpoint);
        perPlayerKills.clear();
        perPlayerKills.putAll(restored);
    }
    public boolean isCategoryDrawn(int category) { return drawnCategories.contains(category); }
    public void markCategoryDrawn(int category) {
        drawnCategories.add(category);
        sync();
    }
    public void resetDrawnCategories() {
        drawnCategories.clear();
        sync();
    }
    public Set<Integer> getDrawnCategories() { return new HashSet<>(drawnCategories); }
    private static final class BloodSpot {
        final double x;
        final double y;
        final double z;
        final long spawnTick;
        BloodSpot(double x, double y, double z, long spawnTick) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.spawnTick = spawnTick;
        }
    }
    private static final class Bleeder {
        long until;
        double lastX;
        double lastZ;
    }
    private final java.util.List<BloodSpot> bloodSpots = new java.util.ArrayList<>();
    private final java.util.Map<UUID, Bleeder> bleeders = new java.util.HashMap<>();
    private static final int MAX_BLOOD_SPOTS = 200;
    private static final double TRAIL_MIN_SPACING = 1.8;
    private static final net.minecraft.core.particles.DustParticleOptions BLOOD_DUST = new net.minecraft.core.particles.DustParticleOptions(
            new org.joml.Vector3f(0.45f, 0.02f, 0.02f), 0.9f);
    public void startKillerBleed(ServerPlayer killer, Vec3 site, long now, int bleedTicks) {
        if (!(world instanceof ServerLevel) || killer == null) { return; }
        addBloodSpotInternal(site.x, site.y + 0.05, site.z, now);
        Bleeder b = new Bleeder();
        b.until = now + bleedTicks;
        b.lastX = killer.getX();
        b.lastZ = killer.getZ();
        bleeders.put(killer.getUUID(), b);
    }
    private void addBloodSpotInternal(double x, double y, double z, long now) {
        bloodSpots.add(new BloodSpot(x, y, z, now));
        while (bloodSpots.size() > MAX_BLOOD_SPOTS) { bloodSpots.remove(0); }
    }
    private void tickBlood(ServerLevel serverWorld) {
        long now = serverWorld.getGameTime();
        if (!bleeders.isEmpty()) {
            java.util.Iterator<java.util.Map.Entry<UUID, Bleeder>> bit = bleeders.entrySet().iterator();
            while (bit.hasNext()) {
                java.util.Map.Entry<UUID, Bleeder> en = bit.next();
                Bleeder b = en.getValue();
                if (now >= b.until) {
                    bit.remove();
                    continue;
                }
                net.minecraft.world.entity.player.Player p = serverWorld.getPlayerByUUID(en.getKey());
                if (!(p instanceof net.minecraft.server.level.ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
                    bit.remove();
                    continue;
                }
                double dx = sp.getX() - b.lastX;
                double dz = sp.getZ() - b.lastZ;
                if (dx * dx + dz * dz >= TRAIL_MIN_SPACING * TRAIL_MIN_SPACING) {
                    addBloodSpotInternal(sp.getX(), sp.getY() + 0.05, sp.getZ(), now);
                    b.lastX = sp.getX();
                    b.lastZ = sp.getZ();
                }
            }
        }
        if (bloodSpots.isEmpty() || now % 12 != 0) { return; }
        int maxAge = io.wifi.starrailexpress.SREConfig.instance().forensicBloodTrailSeconds * 20;
        if (maxAge <= 0) { return; }
        java.util.Iterator<BloodSpot> it = bloodSpots.iterator();
        while (it.hasNext()) {
            BloodSpot s = it.next();
            if (now - s.spawnTick >= maxAge) {
                it.remove();
                continue;
            }
            serverWorld.sendParticles(BLOOD_DUST, s.x, s.y, s.z, 1, 0.03, 0.0, 0.03, 0.0);
        }
    }
    public void clearBloodTrail() {
        bloodSpots.clear();
        bleeders.clear();
    }
    public void markCorpseDragged(UUID corpseOwner) {
        if (corpseOwner == null) { return; }
        if (draggedCorpseOwners.add(corpseOwner)) { sync(); }
    }
    public boolean wasCorpseDragged(UUID corpseOwner) {
        return corpseOwner != null && draggedCorpseOwners.contains(corpseOwner);
    }
    public int getPlayerCount() { return playerCount; }
    public void setPlayerCount(int playerCount) { this.playerCount = playerCount; }
    private int playerCount = 0;
    public boolean isOutsideSoundsAvailable() { return haveOutsideSounds; }
    public void setOutsideSoundsAvailable(boolean bl) { haveOutsideSounds = bl; }
    public String getSceneOutsideSoundType() { return sceneOutsideSoundType; }
    public void setSceneOutsideSoundType(String type) {
        sceneOutsideSoundType = (type != null && !type.isBlank()) ? type : "train";
    }
    public boolean isSkillAvailable = false;
    public void enableSkillsAndSync() {
        isSkillAvailable = true;
        sync();
    }
    public void disableSkillsAndSync() {
        isSkillAvailable = false;
        sync();
    }
    public boolean isJumpAvailable() { return canJump; }
    public void setJumpAvailable(boolean available) {
        this.canJump = available;
        this.sync();
    }
    public boolean isSyncRole() { return syncRole; }
    public SREGameWorldComponent setSyncRole(boolean syncRole) {
        this.syncRole = syncRole;
        return this;
    }
    private boolean syncRole = false;
    public void setWeightsEnabled(boolean enabled) { this.enableWeights = enabled; }
    public boolean areWeightsEnabled() { return enableWeights; }
    public enum GameStatus {
        INACTIVE, STARTING, INITIATING, ACTIVE, STOPPING
    }
    public GameMode gameMode = SREGameModes.MURDER;
    private GameMode clientRuntime;
    private boolean interruptedSave;
    public boolean bound = true;
    public GameStatus gameStatus = GameStatus.INACTIVE;
    public static final int AUDIO_FLAG_JESTER_PSYCHO = 1 << 0;
    public static final int AUDIO_FLAG_CAT_KILLER_PSYCHO = 1 << 1;
    public static final int AUDIO_FLAG_DREAM_BERSERK = 1 << 2;
    public static final int AUDIO_FLAG_PHANTOM_DRONE = 1 << 3;
    public int fade = 0;
    public int psychosActive = 0;
    private int activeAudioFlags = 0;
    public UUID looseEndWinner;

    public boolean hasAudioFlag(int flag) { return (this.activeAudioFlags & flag) != 0; }
    public int getActiveAudioFlags() { return this.activeAudioFlags; }
    private GameUtils.WinStatus lastWinStatus = GameUtils.WinStatus.NONE;
    private float backfireChance = 0f;
    public SREGameWorldComponent(Level world) { this.world = world; }
    private int startingPlayerCount = 0;
    public int getStartingPlayerCount() { return startingPlayerCount; }
    public void setStartingPlayerCount(int count) {
        this.startingPlayerCount = Math.max(0, count);
        this.sync();
    }
    public void sync() {
        if (this.world != null && !this.world.isClientSide()) { SREGameWorldComponent.KEY.sync(this.world); }
    }
    public boolean isBound() { return bound; }
    public void setBound(boolean bound) {
        this.bound = bound;
        this.sync();
    }
    public int getFade() {
        return world != null && world.isClientSide() && HudVisibilityGate.suppressed(HudVisibilityGate.Layer.FADE) ? 0 : fade;
    }
    public void setFade(int fade) { this.fade = Mth.clamp(fade, 0, GameConstants.FADE_TIME + GameConstants.FADE_PAUSE); }
    public void setGameStatus(GameStatus gameStatus) {
        if (this.gameStatus != gameStatus) {
            this.gameStatus = gameStatus;
            CollisionRuntimeCache.bumpEpoch();
            if (world instanceof ServerLevel) {
                var roles = SRERoleWorldComponent.KEY.get(world);
                if (gameStatus == GameStatus.STARTING || gameStatus == GameStatus.INACTIVE) {
                    roles.visibility().reset();
                    this.activeAudioFlags = 0;
                }
                roles.sync();
            }
            if (this.world instanceof ServerLevel serverLevel
                    && (gameStatus == GameStatus.STOPPING || gameStatus == GameStatus.INACTIVE)) {
                RoundCleanup.onWorld(serverLevel, gameStatus == GameStatus.STOPPING
                        ? RoundCleanup.Stage.STOPPING : RoundCleanup.Stage.INACTIVE);
            }
        }
        this.sync();
        if (world instanceof ServerLevel level) GameLifecycleEvents.STATUS_CHANGED.invoker().changed(level, gameStatus.name());
    }
    public GameStatus getGameStatus() { return gameStatus; }
    public boolean canPickUpRevolver(@NotNull Player player) {
        if (player != null && isConverted(player.getUUID())) return false;
        SRERole role = getRole(player);
        return RoleBehaviorEvents.REVOLVER_PICKUP.invoker().allow(player, role != null && role.canPickUpRevolver());
    }
    public boolean isGameRunning(net.minecraft.world.entity.Entity entity) {
        return isRunning() || entity != null && entity.level() == world && RoleCatalogBridgeSpi.isInActivePlayZone(entity);
    }
    public boolean isRunning() {
        if (world != null && world.isClientSide() && localSimulation.test(world)) return true;
        return this.gameStatus == GameStatus.ACTIVE || this.gameStatus == GameStatus.STOPPING
                || this.gameStatus == GameStatus.INITIATING;
    }
    public void addRole(Player player, SRERole role) { this.addRole(player.getUUID(), role); }
    public void addRole(Player player, SRERole role, boolean sync) { this.addRole(player.getUUID(), role, sync); }
    public void syncRoles() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.sync();
    }
    public void addRole(UUID player, SRERole role, boolean sync) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.addRole(player, role, sync);
    }
    public void addRole(UUID player, SRERole role) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.addRole(player, role);
    }
    public void removeRole(Player player) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.removeRole(player);
    }
    public void resetRole(SRERole role) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.resetRole(role);
    }
    public void setRoles(List<UUID> players, SRERole role) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.setRoles(players, role);
    }
    public HashMap<UUID, SRERole> getRoles() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.getRoles();
    }
    public java.util.Map<UUID, SRERole> roleView() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.roleView();
    }
    public SRERole getRoleUncached(Player player) {
        if (player == null) { return null; }
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.getRole(player);
    }
    public SRERole getRole(Player player) {
        if (player == null) { return null; }
        if (player.level() == this.world && this.world != null) {
            return CollisionRuntimeCache.getPlayerRole(player);
        }
        return getRoleUncached(player);
    }
    public @Nullable SRERole getRole(UUID uuid) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.getRole(uuid);
    }
    public @Nullable SRERole getVisibleRole(UUID target) { return getRole(target); }
    public boolean isVisibleTeammate(UUID target) {
        return SRERoleWorldComponent.KEY.get(world).isVisibleTeammate(target);
    }
    public boolean isInspected(UUID target) {
        return SRERoleWorldComponent.KEY.get(world).isInspected(target);
    }
    public boolean isInstinctHidden(UUID target) {
        return SRERoleWorldComponent.KEY.get(world).isInstinctHidden(target);
    }
    public boolean isInstinctHidden(UUID target, boolean enabled) {
        return SRERoleWorldComponent.KEY.get(world).isInstinctHidden(target, enabled);
    }
    public @Nullable Integer getInstinctColorOverride(UUID target) {
        return SRERoleWorldComponent.KEY.get(world).getInstinctColorOverride(target);
    }
    public @Nullable SRERole getPublicSkinRole(@Nullable UUID target) {
        return SRERoleWorldComponent.KEY.get(world).getPublicSkinRole(target);
    }
    public boolean isPublicLooseEndVisual(@Nullable UUID target) {
        return SRERoleWorldComponent.KEY.get(world).isPublicLooseEndVisual(target);
    }
    public List<UUID> getAllKillerPlayers() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.getAllKillerPlayers();
    }
    public List<UUID> getAllKillerTeamPlayers() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.getAllKillerTeamPlayers();
    }
    public List<UUID> getAllWithRole(SRERole role) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.getAllWithRole(role);
    }
    public boolean isRole(@NotNull Player player, SRERole role) {
        if (player == null) { return role == null; }
        if (player.level() == this.world && this.world != null) {
            return CollisionRuntimeCache.getPlayerRole(player) == role;
        }
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.isRole(player, role);
    }
    public boolean isRole(@NotNull UUID uuid, SRERole role) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        return roleWorldComponent.isRole(uuid, role);
    }
    public boolean isNeutralForKiller(@NotNull Player player) {
        if (player != null && isConverted(player.getUUID())) return true;
        SRERole role = getRole(player);
        return role != null && role.isNeutralForKiller();
    }
    public boolean canUseKillerFeatures(@NotNull Player player) {
        SRERole role = getRole(player);
        return role != null && role.canUseKiller();
    }
    public boolean isInnocent(@NotNull UUID player) {
        if (player != null && isConverted(player)) return false;
        SRERole role = getRole(player);
        return role != null && role.isInnocent();
    }
    public boolean isInnocent(@NotNull Player player) {
        if (player != null && isConverted(player.getUUID())) return false;
        SRERole role = getRole(player);
        return role != null && role.isInnocent();
    }
    public void clearRoleMap(boolean sync) {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        roleWorldComponent.clearRoleMap(sync);
        setPsychosActive(0, sync);
    }
    public void clearRoleMap() { this.clearRoleMap(true); }
    public int getPsychosActive() { return psychosActive; }
    public boolean isPsychoActive() { return psychosActive > 0; }
    public int setPsychosActive(int psychosActive) { return this.setPsychosActive(psychosActive, true); }
    public int setPsychosActive(int psychosActive, boolean sync) {
        this.psychosActive = Math.max(0, psychosActive);
        if (sync)
            this.sync();
        return this.psychosActive;
    }
    public GameMode getGameMode() { return gameMode == null ? SREGameModes.MURDER : gameMode; }
    public boolean interruptedSave() { return interruptedSave; }
    public GameMode getModeRuntime() {
        if (world != null && world.isClientSide) return clientRuntime == null ? getGameMode() : clientRuntime;
        return GameLifecycleManager.runtime(world, getGameMode());
    }
    public void setGameMode(GameMode gameMode) {
        this.gameMode = gameMode;
        this.sync();
    }
    public UUID getLooseEndWinner() { return this.looseEndWinner; }
    public void setLooseEndWinner(UUID looseEndWinner) {
        this.looseEndWinner = looseEndWinner;
        this.sync();
    }
    public boolean isLockedToSupporters() { return lockedToSupporters; }
    public void setLockedToSupporters(boolean lockedToSupporters) { this.lockedToSupporters = lockedToSupporters; }
    @Deprecated
    public GameUtils.WinStatus getLastWinStatus() { return lastWinStatus; }
    @Deprecated
    public void setLastWinStatus(GameUtils.WinStatus lastWinStatus) {
        this.lastWinStatus = lastWinStatus;
        this.sync();
    }
    public float getBackfireChance() { return backfireChance; }
    public void setBackfireChance(float backfireChance) {
        this.backfireChance = backfireChance;
        this.sync();
    }
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return true; }
    @Override public void readFromNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        this.canJump = nbtCompound.contains("canJump") ? nbtCompound.getBoolean("canJump") : false;
        this.haveOutsideSounds = nbtCompound.contains("haveOutsideSounds") ? nbtCompound.getBoolean("haveOutsideSounds")
                : false;
        this.sceneOutsideSoundType = nbtCompound.contains("sceneOutsideSoundType")
                && !nbtCompound.getString("sceneOutsideSoundType").isBlank()
                        ? nbtCompound.getString("sceneOutsideSoundType")
                        : "train";
        if (nbtCompound.contains("StartingPlayerCount")) {
            this.startingPlayerCount = nbtCompound.getInt("StartingPlayerCount");
        } else { this.startingPlayerCount = 0; }
        GameMode previousMode = gameMode;
        GameStatus previousStatus = gameStatus;
        if (nbtCompound.contains("GameMode", Tag.TAG_STRING)) {
            ResourceLocation modeId = ResourceLocation.tryParse(nbtCompound.getString("GameMode"));
            this.gameMode = modeId != null ? SREGameModes.GAME_MODES.get(modeId) : null;
        } else
            this.gameMode = null;
        if (nbtCompound.contains("GameStatus", Tag.TAG_STRING)) {
            try {
                this.gameStatus = GameStatus.valueOf(nbtCompound.getString("GameStatus"));
            } catch (IllegalArgumentException e) {
                SRE.LOGGER.warn("Invalid GameStatus '{}' in world NBT, defaulting to INACTIVE",
                        nbtCompound.getString("GameStatus"));
                this.gameStatus = GameStatus.INACTIVE;
            }
        } else
            this.gameStatus = GameStatus.INACTIVE;
        if (world instanceof ServerLevel) {
            interruptedSave = nbtCompound.contains("GameStatus") && !GameStatus.INACTIVE.name().equals(nbtCompound.getString("GameStatus"));
            gameStatus = GameStatus.INACTIVE;
            startingPlayerCount = playerCount = fade = psychosActive = activeAudioFlags = 0;
            isSkillAvailable = false;
            looseEndWinner = null;
            drawnCategories.clear();
            draggedCorpseOwners.clear();
            CollisionRuntimeCache.bumpEpoch();
            return;
        }
        if (previousMode != gameMode || gameStatus == GameStatus.INACTIVE
                || (gameStatus == GameStatus.STARTING && previousStatus != gameStatus)) clientRuntime = null;
        if (gameMode != null && gameStatus != GameStatus.INACTIVE) {
            if (clientRuntime == null) clientRuntime = gameMode.definition().createRuntime();
            if (nbtCompound.contains("GameModeData", Tag.TAG_COMPOUND)) {
                clientRuntime.readFromNbt(nbtCompound.getCompound("GameModeData"), wrapperLookup);
            }
        }
        if (nbtCompound.contains("PsychosActive"))
            this.psychosActive = nbtCompound.getInt("PsychosActive");
        else
            this.psychosActive = 0;
        this.activeAudioFlags = nbtCompound.contains("ActiveAudioFlags")
                ? nbtCompound.getInt("ActiveAudioFlags") : 0;
        this.isSkillAvailable = nbtCompound.contains("isSkillAvailable") ? nbtCompound.getBoolean("isSkillAvailable")
                : false;
        if (nbtCompound.contains("LooseEndWinner")) {
            this.looseEndWinner = nbtCompound.getUUID("LooseEndWinner");
        } else { this.looseEndWinner = null; }
        this.drawnCategories.clear();
        if (nbtCompound.contains("DrawnCategories", Tag.TAG_LIST)) {
            ListTag drawnList = nbtCompound.getList("DrawnCategories", Tag.TAG_INT);
            for (Tag tag : drawnList) { this.drawnCategories.add(((net.minecraft.nbt.IntTag) tag).getAsInt()); }
        }
        this.draggedCorpseOwners.clear();
        if (nbtCompound.contains("DraggedCorpses", Tag.TAG_LIST)) {
            for (UUID u : uuidListFromNbt(nbtCompound, "DraggedCorpses")) { this.draggedCorpseOwners.add(u); }
        }
        CollisionRuntimeCache.bumpEpoch();
    }
    public ArrayList<UUID> uuidListFromNbt(CompoundTag nbtCompound, String listName) {
        ArrayList<UUID> ret = new ArrayList<>();
        for (Tag e : nbtCompound.getList(listName, Tag.TAG_INT_ARRAY)) { ret.add(NbtUtils.loadUUID(e)); }
        return ret;
    }
    @Override public void writeToNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        writeState(nbtCompound, wrapperLookup, null);
    }
    private void writeState(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup, @Nullable ServerPlayer recipient) {
        if (this.gameMode != null) {
            nbtCompound.putString("GameMode", this.gameMode.identifier.toString());
            CompoundTag gameModeTag = new CompoundTag();
            if (recipient == null) getModeRuntime().writeToNbt(gameModeTag, wrapperLookup);
            else getModeRuntime().writeClientData(gameModeTag, wrapperLookup, recipient);
            nbtCompound.put("GameModeData", gameModeTag);
            if ((this.gameMode.isLooseEndMode() || this.gameMode.onlyOneWinner()) && this.looseEndWinner != null)
                nbtCompound.putUUID("LooseEndWinner", this.looseEndWinner);
        }
        if (haveOutsideSounds)
            nbtCompound.putBoolean("haveOutsideSounds", haveOutsideSounds);
        if (!sceneOutsideSoundType.equals("train"))
            nbtCompound.putString("sceneOutsideSoundType", sceneOutsideSoundType);
        if (canJump)
            nbtCompound.putBoolean("canJump", canJump);
        if (isSkillAvailable)
            nbtCompound.putBoolean("isSkillAvailable", isSkillAvailable);
        if (gameStatus == GameStatus.INACTIVE) { return; }
        nbtCompound.putString("GameStatus", this.gameStatus.name());
        nbtCompound.putInt("StartingPlayerCount", startingPlayerCount);
        nbtCompound.putInt("PsychosActive", psychosActive);
        if (activeAudioFlags != 0) {
            nbtCompound.putInt("ActiveAudioFlags", activeAudioFlags);
        }
        if (!drawnCategories.isEmpty()) {
            ListTag drawnList = new ListTag();
            for (Integer category : drawnCategories) { drawnList.add(net.minecraft.nbt.IntTag.valueOf(category)); }
            nbtCompound.put("DrawnCategories", drawnList);
        }
        if (!draggedCorpseOwners.isEmpty()) {
            nbtCompound.put("DraggedCorpses", nbtFromUuidList(new ArrayList<>(draggedCorpseOwners)));
        }
    }
    public ListTag nbtFromUuidList(List<UUID> list) {
        ListTag ret = new ListTag();
        for (UUID player : list) { ret.add(NbtUtils.createUUID(player)); }
        return ret;
    }
    @Override public void clientTick() {
        tickCommon();
        if (this.isRunning()) {
            if (gameMode == null)
                return;
            getModeRuntime().tickClientGameLoop(this.world);
        }
    }
    @Override public void serverTick() {
        tickCommon();
        if (!(this.world instanceof ServerLevel serverWorld)) { return; }
        if (isRunning()) this.roleWorldComponent.visibility().tick();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        {
            if (this.gameStatus == GameStatus.ACTIVE || this.gameStatus == GameStatus.INITIATING) {
                if (gameMode == null) {
                    GameUtils.stopGame(serverWorld);
                    return;
                }
                List<ServerPlayer> levelPlayers = serverWorld.players();
                boolean anyStrictAlive = false;
                for (int i = 0, n = levelPlayers.size(); i < n; i++) {
                    ServerPlayer p = levelPlayers.get(i);
                    if (!io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(p)
                            && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)) {
                        anyStrictAlive = true;
                        break;
                    }
                }
                if (!anyStrictAlive) {
                    GameUtils.requestEnd(serverWorld, io.wifi.starrailexpress.game.RoundOutcome.faction(WinStatus.NO_PLAYER));
                    return;
                }
                var worldModifierComponent = WorldModifierComponent.KEY.get(world);
                boolean boundNow = isBound();
                GameMode runtime = getModeRuntime();
                boolean reqRole = runtime.requiresAssignedRole();
                boolean envDetect = runtime.enableEnvironmentDetection();
                boolean playAreaDetect = envDetect && this.getGameMode().enablePlayAreaDetections();
                boolean checkDarkness = envDetect && areas.areasSettings.deadInDarknessTime > 0;
                boolean blackoutActive = checkDarkness && SREWorldBlackoutComponent.KEY.get(serverWorld).isBlackoutActive();
                boolean evenTick = (serverWorld.getGameTime() & 1L) == 0L;
                var bannedMap = (envDetect && evenTick) ? this.resolveBannedMap(areas) : null;
                int computedAudioFlags = 0;
                for (int i = 0, n = levelPlayers.size(); i < n; i++) {
                    ServerPlayer player = levelPlayers.get(i);
                    if (io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)) continue;
                    boolean alive = GameUtils.isPlayerAliveAndSurvival(player, worldModifierComponent);
                    if (!alive) {
                        if (boundNow && !player.isCreative()) { runtime.limitSpectatorPlayer(player, this, areas); }
                        continue;
                    }
                    SRERole role = this.getRole(player);
                    if (reqRole && role == null) {
                        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                        continue;
                    }
                    if (role != null) {
                        if (role == org.agmas.noellesroles.role.ModRoles.PHANTOM_MUSICIAN) {
                            var musician = PhantomMusicianPlayerComponent.KEY.getNullable(player);
                            if (musician != null && musician.psychoSoundPlayTimer > 0) {
                                computedAudioFlags |= AUDIO_FLAG_PHANTOM_DRONE;
                            }
                        }
                        SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.maybeGet(player).orElse(null);
                        if (psychoComp != null && psychoComp.getPsychoTicks() > 0) {
                            ResourceLocation rid = role.identifier();
                            if (org.agmas.noellesroles.role.ModRoles.JESTER_ID.equals(rid)) {
                                computedAudioFlags |= AUDIO_FLAG_JESTER_PSYCHO;
                            } else if (org.agmas.noellesroles.role.BounsRoles.CAT_KILLER != null
                                    && org.agmas.noellesroles.role.BounsRoles.CAT_KILLER.identifier().equals(rid)) {
                                computedAudioFlags |= AUDIO_FLAG_CAT_KILLER_PSYCHO;
                            } else if (org.agmas.noellesroles.game.roles.killer.dream.DreamPlayerComponent.isDreamRole(rid)) {
                                computedAudioFlags |= AUDIO_FLAG_DREAM_BERSERK;
                            }
                        }
                    }
                    boolean envMutated = false;
                    if (envDetect) {
                        envMutated = playerEnvironmentDetectionInternal(
                                player, areas, this, role, playAreaDetect, checkDarkness, blackoutActive, evenTick, bannedMap);
                    }
                    if (!envMutated || GameUtils.isPlayerAliveAndSurvival(player, worldModifierComponent)) {
                        io.wifi.starrailexpress.stats.PlayerStatsManager.get(player).addPlayTime(1);
                    }
                }
                if (computedAudioFlags != this.activeAudioFlags) {
                    this.activeAudioFlags = computedAudioFlags;
                    this.sync();
                }
                if (getModeRuntime() == runtime) runtime.tickServerGameLoop(serverWorld, this);
                tickBlood(serverWorld);
            }
        }
    }
    public static void playerEnvironmentDetection(ServerPlayer player, AreasWorldComponent areas, SREGameWorldComponent gameCCA) {
        if (player.isSpectator() || player.isCreative()
                || io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player))
            return;
        boolean playAreaDetect = gameCCA.getGameMode().enablePlayAreaDetections();
        boolean checkDarkness = areas.areasSettings.deadInDarknessTime > 0;
        boolean blackoutActive = checkDarkness && SREWorldBlackoutComponent.KEY.get(player.level()).isBlackoutActive();
        boolean evenTick = (player.level().getGameTime() & 1L) == 0L;
        var bannedMap = evenTick ? gameCCA.resolveBannedMap(areas) : null;
        playerEnvironmentDetectionInternal(
                player, areas, gameCCA, gameCCA.getRole(player), playAreaDetect, checkDarkness, blackoutActive, evenTick, bannedMap);
    }
    private static boolean playerEnvironmentDetectionInternal(
            ServerPlayer player,
            AreasWorldComponent areas,
            SREGameWorldComponent gameCCA,
            @Nullable SRERole role,
            boolean playAreaDetect,
            boolean checkDarkness,
            boolean blackoutActive,
            boolean evenTick,
            @Nullable it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap<net.minecraft.world.level.block.Block, BannedBlockRule> bannedMap) {
        if (player.isSpectator() || player.isCreative())
            return false;
        if (GroselleJourneyManager.isBanished(player.getUUID())) { return false; }
        boolean mutated = false;
        // Remote rooms exist on both sides of the map. Check their participants before
        // the height check can retry an ordinary environmental death as a forced kill.
        if (Math.abs(player.getZ()) >= 19000
                && io.wifi.starrailexpress.event.AllowOobImmunity.EVENT.invoker().allowOobImmunity(player)) {
            gameCCA.playerBannedBlockTime.remove(player.getUUID());
            perPlayerDarknessTime.remove(player.getUUID());
            return false;
        }
        if (player.getZ() < 19000) {
            if (playAreaDetect) {
                if (checkPlayerIsOutOfAreas(player, areas)) {
                    if (org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.bounceBackIfControlled(player)) {
                        return false;
                    }
                    mutated = true;
                    GameUtils.killPlayer(player, false,
                            player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player) && checkPlayerIsOutOfAreas(player, areas)) {
                        GameUtils.forceKillPlayer(player, false,
                                player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                    }
                }
            }
            if (checkPlayerBannedBlocksInternal(player, gameCCA, role, evenTick, bannedMap)) {
                mutated = true;
            }
            boolean hasSafeTime = player.hasEffect(ModEffects.SAFE_TIME);
            if (checkDarkness && !hasSafeTime) {
                if (checkPlayerDarknessInternal(player, areas, role, blackoutActive, gameCCA.envPosCursor)) {
                    mutated = true;
                }
            }
            if (!hasSafeTime) {
                if (!areas.areasSettings.canUnderWater) {
                    if (player.isUnderWater()) {
                        if (InControlCCA.bounceBackIfControlled(player)) { return mutated; }
                        mutated = true;
                        GameUtils.killPlayer(player, false,
                                player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.CANNOT_SWIM);
                        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player) && player.isUnderWater()) {
                            GameUtils.forceKillPlayer(player, false,
                                    player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                    GameConstants.DeathReasons.CANNOT_SWIM);
                        }
                    }
                }
                if (!areas.areasSettings.allowInDeepWater) {
                    if (checkPlayerIsInDeepWaterNoSafeTime(player, gameCCA.envPosCursor)) {
                        if (InControlCCA.bounceBackIfControlled(player)) { return mutated; }
                        mutated = true;
                        GameUtils.killPlayer(player, false,
                                player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.CANNOT_SWIM);
                        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player) && checkPlayerIsInDeepWaterNoSafeTime(player, gameCCA.envPosCursor)) {
                            GameUtils.forceKillPlayer(player, false,
                                    player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                    GameConstants.DeathReasons.CANNOT_SWIM);
                        }
                    }
                }
                if (!areas.areasSettings.canSimpleSwim) {
                    if (checkPlayerIsSwimingNoSafeTime(player, gameCCA.envPosCursor)) {
                        if (InControlCCA.bounceBackIfControlled(player)) { return mutated; }
                        mutated = true;
                        GameUtils.killPlayer(player, false,
                                player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.CANNOT_SWIM);
                        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player) && checkPlayerIsSwimingNoSafeTime(player, gameCCA.envPosCursor)) {
                            GameUtils.forceKillPlayer(player, false,
                                    player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                    GameConstants.DeathReasons.CANNOT_SWIM);
                        }
                    }
                }
                if (!areas.areasSettings.canInLava) {
                    if (checkPlayerIsInLavaNoSafeTime(player)) {
                        if (InControlCCA.bounceBackIfControlled(player)) { return mutated; }
                        mutated = true;
                        GameUtils.killPlayer(player, false,
                                player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.LAVA);
                        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player) && checkPlayerIsInLavaNoSafeTime(player)) {
                            GameUtils.forceKillPlayer(player, false,
                                    player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                                    GameConstants.DeathReasons.LAVA);
                        }
                    }
                }
            }
        } else {
            gameCCA.playerBannedBlockTime.remove(player.getUUID());
            perPlayerDarknessTime.remove(player.getUUID());
            mutated = true;
            GameUtils.killPlayer(player, false, player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                    GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            if (!GameUtils.isPlayerEliminated(player) && player.getZ() >= 19000) {
                GameUtils.forceKillPlayer(player, false,
                        player.getLastAttacker() instanceof Player killerPlayer ? killerPlayer : null,
                        GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            }
        }
        return mutated;
    }
    private static boolean checkPlayerDarknessInternal(
            ServerPlayer player,
            AreasWorldComponent areas,
            @Nullable SRERole role,
            boolean blackoutActive,
            BlockPos.MutableBlockPos cursor) {
        if (player.isSpectator() || player.isCreative())
            return false;
        final var level = player.level();
        if (blackoutActive) {
            int time = perPlayerDarknessTime.getOrDefault(player.getUUID(), 0);
            if (time > 0 && level.getGameTime() % 20 == 1) {
                player.displayClientMessage(Component.translatable("message.starrailexpress.darkness_warn.warning.blackout",
                                (areas.areasSettings.deadInDarknessTime - time) / 20), true);
            }
            return false;
        }
        if (role == null || role.isKillerTeam()) {
            if (!perPlayerDarknessTime.isEmpty())
                perPlayerDarknessTime.remove(player.getUUID());
            return false;
        }
        cursor.set(Mth.floor(player.getX()), Mth.floor(player.getEyeY()), Mth.floor(player.getZ()));
        if (level.getBrightness(LightLayer.BLOCK, cursor) < 3
                && (level.getBrightness(LightLayer.SKY, cursor) < 10
                        || (level.getDayTime() % 24000L) > 13000L)) {
            int time = perPlayerDarknessTime.getOrDefault(player.getUUID(), 0);
            if (time > areas.areasSettings.deadInDarknessTime) {
                boolean killed = false;
                if (!role.isDarknessImmune()) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.DEATH_IN_DARKNESS);
                    killed = true;
                }
                perPlayerDarknessTime.remove(player.getUUID());
                return killed;
            } else {
                perPlayerDarknessTime.put(player.getUUID(), time + 1);
                if (time % 20 == 1) {
                    player.displayClientMessage(Component.translatable("message.starrailexpress.darkness_warn.warning",
                                    (areas.areasSettings.deadInDarknessTime - time) / 20), true);
                }
            }
        } else if (!perPlayerDarknessTime.isEmpty()) {
            perPlayerDarknessTime.remove(player.getUUID());
        }
        return false;
    }
    private record BannedBlockRule(String blockId, int deathTimeKillers, int deathTimeInnocent) {}
    private transient final BlockPos.MutableBlockPos envPosCursor = new BlockPos.MutableBlockPos();
    private transient long cachedBannedCheckTick = Long.MIN_VALUE;
    private transient ArrayList<AreasSettings.MapBlockedBlockSetting> cachedBannedListRef;
    private transient int cachedBannedListSize = -1;
    private transient int cachedBannedRulesHash = Integer.MIN_VALUE;
    private transient it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap<net.minecraft.world.level.block.Block, BannedBlockRule> cachedBannedBlocks;
    private it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap<net.minecraft.world.level.block.Block, BannedBlockRule> resolveBannedMap(AreasWorldComponent areas) {
        var list = areas.areasSettings.bannedBlock;
        int size = list == null ? -1 : list.size();
        long now = this.world.getGameTime();
        if (cachedBannedBlocks != null && list == cachedBannedListRef
                && (now == cachedBannedCheckTick
                        || (size == cachedBannedListSize && (now - cachedBannedCheckTick) >= 0L && (now - cachedBannedCheckTick) < 20L))) {
            return cachedBannedBlocks;
        }
        int h = list == null ? 0 : list.hashCode();
        cachedBannedCheckTick = now;
        cachedBannedListRef = list;
        cachedBannedListSize = size;
        if (cachedBannedBlocks != null && cachedBannedRulesHash == h) return cachedBannedBlocks;
        var map = new it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap<net.minecraft.world.level.block.Block, BannedBlockRule>(list == null ? 0 : list.size());
        if (list != null) {
            for (var info : list) {
                if (info == null || info.blockId() == null) continue;
                ResourceLocation rl = ResourceLocation.tryParse(info.blockId().toLowerCase(Locale.ROOT));
                if (rl == null) continue;
                var block = BuiltInRegistries.BLOCK.get(rl);
                if (block != Blocks.AIR || rl.getPath().equals("air")) {
                    map.put(block, new BannedBlockRule(rl.toString(), info.deathTimeForKillers(), info.deathTimeForInnocent()));
                }
            }
        }
        cachedBannedRulesHash = h;
        cachedBannedBlocks = map;
        return map;
    }
    private static boolean checkPlayerBannedBlocksInternal(
            ServerPlayer player,
            SREGameWorldComponent gameCCA,
            @Nullable SRERole role,
            boolean evenTick,
            @Nullable it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap<net.minecraft.world.level.block.Block, BannedBlockRule> bannedMap) {
        if (!evenTick) return false;
        if (player.isSpectator()) {
            if (!gameCCA.playerBannedBlockTime.isEmpty()) { gameCCA.playerBannedBlockTime.remove(player.getUUID()); }
            return false;
        }
        if (role == null) {
            if (!gameCCA.playerBannedBlockTime.isEmpty()) { gameCCA.playerBannedBlockTime.remove(player.getUUID()); }
            return false;
        }
        if (bannedMap == null || bannedMap.isEmpty()) {
            if (!gameCCA.playerBannedBlockTime.isEmpty()) { gameCCA.playerBannedBlockTime.remove(player.getUUID()); }
            return false;
        }
        final var level = player.level();
        final BlockPos.MutableBlockPos cursor = gameCCA.envPosCursor;
        if (!findNearestSupportBelowInto(player, 3, cursor)) return false;
        BannedBlockRule rule = bannedMap.get(level.getBlockState(cursor).getBlock());
        if (rule != null) {
            boolean killerSide = isKillerTeamRoleStatic(role);
            int limitTicks = killerSide ? rule.deathTimeKillers() : rule.deathTimeInnocent();
            if (limitTicks >= 0) {
                if (InControlCCA.bounceBackIfControlled(player)) return false;
                PlayerBannedBlockTimeInfo nowInfo = gameCCA.playerBannedBlockTime.get(player.getUUID());
                long now = level.getGameTime();
                if (nowInfo == null || nowInfo.standonTick <= 0 || !rule.blockId().equalsIgnoreCase(nowInfo.blockId)) {
                    gameCCA.playerBannedBlockTime.put(player.getUUID(), new PlayerBannedBlockTimeInfo(rule.blockId(), now));
                } else if (now - nowInfo.standonTick > limitTicks) {
                    if (InControlCCA.bounceBackIfControlled(player)) return false;
                    if (killerSide) {
                        GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.TOUCH_INCORRECT);
                    } else { GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.TOUCH_INCORRECT); }
                    gameCCA.playerBannedBlockTime.remove(player.getUUID());
                    return true;
                }
                return false;
            }
        }
        if (!gameCCA.playerBannedBlockTime.isEmpty()) { gameCCA.playerBannedBlockTime.remove(player.getUUID()); }
        return false;
    }
    public static String getBlockId(BlockState state) {
        if (state == null || state.getBlock() == null)
            return "";
        final var res = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (res == null)
            return "";
        return res.toString();
    }
    private static boolean checkPlayerIsInLavaNoSafeTime(ServerPlayer player) {
        if (player.isInLava()) { return true; }
        var vehicle = player.getVehicle();
        return vehicle != null && vehicle.isInLava();
    }
    private static boolean checkPlayerIsOutOfAreas(ServerPlayer player, AreasWorldComponent areas) {
        return player.getY() < areas.playArea.minY || player.getY() > areas.playArea.maxY;
    }
    private static boolean checkPlayerIsInDeepWaterNoSafeTime(ServerPlayer player, BlockPos.MutableBlockPos cursor) {
        if (player.isUnderWater()) { return true; }
        var vehicle = player.getVehicle();
        if (vehicle != null && vehicle.isUnderWater()) { return true; }
        final var level = player.level();
        int px = Mth.floor(player.getX());
        int py = Mth.floor(player.getY());
        int pz = Mth.floor(player.getZ());
        cursor.set(px, py, pz);
        if (level.getBlockState(cursor).getBlock() != Blocks.WATER) { return false; }
        cursor.set(px, py - 1, pz);
        return level.getBlockState(cursor).getBlock() == Blocks.WATER;
    }
    private static boolean checkPlayerIsSwimingNoSafeTime(ServerPlayer player, BlockPos.MutableBlockPos cursor) {
        if (!player.isUnderWater()) {
            var vehicle = player.getVehicle();
            if (vehicle == null || !vehicle.isUnderWater()) { return false; }
        }
        final var level = player.level();
        int px = Mth.floor(player.getX());
        int py = Mth.floor(player.getY());
        int pz = Mth.floor(player.getZ());
        cursor.set(px, py, pz);
        if (level.getBlockState(cursor).getBlock() != Blocks.WATER) { return false; }
        cursor.set(px, py + 1, pz);
        if (level.getBlockState(cursor).getBlock() != Blocks.WATER) { return false; }
        cursor.set(px, py + 2, pz);
        return level.getBlockState(cursor).getBlock() == Blocks.WATER;
    }
    private void tickCommon() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        if (this.getGameStatus() == GameStatus.STARTING || this.getGameStatus() == GameStatus.STOPPING) {
            this.setFade(fade + 1);
            if (this.getFade() >= GameConstants.FADE_TIME + GameConstants.FADE_PAUSE) {
                if (world instanceof ServerLevel serverWorld) {
                    if (this.getGameStatus() == GameStatus.STARTING)
                        GameUtils.initializeGame(serverWorld);
                    if (this.getGameStatus() == GameStatus.STOPPING)
                        GameUtils.finalizeGame(serverWorld);
                } else if (!world.isClientSide()) {
                    if (this.getGameStatus() == GameStatus.STARTING)
                        this.setGameStatus(GameStatus.ACTIVE);
                    if (this.getGameStatus() == GameStatus.STOPPING)
                        this.setGameStatus(GameStatus.INACTIVE);
                }
            }
        } else if (this.fade > 0) { this.fade--; }
        if (this.isRunning()) {
            if (gameMode == null) { return; }
            getModeRuntime().tickCommonGameLoop(this.world);
        }
    }
    public boolean canSeeKillerTeammate(Player player) {
        SRERole role = getRole(player);
        if (role != null && !role.canIdentifyKillerTeammates()) return false;
        if (player != null && isConverted(player.getUUID())) return true;
        return role != null && role.canSeeTeammateKillerRole();
    }
    public boolean isKillerTeamRole(SRERole role) {
        return role != null && role.isKillerTeam();
    }
    public boolean isKillerTeam(UUID player) {
        if (player != null && isConverted(player)) return true;
        return player != null && (isKillerTeamRole(this.getRole(player)) || (world.isClientSide && isVisibleTeammate(player)));
    }
    public boolean isKillerTeam(Player player) {
        if (player != null) { return isKillerTeam(player.getUUID()); }
        return false;
    }
    public static boolean isKillerTeamStatic(Player player) {
        if (player != null) { return getInstance(player).isKillerTeam(player.getUUID()); }
        return false;
    }
    public static boolean isInnocentStatic(Player player) {
        if (player != null) { return getInstance(player).isInnocent(player.getUUID()); }
        return false;
    }
    public static boolean isKillerTeamRoleStatic(SRERole role) {
        return role != null && role.isKillerTeam();
    }
    public boolean canAutoAddMoney(ServerPlayer player) {
        var role = this.getRole(player);
        if (role == null)
            return false;
        return role.canAutoAddMoney();
    }
    public boolean isVigilanteTeam(ServerPlayer player) {
        var role = this.getRole(player);
        if (role == null)
            return false;
        return role.isVigilanteTeam();
    }
    public int getRoleType(Player player) {
        if (player == null) { return -1; }
        SRERole role = this.getRole(player);
        return RoleUtils.getRoleType(role);
    }
    public static class AlivePlayerRoleTeamInfo {
        public final int innocent;
        public final int all_neturals;
        public final int neturals_for_killer;
        public final int custom_winner_neturals;
        public final int killer;
        public final int vigilante;
        public AlivePlayerRoleTeamInfo(int innocent, int vigilante, int all_neturals, int neturals_for_killer,
                int custom_winner_neturals, int killer) {
            this.innocent = innocent;
            this.all_neturals = all_neturals;
            this.neturals_for_killer = neturals_for_killer;
            this.custom_winner_neturals = custom_winner_neturals;
            this.killer = killer;
            this.vigilante = vigilante;
        }
        public boolean hasKiller() { return killer > 0; }
        public boolean hasKillerTeam() { return killer + neturals_for_killer > 0; }
        public boolean hasNeuturals() { return all_neturals > 0; }
        public boolean hasNeuturalsForKiller() { return neturals_for_killer > 0; }
        public boolean hasVigilante() { return vigilante > 0; }
        public boolean hasInnocentAndVigilante() { return innocent + vigilante > 0; }
        public boolean hasCustomWinnerNeturals() { return custom_winner_neturals > 0; }
    }
    public AlivePlayerRoleTeamInfo getAlivePlayerRoleTeamInfo() {
        if (roleWorldComponent == null) { roleWorldComponent = SRERoleWorldComponent.KEY.get(world); }
        List<UUID> players = SREPlayerUtils.getServerPlayersUUID(world);
        int innocent = 0;
        int all_neturals = 0;
        int neturals_for_killer = 0;
        int custom_winner_neturals = 0;
        int killer = 0;
        int vigilante = 0;
        for (var p : players) {
            if (!SREPlayerUtils.isPlayerAlive(this.world, p)) { continue; }
            SRERole role = roleWorldComponent.getRole(p);
            if (role == null) { continue; }
            if (role.isVigilanteTeam()) {
                vigilante++;
            } else if (role.isInnocent() && !role.isNeutrals()) {
                innocent++;
            } else if (role.isNeutrals()) {
                all_neturals++;
                if (role.isNeutralForKiller()) {
                    neturals_for_killer++;
                } else { custom_winner_neturals++; }
            } else { killer++; }
        }
        return new AlivePlayerRoleTeamInfo(innocent, vigilante, all_neturals, neturals_for_killer,
                custom_winner_neturals, killer);
    }
    public static SREGameWorldComponent getInstance(Player player) { return KEY.get(player.level()); }
    public static SREGameWorldComponent getInstance(Level level) { return KEY.get(level); }
    public boolean isInnocentTeamRole(SRERole role) {
        if (role == null)
            return false;
        return role.isInnocent();
    }
    public static BlockPos findNearestSupportBelow(Player player, int maxDistance) {
        BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();
        return findNearestSupportBelowInto(player, maxDistance, mutablePos) ? mutablePos.immutable() : null;
    }
    private static boolean findNearestSupportBelowInto(Player player, int maxDistance, BlockPos.MutableBlockPos mutablePos) {
        Level level = player.level();
        double feetY = player.getY();
        BlockPos base = player.blockPosition();
        int bx = base.getX();
        int by = base.getY();
        int bz = base.getZ();
        for (int i = 0; i < maxDistance; i++) {
            mutablePos.set(bx, by - i, bz);
            BlockState state = level.getBlockState(mutablePos);
            if (state.isAir()) { continue; }
            VoxelShape shape = state.getCollisionShape(level, mutablePos, CollisionContext.of(player));
            if (shape.isEmpty()) { continue; }
            double topY = mutablePos.getY() + shape.max(Direction.Axis.Y);
            if (topY <= feetY && (feetY - topY) < 1.2) { return true; }
        }
        return false;
    }
    public boolean canIncreaseSurvivingInnocents(Player player) {
        if (player != null && isConverted(player.getUUID())) return false;
        var role = getRole(player);
        if (role == null)
            return false;
        return role.canIncreaseSurvivingInnocents();
    }
    public boolean canIncreaseSurvivingKillers(ServerPlayer player) {
        if (player != null && isConverted(player.getUUID())) return false;
        var role = getRole(player);
        if (role == null)
            return false;
        return role.canIncreaseSurvivingKillers();
    }

    /** A displayed allegiance can change during a round without replacing the player's ability role. */
    public interface Allegiance {
        boolean converted(Level world, UUID player);
        default SRERole display(SRERole role) { return role; }
    }
    private static final java.util.List<Allegiance> ALLEGIANCES = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerAllegiance(Allegiance allegiance) {
        ALLEGIANCES.add(java.util.Objects.requireNonNull(allegiance));
    }
    public boolean isConverted(UUID id) {
        if (id != null) for (var rule : ALLEGIANCES) if (rule.converted(world, id)) return true;
        return false;
    }
    public SRERole getDisplayRole(Player player) {
        var role = getRole(player);
        if (player != null) for (var rule : ALLEGIANCES) {
            if (rule.converted(world, player.getUUID())) return rule.display(role);
        }
        return role;
    }

    private static java.util.function.Predicate<Level> localSimulation = level -> false;
    public static void registerLocalSimulation(java.util.function.Predicate<Level> active) {
        localSimulation = localSimulation.or(active);
    }
}
