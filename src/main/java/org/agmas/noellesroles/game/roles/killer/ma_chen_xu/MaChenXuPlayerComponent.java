// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.ma_chen_xu;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.resources.ResourceLocation;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
import static org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuEventHandler.HIT_SELF_LOCK_TICKS;
public class MaChenXuPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MaChenXuPlayerComponent> KEY = ModComponents.MA_CHEN_XU;
    public static final String[] ART_ORDER = { "veil", "effigy", "wail", "seize" };
    public static final int SYNC_CORE = 0x01;
    public static final int SYNC_SKILLS = 0x02;
    public static final int SYNC_COOLDOWNS = 0x04;
    public static final int SYNC_OTHERWORLD = 0x08;
    public static final int SYNC_TURBID = 0x10;
    public static final int SYNC_ALL = 0x1F;
    public static final double[] STAGE_RANGE = { 0, 30.0, 40.0, 50.0, 50.0 };
    public static final double[] STAGE_EROSION = { 0, 0.00032, 0.00052, 0.00072, 0.00092 };
    public static final double GAZE_MULT = 1.8;
    public static final float LOW_SAN_THRESHOLD = 0.3f;
    public static final double LOW_SAN_MAX_BONUS = 0.5;
    public static final double OTHERWORLD_PROX_FLOOR = 0.5;
    public int STAGE_2_THRESHOLD = 100;
    public int STAGE_3_THRESHOLD = 250;
    public int STAGE_4_THRESHOLD = 500;
    public static final int ULTIMATE_COST = 150;
    public static final int ULTIMATE_DURATION_STAGE_3 = 600;
    public static final int ULTIMATE_DURATION_STAGE_4 = 900;
    public static final int INITIAL_GOLD = 50;
    public static final int OTHERWORLD_GLOW_INTERVAL = 300;
    public static final int OTHERWORLD_GLOW_DURATION = 100;
    public static final double OTHERWORLD_WARN_RANGE = 20.0;
    public static final int BLACK_FOG_PARTICLE_INTERVAL = 10;
    public static final int EROSION_INTERVAL = 10;
    public static final int OTHERWORLD_DESCENT_DURATION = 100;
    public static final int OTHERWORLD_INTRO_FREEZE_DURATION = 40;
    public static final int VEIL_COOLDOWN = 320;
    public static final double VEIL_AIM_DISTANCE = 9.0;
    public static final double VEIL_RADIUS = 4.0;
    public static final int VEIL_DEBUFF_TICKS = 100;
    public static final int VEIL_SAN_LOSS = 15;
    public static final int EFFIGY_COOLDOWN = 500;
    public static final int EFFIGY_LIFETIME = 600;
    public static final double EFFIGY_TRIGGER_RANGE = 3.0;
    public static final int EFFIGY_SAN_LOSS = 20;
    public static final int EFFIGY_GLOW_TICKS = 120;
    public static final int WAIL_COOLDOWN = 400;
    public static final double WAIL_RANGE = 12.0;
    public static final int WAIL_SAN_MAX = 18;
    public static final int WAIL_SAN_MIN = 8;
    public static final int WAIL_SLOW_TICKS = 50;
    public static final int SEIZE_COOLDOWN = 600;
    public static final double SEIZE_RANGE = 12.0;
    public static final float SEIZE_SAN_THRESHOLD = 0.35f;
    public static final int SEIZE_ROOT_TICKS = 50;
    public static final int SEIZE_SAN_LOSS = 20;
    public static final String[] MINOR_TRICK_POOL = { "parasite", "push", "echo" };
    public static final int MAX_MINOR_TRICKS = 4;
    public static final int PARASITE_COOLDOWN = 480;
    public static final double PARASITE_RANGE = 8.0;
    public static final int PARASITE_DEATH_DELAY = 400;
    public static final int PARASITE_INVIS_DURATION = 160;
    public static final int PARASITE_SAN_LOSS = 20;
    public static final int PUSH_COOLDOWN = 280;
    public static final double PUSH_RANGE = 6.0;
    public static final double PUSH_FORCE = 2.8;
    public static final int ECHO_COOLDOWN = 360;
    public static final double ECHO_TELEPORT_DISTANCE = 10.0;
    public static final int ECHO_RETURN_WINDOW = 160;
    public static final int ECHO_SAN_LOSS = 12;
    public static final float SOUL_DEVOUR_THRESHOLD = 0.15f;
    public static final int TURBID_RAIN_DURATION = 600;
    public static final int TURBID_RAIN_SAN_INTERVAL = 100;
    public static final int TURBID_RAIN_SAN_LOSS = 3;
    public static final double SOUL_BELL_RANGE = 20.0;
    public static final int SOUL_BELL_DURATION = 200;
    private final Player player;
    public int stage = 1;
    public int totalSanLoss = 0;
    private float sanLossAccumulator = 0f;
    public boolean otherworldActive = false;
    public boolean hasOpenedOtherworld = false;
    public int otherworldTimer = 0;
    public int otherworldDuration = 0;
    public int ultimateCooldown = 0;
    public boolean stage4FreeUltUsed = false;
    public List<UUID> markedPlayers = new ArrayList<>();
    public boolean permanentShield = false;
    private static final ResourceLocation SPEED_BONUS_ID = Noellesroles.id("ma_chen_xu_speed");
    public int permanentSpeedBonus = 0;

    private void updateSpeedBonus(int percent) {
        if (!(player instanceof ServerPlayer)) return;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        var current = speed.getModifier(SPEED_BONUS_ID);
        double value = Math.clamp(percent, 0, 30) / 100.0;
        if (current != null && current.amount() == value) return;
        if (current != null) speed.removeModifier(SPEED_BONUS_ID);
        if (value > 0) speed.addTransientModifier(new AttributeModifier(SPEED_BONUS_ID, value,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }
    public List<String> ghostSkills = new ArrayList<>();
    public final List<String> minorTricks = new ArrayList<>();
    public int nowSelectedSkill = 0;
    public int veilCooldown = 0;
    public int effigyCooldown = 0;
    public int wailCooldown = 0;
    public int seizeCooldown = 0;
    public int parasiteCooldown = 0;
    public int pushCooldown = 0;
    public int echoCooldown = 0;
    private final Map<UUID, Integer> parasiteTargets = new HashMap<>();
    private Vec3 echoRecordedPos = null;
    private boolean echoActive = false;
    private int echoReturnTimer = 0;
    private Vec3 effigyPos = null;
    private int effigyTicks = 0;
    private final Set<UUID> effigyTriggered = new HashSet<>();
    public boolean turbidRainActive = false;
    public int turbidRainDuration = 0;
    public int turbidRainTimer = 0;
    public int turbidRainUseCount = 0;
    private int otherworldGlowTimer = 0;
    private int blackFogTimer = 0;
    private final Random random = new Random();
    private transient int pendingSyncMask = SYNC_ALL;
    public MaChenXuPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        this.stage = 1;
        this.totalSanLoss = 0;
        this.sanLossAccumulator = 0f;
        this.otherworldActive = false;
        this.hasOpenedOtherworld = false;
        this.otherworldTimer = 0;
        this.otherworldDuration = 0;
        this.ultimateCooldown = 0;
        this.stage4FreeUltUsed = false;
        this.markedPlayers.clear();
        this.permanentShield = false;
        this.permanentSpeedBonus = 0;
        this.ghostSkills.clear();
        this.ghostSkills.add("veil");
        this.minorTricks.clear();
        this.nowSelectedSkill = 0;
        this.veilCooldown = 0;
        this.effigyCooldown = 0;
        this.wailCooldown = 0;
        this.seizeCooldown = 0;
        this.parasiteCooldown = 0;
        this.pushCooldown = 0;
        this.echoCooldown = 0;
        this.parasiteTargets.clear();
        this.echoRecordedPos = null;
        this.echoActive = false;
        this.echoReturnTimer = 0;
        resetEffigy();
        this.turbidRainActive = false;
        this.turbidRainDuration = 0;
        this.turbidRainTimer = 0;
        this.turbidRainUseCount = 0;
        this.otherworldGlowTimer = 0;
        this.blackFogTimer = 0;
        this.pendingSyncMask = SYNC_ALL;
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(serverPlayer);
            shopComponent.replaceBalance(INITIAL_GOLD, LedgerCategory.MODIFIER_EFFECT);
            shopComponent.sync();
            updateStageNeeds(serverPlayer.level().players().size());
        }
        this.sync(SYNC_ALL);
    }
    public void updateStageNeeds(int playerCount) {
        if (playerCount <= 12) {
            STAGE_2_THRESHOLD = 350;
            STAGE_3_THRESHOLD = 600;
            STAGE_4_THRESHOLD = 1000;
        } else if (playerCount <= 24) {
            STAGE_2_THRESHOLD = 700;
            STAGE_3_THRESHOLD = 1200;
            STAGE_4_THRESHOLD = 1800;
        } else {
            STAGE_2_THRESHOLD = 950;
            STAGE_3_THRESHOLD = 1600;
            STAGE_4_THRESHOLD = 2400;
        }
    }
    @Override public void clear() {
        cleanupActiveEffectsOnStop(false);
        this.stage = 0;
        this.totalSanLoss = 0;
        this.sanLossAccumulator = 0f;
        this.otherworldActive = false;
        this.hasOpenedOtherworld = false;
        this.otherworldTimer = 0;
        this.otherworldDuration = 0;
        this.ultimateCooldown = 0;
        this.stage4FreeUltUsed = false;
        this.markedPlayers.clear();
        this.permanentShield = false;
        this.permanentSpeedBonus = 0;
        this.ghostSkills.clear();
        this.minorTricks.clear();
        this.nowSelectedSkill = 0;
        this.veilCooldown = 0;
        this.effigyCooldown = 0;
        this.wailCooldown = 0;
        this.seizeCooldown = 0;
        this.parasiteCooldown = 0;
        this.pushCooldown = 0;
        this.echoCooldown = 0;
        this.parasiteTargets.clear();
        this.echoRecordedPos = null;
        this.echoActive = false;
        this.echoReturnTimer = 0;
        resetEffigy();
        this.turbidRainActive = false;
        this.turbidRainDuration = 0;
        this.turbidRainTimer = 0;
        this.turbidRainUseCount = 0;
        this.otherworldGlowTimer = 0;
        this.blackFogTimer = 0;
        this.pendingSyncMask = SYNC_ALL;
        this.sync(SYNC_ALL);
    }
    private void resetEffigy() {
        this.effigyPos = null;
        this.effigyTicks = 0;
        this.effigyTriggered.clear();
    }
    public boolean isActiveMaChenXu() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null)
            return false;
        if (!gameWorldComponent.isRole(player, ModRoles.MA_CHEN_XU))
            return false;
        return stage > 0;
    }
    private boolean isKiller(Player target) { return SREGameWorldComponent.KEY.get(target.level()).isKillerTeam(target); }
    public static final double ADVANCE_SPEED_MULT = 1.4;
    private void accrueSanLoss(int amount) {
        if (amount <= 0)
            return;
        this.totalSanLoss += (int) Math.round(amount * ADVANCE_SPEED_MULT);
        checkStageAdvance();
    }
    public void addSanLoss(int amount) {
        if (amount <= 0)
            return;
        accrueSanLoss(amount);
        this.sync(SYNC_CORE | SYNC_SKILLS);
    }
    public void checkStageAdvance() {
        if (stage == 1 && totalSanLoss >= STAGE_2_THRESHOLD) {
            advanceToStage2();
        } else if (stage == 2 && totalSanLoss >= STAGE_3_THRESHOLD) {
            advanceToStage3();
        } else if (stage == 3 && totalSanLoss >= STAGE_4_THRESHOLD) { advanceToStage4(); }
    }
    private void unlockArt(String artId) {
        if (!ghostSkills.contains(artId)) {
            ghostSkills.add(artId);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.ghost_skill_acquired",
                                Component.translatable("hud.noellesroles.ma_chen_xu.skill." + artId))
                                .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }
    private void unlockRandomMinorTrick() {
        if (minorTricks.size() >= MAX_MINOR_TRICKS)
            return;
        List<String> pool = new ArrayList<>();
        for (String id : MINOR_TRICK_POOL) {
            if (!minorTricks.contains(id))
                pool.add(id);
        }
        if (pool.isEmpty())
            return;
        Collections.shuffle(pool, random);
        String picked = pool.get(0);
        minorTricks.add(picked);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.minor_trick_acquired",
                            Component.translatable("hud.noellesroles.ma_chen_xu.skill." + picked))
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), true);
            serverPlayer.displayClientMessage(Component.translatable("tip.noellesroles.ma_chen_xu.minor_trick_usage")
                            .withStyle(ChatFormatting.GRAY), false);
        }
    }
    private void announceStage(String phaseKey, ChatFormatting... styles) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.stage_advance",
                            Component.translatable(phaseKey)).withStyle(styles), true);
        }
    }
    public void advanceToStage2() {
        this.stage = 2;
        unlockArt("effigy");
        unlockRandomMinorTrick();
        announceStage("hud.noellesroles.ma_chen_xu.phase2", ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.8F);
        sync(SYNC_CORE | SYNC_SKILLS);
    }
    public void advanceToStage3() {
        this.stage = 3;
        unlockArt("wail");
        unlockRandomMinorTrick();
        announceStage("hud.noellesroles.ma_chen_xu.phase3", ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.ghost_skill_acquired",
                            Component.translatable("hud.noellesroles.ma_chen_xu.skill.prayer_rain"))
                            .withStyle(ChatFormatting.GOLD), false);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0F, 0.6F);
        sync(SYNC_CORE | SYNC_SKILLS);
    }
    public void advanceToStage4() {
        this.stage = 4;
        unlockArt("seize");
        unlockRandomMinorTrick();
        announceStage("hud.noellesroles.ma_chen_xu.phase4", ChatFormatting.BLACK, ChatFormatting.BOLD);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 0.4F);
        sync(SYNC_CORE | SYNC_SKILLS);
    }
    private double getFearRange() { return (stage >= 1 && stage <= 4) ? STAGE_RANGE[stage] : 0; }
    private double getBaseErosion() { return (stage >= 1 && stage <= 4) ? STAGE_EROSION[stage] : 0; }
    private boolean canDrainSan(Player target) {
        return !player.hasEffect(ModEffects.SAFE_TIME) && !target.hasEffect(ModEffects.SAFE_TIME);
    }
    private void processErosion() {
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
        double range = getFearRange();
        double base = getBaseErosion();
        if (range <= 0 || base <= 0)
            return;
        Level world = player.level();
        if (world.getGameTime() % EROSION_INTERVAL != 0)
            return;
        Vec3 playerPos = player.position();
        float drainedTotal = 0f;
        for (Player target : world.players()) {
            if (target.equals(player))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            if (isKiller(target))
                continue;
            if (!canDrainSan(target))
                continue;
            double distance = playerPos.distanceTo(target.position());
            double prox;
            if (otherworldActive) {
                double t = Math.min(1.0, distance / range);
                prox = Math.max(OTHERWORLD_PROX_FLOOR, Math.pow(1.0 - t, 1.5));
            } else {
                if (distance > range)
                    continue;
                double t = distance / range;
                prox = Math.pow(1.0 - t, 1.5);
            }
            double gaze = target.hasLineOfSight(player) ? GAZE_MULT : 1.0;
            float mood = SREPlayerMoodComponent.KEY.get(target).getMood();
            double low = 1.0;
            if (mood < LOW_SAN_THRESHOLD) { low = 1.0 + LOW_SAN_MAX_BONUS * ((LOW_SAN_THRESHOLD - mood) / LOW_SAN_THRESHOLD); }
            float rate = (float) (base * prox * gaze * low * EROSION_INTERVAL);
            if (rate <= 0f)
                continue;
            SREPlayerMoodComponent.KEY.get(target).addMood(-rate);
            drainedTotal += rate;
        }
        if (drainedTotal > 0f) {
            sanLossAccumulator += drainedTotal * 100f;
            if (sanLossAccumulator >= 1f) {
                int whole = (int) sanLossAccumulator;
                sanLossAccumulator -= whole;
                accrueSanLoss(whole);
            }
        }
    }
    private void processOtherworldMechanism() {
        if (!otherworldActive)
            return;
        otherworldTimer++;
        otherworldDuration--;
        otherworldGlowTimer++;
        blackFogTimer++;
        Level world = player.level();
        if (world.getGameTime() % 60 == 0) {
            for (UUID uuid : markedPlayers) {
                Player marked = world.getPlayerByUUID(uuid);
                if (marked != null && GameUtils.isPlayerAliveAndSurvival(marked) && !isKiller(marked)) {
                    marked.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false, true));
                }
            }
        }
        if (otherworldGlowTimer >= OTHERWORLD_GLOW_INTERVAL) {
            otherworldGlowTimer = 0;
            for (Player target : world.players()) {
                if (target.equals(player) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                    continue;
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, OTHERWORLD_GLOW_DURATION, 0, false, false, true));
                if (target instanceof ServerPlayer targetSp) {
                    targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 30, 10));
                    targetSp.connection.send(new ClientboundSetTitleTextPacket(
                            Component.translatable("message.noellesroles.ma_chen_xu.glow_pulse")
                                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
                    world.playSound(null, target.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.6F, 0.8F);
                }
            }
        }
        if (world.getGameTime() % 40 == 0) {
            Vec3 playerPos = player.position();
            for (Player target : world.players()) {
                if (target.equals(player) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                    continue;
                if (!(target instanceof ServerPlayer targetSp))
                    continue;
                double distance = playerPos.distanceTo(target.position());
                if (distance > OTHERWORLD_WARN_RANGE)
                    continue;
                if (distance <= 8.0) {
                    targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
                    targetSp.connection.send(new ClientboundSetTitleTextPacket(
                            Component.translatable("message.noellesroles.ma_chen_xu.proximity_danger")
                                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
                    world.playSound(null, target.blockPosition(),
                            SoundEvents.WARDEN_NEARBY_CLOSEST, SoundSource.HOSTILE, 0.8F, 1.0F);
                } else {
                    targetSp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.proximity_warning")
                                    .withStyle(ChatFormatting.RED), true);
                }
            }
        }
        if (otherworldTimer <= OTHERWORLD_DESCENT_DURATION && player instanceof ServerPlayer sp
                && world instanceof ServerLevel sl) { playOtherworldDescentEffects(sl, sp, otherworldTimer); }
        if (blackFogTimer >= BLACK_FOG_PARTICLE_INTERVAL && world instanceof ServerLevel sl) {
            blackFogTimer = 0;
            Vec3 pos = player.position();
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.5, pos.z, 10, 1.2, 0.8, 1.2, 0.02);
            sl.sendParticles(ParticleTypes.SCULK_SOUL, pos.x, pos.y + 0.2, pos.z, 3, 1.4, 0.2, 1.4, 0.01);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 0.8, pos.z, 4, 1.0, 0.4, 1.0, 0.01);
        }
        if (otherworldDuration <= 0) { endOtherworld(); }
    }
    private void playOtherworldDescentEffects(ServerLevel sl, ServerPlayer sp, int timer) {
        Vec3 pos = sp.position();
        if (timer % 5 == 0) {
            double radius = 4.0 + (12.0 * Math.min(timer, OTHERWORLD_DESCENT_DURATION) / OTHERWORLD_DESCENT_DURATION);
            for (int i = 0; i < 12; i++) {
                double yaw = random.nextDouble() * Math.PI * 2.0;
                double pitch = (random.nextDouble() - 0.5) * Math.PI;
                double px = pos.x + Math.cos(yaw) * Math.cos(pitch) * radius;
                double py = pos.y + 1.2 + Math.sin(pitch) * radius * 0.6;
                double pz = pos.z + Math.sin(yaw) * Math.cos(pitch) * radius;
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 1, 0, 0, 0, 0.01);
            }
        }
        if (timer == 1) {
            sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_NEARBY_CLOSE, SoundSource.HOSTILE, 1.3F, 0.55F);
        } else if (timer == 35) {
            sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.2F, 0.75F);
        } else if (timer == 70) {
            sl.playSound(null, sp.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 0.9F);
        } else if (timer == OTHERWORLD_DESCENT_DURATION) {
            sl.playSound(null, sp.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.4F, 0.65F);
        }
    }
    public void activateOtherworld(int duration) {
        if (!(player instanceof ServerPlayer sp))
            return;
        this.otherworldActive = true;
        this.hasOpenedOtherworld = true;
        this.otherworldDuration = duration;
        this.otherworldTimer = 0;
        this.otherworldGlowTimer = 0;
        this.blackFogTimer = 0;
        this.markedPlayers.clear();
        sp.setInvulnerable(true);
        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, 2, false, false, false));
        sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, duration, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(ModEffects.BACKWORLD_OUTLINE, duration, 0, false, false, false));
        Level world = player.level();
        for (Player target : world.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            if (target instanceof ServerPlayer targetSp) {
                targetSp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, false));
            }
            if (!target.equals(sp)) {
                target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, OTHERWORLD_INTRO_FREEZE_DURATION, 0, false, false, true));
                target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, OTHERWORLD_INTRO_FREEZE_DURATION, 0, false, false, true));
            }
        }
        if (world instanceof ServerLevel sl) {
            Vec3 pos = sp.position();
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 1.0, pos.z, 40, 3.0, 2.0, 3.0, 0.05);
            sl.sendParticles(ParticleTypes.SCULK_SOUL, pos.x, pos.y + 0.5, pos.z, 25, 4.0, 1.0, 4.0, 0.03);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.3, pos.z, 30, 5.0, 1.0, 5.0, 0.02);
            playOtherworldDescentEffects(sl, sp, 1);
        }
        for (Player target : world.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, 2, false, false, true));
            target.addEffect(new MobEffectInstance(ModEffects.OTHERWORLD_AURA, duration, 0, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.BACKWORLD_OUTLINE, duration, 0, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.INFINITE_STAMINA, duration, 5, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.LOW_SAN_SHADER_RESISTANCE, duration, 10, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.MOOD_DRAIN_REDUCTION, duration, 1, false, false, false));
            if (target instanceof ServerPlayer targetSp) {
                targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
                targetSp.connection.send(new ClientboundSetTitleTextPacket(
                        Component.translatable("message.noellesroles.ma_chen_xu.otherworld_warning_title")
                                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD, ChatFormatting.OBFUSCATED)));
                targetSp.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.translatable("message.noellesroles.ma_chen_xu.otherworld_warning_subtitle")
                                .withStyle(ChatFormatting.RED)));
                world.playSound(null, target.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.0F, 0.5F);
            }
        }
        sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 40, 10));
        sp.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable("message.noellesroles.ma_chen_xu.li_shi_jie_activated")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
        world.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.5F, 0.6F);
        this.sync(SYNC_OTHERWORLD);
    }
    private void endOtherworld() {
        otherworldActive = false;
        otherworldTimer = 0;
        otherworldDuration = 0;
        otherworldGlowTimer = 0;
        blackFogTimer = 0;
        if (!(player instanceof ServerPlayer sp))
            return;
        sp.setInvulnerable(false);
        sp.removeEffect(MobEffects.INVISIBILITY);
        sp.removeEffect(ModEffects.BACKWORLD_OUTLINE);
        Level world = player.level();
        int markCount = 0;
        for (UUID uuid : markedPlayers) {
            Player markedPlayer = world.getPlayerByUUID(uuid);
            if (markedPlayer != null && GameUtils.isPlayerAliveAndSurvival(markedPlayer)) {
                GameUtils.killPlayer(markedPlayer, true, player, Noellesroles.id("machenxu"));
                markCount++;
            }
        }
        for (Player target : world.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            if (!markedPlayers.contains(target.getUUID())) { SREPlayerMoodComponent.KEY.get(target).addMood(0.2f); }
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(sp);
        long aliveInnocents = world.players().stream()
                .filter(p -> GameUtils.isPlayerAliveAndSurvival(p) && !isKiller(p) && !markedPlayers.contains(p.getUUID()))
                .count();
        double dynamicMultiplier = Math.clamp(8.0 / Math.max(1.0, (double) aliveInnocents), 0.5, 2.0);
        if (markCount >= 3) {
            int reward = (int) Math.round(150 * dynamicMultiplier);
            shopComponent.replaceBalance(shopComponent.balance + reward, LedgerCategory.MODIFIER_EFFECT);
            permanentSpeedBonus = Math.min(30, permanentSpeedBonus + 10);
            permanentShield = true;
            sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.ult_reward_3", reward)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        } else if (markCount >= 2) {
            int reward = (int) Math.round(100 * dynamicMultiplier);
            shopComponent.replaceBalance(shopComponent.balance + reward, LedgerCategory.MODIFIER_EFFECT);
            permanentShield = true;
            sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.ult_reward_2", reward)
                            .withStyle(ChatFormatting.GOLD), true);
        } else if (markCount >= 1) {
            int reward = (int) Math.round(50 * dynamicMultiplier);
            shopComponent.replaceBalance(shopComponent.balance + reward, LedgerCategory.MODIFIER_EFFECT);
            ultimateCooldown = Math.max(0, ultimateCooldown - 600);
            sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.ult_reward_1", reward)
                            .withStyle(ChatFormatting.YELLOW), true);
        }
        shopComponent.sync();
        markedPlayers.clear();
        cleanupOtherworldEffects(world, sp, true);
        if (world instanceof ServerLevel sl) {
            Vec3 pos = sp.position();
            sl.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.0, pos.z, 30, 3.0, 2.0, 3.0, 0.05);
            sl.sendParticles(ParticleTypes.FLASH, pos.x, pos.y + 1.0, pos.z, 1, 0, 0, 0, 0);
        }
        this.sync(SYNC_OTHERWORLD | SYNC_CORE | SYNC_SKILLS | SYNC_COOLDOWNS);
    }
    public void cleanupOtherworldEffects(Level world, ServerPlayer self, boolean notifyEnd) {
        if (world == null || world.isClientSide())
            return;
        if (self != null) {
            self.setInvulnerable(false);
            self.removeEffect(MobEffects.MOVEMENT_SPEED);
            self.removeEffect(MobEffects.INVISIBILITY);
            self.removeEffect(ModEffects.BACKWORLD_OUTLINE);
        }
        for (Player target : world.players()) {
            if (target.equals(player) || isKiller(target))
                continue;
            target.removeEffect(MobEffects.MOVEMENT_SPEED);
            target.removeEffect(MobEffects.GLOWING);
            target.removeEffect(MobEffects.DARKNESS);
            target.removeEffect(ModEffects.OTHERWORLD_AURA);
            target.removeEffect(ModEffects.BACKWORLD_OUTLINE);
            target.removeEffect(ModEffects.INFINITE_STAMINA);
            target.removeEffect(ModEffects.LOW_SAN_SHADER_RESISTANCE);
            target.removeEffect(ModEffects.MOOD_DRAIN_REDUCTION);
            target.removeEffect(ModEffects.GHOST_CURSE);
            if (!notifyEnd) {
                target.removeEffect(ModEffects.MOVE_BANED);
                target.removeEffect(ModEffects.USED_BANED);
                target.removeEffect(ModEffects.SKILL_BANED);
            }
            if (notifyEnd && GameUtils.isPlayerAliveAndSurvival(target) && target instanceof ServerPlayer targetSp) {
                targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 40, 20));
                targetSp.connection.send(new ClientboundSetTitleTextPacket(
                        Component.translatable("message.noellesroles.ma_chen_xu.otherworld_end_notice")
                                .withStyle(ChatFormatting.GREEN)));
            }
        }
    }
    public void stopTurbidRain() {
        boolean wasActive = this.turbidRainActive;
        this.turbidRainActive = false;
        this.turbidRainDuration = 0;
        this.turbidRainTimer = 0;
        if (wasActive && player instanceof ServerPlayer sp) {
            sp.serverLevel().setWeatherParameters(6000, 0, false, false);
        }
    }
    public void cleanupActiveEffectsOnStop() {
        cleanupActiveEffectsOnStop(true);
    }
    private void cleanupActiveEffectsOnStop(boolean syncNow) {
        updateSpeedBonus(0);
        boolean changed = this.otherworldActive || this.turbidRainActive || this.echoActive
                || this.effigyPos != null || !this.parasiteTargets.isEmpty();
        if (this.otherworldActive || (player instanceof ServerPlayer spCheck && spCheck.isInvulnerable())) {
            this.otherworldActive = false;
            this.otherworldTimer = 0;
            this.otherworldDuration = 0;
            this.otherworldGlowTimer = 0;
            this.blackFogTimer = 0;
            this.markedPlayers.clear();
            cleanupOtherworldEffects(player.level(), player instanceof ServerPlayer sp ? sp : null, false);
        }
        stopTurbidRain();
        this.echoActive = false;
        this.echoReturnTimer = 0;
        this.echoRecordedPos = null;
        resetEffigy();
        this.parasiteTargets.clear();
        if (syncNow && changed) {
            this.sync(SYNC_ALL);
        }
    }
    public boolean soulDevour(Player target) {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning())
            return false;
        if (sp.hasEffect(ModEffects.SAFE_TIME) || sp.hasEffect(ModEffects.USED_BANED))
            return false;
        if (gameWorld.canUseKillerFeatures(target))
            return false;
        float mood = SREPlayerMoodComponent.KEY.get(target).getMood();
        if (mood > SOUL_DEVOUR_THRESHOLD)
            return false;
        if (!sp.hasLineOfSight(target))
            return false;
        if (player.level() instanceof ServerLevel sl) { playSoulDevourExecutionEffects(sl, player, target); }
        GameUtils.forceKillPlayer(target, true, player, Noellesroles.id("machenxu"));
        if (target instanceof ServerPlayer targetSp) { targetSp.getInventory().clearContent(); }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(sp);
        shopComponent.replaceBalance(shopComponent.balance + 50, LedgerCategory.MODIFIER_EFFECT);
        shopComponent.sync();
        double range = getFearRange();
        Vec3 playerPos = player.position();
        for (Player nearby : player.level().players()) {
            if (nearby.equals(player) || nearby.equals(target))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(nearby) || isKiller(nearby))
                continue;
            if (canDrainSan(nearby) && playerPos.distanceTo(nearby.position()) <= range) { SREPlayerMoodComponent.KEY.get(nearby).addMood(-0.1f); }
        }
        return true;
    }
    public boolean markPlayer(Player target) {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning())
            return false;
        if (sp.hasEffect(ModEffects.SAFE_TIME) || sp.hasEffect(ModEffects.USED_BANED))
            return false;
        if (!otherworldActive)
            return false;
        if (!GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
            return false;
        if (markedPlayers.contains(target.getUUID()))
            return false;
        if (!sp.hasLineOfSight(target))
            return false;
        if (!io.wifi.starrailexpress.event.AllowPlayerMarked.EVENT.invoker().allowMarked(sp, target))
            return false;
        if (player.level() instanceof ServerLevel sl) { playSoulDevourExecutionEffects(sl, player, target); }
        markedPlayers.add(target.getUUID());
        player.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, HIT_SELF_LOCK_TICKS, 1, false, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, HIT_SELF_LOCK_TICKS, 1, false, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, HIT_SELF_LOCK_TICKS, 1, false, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, otherworldDuration + 200, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.GHOST_CURSE, otherworldDuration + 200, 0, false, false, true));
        if (target instanceof ServerPlayer targetSp) {
            targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 60, 10));
            targetSp.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("message.noellesroles.ma_chen_xu.marked")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
        }
        player.level().playSound(null, target.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 1.0F, 1.5F);
        this.sync(SYNC_OTHERWORLD);
        return true;
    }
    private void playSoulDevourExecutionEffects(ServerLevel sl, Player killer, Player target) {
        Vec3 tp = target.position();
        Vec3 kp = killer.position();
        for (int ring = 0; ring < 3; ring++) {
            double y = tp.y + 0.35 + ring * 0.65;
            for (int i = 0; i < 8; i++) {
                double angle = (Math.PI * 2.0 * i) / 8.0;
                double px = tp.x + Math.cos(angle) * (2.0 + ring * 0.35);
                double pz = tp.z + Math.sin(angle) * (2.0 + ring * 0.35);
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, y, pz, 1, 0, 0, 0, 0.01);
            }
        }
        sl.sendParticles(ParticleTypes.FLASH, tp.x, tp.y + 1.0, tp.z, 1, 0, 0, 0, 0);
        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, tp.x, tp.y + 0.9, tp.z, 4, 0.8, 0.5, 0.8, 0.0);
        Vec3 dir = tp.subtract(kp).normalize();
        for (int i = 1; i <= 4; i++) {
            Vec3 p = kp.add(dir.scale(i * 1.2)).add(0, 1.0, 0);
            sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.02);
        }
        sl.playSound(null, target.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 1.25F, 0.7F);
    }
    public boolean usePrayerRain() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer) || serverPlayer.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (otherworldActive)
            return false;
        if (stage < 3) {
            player.displayClientMessage(
                    Component.translatable("tip.noellesroles.not_enough_energy").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (ultimateCooldown > 0) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.ma_chen_xu.prayer_rain_cooldown", ultimateCooldown / 20)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean isFree = (stage == 4 && !stage4FreeUltUsed);
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(serverPlayer);
        if (!isFree) {
            if (shopComponent.balance < ULTIMATE_COST) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.insufficient_funds").withStyle(ChatFormatting.RED), true);
                return false;
            }
            shopComponent.replaceBalance(shopComponent.balance - ULTIMATE_COST, LedgerCategory.MODIFIER_EFFECT);
            shopComponent.sync();
        } else { stage4FreeUltUsed = true; }
        int duration = (stage >= 4) ? ULTIMATE_DURATION_STAGE_4 : ULTIMATE_DURATION_STAGE_3;
        activateOtherworld(duration);
        ultimateCooldown = duration * 2;
        sync(SYNC_COOLDOWNS | SYNC_CORE);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.prayer_rain_activated")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.0F, 0.8F);
        return true;
    }
    public boolean useTurbidRain() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        if (turbidRainActive)
            return false;
        this.turbidRainActive = true;
        this.turbidRainDuration = TURBID_RAIN_DURATION;
        this.turbidRainTimer = 0;
        this.turbidRainUseCount++;
        sp.serverLevel().setWeatherParameters(0, TURBID_RAIN_DURATION + 20, true, false);
        sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.turbid_rain_activated")
                        .withStyle(ChatFormatting.DARK_AQUA), false);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.8F, 1.0F);
        this.sync(SYNC_TURBID);
        return true;
    }
    public boolean useSoulBell() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        Level world = player.level();
        Vec3 playerPos = player.position();
        boolean hitAny = false;
        for (Player target : world.players()) {
            if (target.equals(player) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            if (playerPos.distanceTo(target.position()) > SOUL_BELL_RANGE)
                continue;
            PlayerVolumeComponent.KEY.get(target).setVolume(10 * 20, 5);
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, SOUL_BELL_DURATION, 2, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SOUL_BELL_DURATION, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, SOUL_BELL_DURATION, 0, false, false, true));
            hitAny = true;
        }
        if (hitAny) {
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.5F, 0.5F);
        }
        return hitAny;
    }
    private void processTurbidRain() {
        if (!turbidRainActive)
            return;
        turbidRainDuration--;
        turbidRainTimer++;
        if (turbidRainTimer >= TURBID_RAIN_SAN_INTERVAL) {
            turbidRainTimer = 0;
            if (!player.hasEffect(ModEffects.SAFE_TIME)) {
                double fearRange = getFearRange();
                Vec3 playerPos = player.position();
                int sanGain = 0;
                for (Player target : player.level().players()) {
                    if (target.equals(player) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                        continue;
                    if (!canDrainSan(target))
                        continue;
                    if (playerPos.distanceTo(target.position()) > fearRange) {
                        SREPlayerMoodComponent.KEY.get(target).addMood(-((float) TURBID_RAIN_SAN_LOSS / 100));
                        sanGain += TURBID_RAIN_SAN_LOSS;
                    }
                }
                if (sanGain > 0) {
                    accrueSanLoss(sanGain);
                    this.sync(SYNC_CORE | SYNC_SKILLS);
                }
            }
        }
        if (turbidRainDuration <= 0) {
            stopTurbidRain();
            this.sync(SYNC_TURBID);
        }
    }
    public boolean onGhostArt(String artId) {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        if (this.player.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (player.isShiftKeyDown()) { return usePrayerRain(); }
        if (!ghostSkills.contains(artId)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.skill_locked",
                            Component.translatable("hud.noellesroles.ma_chen_xu.skill." + artId)).withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        boolean mainOnCd = switch (artId) {
            case "veil" -> veilCooldown > 0;
            case "effigy" -> effigyCooldown > 0;
            case "wail" -> wailCooldown > 0;
            case "seize" -> seizeCooldown > 0;
            default -> true;
        };
        if (mainOnCd) {
            if (tryUseMinorTrick())
                return true;
            sendCooldownTip(artId, getArtCooldown(artId));
            return false;
        }
        return switch (artId) {
            case "veil" -> useVeil();
            case "effigy" -> useEffigy();
            case "wail" -> useWail();
            case "seize" -> useSeize();
            default -> false;
        };
    }
    private boolean tryUseMinorTrick() {
        if (minorTricks.isEmpty())
            return false;
        if (echoActive && minorTricks.contains("echo")) {
            boolean echoed = useEcho();
            if (echoed && player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("tip.noellesroles.ma_chen_xu.minor_trick_cast",
                                Component.translatable("hud.noellesroles.ma_chen_xu.skill.echo"))
                                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            return echoed;
        }
        List<String> ready = new ArrayList<>();
        for (String t : minorTricks) {
            int cd = getArtCooldown(t);
            if (cd <= 0)
                ready.add(t);
        }
        if (ready.isEmpty())
            return false;
        Collections.shuffle(ready, random);
        for (String picked : ready) {
            boolean success = switch (picked) {
                case "parasite" -> useParasite();
                case "push" -> usePush();
                case "echo" -> useEcho();
                default -> false;
            };
            if (success) {
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("tip.noellesroles.ma_chen_xu.minor_trick_cast",
                                    Component.translatable("hud.noellesroles.ma_chen_xu.skill." + picked))
                                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                return true;
            }
        }
        return false;
    }
    public boolean useVeil() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (veilCooldown > 0) {
            sendCooldownTip("veil", veilCooldown);
            return false;
        }
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getViewVector(1.0F);
        Vec3 aim = eye.add(look.scale(VEIL_AIM_DISTANCE));
        List<Player> hits = new ArrayList<>();
        for (Player target : sp.level().players()) {
            if (target.equals(sp) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            if (target.position().add(0, 1.0, 0).distanceTo(aim) <= VEIL_RADIUS) { hits.add(target); }
        }
        if (hits.isEmpty()) {
            sp.displayClientMessage(Component.translatable("tip.noellesroles.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        int sanGain = 0;
        for (Player target : hits) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, VEIL_DEBUFF_TICKS, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, VEIL_DEBUFF_TICKS, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, VEIL_DEBUFF_TICKS, 0, false, false, false));
            if (canDrainSan(target)) {
                SREPlayerMoodComponent.KEY.get(target).addMood(-((float) VEIL_SAN_LOSS / 100));
                sanGain += VEIL_SAN_LOSS;
            }
            if (target instanceof ServerPlayer targetSp) {
                targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(3, 40, 10));
                targetSp.connection.send(new ClientboundSetTitleTextPacket(
                        Component.translatable("message.noellesroles.ma_chen_xu.veil.hit")
                                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
            }
            if (sp.level() instanceof ServerLevel sl) {
                Vec3 hp = target.position();
                sl.sendParticles(ParticleTypes.SQUID_INK, hp.x, hp.y + 1.5, hp.z, 30, 0.4, 0.4, 0.4, 0.02);
                sl.sendParticles(ParticleTypes.SCULK_SOUL, hp.x, hp.y + 1.5, hp.z, 12, 0.3, 0.3, 0.3, 0.01);
            }
        }
        if (sanGain > 0) {
            accrueSanLoss(sanGain);
        }
        veilCooldown = VEIL_COOLDOWN;
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, aim.x, aim.y, aim.z, 25, 1.0, 1.0, 1.0, 0.03);
        }
        sendActivatedTip("veil", ChatFormatting.DARK_PURPLE);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.7F, 1.4F);
        sync(SYNC_CORE | SYNC_SKILLS | SYNC_COOLDOWNS);
        return true;
    }
    public boolean useEffigy() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (effigyCooldown > 0) {
            sendCooldownTip("effigy", effigyCooldown);
            return false;
        }
        effigyPos = sp.position();
        effigyTicks = EFFIGY_LIFETIME;
        effigyTriggered.clear();
        effigyCooldown = EFFIGY_COOLDOWN;
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, effigyPos.x, effigyPos.y + 0.5, effigyPos.z, 20, 0.6, 0.8, 0.6, 0.02);
        }
        sendActivatedTip("effigy", ChatFormatting.DARK_GREEN);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.7F);
        sync(SYNC_COOLDOWNS);
        return true;
    }
    private void processEffigy() {
        if (effigyTicks <= 0 || effigyPos == null)
            return;
        effigyTicks--;
        Level world = player.level();
        if (world instanceof ServerLevel sl && effigyTicks % BLACK_FOG_PARTICLE_INTERVAL == 0) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, effigyPos.x, effigyPos.y + 0.5, effigyPos.z, 6, 0.5, 0.7, 0.5, 0.02);
            sl.sendParticles(ParticleTypes.SCULK_SOUL, effigyPos.x, effigyPos.y + 0.2, effigyPos.z, 2, 0.4, 0.2, 0.4, 0.01);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, effigyPos.x, effigyPos.y + 0.8, effigyPos.z, 2, 0.4, 0.4, 0.4, 0.01);
        }
        int sanGain = 0;
        for (Player target : world.players()) {
            if (target.equals(player) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            if (effigyTriggered.contains(target.getUUID()))
                continue;
            if (target.position().distanceTo(effigyPos) > EFFIGY_TRIGGER_RANGE)
                continue;
            effigyTriggered.add(target.getUUID());
            if (canDrainSan(target)) {
                SREPlayerMoodComponent.KEY.get(target).addMood(-((float) EFFIGY_SAN_LOSS / 100));
                sanGain += EFFIGY_SAN_LOSS;
            }
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, EFFIGY_GLOW_TICKS, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 60, 0, false, false, true));
            if (target instanceof ServerPlayer targetSp) {
                targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(3, 35, 8));
                targetSp.connection.send(new ClientboundSetTitleTextPacket(
                        Component.translatable("message.noellesroles.ma_chen_xu.effigy.scared")
                                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
            }
            if (player instanceof ServerPlayer self) {
                self.displayClientMessage(
                        Component.translatable("message.noellesroles.ma_chen_xu.effigy.triggered", target.getName())
                                .withStyle(ChatFormatting.GOLD), true);
            }
            if (world instanceof ServerLevel sl) {
                Vec3 tp = target.position();
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tp.x, tp.y + 1.0, tp.z, 20, 0.4, 0.6, 0.4, 0.05);
                sl.playSound(null, target.blockPosition(), SoundEvents.WARDEN_NEARBY_CLOSEST, SoundSource.HOSTILE, 1.0F, 1.3F);
            }
        }
        if (sanGain > 0) {
            accrueSanLoss(sanGain);
            sync(SYNC_CORE | SYNC_SKILLS);
        }
        if (effigyTicks <= 0) { resetEffigy(); }
    }
    private void processParasite() {
        if (parasiteTargets.isEmpty())
            return;
        Level world = player.level();
        List<UUID> expired = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : parasiteTargets.entrySet()) {
            int remaining = entry.getValue() - 1;
            if (remaining <= 0) {
                expired.add(entry.getKey());
            } else { entry.setValue(remaining); }
        }
        for (UUID uuid : expired) {
            parasiteTargets.remove(uuid);
            Player target = world.getPlayerByUUID(uuid);
            if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                if (world instanceof ServerLevel sl) {
                    Vec3 tp = target.position();
                    sl.sendParticles(ParticleTypes.SCULK_CHARGE_POP, tp.x, tp.y + 1.5, tp.z,
                            25, 0.7, 0.7, 0.7, 0.04);
                    sl.playSound(null, target.blockPosition(), SoundEvents.WARDEN_DEATH, SoundSource.HOSTILE, 1.4F, 0.5F);
                }
                GameUtils.forceKillPlayer(target, true, player, Noellesroles.id("machenxu"));
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            Component.translatable("message.noellesroles.ma_chen_xu.parasite.killed", target.getName())
                                    .withStyle(ChatFormatting.DARK_RED), true);
                }
            }
        }
    }
    private void processEchoTimer() {
        if (!echoActive)
            return;
        echoReturnTimer--;
        if (echoReturnTimer <= 0) {
            echoActive = false;
            echoCooldown = ECHO_COOLDOWN / 2;
            echoRecordedPos = null;
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.echo.expired")
                                .withStyle(ChatFormatting.GRAY), true);
            }
            sync(SYNC_COOLDOWNS);
        }
    }
    public boolean useWail() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (wailCooldown > 0) {
            sendCooldownTip("wail", wailCooldown);
            return false;
        }
        Vec3 center = sp.position();
        int sanGain = 0;
        for (Player target : sp.level().players()) {
            if (target.equals(sp) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            double dist = center.distanceTo(target.position());
            if (dist > WAIL_RANGE)
                continue;
            double t = dist / WAIL_RANGE;
            int san = (int) Math.round(WAIL_SAN_MIN + (WAIL_SAN_MAX - WAIL_SAN_MIN) * (1.0 - t));
            if (canDrainSan(target)) {
                SREPlayerMoodComponent.KEY.get(target).addMood(-((float) san / 100));
                sanGain += san;
            }
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, WAIL_SLOW_TICKS, 1, false, false, true));
            if (target instanceof ServerPlayer targetSp) {
                targetSp.displayClientMessage(
                        Component.translatable("message.noellesroles.ma_chen_xu.wail.hit").withStyle(ChatFormatting.DARK_RED),
                        true);
            }
        }
        if (sanGain > 0) {
            accrueSanLoss(sanGain);
        }
        wailCooldown = WAIL_COOLDOWN;
        if (sp.level() instanceof ServerLevel sl) {
            Vec3 c = sp.position();
            for (int ring = 1; ring <= 2; ring++) {
                double r = ring * 4.0;
                int count = ring * 8;
                for (int i = 0; i < count; i++) {
                    double a = (Math.PI * 2.0 * i) / count;
                    sl.sendParticles(ParticleTypes.SONIC_BOOM, c.x + Math.cos(a) * r, c.y + 1.0, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0.0);
                }
            }
        }
        sendActivatedTip("wail", ChatFormatting.DARK_RED);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 1.2F, 0.7F);
        sync(SYNC_CORE | SYNC_SKILLS | SYNC_COOLDOWNS);
        return true;
    }
    public boolean useSeize() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (seizeCooldown > 0) {
            sendCooldownTip("seize", seizeCooldown);
            return false;
        }
        Vec3 eyePos = sp.getEyePosition();
        Vec3 lookVec = sp.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(SEIZE_RANGE));
        AABB searchArea = new AABB(eyePos, endPos).inflate(2.0);
        Player target = null;
        double closest = Double.MAX_VALUE;
        for (Player p : sp.level().getEntitiesOfClass(Player.class, searchArea)) {
            if (p.equals(sp) || !GameUtils.isPlayerAliveAndSurvival(p) || isKiller(p))
                continue;
            if (!sp.hasLineOfSight(p))
                continue;
            double d = eyePos.distanceTo(p.getEyePosition());
            if (d < closest) {
                closest = d;
                target = p;
            }
        }
        if (target == null) {
            sp.displayClientMessage(Component.translatable("tip.noellesroles.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (SREPlayerMoodComponent.KEY.get(target).getMood() > SEIZE_SAN_THRESHOLD) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.ma_chen_xu.seize.too_high").withStyle(ChatFormatting.RED), true);
            return false;
        }
        Vec3 flat = new Vec3(lookVec.x, 0, lookVec.z);
        if (flat.lengthSqr() < 1.0e-4) {
            double yawRad = Math.toRadians(sp.getYRot());
            flat = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
        } else {
            flat = flat.normalize();
        }
        ServerLevel sl = sp.serverLevel();
        Vec3 dest = findSafeTeleportPos(sl, target, sp.position().add(flat.scale(1.6)), 1, 2);
        if (dest == null) {
            dest = findSafeTeleportPos(sl, target, sp.position().add(flat.scale(0.8)), 1, 2);
        }
        if (dest == null) {
            dest = findSafeTeleportPos(sl, target, sp.position(), 1, 1);
        }
        if (dest == null) {
            sp.displayClientMessage(Component.translatable("tip.noellesroles.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        target.fallDistance = 0f;
        target.teleportTo(dest.x, dest.y, dest.z);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SEIZE_ROOT_TICKS, 255, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, SEIZE_ROOT_TICKS, 0, false, false, true));
        if (canDrainSan(target)) {
            SREPlayerMoodComponent.KEY.get(target).addMood(-((float) SEIZE_SAN_LOSS / 100));
            accrueSanLoss(SEIZE_SAN_LOSS);
        }
        seizeCooldown = SEIZE_COOLDOWN;
        if (target instanceof ServerPlayer targetSp) {
            targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(3, 40, 10));
            targetSp.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("message.noellesroles.ma_chen_xu.seize.pulled")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
        }
        playSoulDevourExecutionEffects(sl, sp, target);
        sendActivatedTip("seize", ChatFormatting.DARK_RED);
        sp.level().playSound(null, target.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1.0F, 0.8F);
        sync(SYNC_CORE | SYNC_SKILLS | SYNC_COOLDOWNS);
        return true;
    }
    public boolean useParasite() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (parasiteCooldown > 0) {
            sendCooldownTip("parasite", parasiteCooldown);
            return false;
        }
        Vec3 eyePos = sp.getEyePosition();
        Vec3 lookVec = sp.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(PARASITE_RANGE));
        AABB searchArea = new AABB(eyePos, endPos).inflate(1.5);
        Player target = null;
        double closest = Double.MAX_VALUE;
        for (Player p : sp.level().getEntitiesOfClass(Player.class, searchArea)) {
            if (p.equals(sp) || !GameUtils.isPlayerAliveAndSurvival(p) || isKiller(p))
                continue;
            if (parasiteTargets.containsKey(p.getUUID()))
                continue;
            if (!sp.hasLineOfSight(p))
                continue;
            double d = eyePos.distanceTo(p.getEyePosition());
            if (d < closest) {
                closest = d;
                target = p;
            }
        }
        if (target == null) {
            sp.displayClientMessage(Component.translatable("tip.noellesroles.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        parasiteTargets.put(target.getUUID(), PARASITE_DEATH_DELAY);
        sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, PARASITE_INVIS_DURATION, 0, false, false, false));
        if (canDrainSan(target)) {
            SREPlayerMoodComponent.KEY.get(target).addMood(-((float) PARASITE_SAN_LOSS / 100));
            accrueSanLoss(PARASITE_SAN_LOSS);
        }
        parasiteCooldown = PARASITE_COOLDOWN;
        if (target instanceof ServerPlayer targetSp) {
            targetSp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 60, 10));
            targetSp.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("message.noellesroles.ma_chen_xu.parasite.infected")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
        }
        if (sp.level() instanceof ServerLevel sl) {
            Vec3 tp = target.position();
            sl.sendParticles(ParticleTypes.SCULK_CHARGE_POP, tp.x, tp.y + 1.5, tp.z, 25, 0.7, 0.7, 0.7, 0.02);
            sl.playSound(null, target.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0F, 0.6F);
        }
        sendActivatedTip("parasite", ChatFormatting.DARK_RED);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.6F, 1.8F);
        sync(SYNC_CORE | SYNC_SKILLS | SYNC_COOLDOWNS);
        return true;
    }
    public boolean usePush() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        if (pushCooldown > 0) {
            sendCooldownTip("push", pushCooldown);
            return false;
        }
        Vec3 selfPos = sp.position();
        boolean hitAny = false;
        for (Player target : sp.level().players()) {
            if (target.equals(sp) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                continue;
            double dist = selfPos.distanceTo(target.position());
            if (dist > PUSH_RANGE)
                continue;
            Vec3 dir = target.position().subtract(selfPos);
            double hDist = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            if (hDist < 0.01)
                hDist = 0.01;
            Vec3 knockback = new Vec3(dir.x / hDist * PUSH_FORCE, 0.6, dir.z / hDist * PUSH_FORCE);
            target.setDeltaMovement(target.getDeltaMovement().add(knockback));
            target.hurtMarked = true;
            if (target instanceof ServerPlayer targetSp) {
                targetSp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.push.pushed")
                                .withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            hitAny = true;
        }
        if (!hitAny) {
            sp.displayClientMessage(Component.translatable("tip.noellesroles.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        pushCooldown = PUSH_COOLDOWN;
        if (sp.level() instanceof ServerLevel sl) {
            for (int ring = 0; ring < 2; ring++) {
                double r = 2.0 + ring * 2.5;
                int count = 8 + ring * 4;
                for (int i = 0; i < count; i++) {
                    double a = (Math.PI * 2.0 * i) / count;
                    sl.sendParticles(ParticleTypes.POOF, selfPos.x + Math.cos(a) * r, selfPos.y + 1.0,
                            selfPos.z + Math.sin(a) * r, 2, 0.2, 0.3, 0.2, 0.05);
                }
            }
        }
        sendActivatedTip("push", ChatFormatting.DARK_PURPLE);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8F, 1.6F);
        sync(SYNC_COOLDOWNS);
        return true;
    }
    public boolean useEcho() {
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(sp) || sp.hasEffect(ModEffects.SKILL_BANED))
            return false;
        ServerLevel sl = sp.serverLevel();
        if (!echoActive) {
            if (echoCooldown > 0) {
                sendCooldownTip("echo", echoCooldown);
                return false;
            }
            Vec3 lookVec = sp.getViewVector(1.0F);
            Vec3 horiz = new Vec3(lookVec.x, 0, lookVec.z);
            if (horiz.lengthSqr() < 1.0e-4) {
                double yawRad = Math.toRadians(sp.getYRot());
                horiz = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
            } else {
                horiz = horiz.normalize();
            }
            Vec3 safePos = null;
            for (int step = (int) ECHO_TELEPORT_DISTANCE; step >= 2; step--) {
                Vec3 probe = sp.position().add(horiz.scale(step));
                Vec3 candidate = findSafeTeleportPos(sl, sp, probe, 2, 4);
                if (candidate != null) {
                    safePos = candidate;
                    break;
                }
            }
            if (safePos == null) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.echo.no_safe_spot")
                        .withStyle(ChatFormatting.RED), true);
                return false;
            }
            echoRecordedPos = sp.position();
            sp.fallDistance = 0f;
            sp.teleportTo(safePos.x, safePos.y, safePos.z);
            echoActive = true;
            echoReturnTimer = ECHO_RETURN_WINDOW;
            Vec3 pos = sp.position();
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 1.0, pos.z, 30, 0.6, 0.8, 0.6, 0.03);
            sl.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.5, pos.z, 8, 0.3, 0.4, 0.3, 0.02);
            sendActivatedTip("echo", ChatFormatting.AQUA);
            sp.level().playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
            sync(SYNC_COOLDOWNS);
            return true;
        } else {
            Vec3 returnPos = echoRecordedPos;
            echoActive = false;
            echoReturnTimer = 0;
            echoRecordedPos = null;
            if (returnPos == null) {
                echoCooldown = ECHO_COOLDOWN / 2;
                sync(SYNC_COOLDOWNS);
                return false;
            }
            Vec3 safeReturn = isSafeStandingPos(sl, sp, returnPos)
                    ? returnPos
                    : findSafeTeleportPos(sl, sp, returnPos, 2, 3);
            if (safeReturn == null) {
                safeReturn = sp.position();
            }
            echoCooldown = ECHO_COOLDOWN;
            sp.fallDistance = 0f;
            sp.teleportTo(safeReturn.x, safeReturn.y, safeReturn.z);
            Vec3 pos = sp.position();
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 1.0, pos.z, 30, 0.6, 0.8, 0.6, 0.03);
            sl.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.5, pos.z, 8, 0.3, 0.4, 0.3, 0.02);
            int sanGain = 0;
            for (Player target : sl.players()) {
                if (target.equals(sp) || !GameUtils.isPlayerAliveAndSurvival(target) || isKiller(target))
                    continue;
                if (canDrainSan(target) && pos.distanceTo(target.position()) <= 6.0) {
                    SREPlayerMoodComponent.KEY.get(target).addMood(-((float) ECHO_SAN_LOSS / 100));
                    sanGain += ECHO_SAN_LOSS;
                }
            }
            if (sanGain > 0) {
                accrueSanLoss(sanGain);
            }
            sp.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.echo.returned")
                            .withStyle(ChatFormatting.AQUA), true);
            sp.level().playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.6F);
            sync(SYNC_CORE | SYNC_SKILLS | SYNC_COOLDOWNS);
            return true;
        }
    }
    private static Vec3 findSafeTeleportPos(ServerLevel level, Player entity, Vec3 probe, int upSearch, int downSearch) {
        if (!level.getWorldBorder().isWithinBounds(probe.x, probe.z))
            return null;
        int bx = Mth.floor(probe.x);
        int bz = Mth.floor(probe.z);
        int baseY = Mth.floor(probe.y);
        int minY = Math.max(level.getMinBuildHeight(), baseY - downSearch);
        int maxY = Math.min(level.getMaxBuildHeight() - 3, baseY + upSearch);
        for (int fy = maxY; fy >= minY; fy--) {
            BlockPos floorPos = new BlockPos(bx, fy, bz);
            BlockState floorState = level.getBlockState(floorPos);
            VoxelShape floorShape = floorState.getCollisionShape(level, floorPos);
            if (floorShape.isEmpty())
                continue;
            double topY = fy + floorShape.max(Direction.Axis.Y);
            Vec3 candidate = new Vec3(probe.x, topY, probe.z);
            if (isSafeStandingPos(level, entity, candidate)) {
                return candidate;
            }
        }
        return null;
    }
    private static boolean isSafeStandingPos(ServerLevel level, Player entity, Vec3 pos) {
        if (!level.getWorldBorder().isWithinBounds(pos.x, pos.z))
            return false;
        int bx = Mth.floor(pos.x);
        int bz = Mth.floor(pos.z);
        int feetY = Mth.floor(pos.y);
        int headY = Mth.floor(pos.y + Math.max(0.5, entity.getBbHeight() - 0.05));
        BlockPos floorPos = new BlockPos(bx, Mth.floor(pos.y - 0.05), bz);
        if (level.getBlockState(floorPos).getCollisionShape(level, floorPos).isEmpty())
            return false;
        for (int y = feetY; y <= headY; y++) {
            BlockPos checkPos = new BlockPos(bx, y, bz);
            BlockState state = level.getBlockState(checkPos);
            if (!state.getCollisionShape(level, checkPos).isEmpty())
                return false;
            if (level.getFluidState(checkPos).is(FluidTags.LAVA))
                return false;
        }
        AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(pos);
        return level.noCollision(entity, box);
    }
    private void sendActivatedTip(String artId, ChatFormatting color) {
        player.displayClientMessage(Component.translatable("tip.noellesroles.activated.with_name",
                        Component.translatable("hud.noellesroles.ma_chen_xu.skill." + artId)).withStyle(color), true);
    }
    private void sendCooldownTip(String artId, int cooldown) {
        player.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.cooldown",
                        Component.translatable("hud.noellesroles.ma_chen_xu.skill." + artId), cooldown / 20)
                        .withStyle(ChatFormatting.RED), true);
    }
    public String getSelectedArtId() {
        int slot = SREAbilityPlayerComponent.KEY.get(player).getSelectedSkill();
        if (slot < 0 || slot >= ART_ORDER.length)
            slot = 0;
        return ART_ORDER[slot];
    }
    public int getArtCooldown(String artId) {
        return switch (artId) {
            case "veil" -> veilCooldown;
            case "effigy" -> effigyCooldown;
            case "wail" -> wailCooldown;
            case "seize" -> seizeCooldown;
            case "parasite" -> parasiteCooldown;
            case "push" -> pushCooldown;
            case "echo" -> echoCooldown;
            default -> 0;
        };
    }
    public Component getSelectedArtName() {
        return Component.translatable("hud.noellesroles.ma_chen_xu.skill." + getSelectedArtId());
    }
    public Component getNowCooldownText() {
        String artId = getSelectedArtId();
        Component name = Component.translatable("hud.noellesroles.ma_chen_xu.skill." + artId);
        if (!ghostSkills.contains(artId)) {
            return Component.translatable("message.noellesroles.ma_chen_xu.skill_locked", name).withStyle(ChatFormatting.GRAY);
        }
        int cd = getArtCooldown(artId);
        if (cd <= 0) {
            return Component.translatable("message.noellesroles.ma_chen_xu.ready_named",
                    name, Component.keybind("key.noellesroles.ability")).withStyle(ChatFormatting.GREEN);
        }
        return Component.translatable("message.noellesroles.ma_chen_xu.cooldown", name, cd / 20)
                .withStyle(ChatFormatting.YELLOW);
    }
    public void sync(int mask) {
        this.pendingSyncMask |= mask;
        ModComponents.MA_CHEN_XU.sync(this.player);
    }
    public void sync() { sync(SYNC_ALL); }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveMaChenXu()
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            cleanupActiveEffectsOnStop();
            return;
        }
        if (ultimateCooldown > 0)
            ultimateCooldown--;
        processErosion();
        processOtherworldMechanism();
        updateSpeedBonus(otherworldActive ? 0 : permanentSpeedBonus);
        processTurbidRain();
        processEffigy();
        processParasite();
        processEchoTimer();
        if (veilCooldown > 0)
            veilCooldown--;
        if (effigyCooldown > 0)
            effigyCooldown--;
        if (wailCooldown > 0)
            wailCooldown--;
        if (seizeCooldown > 0)
            seizeCooldown--;
        if (parasiteCooldown > 0)
            parasiteCooldown--;
        if (pushCooldown > 0)
            pushCooldown--;
        if (echoCooldown > 0)
            echoCooldown--;
        if (player.level().getGameTime() % 20 == 0) {
            if (!otherworldActive && stage >= 2) {
                int amplifier = 0;
                MobEffectInstance currentSpeed = player.getEffect(MobEffects.MOVEMENT_SPEED);
                if (currentSpeed == null || currentSpeed.getDuration() <= 15 || currentSpeed.getAmplifier() < amplifier) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, amplifier, false, false, false));
                }
            }
            sync(SYNC_CORE | SYNC_COOLDOWNS);
        }
    }
    @Override public void clientTick() {
        if (otherworldActive && otherworldDuration > 1)
            otherworldDuration--;
        if (ultimateCooldown > 1)
            ultimateCooldown--;
        if (veilCooldown > 1)
            veilCooldown--;
        if (effigyCooldown > 1)
            effigyCooldown--;
        if (wailCooldown > 1)
            wailCooldown--;
        if (seizeCooldown > 1)
            seizeCooldown--;
        if (parasiteCooldown > 1)
            parasiteCooldown--;
        if (pushCooldown > 1)
            pushCooldown--;
        if (echoCooldown > 1)
            echoCooldown--;
        if (echoActive && echoReturnTimer > 1)
            echoReturnTimer--;
        if (turbidRainActive && turbidRainDuration > 1)
            turbidRainDuration--;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        int mask = this.pendingSyncMask != 0 ? this.pendingSyncMask : SYNC_ALL;
        this.pendingSyncMask = 0;
        tag.putInt("_mask", mask);
        if ((mask & SYNC_CORE) != 0) {
            tag.putInt("STAGE_2_THRESHOLD", this.STAGE_2_THRESHOLD);
            tag.putInt("STAGE_3_THRESHOLD", this.STAGE_3_THRESHOLD);
            tag.putInt("STAGE_4_THRESHOLD", this.STAGE_4_THRESHOLD);
            tag.putInt("stage", this.stage);
            tag.putInt("totalSanLoss", this.totalSanLoss);
            tag.putBoolean("stage4FreeUltUsed", this.stage4FreeUltUsed);
            tag.putBoolean("permanentShield", this.permanentShield);
            tag.putInt("permanentSpeedBonus", this.permanentSpeedBonus);
        }
        if ((mask & SYNC_SKILLS) != 0) {
            tag.putInt("nowSelectedSkill", this.nowSelectedSkill);
            CompoundTag skillsTag = new CompoundTag();
            for (int i = 0; i < ghostSkills.size(); i++) { skillsTag.putString("skill_" + i, ghostSkills.get(i)); }
            skillsTag.putInt("size", ghostSkills.size());
            tag.put("ghostSkills", skillsTag);
            CompoundTag minorTag = new CompoundTag();
            for (int i = 0; i < minorTricks.size(); i++) { minorTag.putString("mt_" + i, minorTricks.get(i)); }
            minorTag.putInt("size", minorTricks.size());
            tag.put("minorTricks", minorTag);
        }
        if ((mask & SYNC_COOLDOWNS) != 0) {
            tag.putInt("ultimateCooldown", this.ultimateCooldown);
            tag.putInt("veilCooldown", this.veilCooldown);
            tag.putInt("effigyCooldown", this.effigyCooldown);
            tag.putInt("wailCooldown", this.wailCooldown);
            tag.putInt("seizeCooldown", this.seizeCooldown);
            tag.putInt("parasiteCooldown", this.parasiteCooldown);
            tag.putInt("pushCooldown", this.pushCooldown);
            tag.putInt("echoCooldown", this.echoCooldown);
            tag.putBoolean("echoActive", this.echoActive);
            tag.putInt("echoReturnTimer", this.echoReturnTimer);
        }
        if ((mask & SYNC_OTHERWORLD) != 0) {
            tag.putBoolean("otherworldActive", this.otherworldActive);
            tag.putBoolean("hasOpenedOtherworld", this.hasOpenedOtherworld);
            tag.putInt("otherworldTimer", this.otherworldTimer);
            tag.putInt("otherworldDuration", this.otherworldDuration);
            CompoundTag markedTag = new CompoundTag();
            for (int i = 0; i < markedPlayers.size(); i++) { markedTag.putUUID("player_" + i, markedPlayers.get(i)); }
            markedTag.putInt("size", markedPlayers.size());
            tag.put("markedPlayers", markedTag);
        }
        if ((mask & SYNC_TURBID) != 0) {
            tag.putBoolean("turbidRainActive", this.turbidRainActive);
            tag.putInt("turbidRainDuration", this.turbidRainDuration);
            tag.putInt("turbidRainUseCount", this.turbidRainUseCount);
        }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        int mask = tag.contains("_mask") ? tag.getInt("_mask") : SYNC_ALL;
        if ((mask & SYNC_CORE) != 0) {
            this.STAGE_2_THRESHOLD = tag.contains("STAGE_2_THRESHOLD") ? tag.getInt("STAGE_2_THRESHOLD") : 100000;
            this.STAGE_3_THRESHOLD = tag.contains("STAGE_3_THRESHOLD") ? tag.getInt("STAGE_3_THRESHOLD") : 100000;
            this.STAGE_4_THRESHOLD = tag.contains("STAGE_4_THRESHOLD") ? tag.getInt("STAGE_4_THRESHOLD") : 100000;
            this.stage = tag.contains("stage") ? tag.getInt("stage") : 0;
            this.totalSanLoss = tag.contains("totalSanLoss") ? tag.getInt("totalSanLoss") : 0;
            this.stage4FreeUltUsed = tag.contains("stage4FreeUltUsed") && tag.getBoolean("stage4FreeUltUsed");
            this.permanentShield = tag.contains("permanentShield") && tag.getBoolean("permanentShield");
            this.permanentSpeedBonus = tag.contains("permanentSpeedBonus") ? tag.getInt("permanentSpeedBonus") : 0;
        }
        if ((mask & SYNC_SKILLS) != 0) {
            this.nowSelectedSkill = tag.contains("nowSelectedSkill") ? tag.getInt("nowSelectedSkill") : 0;
            this.ghostSkills.clear();
            if (tag.contains("ghostSkills")) {
                CompoundTag skillsTag = tag.getCompound("ghostSkills");
                int size = skillsTag.getInt("size");
                for (int i = 0; i < size; i++) {
                    String skill = skillsTag.getString("skill_" + i);
                    if (!skill.isEmpty())
                        this.ghostSkills.add(skill);
                }
            }
            this.minorTricks.clear();
            if (tag.contains("minorTricks")) {
                CompoundTag minorTag = tag.getCompound("minorTricks");
                int size = minorTag.getInt("size");
                for (int i = 0; i < size; i++) {
                    String mt = minorTag.getString("mt_" + i);
                    if (!mt.isEmpty())
                        this.minorTricks.add(mt);
                }
            }
        }
        if ((mask & SYNC_COOLDOWNS) != 0) {
            this.ultimateCooldown = tag.contains("ultimateCooldown") ? tag.getInt("ultimateCooldown") : 0;
            this.veilCooldown = tag.contains("veilCooldown") ? tag.getInt("veilCooldown") : 0;
            this.effigyCooldown = tag.contains("effigyCooldown") ? tag.getInt("effigyCooldown") : 0;
            this.wailCooldown = tag.contains("wailCooldown") ? tag.getInt("wailCooldown") : 0;
            this.seizeCooldown = tag.contains("seizeCooldown") ? tag.getInt("seizeCooldown") : 0;
            this.parasiteCooldown = tag.contains("parasiteCooldown") ? tag.getInt("parasiteCooldown") : 0;
            this.pushCooldown = tag.contains("pushCooldown") ? tag.getInt("pushCooldown") : 0;
            this.echoCooldown = tag.contains("echoCooldown") ? tag.getInt("echoCooldown") : 0;
            this.echoActive = tag.contains("echoActive") && tag.getBoolean("echoActive");
            this.echoReturnTimer = tag.contains("echoReturnTimer") ? tag.getInt("echoReturnTimer") : 0;
        }
        if ((mask & SYNC_OTHERWORLD) != 0) {
            this.otherworldActive = tag.contains("otherworldActive") && tag.getBoolean("otherworldActive");
            this.hasOpenedOtherworld = tag.contains("hasOpenedOtherworld") && tag.getBoolean("hasOpenedOtherworld");
            this.otherworldTimer = tag.contains("otherworldTimer") ? tag.getInt("otherworldTimer") : 0;
            this.otherworldDuration = tag.contains("otherworldDuration") ? tag.getInt("otherworldDuration") : 0;
            this.markedPlayers.clear();
            if (tag.contains("markedPlayers")) {
                CompoundTag markedTag = tag.getCompound("markedPlayers");
                int size = markedTag.getInt("size");
                for (int i = 0; i < size; i++) {
                    if (markedTag.contains("player_" + i))
                        this.markedPlayers.add(markedTag.getUUID("player_" + i));
                }
            }
        }
        if ((mask & SYNC_TURBID) != 0) {
            this.turbidRainActive = tag.contains("turbidRainActive") && tag.getBoolean("turbidRainActive");
            this.turbidRainDuration = tag.contains("turbidRainDuration") ? tag.getInt("turbidRainDuration") : 0;
            this.turbidRainUseCount = tag.contains("turbidRainUseCount") ? tag.getInt("turbidRainUseCount") : 0;
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
