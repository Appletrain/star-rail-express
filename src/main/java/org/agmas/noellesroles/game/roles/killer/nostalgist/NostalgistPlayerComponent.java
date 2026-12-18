// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.nostalgist;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class NostalgistPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<NostalgistPlayerComponent> KEY = ModComponents.NOSTALGIST;
    private final Player player;
    public boolean inBackWorld = false;
    public boolean converted = false;
    public int aliveKillerCount = 0;
    private int backWorldIncomeTimer = 0;
    private int collapseWindup = 0;
    public NostalgistPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return this.player == target; }
    public void sync() { KEY.sync(this.player); }
    @Override public void init() {
        this.inBackWorld = true;
        this.converted = false;
        this.aliveKillerCount = 0;
        this.backWorldIncomeTimer = 0;
        this.collapseWindup = 0;
        sync();
    }
    @Override public void clear() {
        this.inBackWorld = false;
        this.converted = false;
        this.aliveKillerCount = 0;
        this.backWorldIncomeTimer = 0;
        this.collapseWindup = 0;
        removeBackWorldEffects();
        sync();
    }
    public boolean isActiveBackWorld() {
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
        if (gwc == null || !gwc.isRunning() || !gwc.isRole(player, ModRoles.NOSTALGIST)) { return false; }
        return inBackWorld && !converted && GameUtils.isPlayerAliveAndSurvival(player);
    }
    public void resetBackWorldOnExit() {
        boolean changed = this.inBackWorld || this.collapseWindup != 0 || this.backWorldIncomeTimer != 0;
        this.inBackWorld = false;
        this.backWorldIncomeTimer = 0;
        this.collapseWindup = 0;
        removeBackWorldEffects();
        if (changed) { sync(); }
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
        if (gwc == null || !gwc.isRunning() || !gwc.isRole(player, ModRoles.NOSTALGIST)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            resetBackWorldOnExit();
            return;
        }
        if (converted) { return; }
        ServerLevel level = serverPlayer.serverLevel();
        int alive = 0;
        for (UUID uuid : gwc.getAllKillerPlayers()) {
            Player killer = level.getPlayerByUUID(uuid);
            if (killer != null && GameUtils.isPlayerAliveAndSurvival(killer)) { alive++; }
        }
        if (alive != aliveKillerCount) {
            aliveKillerCount = alive;
            sync();
        }
        if (alive <= 1) {
            collapseBackWorld(serverPlayer);
            return;
        }
        if (!inBackWorld) {
            inBackWorld = true;
            sync();
        }
        applyBackWorldEffects();
        if (collapseWindup > 0) {
            spawnWindupParticles(serverPlayer);
            if (--collapseWindup <= 0) {
                collapseBackWorld(serverPlayer);
                return;
            }
        }
        int interval = Math.max(20, GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().nostalgistBackWorldIncomeInterval));
        if (++backWorldIncomeTimer >= interval) {
            backWorldIncomeTimer = 0;
            int amount = NoellesRolesConfig.HANDLER.instance().nostalgistBackWorldIncomeAmount;
            if (amount > 0) {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                shop.award(amount, LedgerCategory.MODIFIER_EFFECT);
                shop.sync();
            }
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.nostalgist.income", amount)
                            .withStyle(ChatFormatting.GOLD), true);
        }
    }
    public void tryManualCollapse(ServerPlayer serverPlayer) {
        beginManualCollapse(serverPlayer);
    }
    public boolean beginManualCollapse(ServerPlayer serverPlayer) {
        if (!isActiveBackWorld() || collapseWindup > 0) return false;
        startCollapseWindup(serverPlayer);
        return true;
    }
    private void startCollapseWindup(ServerPlayer serverPlayer) {
        collapseWindup = Math.max(1, NoellesRolesConfig.HANDLER.instance().nostalgistCollapseWindupTicks);
        ServerLevel level = serverPlayer.serverLevel();
        level.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.8f, 0.6f);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.nostalgist.collapsing")
                        .withStyle(ChatFormatting.GRAY), true);
    }
    private void spawnWindupParticles(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, serverPlayer.getX(), serverPlayer.getY() + 1.0, serverPlayer.getZ(),
                6, 0.4, 0.7, 0.4, 0.03);
    }
    private void collapseBackWorld(ServerPlayer serverPlayer) {
        converted = true;
        inBackWorld = false;
        backWorldIncomeTimer = 0;
        collapseWindup = 0;
        removeBackWorldEffects();
        ServerLevel level = serverPlayer.serverLevel();
        level.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.7f, 1.0f);
        level.sendParticles(ParticleTypes.PORTAL, serverPlayer.getX(), serverPlayer.getY() + 1.0, serverPlayer.getZ(),
                40, 0.5, 1.0, 0.5, 0.4);
        int reward = NoellesRolesConfig.HANDLER.instance().nostalgistCollapseReward;
        if (reward > 0) {
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            shop.award(reward, LedgerCategory.MODIFIER_EFFECT);
            shop.sync();
        }
        sync();
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.nostalgist.collapse", reward)
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        RoleUtils.changeRole(player, TMMRoles.KILLER);
    }
    private void applyBackWorldEffects() {
        MobEffectInstance marker = player.getEffect(ModEffects.NOSTALGIST_BACKWORLD);
        if (marker != null && marker.getDuration() > 40) { return; }
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.NOSTALGIST_BACKWORLD, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.FOOTSTEP_VANISH, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.BACKWORLD_OUTLINE, 60, 0, true, false, false));
    }
    private void removeBackWorldEffects() {
        if (player.hasEffect(MobEffects.INVISIBILITY)) { player.removeEffect(MobEffects.INVISIBILITY); }
        if (player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)) { player.removeEffect(ModEffects.NOSTALGIST_BACKWORLD); }
        if (player.hasEffect(ModEffects.USED_BANED)) { player.removeEffect(ModEffects.USED_BANED); }
        if (player.hasEffect(ModEffects.CHAT_BAN)) { player.removeEffect(ModEffects.CHAT_BAN); }
        if (player.hasEffect(ModEffects.VOICE_SILENCE)) { player.removeEffect(ModEffects.VOICE_SILENCE); }
        if (player.hasEffect(ModEffects.FOOTSTEP_VANISH)) { player.removeEffect(ModEffects.FOOTSTEP_VANISH); }
        if (player.hasEffect(ModEffects.BACKWORLD_OUTLINE)) { player.removeEffect(ModEffects.BACKWORLD_OUTLINE); }
        if (player.hasEffect(ModEffects.NO_COLLIDE)) { player.removeEffect(ModEffects.NO_COLLIDE); }
    }
    private static boolean eventsRegistered = false;
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            NostalgistPlayerComponent victimComp = KEY.getNullable(victim);
            if (victimComp != null && victimComp.isActiveBackWorld()
                    && !GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) { return false; }
            if (killer != null) {
                NostalgistPlayerComponent killerComp = KEY.getNullable(killer);
                if (killerComp != null && killerComp.isActiveBackWorld()) { return false; }
            }
            return true;
        });
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            NostalgistPlayerComponent victimComp = KEY.getNullable(victim);
            if (victimComp != null && victimComp.isActiveBackWorld()
                    && !GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) { return false; }
            return true;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            NostalgistPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null) { comp.resetBackWorldOnExit(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.NOSTALGIST)) {
                NostalgistPlayerComponent comp = KEY.getNullable(player);
                if (comp != null) { comp.resetBackWorldOnExit(); }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            NostalgistPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null) { comp.resetBackWorldOnExit(); }
        });
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("inBackWorld", inBackWorld);
        tag.putBoolean("converted", converted);
        tag.putInt("aliveKillerCount", aliveKillerCount);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        inBackWorld = tag.getBoolean("inBackWorld");
        converted = tag.getBoolean("converted");
        aliveKillerCount = tag.getInt("aliveKillerCount");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
