// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.delayer;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
public class DelayerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DelayerPlayerComponent> KEY = ModComponents.DELAYER;
    private final Player player;
    public static volatile boolean timeBoostTriggered = false;
    private static final int REWIND_DELAY_SECONDS = 15;
    private static final int DAZE_SECONDS = 1;
    private static final int PATH_SAMPLE_SECONDS = 2;
    private static final int PATH_RECORD_SECONDS = 30;
    private static final int RETURN_SEGMENT_TICKS = 6;
    private static final int DOWNED_SECONDS = 30;
    private boolean anchored = false;
    private int rewindTicksLeft = 0;
    private double anchorX, anchorY, anchorZ;
    private int anchorBalance;
    private final List<MobEffectInstance> effectSnapshot = new ArrayList<>();
    private final List<Vec3> pathPoints = new ArrayList<>();
    private int sampleTicks = 0;
    private float prevHealth = -1f;
    private boolean rewinding = false;
    private List<Vec3> returnPath = null;
    private int returnIndex = 0;
    private int segTick = 0;
    private boolean penaltyPending = false;
    private int downedTicksLeft = 0;
    public DelayerPlayerComponent(Player player) { this.player = player; }
    public static void registerEvents() {
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || killer == null || victim == killer) return;
            var world = victim.level();
            if (world == null || world.isClientSide()) return;
            var gameWorld = SREGameWorldComponent.KEY.get(world);
            if (!gameWorld.isRunning()) return;
            if (gameWorld.isRole(killer, ModRoles.DELAYER)) { SREGameTimeComponent.KEY.get(world).addTime(20 * 20); }
        });
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || killer == null || victim == killer) return true;
            if (!(victim instanceof ServerPlayer sp)) return true;
            var world = victim.level();
            if (world == null || world.isClientSide()) return true;
            var gameWorld = SREGameWorldComponent.KEY.get(world);
            if (!gameWorld.isRunning() || !gameWorld.isRole(victim, ModRoles.DELAYER)) return true;
            DelayerPlayerComponent comp = KEY.get(victim);
            if (comp == null || !comp.isAnchored()) return true;
            if (!GameUtils.isPlayerAliveAndSurvival(sp)) return true;
            comp.forceRewindByHit(sp);
            return false;
        });
    }
    @Override public Player getPlayer() { return player; }
    public boolean isAnchored() { return anchored; }
    public void forceRewindByHit(ServerPlayer sp) {
        if (!anchored || rewinding) return;
        penaltyPending = true;
        beginReturn(sp);
    }
    public void anchor() { tryAnchor(0); }
    public boolean tryBuyAnchor() { return tryAnchor(75); }
    private boolean tryAnchor(int cost) {
        if (!(player instanceof ServerPlayer sp)) { return false; }
        var gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.DELAYER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        if (anchored || rewinding || downedTicksLeft > 0) {
            return false;
        }
        var shop = SREPlayerShopComponent.KEY.get(sp);
        if (cost > 0) {
            if (shop.balance < cost) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.no_money", cost)
                        .withStyle(ChatFormatting.RED), true);
                return false;
            }
            shop.mutateBalance(-cost, LedgerCategory.ROLE_SKILL_COST,
                    org.agmas.noellesroles.Noellesroles.id("skill"), null);
        }
        this.anchorX = sp.getX();
        this.anchorY = sp.getY();
        this.anchorZ = sp.getZ();
        this.anchorBalance = shop.balance;
        this.effectSnapshot.clear();
        for (MobEffectInstance e : sp.getActiveEffects()) { this.effectSnapshot.add(new MobEffectInstance(e)); }
        this.rewinding = false;
        this.returnPath = null;
        this.returnIndex = 0;
        this.segTick = 0;
        this.penaltyPending = false;
        this.downedTicksLeft = 0;
        this.pathPoints.clear();
        this.pathPoints.add(new Vec3(anchorX, anchorY, anchorZ));
        this.sampleTicks = 0;
        this.prevHealth = sp.getHealth();
        this.rewindTicksLeft = GameConstants.getInTicks(0, REWIND_DELAY_SECONDS);
        this.anchored = true;
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.5f);
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                    sp.getX(), sp.getY() + 1.0, sp.getZ(), 30, 0.4, 0.8, 0.4, 0.2);
        }
        sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.anchored",
                REWIND_DELAY_SECONDS).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }
    private void tickAnchored(ServerPlayer sp) {
        float hp = sp.getHealth();
        if (prevHealth >= 0f && hp < prevHealth - 0.001f) {
            prevHealth = hp;
            forceRewindByHit(sp);
            return;
        }
        prevHealth = hp;
        int sampleInterval = GameConstants.getInTicks(0, PATH_SAMPLE_SECONDS);
        if (sampleInterval < 1) sampleInterval = 1;
        sampleTicks++;
        if (sampleTicks >= sampleInterval) {
            sampleTicks = 0;
            addPathSample(sp.position(), sampleInterval);
        }
        if (rewindTicksLeft > 0) {
            rewindTicksLeft--;
            if (rewindTicksLeft % 20 == 0) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.rewind_countdown",
                        rewindTicksLeft / 20).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
        }
        if (rewindTicksLeft <= 0) { beginReturn(sp); }
    }
    private void addPathSample(Vec3 pos, int sampleInterval) {
        pathPoints.add(pos);
        int maxSamples = Math.max(2, GameConstants.getInTicks(0, PATH_RECORD_SECONDS) / sampleInterval + 1);
        while (pathPoints.size() > maxSamples) { pathPoints.remove(1); }
    }
    private void beginReturn(ServerPlayer sp) {
        anchored = false;
        rewinding = true;
        rewindTicksLeft = 0;
        returnPath = new ArrayList<>();
        returnPath.add(sp.position());
        for (int i = pathPoints.size() - 1; i >= 0; i--) { returnPath.add(pathPoints.get(i)); }
        returnIndex = 0;
        segTick = 0;
        int segTicks = Math.max(1, RETURN_SEGMENT_TICKS);
        int segments = Math.max(1, returnPath.size() - 1);
        int filterTicks = segments * segTicks + 10;
        sp.addEffect(new MobEffectInstance(ModEffects.TIME_STOP_FILTER, filterTicks, 0, false, false, false));
        int daze = GameConstants.getInTicks(0, DAZE_SECONDS);
        if (sp.level() instanceof ServerLevel level) {
            for (ServerPlayer p : level.players()) {
                if (p == sp || !GameUtils.isPlayerAliveAndSurvival(p)) continue;
                p.addEffect(new MobEffectInstance(ModEffects.TIME_REWIND_DAZE, daze, 0, false, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, daze, 0, false, true, true));
                p.playNotifySound(SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 0.8f);
            }
        }
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 0.8f);
        sp.displayClientMessage(Component.translatable(penaltyPending
                        ? "message.noellesroles.delayer.forced_return"
                        : "message.noellesroles.delayer.returning").withStyle(ChatFormatting.AQUA), true);
    }
    private void tickReturn(ServerPlayer sp) {
        applyRestraints(sp, false);
        if (returnPath == null || returnIndex >= returnPath.size() - 1) {
            finishReturn(sp);
            return;
        }
        int segTicks = Math.max(1, RETURN_SEGMENT_TICKS);
        Vec3 a = returnPath.get(returnIndex);
        Vec3 b = returnPath.get(returnIndex + 1);
        segTick++;
        double frac = Math.min(1.0, (double) segTick / segTicks);
        double x = a.x + (b.x - a.x) * frac;
        double y = a.y + (b.y - a.y) * frac;
        double z = a.z + (b.z - a.z) * frac;
        sp.setDeltaMovement(Vec3.ZERO);
        sp.teleportTo(x, y, z);
        sp.fallDistance = 0f;
        if (segTick >= segTicks) {
            returnIndex++;
            segTick = 0;
        }
    }
    private void finishReturn(ServerPlayer sp) {
        rewinding = false;
        returnPath = null;
        returnIndex = 0;
        segTick = 0;
        pathPoints.clear();
        sp.setDeltaMovement(Vec3.ZERO);
        sp.teleportTo(anchorX, anchorY, anchorZ);
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        shop.replaceBalance(anchorBalance, LedgerCategory.MODIFIER_EFFECT);
        sp.removeAllEffects();
        for (MobEffectInstance e : effectSnapshot) { sp.addEffect(new MobEffectInstance(e)); }
        effectSnapshot.clear();
        if (penaltyPending) {
            penaltyPending = false;
            startDowned(sp);
        } else {
            sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.rewound")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }
    private void startDowned(ServerPlayer sp) {
        downedTicksLeft = GameConstants.getInTicks(0, DOWNED_SECONDS);
        sp.setSwimming(true);
        applyRestraints(sp, true);
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.6f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.downed",
                DOWNED_SECONDS).withStyle(ChatFormatting.RED), true);
    }
    private void tickDowned(ServerPlayer sp) {
        sp.setSwimming(true);
        applyRestraints(sp, true);
        sp.setDeltaMovement(new Vec3(0.0, sp.getDeltaMovement().y, 0.0));
        downedTicksLeft--;
        if (downedTicksLeft % 20 == 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.downed",
                    Math.max(0, downedTicksLeft / 20)).withStyle(ChatFormatting.RED), true);
        }
        if (downedTicksLeft <= 0) {
            downedTicksLeft = 0;
            sp.setSwimming(false);
            sp.displayClientMessage(Component.translatable("message.noellesroles.delayer.downed_end")
                    .withStyle(ChatFormatting.GREEN), true);
        }
    }
    private void applyRestraints(ServerPlayer sp, boolean prone) {
        sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 10, 0, false, false, false));
        if (prone) {
            sp.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 10, 0, false, false, false));
            sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 255, false, false, false));
        } else { sp.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, 10, 0, false, false, false)); }
    }
    private void abortActive(ServerPlayer sp) {
        anchored = false;
        rewinding = false;
        returnPath = null;
        returnIndex = 0;
        segTick = 0;
        rewindTicksLeft = 0;
        penaltyPending = false;
        downedTicksLeft = 0;
        pathPoints.clear();
        effectSnapshot.clear();
        sp.removeEffect(ModEffects.TIME_STOP_FILTER);
        sp.removeEffect(ModEffects.MOVE_BANED);
        sp.removeEffect(ModEffects.TURN_BANED);
        sp.removeEffect(ModEffects.USED_BANED);
        sp.setSwimming(false);
    }
    @Override public void init() {
        anchored = false;
        rewinding = false;
        returnPath = null;
        returnIndex = 0;
        segTick = 0;
        rewindTicksLeft = 0;
        penaltyPending = false;
        downedTicksLeft = 0;
        sampleTicks = 0;
        prevHealth = -1f;
        pathPoints.clear();
        effectSnapshot.clear();
        if (player instanceof ServerPlayer sp) {
            sp.removeEffect(ModEffects.TIME_STOP_FILTER);
            sp.removeEffect(ModEffects.MOVE_BANED);
            sp.removeEffect(ModEffects.TURN_BANED);
            sp.removeEffect(ModEffects.USED_BANED);
            sp.setSwimming(false);
        }
    }
    @Override public void clear() { init(); }
    @Override public void clientTick() {
    }
    @Override public void serverTick() {
        var world = player.level();
        if (world.isClientSide()) return;
        var gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.DELAYER)) {
            if (anchored || rewinding || downedTicksLeft > 0) {
                if (player instanceof ServerPlayer sp) {
                    abortActive(sp);
                } else {
                    init();
                }
            }
            return;
        }
        if (player instanceof ServerPlayer sp) {
            if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
                if (anchored || rewinding || downedTicksLeft > 0) { abortActive(sp); }
            } else if (downedTicksLeft > 0) {
                tickDowned(sp);
            } else if (rewinding) {
                tickReturn(sp);
            } else if (anchored) { tickAnchored(sp); }
        }
        if (!timeBoostTriggered && GameUtils.isPlayerAliveAndSurvival(player)) {
            var timeComp = SREGameTimeComponent.KEY.get(world);
            int timeLeft = timeComp.getTime();
            if (timeLeft <= 85 * 20 && timeLeft > 0) {
                timeComp.addTime(30 * 20);
                timeBoostTriggered = true;
            }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
