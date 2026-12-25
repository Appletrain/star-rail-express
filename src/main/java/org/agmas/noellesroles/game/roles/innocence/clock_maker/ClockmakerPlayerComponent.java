// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.clock_maker;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class ClockmakerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ClockmakerPlayerComponent> KEY = ModComponents.CLOCKMAKER;
    public static final int SKILL_COST = 125;
    public static final int TIME_REDUCTION_TICKS = 900;
    public static final int WORLD_TIME_BOOST_TICKS = 2000;
    public static final int MIN_GAME_TIME_TICKS = 1800;
    private static final int SKILL_LOCK_TICKS = 20;
    private final Player player;
    public boolean isUsingSkill = false;
    private int skillLockTicks = 0;
    public ClockmakerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.isUsingSkill = false;
        this.skillLockTicks = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean useSkill() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable) { return false; }
        if (!gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.CLOCKMAKER)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (isUsingSkill) {
            player.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.already_using").withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
        long currentTime = gameTime.getTime();
        if (currentTime <= MIN_GAME_TIME_TICKS) {
            player.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.min_time_reached").withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < SKILL_COST) {
            player.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.insufficient_funds", SKILL_COST).withStyle(ChatFormatting.RED), true);
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        shopComponent.mutateBalance(-SKILL_COST, LedgerCategory.ROLE_SKILL_COST,
                org.agmas.noellesroles.Noellesroles.id("skill"), null);
        executeTimeReduction();
        this.isUsingSkill = true;
        this.skillLockTicks = SKILL_LOCK_TICKS;
        this.sync();
        return true;
    }
    private void executeTimeReduction() {
        Level level = player.level();
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(level);
        long currentTime = gameTime.getTime();
        long newTime = Math.max(MIN_GAME_TIME_TICKS, currentTime - TIME_REDUCTION_TICKS);
        int actualReducedTicks = (int) Math.max(0L, currentTime - newTime);
        gameTime.setTime((int) newTime);
        if (level instanceof ServerLevel serverLevel) {
            long currentDayTime = serverLevel.getDayTime();
            serverLevel.setDayTime(currentDayTime + WORLD_TIME_BOOST_TICKS);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.0F, 1.5F);
        if (player instanceof ServerPlayer serverPlayer) {
            long reducedSeconds = actualReducedTicks / 20;
            long newTimeSeconds = newTime / 20;
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.time_reduced",
                            reducedSeconds, newTimeSeconds / 60, newTimeSeconds % 60)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        }
        this.sync();
    }
    public long getCurrentGameTimeSeconds() {
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
        return gameTime.getTime() / 20;
    }
    public boolean canUseSkill() {
        if (isUsingSkill) { return false; }
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
        if (gameTime.getTime() <= MIN_GAME_TIME_TICKS) { return false; }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        return shopComponent.balance >= SKILL_COST;
    }
    public void sync() { ModComponents.CLOCKMAKER.sync(this.player); }
    @Override public void serverTick() {
        if (this.skillLockTicks > 0) {
            this.skillLockTicks--;
            if (this.skillLockTicks == 0) {
                this.isUsingSkill = false;
                this.sync();
            }
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.CLOCKMAKER)) {
            if (this.isUsingSkill || this.skillLockTicks > 0) {
                this.isUsingSkill = false;
                this.skillLockTicks = 0;
                this.sync();
            }
            return;
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isUsingSkill", this.isUsingSkill);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isUsingSkill = tag.contains("isUsingSkill") && tag.getBoolean("isUsingSkill");
        if (!this.isUsingSkill) { this.skillLockTicks = 0; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("skillLockTicks", this.skillLockTicks);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.skillLockTicks = Math.max(0, tag.getInt("skillLockTicks"));
    }
}
