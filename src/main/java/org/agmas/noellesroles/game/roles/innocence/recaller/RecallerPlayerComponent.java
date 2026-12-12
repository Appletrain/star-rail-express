// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.recaller;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class RecallerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<RecallerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "recaller"), RecallerPlayerComponent.class, RecallerPlayerComponent::new);
    private final Player player;
    public boolean placed = false;
    public double x = 0;
    public double y = 0;
    public double z = 0;
    public ResourceLocation markedDimension = null;
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.placed = false;
        this.x = 0;
        this.y = 0;
        this.z = 0;
        this.markedDimension = null;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public RecallerPlayerComponent(Player player) { this.player = player; }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) { KEY.sync(this.player); }
    }
    public void clientTick() {
    }
    public void serverTick() {
    }
    public void setPosition() { trySetPosition(); }
    public boolean trySetPosition() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.RECALLER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        x = serverPlayer.getX();
        y = serverPlayer.getY();
        z = serverPlayer.getZ();
        markedDimension = serverPlayer.level().dimension().location();
        placed = true;
        this.sync();
        return true;
    }
    public void teleport() { tryTeleport(); }
    public boolean tryTeleport() {
        if (!(player instanceof ServerPlayer serverPlayer) || !placed) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.RECALLER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        ResourceLocation currentDim = serverPlayer.level().dimension().location();
        if (markedDimension != null && !markedDimension.equals(currentDim)) {
            return false;
        }
        ServerLevel serverLevel = serverPlayer.serverLevel();
        if (!serverLevel.isLoaded(BlockPos.containing(x, y, z))) {
            return false;
        }
        double fromX = serverPlayer.getX();
        double fromY = serverPlayer.getY();
        double fromZ = serverPlayer.getZ();
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        playTeleportEffects(serverLevel, fromX, fromY, fromZ);
        serverPlayer.teleportTo(serverLevel, x, y, z, serverPlayer.getYRot(), serverPlayer.getXRot());
        serverPlayer.fallDistance = 0.0F;
        playTeleportEffects(serverLevel, x, y, z);
        placed = false;
        markedDimension = null;
        this.sync();
        return true;
    }
    private void playTeleportEffects(ServerLevel serverLevel, double centerX, double centerY, double centerZ) {
        double particleY = centerY + 0.9D;
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2D * i / 16D;
            double offsetX = Math.cos(angle) * 0.8D;
            double offsetZ = Math.sin(angle) * 0.8D;
            serverLevel.sendParticles(ParticleTypes.PORTAL, centerX + offsetX, particleY, centerZ + offsetZ,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        serverLevel.sendParticles(ParticleTypes.PORTAL, centerX, particleY, centerZ, 10, 0.25D, 0.35D, 0.25D, 0.05D);
        serverLevel.playSound(null, centerX, centerY, centerZ, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putDouble("x", this.x);
        tag.putDouble("y", this.y);
        tag.putDouble("z", this.z);
        tag.putBoolean("placed", this.placed);
        if (this.markedDimension != null) {
            tag.putString("markedDimension", this.markedDimension.toString());
        }
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.x = tag.contains("x") ? tag.getDouble("x") : 0;
        this.y = tag.contains("y") ? tag.getDouble("y") : 0;
        this.z = tag.contains("z") ? tag.getDouble("z") : 0;
        this.placed = tag.contains("placed") && tag.getBoolean("placed");
        this.markedDimension = tag.contains("markedDimension")
                ? ResourceLocation.tryParse(tag.getString("markedDimension")) : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
