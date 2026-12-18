// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.voice_changer;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
public class VoiceChangerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<VoiceChangerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "voice_changer"), VoiceChangerPlayerComponent.class, VoiceChangerPlayerComponent::new);
    public static final List<Holder<MobEffect>> VOICE_EFFECTS = List.of(ModEffects.VOICE_HELIUM, ModEffects.VOICE_ECHO,
            ModEffects.HEAVY_METAL_VOICE, ModEffects.VOICE_BEEP, ModEffects.VOICE_CHORUS, ModEffects.VOICE_DISTORTION,
            ModEffects.VOICE_HELMET, ModEffects.VOICE_REVERB, ModEffects.VOICE_REVERSE, ModEffects.VOICE_ROBOT,
            ModEffects.VOICE_STUTTER, ModEffects.VOICE_SYNTH, ModEffects.VOICE_TREMOLO, ModEffects.VOICE_UNDERWATER);
    private static final double MARK_MAX_DISTANCE = 5.0D;
    private static final double MARK_LOOK_DOT_THRESHOLD = 0.80D;
    private final Player player;
    public Set<UUID> markedTargets = new HashSet<>();
    public int currentVoiceType = 0;
    public int currentVoiceLevel = 0;
    public VoiceChangerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.markedTargets.clear();
        this.currentVoiceType = 0;
        this.currentVoiceLevel = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean markTarget() { return markTarget(null); }
    public boolean markTarget(UUID crosshairTarget) {
        if (RoleCatalogBridgeSpi.isBlocked(getPlayer(), crosshairTarget, Noellesroles.id("voice_changer"))) return false;
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.VOICE_CHANGER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || PelicanManager.isStashed(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        Player target;
        if (crosshairTarget != null) {
            if (crosshairTarget.equals(serverPlayer.getUUID())) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.no_target")
                                .withStyle(ChatFormatting.RED), true);
                return false;
            }
            target = findPlayerByUuid(crosshairTarget);
            if (target != null && !GameUtils.isPlayerAliveAndSurvival(target)) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.target_eliminated")
                                .withStyle(ChatFormatting.RED), true);
                return false;
            }
            if (target == null || PelicanManager.isStashed(target)
                    || serverPlayer.distanceTo(target) > MARK_MAX_DISTANCE
                    || !serverPlayer.hasLineOfSight(target)
                    || !isInCrosshair(serverPlayer, target)) {
                target = null;
            }
        } else {
            target = getLookedAtPlayer();
        }
        if (target == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.no_target")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.target_eliminated")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (markedTargets.contains(target.getUUID())) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.voice_changer.already_marked", target.getName())
                            .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        markedTargets.add(target.getUUID());
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.marked", target.getName())
                        .withStyle(ChatFormatting.GREEN), true);
        this.sync();
        return true;
    }
    public boolean applyVoice() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.VOICE_CHANGER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || PelicanManager.isStashed(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (markedTargets.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.no_marked")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        int safeType = Math.floorMod(currentVoiceType, VOICE_EFFECTS.size());
        int safeLevel = Mth.clamp(currentVoiceLevel, 0, 4);
        Holder<MobEffect> effect = VOICE_EFFECTS.get(safeType);
        int appliedCount = 0;
        for (UUID uuid : markedTargets) {
            ServerPlayer target = findPlayerByUuid(uuid);
            if (target == null || !GameUtils.isPlayerAliveAndSurvival(target) || PelicanManager.isStashed(target)) {
                continue;
            }
            target.addEffect(ModEffects.of(effect, 60 * 20, safeLevel, false, false, true));
            ServerPlayNetworking.send(target, new BroadcastMessageS2CPacket(
                    Component.translatable("message.noellesroles.voice_changer.applied_to_target",
                            Component.translatable(effect.value().getDescriptionId())).withStyle(ChatFormatting.LIGHT_PURPLE)));
            appliedCount++;
        }
        markedTargets.clear();
        this.sync();
        if (appliedCount == 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.target_eliminated")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.applied",
                        Component.translatable(effect.value().getDescriptionId()), appliedCount).withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }
    public void switchVoiceType() { trySwitchVoiceType(); }
    public boolean trySwitchVoiceType() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.VOICE_CHANGER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        currentVoiceType = (currentVoiceType + 1) % VOICE_EFFECTS.size();
        if (player instanceof ServerPlayer serverPlayer) {
            Holder<MobEffect> effect = VOICE_EFFECTS.get(currentVoiceType);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.switched_type",
                            Component.translatable(effect.value().getDescriptionId())).withStyle(ChatFormatting.AQUA), true);
        }
        this.sync();
        return true;
    }
    public void switchVoiceLevel() { trySwitchVoiceLevel(); }
    public boolean trySwitchVoiceLevel() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.VOICE_CHANGER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        currentVoiceLevel = (currentVoiceLevel + 1) % 5;
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.voice_changer.switched_level",
                            currentVoiceLevel + 1).withStyle(ChatFormatting.AQUA), true);
        }
        this.sync();
        return true;
    }
    private boolean isInCrosshair(Player observer, Player target) {
        Vec3 eyePos = observer.getEyePosition();
        Vec3 lookVec = observer.getLookAngle().normalize();
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eyePos);
        double lenSqr = toTarget.lengthSqr();
        if (lenSqr < 1.0E-6D) { return true; }
        return lookVec.dot(toTarget.scale(1.0D / Math.sqrt(lenSqr))) >= MARK_LOOK_DOT_THRESHOLD;
    }
    private Player getLookedAtPlayer() {
        Player closest = null;
        double bestDot = MARK_LOOK_DOT_THRESHOLD;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle().normalize();
        for (Player other : player.level().players()) {
            if (other == player) { continue; }
            if (!GameUtils.isPlayerAliveAndSurvival(other) || PelicanManager.isStashed(other)) { continue; }
            double distance = player.distanceTo(other);
            if (distance > MARK_MAX_DISTANCE || !player.hasLineOfSight(other)) { continue; }
            Vec3 toTarget = other.getBoundingBox().getCenter().subtract(eyePos);
            double lenSqr = toTarget.lengthSqr();
            if (lenSqr < 1.0E-6D) { continue; }
            double dot = lookVec.dot(toTarget.scale(1.0D / Math.sqrt(lenSqr)));
            if (dot >= bestDot) {
                bestDot = dot;
                closest = other;
            }
        }
        return closest;
    }
    private ServerPlayer findPlayerByUuid(UUID uuid) {
        if (uuid == null) { return null; }
        for (Player p : player.level().players()) {
            if (p.getUUID().equals(uuid) && p instanceof ServerPlayer sp) { return sp; }
        }
        return null;
    }
    @Override public void serverTick() {
    }
    @Override public void clientTick() {
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(this.player);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        tag.putInt("VoiceType", currentVoiceType);
        tag.putInt("VoiceLevel", currentVoiceLevel);
        ListTag list = new ListTag();
        for (UUID uuid : markedTargets) { list.add(StringTag.valueOf(uuid.toString())); }
        tag.put("MarkedTargets", list);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        this.currentVoiceType = Math.floorMod(tag.getInt("VoiceType"), VOICE_EFFECTS.size());
        this.currentVoiceLevel = Mth.clamp(tag.getInt("VoiceLevel"), 0, 4);
        this.markedTargets.clear();
        if (tag.contains("MarkedTargets")) {
            ListTag list = tag.getList("MarkedTargets", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                try {
                    this.markedTargets.add(UUID.fromString(list.getString(i)));
                } catch (Exception e) {
                    Noellesroles.LOGGER.warn("Failed to parse marked target UUID '{}'", list.getString(i), e);
                }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
