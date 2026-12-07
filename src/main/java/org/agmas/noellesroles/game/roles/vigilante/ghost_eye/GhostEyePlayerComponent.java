// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.vigilante.ghost_eye;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
public class GhostEyePlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<GhostEyePlayerComponent> KEY = ModComponents.GHOST_EYE;
    public static final int SCAN_RADIUS = 20;
    public static final int REVEAL_TICKS = 40;
    private static final int EFFECT_REFRESH = 15;
    private static final int DOMAIN_APPLY_INTERVAL = 5;
    private static final EntityDataAccessor<Byte> SHARED_FLAGS =
            new EntityDataAccessor<>(0, EntityDataSerializers.BYTE);
    private static final byte GLOWING_FLAG = 0x40;
    private final Player player;
    public int scanCountdown = REVEAL_TICKS;
    public int revealTicks = 0;
    private int domainTicks = 0;
    private double domainX, domainY, domainZ;
    private final Set<Integer> ghostEyeGlowingEntityIds = new HashSet<>();
    public GhostEyePlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return p == player; }
    public void sync() { KEY.sync(player); }
    @Override public void init() {
        scanCountdown = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeScanInterval);
        revealTicks = 0;
        domainTicks = 0;
        clearGhostEyeGlow();
        sync();
    }
    @Override public void clear() { init(); }
    public boolean deployDomain() {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable || !isGhostEyeRole(gameWorld)) {
            return false;
        }
        this.domainX = sp.getX();
        this.domainY = sp.getY();
        this.domainZ = sp.getZ();
        this.domainTicks = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeDomainDuration);
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8f, 0.6f);
        applyDomain(sp);
        return true;
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isGhostEyeRole(gameWorld)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            boolean dirty = revealTicks > 0 || domainTicks > 0;
            revealTicks = 0;
            domainTicks = 0;
            clearGhostEyeGlow();
            if (dirty) { sync(); }
            return;
        }
        if (scanCountdown > 0) scanCountdown--;
        if (scanCountdown <= 0) {
            scanCountdown = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeScanInterval);
            revealTicks = REVEAL_TICKS;
            sp.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, 1.4f);
            sync();
        }
        if (revealTicks > 0) {
            sendGhostEyeGlow(sp);
            revealTicks--;
            if (revealTicks == 0) {
                clearGhostEyeGlow();
                sync();
            }
        }
        if (sp.serverLevel().getGameTime() % 20 == 0) { sync(); }
        if (domainTicks > 0) {
            if (domainTicks % DOMAIN_APPLY_INTERVAL == 0) {
                applyDomain(sp);
            }
            domainTicks--;
        }
    }
    private boolean isGhostEyeRole(SREGameWorldComponent gameWorld) {
        if (gameWorld == null || player == null) return false;
        var role = gameWorld.getRole(player);
        return role != null && role.identifier().equals(ModRoles.GHOST_EYE_ID);
    }
    private void sendGhostEyeGlow(ServerPlayer viewer) {
        if (!(viewer.level() instanceof ServerLevel level)) return;
        double radiusSq = SCAN_RADIUS * SCAN_RADIUS;
        AABB box = viewer.getBoundingBox().inflate(SCAN_RADIUS);
        for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, box, GameUtils::isPlayerAliveAndSurvival)) {
            if (target == viewer || target.isSpectator()) continue;
            if (target.distanceToSqr(viewer) > radiusSq) continue;
            byte flags = target.getEntityData().get(SHARED_FLAGS);
            byte glowingFlags = (byte) (flags | GLOWING_FLAG);
            viewer.connection.send(new ClientboundSetEntityDataPacket(target.getId(),
                    List.of(new SynchedEntityData.DataValue<>(SHARED_FLAGS.id(), SHARED_FLAGS.serializer(), glowingFlags))));
            ghostEyeGlowingEntityIds.add(target.getId());
        }
    }
    private void clearGhostEyeGlow() {
        if (!(player instanceof ServerPlayer viewer) || !(viewer.level() instanceof ServerLevel level)) {
            ghostEyeGlowingEntityIds.clear();
            return;
        }
        for (Integer entityId : new HashSet<>(ghostEyeGlowingEntityIds)) {
            Entity entity = level.getEntity(entityId);
            if (entity == null) continue;
            byte flags = entity.getEntityData().get(SHARED_FLAGS);
            viewer.connection.send(new ClientboundSetEntityDataPacket(entityId,
                    List.of(new SynchedEntityData.DataValue<>(SHARED_FLAGS.id(), SHARED_FLAGS.serializer(), flags))));
        }
        ghostEyeGlowingEntityIds.clear();
    }
    private void applyDomain(ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) return;
        double radius = NoellesRolesConfig.HANDLER.instance().ghostEyeDomainRadius;
        double radiusSq = radius * radius;
        AABB box = new AABB(domainX - radius, domainY - radius, domainZ - radius,
                domainX + radius, domainY + radius, domainZ + radius);
        for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, box, GameUtils::isPlayerAliveAndSurvival)) {
            if (target.distanceToSqr(domainX, domainY, domainZ) > radiusSq) continue;
            if (target == player) {
                target.addEffect(new MobEffectInstance(ModEffects.VISION_FOG, EFFECT_REFRESH, 5, false, false, false));
                continue;
            }
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EFFECT_REFRESH, 1, false, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, EFFECT_REFRESH, 0, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.VISION_FOG, EFFECT_REFRESH, 1, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.EERIE_DOMAIN, EFFECT_REFRESH, 0, false, false, false));
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL, domainX, domainY + 1.0, domainZ,
                8, radius * 0.5, 1.0, radius * 0.5, 0.01);
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isGhostEyeRole(gameWorld)) { return; }
        if (revealTicks > 0) { revealTicks--; }
        if (scanCountdown > 1) { scanCountdown--; }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putInt("revealTicks", revealTicks);
        tag.putInt("scanCountdown", scanCountdown);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        revealTicks = tag.getInt("revealTicks");
        scanCountdown = tag.getInt("scanCountdown");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider p) {}
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider p) {}
}
