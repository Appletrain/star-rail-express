// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.musician_phantom;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
public class PhantomMusicianPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PhantomMusicianPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "phantom_musician"), PhantomMusicianPlayerComponent.class, PhantomMusicianPlayerComponent::new);
    private final Player player;
    public int passiveIncomeTimer = 0;
    public static final int PASSIVE_INCOME_INTERVAL = 30 * 20;
    public int teleportCooldown = 0;
    public static final int TELEPORT_COOLDOWN = 120 * 20;
    public static final int TELEPORT_COST = 100;
    public static final double TELEPORT_RANGE = 30.0;
    public int knifeSoundCooldown = 0;
    public static final int KNIFE_SOUND_COOLDOWN = 30 * 20;
    public static final int KNIFE_SOUND_COST = 50;
    public int revolverSoundCooldown = 0;
    public static final int REVOLVER_SOUND_COOLDOWN = 30 * 20;
    public static final int REVOLVER_SOUND_COST = 75;
    public int stalkerSoundCooldown = 0;
    public static final int STALKER_SOUND_COOLDOWN = 120 * 20;
    public static final int STALKER_SOUND_COST = 100;
    public int psychoSoundCooldown = 0;
    public static final int PSYCHO_SOUND_COOLDOWN = 5 * 60 * 20;
    public static final int PSYCHO_SOUND_COST = 350;
    public int psychoSoundPlayTimer = 0;
    public static final int PSYCHO_SOUND_PLAY_DURATION = 30 * 20;
    public int crowbarSoundCooldown = 0;
    public static final int CROWBAR_SOUND_COOLDOWN = 60 * 20;
    public static final int CROWBAR_SOUND_COST = 75;
    public int randomSoundCooldown = 0;
    public static final int RANDOM_SOUND_COOLDOWN = 40 * 20;
    public static final int RANDOM_SOUND_COST = 100;
    public PhantomMusicianPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.passiveIncomeTimer = 0;
        this.teleportCooldown = 0;
        this.knifeSoundCooldown = 0;
        this.revolverSoundCooldown = 0;
        this.stalkerSoundCooldown = 0;
        this.psychoSoundCooldown = 0;
        this.crowbarSoundCooldown = 0;
        this.randomSoundCooldown = 0;
        this.psychoSoundPlayTimer = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(this.player);
        }
    }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.PHANTOM_MUSICIAN)) { return; }
        // The match-wide sound must expire even if the musician is swallowed.
        if (psychoSoundPlayTimer > 0) psychoSoundPlayTimer--;
        if (!GameUtils.isPlayerAliveAndSurvival(player) || PelicanManager.isStashed(player)) { return; }
        passiveIncomeTimer++;
        if (passiveIncomeTimer >= PASSIVE_INCOME_INTERVAL) {
            passiveIncomeTimer = 0;
            SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
            shopComponent.award(50, LedgerCategory.MODIFIER_EFFECT);
            shopComponent.sync();
        }
        boolean cooldownSync = false;
        if (teleportCooldown > 0) { teleportCooldown--; if (teleportCooldown == 0 || teleportCooldown % 60 == 0) cooldownSync = true; }
        if (knifeSoundCooldown > 0) { knifeSoundCooldown--; if (knifeSoundCooldown == 0 || knifeSoundCooldown % 60 == 0) cooldownSync = true; }
        if (revolverSoundCooldown > 0) { revolverSoundCooldown--; if (revolverSoundCooldown == 0 || revolverSoundCooldown % 60 == 0) cooldownSync = true; }
        if (stalkerSoundCooldown > 0) { stalkerSoundCooldown--; if (stalkerSoundCooldown == 0 || stalkerSoundCooldown % 60 == 0) cooldownSync = true; }
        if (psychoSoundCooldown > 0) { psychoSoundCooldown--; if (psychoSoundCooldown == 0 || psychoSoundCooldown % 60 == 0) cooldownSync = true; }
        if (crowbarSoundCooldown > 0) { crowbarSoundCooldown--; if (crowbarSoundCooldown == 0 || crowbarSoundCooldown % 60 == 0) cooldownSync = true; }
        if (randomSoundCooldown > 0) { randomSoundCooldown--; if (randomSoundCooldown == 0 || randomSoundCooldown % 60 == 0) cooldownSync = true; }
        if (cooldownSync) { this.sync(); }
    }
    @Override public void clientTick() {
        if (teleportCooldown > 0)
            teleportCooldown--;
        if (knifeSoundCooldown > 0)
            knifeSoundCooldown--;
        if (revolverSoundCooldown > 0)
            revolverSoundCooldown--;
        if (stalkerSoundCooldown > 0)
            stalkerSoundCooldown--;
        if (psychoSoundPlayTimer > 0) psychoSoundPlayTimer--;
        if (psychoSoundCooldown > 0)
            psychoSoundCooldown--;
        if (crowbarSoundCooldown > 0)
            crowbarSoundCooldown--;
        if (randomSoundCooldown > 0)
            randomSoundCooldown--;
    }
    public void useTeleport() {
        tryTeleport();
    }
    public boolean tryTeleport() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.PHANTOM_MUSICIAN)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || PelicanManager.isStashed(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (teleportCooldown > 0) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.musician_phantom.teleport.cooldown",
                            (teleportCooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(serverPlayer);
        if (shop.balance < TELEPORT_COST) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.musician_phantom.teleport.no_coin")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerLevel serverLevel = serverPlayer.serverLevel();
        List<ServerPlayer> targets = new ArrayList<>();
        for (ServerPlayer p : serverLevel.players()) {
            if (p == serverPlayer)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(p) || PelicanManager.isStashed(p))
                continue;
            if (serverPlayer.distanceToSqr(p) <= TELEPORT_RANGE * TELEPORT_RANGE)
                continue;
            targets.add(p);
        }
        if (targets.isEmpty()) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.musician_phantom.teleport.no_target")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        Collections.shuffle(targets);
        ServerPlayer target = targets.get(0);
        shop.replaceBalance(shop.balance - TELEPORT_COST, LedgerCategory.MODIFIER_EFFECT);
        shop.sync();
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        double fromX = serverPlayer.getX();
        double fromY = serverPlayer.getY();
        double fromZ = serverPlayer.getZ();
        playTeleportEffects(serverLevel, fromX, fromY, fromZ);
        serverPlayer.teleportTo(serverLevel, target.getX(), target.getY(), target.getZ(),
                serverPlayer.getYRot(), serverPlayer.getXRot());
        playTeleportEffects(serverLevel, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ());
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.musician_phantom.teleport.success")
                        .withStyle(ChatFormatting.GREEN), true);
        teleportCooldown = TELEPORT_COOLDOWN;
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
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("passiveIncomeTimer", this.passiveIncomeTimer);
        tag.putInt("teleportCooldown", this.teleportCooldown);
        tag.putInt("knifeSoundCooldown", this.knifeSoundCooldown);
        tag.putInt("revolverSoundCooldown", this.revolverSoundCooldown);
        tag.putInt("stalkerSoundCooldown", this.stalkerSoundCooldown);
        tag.putInt("psychoSoundCooldown", this.psychoSoundCooldown);
        tag.putInt("psychoSoundPlayTimer", this.psychoSoundPlayTimer);
        tag.putInt("crowbarSoundCooldown", this.crowbarSoundCooldown);
        tag.putInt("randomSoundCooldown", this.randomSoundCooldown);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.passiveIncomeTimer = tag.contains("passiveIncomeTimer") ? tag.getInt("passiveIncomeTimer") : 0;
        this.teleportCooldown = tag.contains("teleportCooldown") ? tag.getInt("teleportCooldown") : 0;
        this.knifeSoundCooldown = tag.contains("knifeSoundCooldown") ? tag.getInt("knifeSoundCooldown") : 0;
        this.revolverSoundCooldown = tag.contains("revolverSoundCooldown") ? tag.getInt("revolverSoundCooldown") : 0;
        this.stalkerSoundCooldown = tag.contains("stalkerSoundCooldown") ? tag.getInt("stalkerSoundCooldown") : 0;
        this.psychoSoundCooldown = tag.contains("psychoSoundCooldown") ? tag.getInt("psychoSoundCooldown") : 0;
        this.psychoSoundPlayTimer = tag.contains("psychoSoundPlayTimer") ? tag.getInt("psychoSoundPlayTimer") : 0;
        this.crowbarSoundCooldown = tag.contains("crowbarSoundCooldown") ? tag.getInt("crowbarSoundCooldown") : 0;
        this.randomSoundCooldown = tag.contains("randomSoundCooldown") ? tag.getInt("randomSoundCooldown") : 0;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
