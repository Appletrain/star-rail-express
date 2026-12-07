// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.youlu;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.YouluAnchorEntity;
import org.agmas.noellesroles.content.entity.YouluSmokeBallEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.packet.YouluFreeCamS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
public class YouluPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<YouluPlayerComponent> KEY = ModComponents.YOULU;
    private static final AtomicBoolean EVENTS_REGISTERED = new AtomicBoolean(false);
    static { registerEvents(); }
    public static void registerEvents() {
        if (!EVENTS_REGISTERED.compareAndSet(false, true)) { return; }
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim instanceof ServerPlayer sp) {
                YouluPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null && comp.freeCamActive) { comp.exitFreeCam(sp, true); }
            }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.YOULU) && player instanceof ServerPlayer sp) {
                YouluPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null) {
                    comp.discardAnchor();
                    if (comp.freeCamActive) { comp.exitFreeCam(sp, true); }
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null) return;
            YouluPlayerComponent comp = KEY.getNullable(sp);
            if (comp != null) {
                comp.discardAnchor();
                comp.clearFreeCamRestraints(sp);
            }
        });
    }
    private final Player player;
    public UUID anchorUuid = null;
    public boolean freeCamActive = false;
    private long freeCamDeadline = 0L;
    public Vec3 lastCamPos = null;
    public YouluPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return p == player; }
    public void sync() { KEY.sync(player); }
    @Override public void init() {
        discardAnchor();
        if (player instanceof ServerPlayer sp) {
            if (freeCamActive) {
                exitFreeCam(sp, true, false);
            } else {
                clearFreeCamRestraints(sp);
            }
        }
        anchorUuid = null;
        freeCamActive = false;
        freeCamDeadline = 0L;
        lastCamPos = null;
        sync();
    }
    @Override public void clear() { init(); }
    @Override public void serverTick() {
        if (!freeCamActive) return;
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(sp, ModRoles.YOULU)
                || !GameUtils.isPlayerAliveAndSurvival(sp)
                || player.level().getGameTime() >= freeCamDeadline) {
            exitFreeCam(sp, true);
        }
    }
    public boolean useCamSkill(ServerPlayer sp) {
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(sp, ModRoles.YOULU)) return false;
        if (sp.hasEffect(ModEffects.SAFE_TIME)
                || sp.hasEffect(ModEffects.SKILL_BANED)
                || sp.hasEffect(ModEffects.SKILL_FREEZED)) return false;
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        if (!freeCamActive) {
            freeCamActive = true;
            lastCamPos = sp.getEyePosition();
            freeCamDeadline = sp.level().getGameTime() + (long) config.youluCamMaxSeconds * 20L;
            int banTicks = (config.youluCamMaxSeconds + 2) * 20;
            sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, banTicks, 0, false, false, false));
            sp.addEffect(new MobEffectInstance(ModEffects.USED_BANED, banTicks, 0, false, false, false));
            ServerPlayNetworking.send(sp, new YouluFreeCamS2CPacket(true));
            sp.displayClientMessage(Component.translatable("message.noellesroles.youlu.freecam_enter")
                            .withStyle(ChatFormatting.AQUA), true);
            sync();
            return false;
        }
        Vec3 pos = lastCamPos != null ? lastCamPos : sp.getEyePosition();
        sp.swing(InteractionHand.MAIN_HAND);
        spawnSmokeBall(sp, pos);
        exitFreeCam(sp, true);
        return true;
    }
    public void cancelFreeCam(ServerPlayer sp) {
        if (!freeCamActive) return;
        exitFreeCam(sp, true);
        sp.displayClientMessage(Component.translatable("message.noellesroles.youlu.freecam_cancel")
                        .withStyle(ChatFormatting.GRAY), true);
    }
    public void reportCamPos(ServerPlayer sp, Vec3 pos) {
        if (!freeCamActive || sp == null || pos == null) return;
        if (!Double.isFinite(pos.x) || !Double.isFinite(pos.y) || !Double.isFinite(pos.z)) return;
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.YOULU)) return;
        double max = NoellesRolesConfig.HANDLER.instance().youluCamMaxDistance;
        Vec3 origin = sp.getEyePosition();
        Vec3 offset = pos.subtract(origin);
        if (offset.length() > max) { pos = origin.add(offset.normalize().scale(max)); }
        lastCamPos = pos;
    }
    private void clearFreeCamRestraints(ServerPlayer sp) {
        freeCamActive = false;
        freeCamDeadline = 0L;
        lastCamPos = null;
        sp.removeEffect(ModEffects.MOVE_BANED);
        sp.removeEffect(ModEffects.USED_BANED);
    }
    private void exitFreeCam(ServerPlayer sp, boolean notifyClient) {
        exitFreeCam(sp, notifyClient, true);
    }
    private void exitFreeCam(ServerPlayer sp, boolean notifyClient, boolean doSync) {
        clearFreeCamRestraints(sp);
        if (notifyClient) { ServerPlayNetworking.send(sp, new YouluFreeCamS2CPacket(false)); }
        if (doSync) { sync(); }
    }
    private void spawnSmokeBall(ServerPlayer sp, Vec3 pos) {
        if (!(sp.level() instanceof ServerLevel serverLevel)) return;
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        YouluSmokeBallEntity ball = new YouluSmokeBallEntity(ModEntities.YOULU_SMOKE_BALL, serverLevel);
        ball.setup(sp.getUUID(), (float) config.youluSmokeBallRadius, GameConstants.getInTicks(0, config.youluSmokeBallSeconds));
        ball.setPos(pos.x, pos.y, pos.z);
        serverLevel.addFreshEntity(ball);
        serverLevel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0f, 0.6f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.youlu.smoke_ball_placed")
                        .withStyle(ChatFormatting.AQUA), true);
    }
    public YouluAnchorEntity getAnchor() {
        if (anchorUuid == null) return null;
        if (!(player.level() instanceof ServerLevel serverLevel)) return null;
        Entity entity = serverLevel.getEntity(anchorUuid);
        if (entity instanceof YouluAnchorEntity anchor && anchor.isAlive()) { return anchor; }
        anchorUuid = null;
        return null;
    }
    public void discardAnchor() {
        YouluAnchorEntity anchor = getAnchor();
        if (anchor != null) { anchor.discard(); }
        anchorUuid = null;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putBoolean("freeCamActive", freeCamActive);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        freeCamActive = tag.getBoolean("freeCamActive");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider p) {}
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider p) {}
}
