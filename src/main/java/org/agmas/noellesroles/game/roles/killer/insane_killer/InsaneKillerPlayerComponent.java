// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.insane_killer;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.packet.ToggleInsaneSkillC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public class InsaneKillerPlayerComponent
        implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<InsaneKillerPlayerComponent> KEY = ModComponents.INSANE_KILLER;
    public static boolean skipPD = false;
    private final Player player;
    public boolean isActive = false;
    public int deathState = 0;
    public int cooldown = 200;
    public static Map<UUID, PlayerBodyEntity> playerBodyEntities = new HashMap<>();
    public static Map<UUID, Boolean> isPlayerBodyEntity = new HashMap<>();
    public InsaneKillerPlayerComponent(Player player) {
        this.player = player;
        this.isActive = false;
    }
    public void nearDeathTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        List<PlayerBodyEntity> bodies = player.level().getEntitiesOfClass(
                PlayerBodyEntity.class, player.getBoundingBox().inflate(2.0D));
        if (bodies.isEmpty()) {
            return;
        }
        UUID selfUuid = player.getUUID();
        boolean canRevive = false;
        for (int i = 0, n = bodies.size(); i < n; i++) {
            PlayerBodyEntity b = bodies.get(i);
            UUID ownerUuid = b.getPlayerUuid();
            if (ownerUuid != null && !ownerUuid.equals(selfUuid) && b.distanceToSqr(player) <= 1.0D
                    && !PlayerBodyEntityComponent.KEY.get(b).isFakeBody) {
                canRevive = true;
                break;
            }
        }
        if (canRevive) {
            if (this.getDeathState() > 0) { this.revive(); }
        }
    }
    public static void registerEvent() {
        AfterShieldAllowPlayerDeath.EVENT.register(((playerEntity, identifier) -> {
            if (playerEntity == null || playerEntity.level().isClientSide())
                return true;
            var gameWorldComponent = SREGameWorldComponent.KEY.get(playerEntity.level());
            if (gameWorldComponent != null && gameWorldComponent.isRunning()
                    && gameWorldComponent.isRole(playerEntity, ModRoles.INSANE_KILLER)) {
                if (!gameWorldComponent.isSkillAvailable) { return true; }
                InsaneKillerPlayerComponent insaneKillerPlayerComponent = InsaneKillerPlayerComponent.KEY.get(playerEntity);
                if (insaneKillerPlayerComponent.getDeathState() == 0) {
                    insaneKillerPlayerComponent.deathState = 20 * 60;
                    insaneKillerPlayerComponent.isActive = true;
                    CollisionRuntimeCache.invalidateEntity(playerEntity);
                    if (playerEntity instanceof ServerPlayer sp) {
                        ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(true));
                    }
                    insaneKillerPlayerComponent.sync();
                    playerEntity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 99999, 3,false,false,false));
                    playerEntity.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 99999, 4,false,false));
                    playerEntity.stopRiding();
                    return false;
                }
            }
            return true;
        }));
    }
    @Override public Player getPlayer() { return player; }
    public void revive() {
        this.deathState = -1;
        this.isActive = false;
        CollisionRuntimeCache.invalidateEntity(this.player);
        if (player instanceof ServerPlayer sp) { ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(false)); }
        if (player instanceof ServerPlayer serverPlayer) {
            SRE.REPLAY_MANAGER.recordPlayerRevival(serverPlayer.getUUID(), ModRoles.INSANE_KILLER);
            serverPlayer.sendSystemMessage(
                    Component.translatable("message.insane_killer.revive").withStyle(ChatFormatting.GOLD), true);
            serverPlayer.sendSystemMessage(
                    Component.translatable("message.insane_killer.revive").withStyle(ChatFormatting.GOLD), false);
            serverPlayer.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.0f);
            serverPlayer.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        SREPlayerShopComponent.KEY.get(player).award(100, LedgerCategory.MODIFIER_EFFECT);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.DARKNESS);
        sync();
    }
    @Override public void init() {
        boolean wasActive = this.isActive;
        boolean wasNearDeath = this.deathState > 0;
        boolean needSync = this.isActive || this.cooldown != 200 || this.deathState != 0;
        isActive = false;
        cooldown = 200;
        deathState = 0;
        if (wasActive || wasNearDeath) {
            CollisionRuntimeCache.invalidateEntity(this.player);
            if (!player.level().isClientSide()) {
                player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                player.removeEffect(MobEffects.DARKNESS);
                if (player instanceof ServerPlayer sp && sp.connection != null) {
                    ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(false));
                }
            }
        }
        if (needSync)
            this.sync();
    }
    public boolean isUsedDeathAbility() { return deathState != 0; }
    public int getDeathState() { return deathState; }
    public boolean inNearDeath() { return deathState > 0; }
    @Override public void clear() { this.init(); }
    public void toggleAbility() { tryToggleAbility(); }
    public boolean tryToggleAbility() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.INSANE_KILLER))
            return false;
        if (inNearDeath())
            return false;
        if (isActive) {
            isActive = false;
            CollisionRuntimeCache.invalidateEntity(this.player);
            if (player instanceof ServerPlayer sp) {
                ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(false));
            }
            cooldown = 45 * 20;
            player.displayClientMessage(Component.translatable("message.noellesroles.insane_killer.ability_deactivated")
                    .withStyle(ChatFormatting.RED), true);
        } else {
            isActive = true;
            CollisionRuntimeCache.invalidateEntity(this.player);
            if (player instanceof ServerPlayer sp) {
                ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(true));
            }
            player.displayClientMessage(Component.translatable("message.noellesroles.insane_killer.ability_activated")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        sync();
        return true;
    }
    public void sync() { KEY.sync(this.player); }
    private void syncOwnerOnly() {
        if (player instanceof ServerPlayer sp) {
            KEY.syncWith(sp, sp.asComponentProvider());
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer p) {
        if (p == this.player || RoleBehaviorEvents.KEEP_FAKE_BODY.invoker().matches(player))
            return true;
        return SREGameWorldComponent.KEY.get(player.level()).isRole(this.player, ModRoles.INSANE_KILLER);
    }
    @Override public void serverTick() {
        if (RoleBehaviorEvents.KEEP_FAKE_BODY.invoker().matches(player)
                && SREGameWorldComponent.KEY.get(player.level()).isRunning()
                && GameUtils.isPlayerAliveAndSurvival(player)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(player, ModRoles.INSANE_KILLER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isActive || this.deathState > 0) {
                boolean wasActive = this.isActive;
                this.isActive = false;
                this.deathState = 0;
                if (wasActive) {
                    CollisionRuntimeCache.invalidateEntity(this.player);
                }
                player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                player.removeEffect(MobEffects.DARKNESS);
                if (player instanceof ServerPlayer sp && sp.connection != null) {
                    ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(false));
                }
                sync();
            }
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            if (cooldown % 200 == 0)
                syncOwnerOnly();
        }
        if (deathState > 0) {
            nearDeathTick();
            if (deathState > 0) {
                deathState--;
                if (deathState <= 1) {
                    this.deathState = -1;
                    this.isActive = false;
                    CollisionRuntimeCache.invalidateEntity(this.player);
                    if (player instanceof ServerPlayer sp) {
                        ServerPlayNetworking.send(sp, new ToggleInsaneSkillC2SPacket(false));
                    }
                    player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    player.removeEffect(MobEffects.DARKNESS);
                    sync();
                    GameUtils.killPlayer(player, true, null, Noellesroles.id("insane_killer_death"));
                } else if (deathState % 200 == 0) {
                    syncOwnerOnly();
                }
            }
        }
    }
    @Override
    public void writeToSyncNbtWithPlayer(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup, ServerPlayer recipient) {
        tag.putBoolean("isActive", isActive);
        if (recipient == this.player) {
            tag.putInt("cooldown", cooldown);
            tag.putInt("death_state", deathState);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isActive", isActive);
        tag.putInt("cooldown", cooldown);
        tag.putInt("death_state", deathState);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        boolean prevActive = isActive;
        isActive = tag.contains("isActive") && tag.getBoolean("isActive");
        if (prevActive != isActive) {
            CollisionRuntimeCache.invalidateEntity(this.player);
        }
        if (tag.contains("cooldown")) {
            cooldown = tag.getInt("cooldown");
        }
        if (tag.contains("death_state")) {
            deathState = tag.getInt("death_state");
        }
    }
    @Override public void clientTick() {
        if (cooldown > 1) { cooldown--; }
        if (deathState > 0) { deathState--; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
