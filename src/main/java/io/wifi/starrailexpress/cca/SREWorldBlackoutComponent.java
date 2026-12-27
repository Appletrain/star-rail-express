// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.api.RoundRules;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMProperties;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import java.util.ArrayList;
import java.util.List;
public class SREWorldBlackoutComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final ComponentKey<SREWorldBlackoutComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("blackout"),
            SREWorldBlackoutComponent.class);
    private final Level world;
    public final List<BlackoutDetails> blackouts = new ArrayList<>();
    public int blackOutRemainingTicks = 0;
    private int blackoutEffectRemainingTicks = 0;
    public SREWorldBlackoutComponent(Level world) { this.world = world; }
    public int getBlackoutEffectRemainingTicks() { return this.blackoutEffectRemainingTicks; }
    static int stepBlackoutEffectRemaining(int currentEffectTicks, int remainingBlackoutTicks, boolean hasActiveBlackouts) {
        return BlackoutEffectCountdown.stepRemaining(currentEffectTicks, remainingBlackoutTicks, hasActiveBlackouts);
    }
    public void reset() {
        for (BlackoutDetails detail : this.blackouts)
            detail.end(this.world);
        this.blackouts.clear();
        this.blackOutRemainingTicks = 0;
        this.blackoutEffectRemainingTicks = 0;
        maintainExemptBlackoutEffects(false);
        sync();
    }
    @Override public void serverTick() {
        if (!world.isClientSide) {
            if (world.getServer().tickRateManager().isFrozen()) { return; }
        }
        boolean wasActive = this.blackOutRemainingTicks > 0;
        this.blackOutRemainingTicks = 0;
        if (!this.blackouts.isEmpty()) {
            for (int i = 0; i < this.blackouts.size(); i++) {
                BlackoutDetails detail = this.blackouts.get(i);
                detail.tick(this.world);
                if (detail.time <= 0) {
                    detail.end(this.world);
                    this.blackouts.remove(i);
                    i--;
                } else { this.blackOutRemainingTicks = Math.max(this.blackOutRemainingTicks, detail.time); }
            }
            if (this.blackouts.isEmpty()) {
                this.blackOutRemainingTicks = 0;
                this.blackoutEffectRemainingTicks = 0;
                maintainExemptBlackoutEffects(false);
                sync();
            } else {
                this.blackoutEffectRemainingTicks = stepBlackoutEffectRemaining(
                        this.blackoutEffectRemainingTicks, this.blackOutRemainingTicks, true);
                maintainExemptBlackoutEffects(true);
            }
        } else {
            this.blackoutEffectRemainingTicks = 0;
            if (wasActive) {
                maintainExemptBlackoutEffects(false);
            }
        }
    }
    public boolean isBlackoutActive() { return this.blackOutRemainingTicks > 0; }
    public boolean triggerBlackout() { return triggerBlackout(true); }
    public boolean triggerBlackout(BlockPos center, int distance, boolean haveSound, int duration) {
        for (var pos : GameUtils.resetPoints) {
            if (pos.distSqr(center) > distance * distance)
                continue;
            BlockState state = this.world.getBlockState(pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE))
                continue;
            int maxFloatRange = (int) ((float) duration * GameConstants.getBlackoutRandomRangePercent());
            maxFloatRange = Math.max(1, maxFloatRange);
            int randomInt = this.world.random.nextInt(0, maxFloatRange);
            randomInt = Math.min(duration, randomInt);
            BlackoutDetails detail = new BlackoutDetails(pos, duration - randomInt, state.getValue(BlockStateProperties.LIT));
            detail.init(this.world);
            this.blackouts.add(detail);
            this.blackOutRemainingTicks = Math.max(this.blackOutRemainingTicks, detail.time);
        }
        if (haveSound)
            playBlackoutSound();
        if (isBlackoutActive()) {
            maintainExemptBlackoutEffects(true);
        }
        sync();
        return true;
    }
    public boolean triggerBlackout(boolean haveSound, int duration) {
        for (var pos : GameUtils.resetPoints) {
            BlockState state = this.world.getBlockState(pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE))
                continue;
            int maxFloatRange = (int) ((float) duration * GameConstants.getBlackoutRandomRangePercent());
            maxFloatRange = Math.max(1, maxFloatRange);
            int randomInt = this.world.random.nextInt(0, maxFloatRange);
            randomInt = Math.min(duration, randomInt);
            BlackoutDetails detail = new BlackoutDetails(pos, duration - randomInt, state.getValue(BlockStateProperties.LIT));
            detail.init(this.world);
            this.blackouts.add(detail);
            this.blackOutRemainingTicks = Math.max(this.blackOutRemainingTicks, detail.time);
        }
        if (haveSound)
            playBlackoutSound();
        if (isBlackoutActive()) {
            maintainExemptBlackoutEffects(true);
        }
        sync();
        return true;
    }
    public void sync() { KEY.sync(this.world); }
    public static boolean isIndependentNeutralWithKillerInstinct(@Nullable SRERole role) {
        return role != null
                && !role.isInnocent()
                && !role.canUseKiller()
                && !role.isNeutralForKiller()
                && !role.isNeutralForInnocent()
                && role.canUseInstinct();
    }
    public static boolean isBlackoutExemptRole(@Nullable SRERole role, @Nullable Player player) {
        return role != null && (role.canUseKiller()
                || role.isNeutralForKiller()
                || role.canIgnoreBlackout(player)
                || isIndependentNeutralWithKillerInstinct(role));
    }
    private static void cleanseBlackoutDebuffs(ServerPlayer player) {
        if (player.hasEffect(MobEffects.DARKNESS)) {
            player.removeEffect(MobEffects.DARKNESS);
        }
        if (player.hasEffect(MobEffects.BLINDNESS)) {
            player.removeEffect(MobEffects.BLINDNESS);
        }
    }
    private void maintainExemptBlackoutEffects(boolean blackoutActive) {
        if (!(this.world instanceof ServerLevel serverWorld)) {
            return;
        }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(serverWorld);
        for (ServerPlayer player : serverWorld.players()) {
            if (!blackoutActive) {
                MagicianPlayerComponent.syncBlackoutEffects(player, false);
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                MagicianPlayerComponent.syncBlackoutEffects(player, false);
                continue;
            }
            SRERole role = gw.getRole(player);
            if (role == null) {
                continue;
            }
            if (ModRoles.MAGICIAN_ID.equals(role.identifier())) {
                MagicianPlayerComponent.syncBlackoutEffects(player, true);
            } else if (isIndependentNeutralWithKillerInstinct(role)) {
                cleanseBlackoutDebuffs(player);
            }
        }
    }
    public boolean shouldAffectPlayer(ServerPlayer player) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        final var role = SREGameWorldComponent.KEY.get(this.world).getRole(player);
        return role != null && !isBlackoutExemptRole(role, player);
    }
    private static boolean applyAtLeastDuration(ServerPlayer player, Holder<MobEffect> effect, int durationTicks) {
        if (durationTicks <= 0) {
            return false;
        }
        MobEffectInstance existing = player.getEffect(effect);
        if (existing != null && (existing.isInfiniteDuration() || existing.getDuration() >= durationTicks)) {
            return false;
        }
        return player.addEffect(new MobEffectInstance(effect, durationTicks, 0, false, false, false));
    }
    private static void sendBlackoutSound(ServerPlayer player) {
        player.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.AMBIENT_BLACKOUT), SoundSource.PLAYERS,
                player.getX(), player.getY(), player.getZ(), 100f, 1f, player.getRandom().nextLong()));
    }
    public boolean applyActiveBlackoutToPlayer(ServerPlayer player, boolean playSoundIfApplied) {
        if (this.world.isClientSide() || !isBlackoutActive() || player == null) {
            return false;
        }
        int remainingEffectTicks = this.blackoutEffectRemainingTicks;
        if (remainingEffectTicks <= 0 || !shouldAffectPlayer(player)) {
            return false;
        }
        boolean hadBlindness = player.hasEffect(MobEffects.BLINDNESS);
        boolean hadDarkness = player.hasEffect(MobEffects.DARKNESS);
        boolean appliedBlindness = applyAtLeastDuration(player, MobEffects.BLINDNESS, remainingEffectTicks);
        boolean appliedDarkness = applyAtLeastDuration(player, MobEffects.DARKNESS, remainingEffectTicks);
        boolean applied = appliedBlindness || appliedDarkness;
        if (playSoundIfApplied && applied && (!hadBlindness || !hadDarkness)) {
            sendBlackoutSound(player);
        }
        return applied;
    }
    public void playBlackoutSound() {
        int effectTicks = RoundRules.active().blackoutEffect(blackOutRemainingTicks, 200);
        if (effectTicks > 0 && blackOutRemainingTicks > 0) {
            this.blackoutEffectRemainingTicks = Math.max(this.blackoutEffectRemainingTicks, effectTicks);
        }
        if (this.world instanceof ServerLevel serverWorld) {
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(serverWorld);
            for (ServerPlayer player : serverWorld.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                    continue;
                }
                if (TarotAssemblyManager.isInTarotMeeting(player)) {
                    continue;
                }
                SRERole role = gw.getRole(player);
                if (shouldAffectPlayer(player)) {
                    applyAtLeastDuration(player, MobEffects.BLINDNESS, effectTicks);
                    applyAtLeastDuration(player, MobEffects.DARKNESS, effectTicks);
                } else if (role != null) {
                    if (ModRoles.MAGICIAN_ID.equals(role.identifier())) {
                        MagicianPlayerComponent.syncBlackoutEffects(player, true);
                    } else if (isIndependentNeutralWithKillerInstinct(role)) {
                        cleanseBlackoutDebuffs(player);
                    }
                }
                sendBlackoutSound(player);
            }
        }
    }
    public static int getMaxDuration(Level world) {
        int duration = (int) (GameConstants.getBlackoutMaxDuration());
        return duration;
    }
    public boolean triggerBlackout(boolean haveSound) {
        if (this.blackOutRemainingTicks > 0)
            return false;
        int duration = getMaxDuration(world);
        return triggerBlackout(haveSound, duration);
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (BlackoutDetails detail : this.blackouts)
            list.add(detail.writeToNbt());
        tag.put("blackouts", list);
        if (this.blackoutEffectRemainingTicks > 0) {
            tag.putInt("effectRemainingTicks", this.blackoutEffectRemainingTicks);
        }
    }
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("bt", blackOutRemainingTicks);
    }
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.contains("bt")) {
            blackOutRemainingTicks = tag.getInt("bt");
        } else { blackOutRemainingTicks = 0; }
    }
    public void writeToSyncNbtWithPlayer(CompoundTag tag, HolderLookup.Provider registryLookup, ServerPlayer recipient) {
        writeToSyncNbt(tag, registryLookup);
    }
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToSyncNbtWithPlayer(tag, buf.registryAccess(), recipient);
        buf.writeNbt(tag);
    }
    @Override
    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) { this.readFromSyncNbt(tag, buf.registryAccess()); }
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.blackouts.clear();
        for (Tag element : tag.getList("blackouts", 10)) {
            BlackoutDetails detail = new BlackoutDetails((CompoundTag) element);
            detail.init(this.world);
            this.blackouts.add(detail);
        }
        this.blackoutEffectRemainingTicks = tag.contains("effectRemainingTicks")
                ? Math.max(0, tag.getInt("effectRemainingTicks"))
                : 0;
    }
    public static class BlackoutDetails {
        private final BlockPos pos;
        private final boolean original;
        private int time;
        public BlackoutDetails(BlockPos pos, int time, boolean original) {
            this.pos = pos;
            this.time = time;
            this.original = original;
        }
        public BlackoutDetails(@NotNull CompoundTag tag) {
            this.pos = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
            this.time = tag.getInt("time");
            this.original = tag.getBoolean("original");
        }
        public void init(@NotNull Level world) {
            BlockState state = world.getBlockState(this.pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE))
                return;
            world.setBlockAndUpdate(this.pos,
                    state.setValue(BlockStateProperties.LIT, false).setValue(TMMProperties.ACTIVE, false));
            world.playSound(null, this.pos, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.5f, 1f);
        }
        public void end(@NotNull Level world) {
            BlockState state = world.getBlockState(this.pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE))
                return;
            world.setBlockAndUpdate(this.pos,
                    state.setValue(BlockStateProperties.LIT, this.original).setValue(TMMProperties.ACTIVE, true));
            world.playSound(null, this.pos, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.5f, 0.5f);
        }
        public void tick(Level world) {
            if (this.time > 0)
                this.time--;
            if (this.time > 4)
                return;
            BlockState state = world.getBlockState(this.pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE))
                return;
            switch (this.time) {
                case 0 -> this.end(world);
                case 1, 3 -> {
                    world.setBlockAndUpdate(this.pos, state.setValue(BlockStateProperties.LIT, false));
                    world.playSound(null, this.pos, TMMSounds.BLOCK_BUTTON_TOGGLE_NO_POWER, SoundSource.BLOCKS, 0.1f, 1f);
                }
                case 2, 5 -> {
                    world.setBlockAndUpdate(this.pos, state.setValue(BlockStateProperties.LIT, true));
                    world.playSound(null, this.pos, TMMSounds.BLOCK_BUTTON_TOGGLE_NO_POWER, SoundSource.BLOCKS, 0.1f, 1f);
                }
            }
        }
        public CompoundTag writeToNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("x", this.pos.getX());
            tag.putInt("y", this.pos.getY());
            tag.putInt("z", this.pos.getZ());
            tag.putInt("time", this.time);
            tag.putBoolean("original", this.original);
            return tag;
        }
    }
    public static SREWorldBlackoutComponent getInstance(Player player) { return KEY.get(player.level()); }
    public static SREWorldBlackoutComponent getInstance(Level level) { return KEY.get(level); }

    /** Extend every active blackout and expose the updated time before the next sync tick. */
    public int extendActive(int ticks) {
        if (ticks <= 0 || world.isClientSide()) return 0;
        int count = 0;
        for (var details : blackouts) {
            if (details.time <= 0) continue;
            details.time = (int) Math.min(Integer.MAX_VALUE, (long) details.time + ticks);
            blackOutRemainingTicks = Math.max(blackOutRemainingTicks, details.time);
            count++;
        }
        blackoutEffectRemainingTicks = BlackoutEffectCountdown.extendRemaining(
                blackoutEffectRemainingTicks, blackOutRemainingTicks, ticks, count);
        return count;
    }

    public int longestRemaining() {
        int remaining = 0;
        for (var details : blackouts) remaining = Math.max(remaining, details.time);
        return remaining;
    }
}
