// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.ghost;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class GhostPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<GhostPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "ghost"), GhostPlayerComponent.class, GhostPlayerComponent::new);
    private final Player player;
    public boolean isActive = true;
    public int cooldown = 0;
    public int invisibilityTicks = 0;
    public boolean abilityUnlocked = false;
    public boolean unlockNotified = false;
    public boolean lastStandNotified = false;
    public static final int UNLOCK_REMAINING_TICKS = 180 * 20;
    public static final int LAST_STAND_TIME = 120 * 20;
    public static final int FURAN_LAST_STAND_TIME = 90 * 20;
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.isActive = true;
        this.cooldown = 0;
        this.invisibilityTicks = 0;
        this.abilityUnlocked = false;
        this.unlockNotified = false;
        this.lastStandNotified = false;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public GhostPlayerComponent(Player player) { this.player = player; }
    public void sync() { KEY.sync(this.player); }
    public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.GHOST)) {
            return;
        }
        if (invisibilityTicks > 1) { invisibilityTicks--; }
        if (cooldown > 1) { cooldown--; }
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRole(player, ModRoles.GHOST)) { return; }
        if (!gameWorld.isRunning()) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        boolean dirty = false;
        if (!abilityUnlocked) {
            SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
            if (gameTime != null) {
                long remainingTicks = gameTime.getTime();
                if (remainingTicks <= UNLOCK_REMAINING_TICKS) {
                    abilityUnlocked = true;
                    dirty = true;
                }
            }
        }
        if (abilityUnlocked && !unlockNotified) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.ghost.ability_unlocked")
                                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
                unlockNotified = true;
                dirty = true;
            }
        }
        checkLastStand(gameWorld);
        if (cooldown > 0) {
            cooldown--;
            if (cooldown == 0) { dirty = true; }
        }
        if (invisibilityTicks > 0) {
            invisibilityTicks--;
            if (invisibilityTicks == 0) { dirty = true; }
        }
        if (dirty) { sync(); }
    }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer sp)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(sp, ModRoles.GHOST)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        if (!abilityUnlocked) {
            player.displayClientMessage(Component.translatable("message.noellesroles.ghost.not_unlocked")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < 150) {
            player.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds"), true);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.level().playSound(null, serverPlayer.blockPosition(), TMMSounds.UI_SHOP_BUY_FAIL,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            return false;
        }
        shopComponent.mutateBalance(-150, LedgerCategory.ROLE_SKILL_COST,
                org.agmas.noellesroles.Noellesroles.id("skill"), null);
        invisibilityTicks = 160;
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 160, 0, false, false, true));
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.level().playSound(null, serverPlayer.blockPosition(), TMMSounds.UI_SHOP_BUY,
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        sync();
        return true;
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isActive", this.isActive);
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("invisibilityTicks", this.invisibilityTicks);
        tag.putBoolean("abilityUnlocked", this.abilityUnlocked);
        tag.putBoolean("unlockNotified", this.unlockNotified);
        tag.putBoolean("lastStandNotified", this.lastStandNotified);
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isActive = !tag.contains("isActive") || tag.getBoolean("isActive");
        this.cooldown = tag.getInt("cooldown");
        this.invisibilityTicks = tag.getInt("invisibilityTicks");
        this.abilityUnlocked = tag.getBoolean("abilityUnlocked");
        this.unlockNotified = tag.getBoolean("unlockNotified");
        this.lastStandNotified = tag.getBoolean("lastStandNotified");
    }
    public void checkLastStand(SREGameWorldComponent gameWorld) {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
        if (player.hasEffect(ModEffects.SKILL_BANED))
            return;
        if (lastStandNotified) { return; }
        int aliveCivilianCount = 0;
        boolean hasGhost = true;
        for (var p : player.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            if (gameWorld.isConverted(p.getUUID())) continue;
            var role = gameWorld.getRole(p.getUUID());
            if (role == null) { continue; }
            if (role.isInnocent() && !role.canUseKiller() && !role.isNeutrals()) { aliveCivilianCount++; }
        }
        if (aliveCivilianCount == 1 && hasGhost) {
            SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
            if (gameTime != null) {
                long currentTicks = gameTime.getTime();
                if (currentTicks > LAST_STAND_TIME) { gameTime.setTime(LAST_STAND_TIME); }
            }
            var broadcastMessage = Component.translatable("message.noellesroles.ghost.last_stand")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            serverPlayer.server.getPlayerList().getPlayers().forEach((p) -> {
                if (p.level() == serverPlayer.level()) {
                    BroadcastCommand.BroadcastMessage(p, broadcastMessage);
                }
            });
            lastStandNotified = true;
            sync();
        }
    }
    public void checkFuranLastStand(SREGameWorldComponent gameWorld) {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
        if (player.hasEffect(ModEffects.SKILL_BANED))
            return;
        if (lastStandNotified) { return; }
        int aliveCivilianCount = 0;
        int aliveKillerCount = 0;
        for (var p : player.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            if (gameWorld.isConverted(p.getUUID())) continue;
            var role = gameWorld.getRole(p.getUUID());
            if (role == null) { continue; }
            if (role.isInnocent() && !role.canUseKiller() && !role.isNeutrals()) { aliveCivilianCount++; }
            if (role.canUseKiller()) { aliveKillerCount++; }
        }
        if ((aliveCivilianCount <= 0 || aliveKillerCount <= 0) && aliveCivilianCount + aliveKillerCount > 0) {
            SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
            if (gameTime != null) {
                long currentTicks = gameTime.getTime();
                if (currentTicks > FURAN_LAST_STAND_TIME) { gameTime.setTime(FURAN_LAST_STAND_TIME); }
            }
            var broadcastMessage = Component.translatable("message.noellesroles.furandoru.last_stand")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            serverPlayer.server.getPlayerList().getPlayers().forEach((p) -> {
                if (p.level() != serverPlayer.level()) { return; }
                BroadcastCommand.BroadcastMessage(p, broadcastMessage);
                if (GameUtils.isPlayerAliveAndSurvival(p)) {
                    RoleUtils.giveOrDropItem(p, Items.WIND_CHARGE.getDefaultInstance());
                }
            });
            lastStandNotified = true;
            this.player.addEffect(new MobEffectInstance(MobEffects.GLOWING, (int) 90 * 20, 0, true, true, false
            ));
            sync();
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        writeToSyncNbt(tag, registryLookup);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        readFromSyncNbt(tag, registryLookup);
    }
}
