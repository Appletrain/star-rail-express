// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.glitch_robot;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class GlitchRobotPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<GlitchRobotPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(Noellesroles.id("glitch_robot"), GlitchRobotPlayerComponent.class, GlitchRobotPlayerComponent::new);
    private final Player player;
    public int glitchTimer = 0;
    public GlitchRobotPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.glitchTimer = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.GLITCH_ROBOT)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        glitchTimer++;
        if (glitchTimer >= 600) {
            glitchTimer = 0;
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 9, false, false, true));
        }
    }
    public static void onKnockOut(Player victim) {
        if (victim instanceof ServerPlayer sp) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
            if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.GLITCH_ROBOT)) {
                return;
            }
            ConfigWorldComponent.onPlayerUsedSkill(sp);
            AreaEffectCloud cloud = new AreaEffectCloud(sp.level(), sp.getX(), sp.getY(), sp.getZ());
            cloud.setRadius(6.0F);
            cloud.setDuration(100);
            cloud.setRadiusOnUse(0.0F);
            cloud.setRadiusPerTick(0.0F);
            cloud.setWaitTime(0);
            cloud.setParticle(ParticleTypes.EFFECT);
            cloud.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2, false, false, true));
            sp.level().addFreshEntity(cloud);
        }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.glitchTimer = tag.getInt("glitchTimer");
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("glitchTimer", this.glitchTimer);
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void sync() { ModComponents.GLITCH_ROBOT.sync(this.player); }
    @Override public Player getPlayer() { return player; }
    @Override public void clientTick() {
        var gameComp = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
        if (gameComp == null || !gameComp.isRunning() || !gameComp.isRole(player, ModRoles.GLITCH_ROBOT)) { return; }
        if (!player.getSlot(103).get().is(ModItems.NIGHT_VISION_GLASSES))
            player.removeEffect(MobEffects.NIGHT_VISION);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
