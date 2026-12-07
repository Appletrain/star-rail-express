// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.vigilante.patroller;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class PatrollerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PatrollerPlayerComponent> KEY = ModComponents.PATROLLER;
    private final Player player;
    private boolean hasTriggered = false;
    public static final double GAZE_ANGLE = 65.0;
    public static final double GAZE_DISTANCE = 48.0;
    public static boolean isBoundTargetVisible(Player boundTarget, Player player) {
        if (boundTarget == null || player == null || boundTarget.level() != player.level())
            return false;
        Vec3 eyePos = player.getEyePosition();
        Vec3 targetPos = boundTarget.getEyePosition();
        Vec3 delta = targetPos.subtract(eyePos);
        double distSq = delta.lengthSqr();
        if (distSq > GAZE_DISTANCE * GAZE_DISTANCE)
            return false;
        if (distSq < 1.0e-8)
            return true;
        Vec3 lookDir = player.getViewVector(1.0f);
        Vec3 toTarget = delta.scale(1.0 / Math.sqrt(distSq));
        double dot = lookDir.dot(toTarget);
        if (dot < Math.cos(Math.toRadians(GAZE_ANGLE)))
            return false;
        Level world = player.level();
        ClipContext context = new ClipContext(eyePos, targetPos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player);
        BlockHitResult hit = world.clip(context);
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(targetPos) < 1.0;
    }
    public PatrollerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void serverTick() {
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }
    @Override public void init() {
        this.hasTriggered = false;
        sync();
    }
    @Override public void clear() { this.init(); }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) {
            KEY.sync(this.player);
        }
    }
    public void onNearbyDeath() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (this.hasTriggered) {
            return;
        }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning() || !gameWorldComponent.isSkillAvailable) {
            return;
        }
        if (!gameWorldComponent.isRole(serverPlayer, ModRoles.PATROLLER)) {
            this.clear();
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        RoleUtils.giveOrDropItem(serverPlayer, new ItemStack(ModItems.PATROLLER_REVOLVER));
        RoleUtils.giveOrDropItem(serverPlayer, new ItemStack(ModItems.MASTER_KEY_P));
        this.hasTriggered = true;
        sync();
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.hasTriggered = tag.contains("hasTriggered") && tag.getBoolean("hasTriggered");
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("hasTriggered", this.hasTriggered);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
