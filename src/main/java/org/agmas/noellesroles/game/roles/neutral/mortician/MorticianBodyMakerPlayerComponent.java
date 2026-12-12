// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.mortician;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ClearBloodParticlesS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.List;
import java.util.UUID;
public class MorticianBodyMakerPlayerComponent extends SREAbilityPlayerComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MorticianBodyMakerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey
            .getOrCreate(ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "mortician_bodymaker"),
                    MorticianBodyMakerPlayerComponent.class, MorticianBodyMakerPlayerComponent::new);
    public static final int ABILITY_COOLDOWN = 60 * 20;
    public static final int DRAG_COOLDOWN = 45 * 20;
    public static final int FUNERAL_COOLDOWN = 60 * 20;
    public static final int CLEAN_COOLDOWN = 45 * 20;
    public static final double DRAG_RANGE = 4.0;
    public static final double FUNERAL_RANGE = 5.0;
    public static final double CLEAN_RANGE = 4.0;
    private final Player player;
    public int cooldown = 0;
    public int bodyCreationCooldown = 0;
    public static final int BODY_CREATION_COOLDOWN = 180 * 20;
    public int currentMode = 0;
    public UUID draggedBodyUuid = null;
    private transient PlayerBodyEntity draggedBody = null;
    private static boolean eventsRegistered = false;
    public MorticianBodyMakerPlayerComponent(Player player) {
        super(player);
        this.player = player;
        if (player != null && !player.level().isClientSide()) {
            registerEvents();
        }
    }
    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            MorticianBodyMakerPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null) {
                comp.dropDraggedBody(false);
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer instanceof ServerPlayer sp && oldRole != null
                    && oldRole.identifier().equals(ModRoles.MORTICIAN_BODYMAKER_ID)) {
                MorticianBodyMakerPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null) {
                    comp.dropDraggedBody(true);
                }
            }
        });
    }
    private void dropDraggedBody(boolean shouldSync) {
        if (this.draggedBody == null && this.draggedBodyUuid == null) return;
        if (this.draggedBody != null && this.draggedBody.isAlive()) {
            if (player != null) {
                Vec3 lookVec = player.getLookAngle();
                Vec3 dropPos = player.position().add(lookVec.x, 0, lookVec.z);
                this.draggedBody.setPos(dropPos.x, player.getY(), dropPos.z);
            }
            this.draggedBody.setNoGravity(false);
        }
        this.draggedBody = null;
        this.draggedBodyUuid = null;
        if (shouldSync) {
            this.sync();
        }
    }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.cooldown = 0;
        this.bodyCreationCooldown = 60 * 20;
        this.currentMode = 0;
        this.draggedBodyUuid = null;
        this.draggedBody = null;
        this.sync();
    }
    @Override public void clear() {
        if (player != null && !player.level().isClientSide()) {
            dropDraggedBody(false);
        } else {
            this.draggedBody = null;
            this.draggedBodyUuid = null;
        }
        this.init();
    }
    @Override public int getCooldown() { return Math.max(cooldown, bodyCreationCooldown); }
    @Override public void setCooldown(int cooldown) {
        this.cooldown = cooldown;
        this.sync();
    }
    public void toggleMode() { tryToggleMode(); }
    public boolean tryToggleMode() {
        if (this.draggedBody != null && this.draggedBody.isAlive()) { return false; }
        this.currentMode = (this.currentMode + 1) % 3;
        if (player instanceof ServerPlayer serverPlayer) {
            Component modeName = switch (this.currentMode) {
                case 0 -> Component.translatable("message.noellesroles.mortician_bodymaker.mode.drag")
                        .withStyle(ChatFormatting.GOLD);
                case 1 -> Component.translatable("message.noellesroles.mortician_bodymaker.mode.funeral")
                        .withStyle(ChatFormatting.RED);
                case 2 -> Component.translatable("message.noellesroles.mortician_bodymaker.mode.clean")
                        .withStyle(ChatFormatting.AQUA);
                default -> Component.translatable("message.noellesroles.mortician_bodymaker.mode.drag")
                        .withStyle(ChatFormatting.GOLD);
            };
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.mortician_bodymaker.current_mode").append(modeName), true);
        }
        this.sync();
        return true;
    }
    @Override public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning() || !gameWorldComponent.isSkillAvailable
                || !gameWorldComponent.isRole(serverPlayer, ModRoles.MORTICIAN_BODYMAKER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || PelicanManager.isStashed(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (this.cooldown > 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.mortician_bodymaker.cooldown",
                                    (this.cooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        switch (this.currentMode) {
            case 0:
                return useDragAbility(serverPlayer);
            case 1:
                return useFuneralAbility(serverPlayer);
            case 2:
                return useCleanAbility(serverPlayer);
            default:
                return false;
        }
    }
    private boolean useDragAbility(ServerPlayer serverPlayer) {
        if (this.draggedBody != null && this.draggedBody.isAlive()) {
            dropDraggedBody(false);
            this.cooldown = DRAG_COOLDOWN;
            this.sync();
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.mortician_bodymaker.drag.release")
                            .withStyle(ChatFormatting.GOLD), true);
            return true;
        }
        PlayerBodyEntity targetBody = findLookedAtBody(serverPlayer);
        if (targetBody == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.mortician_bodymaker.drag.no_body")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0f, 1.0f);
        targetBody.setNoGravity(true);
        this.draggedBody = targetBody;
        this.draggedBodyUuid = targetBody.getUUID();
        this.sync();
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.mortician_bodymaker.drag.start")
                        .withStyle(ChatFormatting.GOLD), true);
        return true;
    }
    private boolean useFuneralAbility(ServerPlayer serverPlayer) {
        double range = FUNERAL_RANGE;
        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 2.0f, 0.8f);
        int affected = 0;
        for (Player target : serverPlayer.level().players()) {
            if (target == serverPlayer)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target) || PelicanManager.isStashed(target))
                continue;
            double distance = serverPlayer.distanceTo(target);
            if (distance <= range) {
                if (!hasInfiniteStamina(target)) {
                    var gameWorld = SREGameWorldComponent.KEY.get(target.level());
                    var targetRole = gameWorld != null ? gameWorld.getRole(target) : null;
                    float maxStamina = targetRole != null ? (float) targetRole.getMaxSprintTime(target) : 100f;
                    if (maxStamina > 0 && maxStamina < Integer.MAX_VALUE) {
                        if (target instanceof PlayerStaminaGetter staminaGetter) {
                            float currentStamina = staminaGetter.starrailexpress$getStamina();
                            float reduceAmount = maxStamina * 0.6f;
                            float newStamina = Math.max(0f, currentStamina - reduceAmount);
                            staminaGetter.starrailexpress$setStamina(newStamina);
                            affected++;
                        }
                    }
                }
            }
        }
        this.cooldown = FUNERAL_COOLDOWN;
        this.sync();
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.mortician_bodymaker.funeral.used", affected)
                        .withStyle(ChatFormatting.RED), true);
        return true;
    }
    private boolean useCleanAbility(ServerPlayer serverPlayer) {
        clearBloodNearPlayer(serverPlayer, CLEAN_RANGE);
        this.cooldown = CLEAN_COOLDOWN;
        this.sync();
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.mortician_bodymaker.clean.used")
                        .withStyle(ChatFormatting.AQUA), true);
        return true;
    }
    private boolean hasInfiniteStamina(Player player) {
        var gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld != null) {
            var role = gameWorld.getRole(player);
            if (role != null && role.getMaxSprintTime(player) == Integer.MAX_VALUE) { return true; }
        }
        return false;
    }
    private void clearBloodNearPlayer(ServerPlayer serverPlayer, double range) {
        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.5f, 1.5f);
        for (ServerPlayer onlinePlayer : serverPlayer.serverLevel().players()) {
            ServerPlayNetworking.send(onlinePlayer,
                    new ClearBloodParticlesS2CPacket(serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(), range));
        }
    }
    private PlayerBodyEntity findLookedAtBody(ServerPlayer serverPlayer) {
        double maxDistance = DRAG_RANGE;
        PlayerBodyEntity closestBody = null;
        double closestDistance = maxDistance;
        Vec3 eyePos = serverPlayer.getEyePosition();
        Vec3 lookVec = serverPlayer.getViewVector(1.0f).normalize();
        for (PlayerBodyEntity body : serverPlayer.level().getEntitiesOfClass(PlayerBodyEntity.class,
                new AABB(eyePos.x - maxDistance, eyePos.y - maxDistance, eyePos.z - maxDistance,
                        eyePos.x + maxDistance, eyePos.y + maxDistance, eyePos.z + maxDistance))) {
            if (org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(body)) { continue; }
            Vec3 bodyPos = body.position();
            Vec3 toBody = bodyPos.subtract(eyePos);
            double lenSqr = toBody.lengthSqr();
            if (lenSqr < 1.0E-6D) { continue; }
            double dot = toBody.scale(1.0D / Math.sqrt(lenSqr)).dot(lookVec);
            if (dot > 0.9) {
                double distance = Math.sqrt(lenSqr);
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestBody = body;
                }
            }
        }
        return closestBody;
    }
    public boolean canCreateBody() { return this.bodyCreationCooldown <= 0; }
    public boolean createBody(ServerPlayer target, String deathReason) {
        if (!(player instanceof ServerPlayer serverPlayer) || target == null) { return false; }
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gwc.isRunning() || !gwc.isSkillAvailable
                || !gwc.isRole(serverPlayer, ModRoles.MORTICIAN_BODYMAKER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || PelicanManager.isStashed(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (this.bodyCreationCooldown > 0) { return false; }
        try {
            PlayerBodyEntity playerBody = TMMEntities.PLAYER_BODY.create(serverPlayer.level());
            if (playerBody != null) {
                playerBody.setPlayerUuid(target.getUUID());
                Vec3 forward = serverPlayer.getViewVector(1.0f).scale(1);
                Vec3 spawnPos = serverPlayer.position().add(forward);
                playerBody.moveTo(spawnPos.x, serverPlayer.getY(), spawnPos.z, serverPlayer.getYRot(), 0f);
                playerBody.setYRot(serverPlayer.getYRot());
                playerBody.setYHeadRot(serverPlayer.getYRot());
                playerBody.yBodyRot = serverPlayer.getYRot();
                playerBody.yBodyRotO = serverPlayer.getYRot();
                playerBody.setXRot(0f);
                PlayerBodyEntityComponent bodyComponent = PlayerBodyEntityComponent.KEY.get(playerBody);
                bodyComponent.setOwnerName(target.getScoreboardName(), false);
                ResourceLocation parsedReason = deathReason != null && !deathReason.isEmpty()
                        ? ResourceLocation.tryParse(deathReason)
                        : null;
                ResourceLocation deathReasonLoc = parsedReason != null
                        ? parsedReason
                        : GameConstants.DeathReasons.MORTICIAN_BODYMAKER;
                bodyComponent.setDeathReason(deathReasonLoc.toString(), true);
                bodyComponent.playerRole = ModRoles.MORTICIAN_BODYMAKER.identifier();
                bodyComponent.isFakeBody = true;
                bodyComponent.sync();
                serverPlayer.level().addFreshEntity(playerBody);
                this.bodyCreationCooldown = BODY_CREATION_COOLDOWN;
                this.sync();
                for (ServerPlayer p : serverPlayer.serverLevel().players()) {
                    p.playNotifySound(SoundEvents.SKELETON_CONVERTED_TO_STRAY, SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                return true;
            }
        } catch (Exception e) { Noellesroles.LOGGER.error("Failed to create body: ", e); }
        return false;
    }
    @Override public void serverTick() {
        var gwc = SREGameWorldComponent.KEY.get(player.level());
        if (!gwc.isRunning() || !gwc.isRole(player, ModRoles.MORTICIAN_BODYMAKER)
                || !GameUtils.isPlayerAliveAndSurvival(player) || PelicanManager.isStashed(player)) {
            dropDraggedBody(true);
            return;
        }
        if (player.hasEffect(ModEffects.SAFE_TIME)) { return; }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 60 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.bodyCreationCooldown > 0) {
            this.bodyCreationCooldown--;
            if (this.bodyCreationCooldown % 60 == 0 || this.bodyCreationCooldown == 0) { this.sync(); }
        }
        if (this.draggedBody != null && this.draggedBody.isAlive()) {
            Vec3 playerPos = player.position();
            this.draggedBody.setPos(playerPos.x, playerPos.y + 2.1, playerPos.z);
            this.draggedBody.setYRot(player.getYRot());
            this.draggedBody.setYHeadRot(player.getYRot());
            this.draggedBody.yBodyRot = player.getYRot();
            SREGameWorldComponent forensicGw = SREGameWorldComponent.KEY.get(player.level());
            if (forensicGw != null && this.draggedBody.getPlayerUuid() != null) {
                forensicGw.markCorpseDragged(this.draggedBody.getPlayerUuid());
            }
        } else if (this.draggedBody != null) {
            this.draggedBody = null;
            this.draggedBodyUuid = null;
            this.cooldown = DRAG_COOLDOWN;
            this.sync();
        }
    }
    @Override public void clientTick() {
        if (player.hasEffect(ModEffects.SAFE_TIME)) { return; }
        if (this.cooldown > 0) { this.cooldown--; }
        if (this.bodyCreationCooldown > 0) { this.bodyCreationCooldown--; }
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(this.player);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        tag.putInt("Cooldown", this.cooldown);
        tag.putInt("BodyCreationCooldown", this.bodyCreationCooldown);
        tag.putInt("CurrentMode", this.currentMode);
        if (this.draggedBodyUuid != null) { tag.putUUID("DraggedBodyUuid", this.draggedBodyUuid); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        this.cooldown = tag.getInt("Cooldown");
        this.bodyCreationCooldown = tag.getInt("BodyCreationCooldown");
        this.currentMode = tag.getInt("CurrentMode");
        if (tag.contains("DraggedBodyUuid")) {
            this.draggedBodyUuid = tag.getUUID("DraggedBodyUuid");
            if (player.level() != null) {
                List<PlayerBodyEntity> bodies = player.level().getEntitiesOfClass(PlayerBodyEntity.class,
                        new AABB(player.getX() - 5, player.getY() - 5, player.getZ() - 5,
                                player.getX() + 5, player.getY() + 5, player.getZ() + 5));
                for (PlayerBodyEntity body : bodies) {
                    if (org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(body)) { continue; }
                    if (body.getUUID().equals(this.draggedBodyUuid)) {
                        this.draggedBody = body;
                        break;
                    }
                }
            }
        } else {
            this.draggedBodyUuid = null;
            this.draggedBody = null;
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
