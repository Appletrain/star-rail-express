// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.flag.FeatureFlagSet;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.agmas.noellesroles.content.effects.NoCollideEffect;
import org.agmas.noellesroles.content.effects.PuppetWanderEffect;
import org.agmas.noellesroles.content.effects.SimpleMobEffect;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.backworld.BackworldOutlineEffectSync;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistBackworldEffectSync;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithDimensionEffectSync;
public class ModEffects {
    public static final Holder<MobEffect> SHOP_BANNED = register("shop_banned",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    public static final Holder<MobEffect> CCA_FREEZED = register("cca_freezed",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    public static final Holder<MobEffect> SKILL_FREEZED = register("skill_freezed",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    public static final Holder<MobEffect> SKILL_BANED = register("skill_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> INVENTORY_BANED = register("inventory_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> EAT_MEAT_FOOD = register("eat_meat_food",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> NEXT_SKILL_BANED = register("next_skill_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> TAROT_ASSEMBLY = register("tarot_assembly",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    public static final Holder<MobEffect> BLACK_MONITOR = register("black_monitor",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> GHOST_STATE = register("ghost_state",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF) {
                @Override public boolean shouldApplyEffectTickThisTick(int i, int j) { return true; }
                @Override public boolean applyEffectTick(LivingEntity livingEntity, int i) {
                    if (livingEntity instanceof ServerPlayer serverPlayer) {
                        GhostStateComponent ghostStateComponent = GhostStateComponent.KEY.get(serverPlayer);
                        if (!ghostStateComponent.isGhostState()) {
                            ghostStateComponent.isGhost = true;
                            ghostStateComponent.sync();
                        }
                    }
                    return super.applyEffectTick(livingEntity, i);
                }
            });
    public static final Holder<MobEffect> MOVE_BANED = register("move_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF) {
                @Override public boolean applyEffectTick(LivingEntity livingEntity, int amplifier) {
                    return super.applyEffectTick(livingEntity, amplifier);
                }
            });
    public static final Holder<MobEffect> TURN_BANED = register("turn_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> USED_BANED = register("used_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> PUPPET_WANDER = register("puppet_wander", new PuppetWanderEffect());
    public static final Holder<MobEffect> TIME_STOP = register("time_stop", new TimeStopEffect());
    public static final Holder<MobEffect> NO_COLLIDE = register("no_collide", new NoCollideEffect());
    public static final Holder<MobEffect> SAFE_TIME = register("safe_time", new NoCollideEffect());
    public static final Holder<MobEffect> GHOST_CURSE = register("ghost_curse",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8B0000) {
                @Override public boolean shouldApplyEffectTickThisTick(int i, int j) { return true; }
                @Override public boolean isEnabled(FeatureFlagSet featureFlagSet) { return true; }
                @Override public boolean applyEffectTick(LivingEntity livingEntity, int amplifier) {
                    if (livingEntity.level() instanceof ServerLevel serverLevel) {
                        BlockPos blockPos = livingEntity.blockPosition().above(1);
                        serverLevel.sendParticles(DustParticleOptions.REDSTONE, (double) blockPos.getX(),
                                (double) blockPos.getY(), (double) blockPos.getZ(), 14, (double) 0.6F, (double) 0.6F,
                                (double) 0.6F, 0.4d);
                    }
                    if (livingEntity.level().getGameTime() % 20 == 0)
                        livingEntity.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 40, 5, true, false, false
                        ));
                    return super.applyEffectTick(livingEntity, amplifier);
                }
            });
    public static final Holder<MobEffect> OTHERWORLD_AURA = register("otherworld_aura",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x4B0082));
    public static final Holder<MobEffect> NOSTALGIST_BACKWORLD = register("nostalgist_backworld",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xBFBFBF));
    public static final Holder<MobEffect> BACKWORLD_OUTLINE = register("backworld_outline",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x7FE7E0));
    public static final Holder<MobEffect> WRAITH_DIMENSION = register("wraith_dimension",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x315B7C));
    public static final Holder<MobEffect> WRAITH_MANIFEST = register("wraith_manifest",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x8FD6FF));
    public static final Holder<MobEffect> FOOTSTEP_VANISH = register("footstep_vanish",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9E9E9E));
    public static final Holder<MobEffect> MOOD_DRAIN_REDUCTION = register("mood_drain_reduction",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x63D5A5));
    public static final Holder<MobEffect> MOOD_DRAIN_IMMUNITY = register("mood_drain_immunity",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x2CC36B));
    public static final Holder<MobEffect> MOOD_REGENERATION = register("mood_regeneration",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7AF2D2));
    public static final Holder<MobEffect> INVINCIBLE = register("invincible",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7AF2D2));
    public static final Holder<MobEffect> INFINITE_STAMINA = register("infinite_stamina",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xF6C95A));
    public static final Holder<MobEffect> STAMINA_BOOST = register("stamina_boost",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xE7A945));
    public static final Holder<MobEffect> STAMINA_RECOVERY = register("stamina_recovery",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xFFD97D));
    public static final Holder<MobEffect> LOW_SAN_SHADER_RESISTANCE = register("low_san_shader_resistance",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xA9D6FF));
    public static final Holder<MobEffect> FAIRYLAND_FILTER = register("fairyland_filter",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xB7F7FF));
    public static final Holder<MobEffect> AFTERLIFE_FILTER = register("afterlife_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xD7D7D7));
    public static final Holder<MobEffect> DREAMCORE_FILTER = register("dreamcore_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFC0F5));
    public static final Holder<MobEffect> BACKROOMS_FILTER = register("backrooms_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xD9C86B));
    public static final Holder<MobEffect> PLAYER_ISOLATION = register("player_isolation",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6A5ACD));
    public static final Holder<MobEffect> HEAVY_METAL_VOICE = register("heavy_metal_voice",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x505050));
    public static final Holder<MobEffect> VOICE_RANGE_BOOST = register("voice_range_boost",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x8FD3FF));
    public static final Holder<MobEffect> VOICE_ECHO = register("voice_echo",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xCBB6FF));
    public static final Holder<MobEffect> VOICE_SILENCE = register("voice_silence",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x808080));
    public static final Holder<MobEffect> VOICE_BEEP = register("voice_beep",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFD700));
    public static final Holder<MobEffect> VOICE_ROBOT = register("voice_robot",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x00CED1));
    public static final Holder<MobEffect> VOICE_HELMET = register("voice_helmet",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9E9E9E));
    public static final Holder<MobEffect> VOICE_UNDERWATER = register("voice_underwater",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x1E90FF));
    public static final Holder<MobEffect> VOICE_REVERB = register("voice_reverb",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xB0E0E6));
    public static final Holder<MobEffect> VOICE_SYNTH = register("voice_synth",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF69B4));
    public static final Holder<MobEffect> VOICE_DISTORTION = register("voice_distortion",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF4500));
    public static final Holder<MobEffect> VOICE_CHORUS = register("voice_chorus",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x7FFF00));
    public static final Holder<MobEffect> VOICE_TREMOLO = register("voice_tremolo",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFF00));
    public static final Holder<MobEffect> VOICE_STUTTER = register("voice_stutter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF00FF));
    public static final Holder<MobEffect> VOICE_REVERSE = register("voice_reverse",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x8A2BE2));
    public static final Holder<MobEffect> VOICE_HELIUM = register("voice_helium",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9FE0FF));
    public static final Holder<MobEffect> CHAT_BAN = register("chat_ban",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x666666));
    public static final Holder<MobEffect> MONOKUMA_FRENZY = register("monokuma_frenzy",
            new org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaFrenzyEffect());
    public static final Holder<MobEffect> DISGUISE = register("disguise",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x7B68EE));
    public static final Holder<MobEffect> TIME_REWIND_DAZE = register("time_rewind_daze",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8A6BFF));
    public static final Holder<MobEffect> TIME_STOP_FILTER = register("time_stop_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    public static final Holder<MobEffect> EERIE_DOMAIN = register("eerie_domain",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6A5ACD));
    public static final Holder<MobEffect> VISION_FOG = register("vision_fog",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x55667A));
    public static final Holder<MobEffect> TWO_DIMENSIONAL_CAMERA = register("two_dimensional_camera",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x87CEFA));
    public static final Holder<MobEffect> TWO_DIMENSIONAL_CAMERA_DISTANCE = register("two_dimensional_camera_distance",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xB3E5FC));
    public static final Holder<MobEffect> POINTER = register("pointer", new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFE082));
    public static final Holder<MobEffect> HAKONIWA_VISION = register("hakoniwa_vision",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9CCFB8));
    public static final Holder<MobEffect> TREMBLE = register("tremble", new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8B1A1A));
    public static float getVisionFogDistance(int amplifier) { return 2.0f + Math.max(0, amplifier) * 3.0f; }
    public static float getTwoDimensionalCameraDistance(int amplifier) {
        return Mth.clamp(2.0f + Math.max(0, amplifier) * 3.0f, 8.0f, 64.0f);
    }
    private static Holder<MobEffect> register(String id, MobEffect statusEffect) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Noellesroles.id(id), statusEffect);
    }
    private static int getAmplifier(LivingEntity entity, Holder<MobEffect> effect) {
        MobEffectInstance instance = entity.getEffect(effect);
        return instance != null ? instance.getAmplifier() : -1;
    }
    public interface MoodDrain { float apply(LivingEntity entity, float base); }
    private static final java.util.List<MoodDrain> DRAIN_RULES = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerMoodDrain(MoodDrain rule) { DRAIN_RULES.add(rule); }
    public static float getMoodDrainMultiplier(LivingEntity entity) {
        float multiplier = baseMoodDrain(entity);
        for (var rule : DRAIN_RULES) multiplier = rule.apply(entity, multiplier);
        return multiplier;
    }
    private static float baseMoodDrain(LivingEntity entity) {
        if (entity.hasEffect(MOOD_DRAIN_IMMUNITY)) { return 0f; }
        int amp = getAmplifier(entity, MOOD_DRAIN_REDUCTION);
        if (amp < 0) { return 1f; }
        return Mth.clamp(1f - 0.3f * (amp + 1), 0f, 1f);
    }
    public static float getMoodRegenPerTick(LivingEntity entity) {
        int amp = getAmplifier(entity, MOOD_REGENERATION);
        if (amp < 0) { return 0f; }
        return 0.005f * (amp + 1);
    }
    public static boolean hasInfiniteStamina(LivingEntity entity) { return entity.hasEffect(INFINITE_STAMINA); }
    public static float getStaminaCapacityMultiplier(LivingEntity entity) {
        int amp = getAmplifier(entity, STAMINA_BOOST);
        float base = amp < 0 ? 1f : 1f + 0.35f * (amp + 1);
        return PlayerRuleEvents.MODIFY_STAMINA.invoker().modify(entity, PlayerRuleEvents.Stamina.CAPACITY, base);
    }
    public static float getStaminaRecoveryMultiplier(LivingEntity entity) {
        int amp = getAmplifier(entity, STAMINA_RECOVERY);
        float base = amp < 0 ? 1f : 1f + 0.75f * (amp + 1);
        return PlayerRuleEvents.MODIFY_STAMINA.invoker().modify(entity, PlayerRuleEvents.Stamina.RECOVERY, base);
    }
    public static float getLowSanShaderResistance(LivingEntity entity) {
        int amp = getAmplifier(entity, LOW_SAN_SHADER_RESISTANCE);
        if (amp < 0) { return 0f; }
        return Mth.clamp(0.25f * (amp + 1), 0f, 1f);
    }
    public static float getHeavyMetalPitchRatio(LivingEntity entity) {
        int amp = getAmplifier(entity, HEAVY_METAL_VOICE);
        if (amp < 0) { return 1f; }
        return Mth.clamp(1f - 0.15f * (amp + 1), 0.4f, 1f);
    }
    public static float getVoiceRangeMultiplier(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_RANGE_BOOST);
        if (amp < 0) { return 1f; }
        return 1f + (amp + 1);
    }
    public static int getVoiceEchoCount(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_ECHO);
        if (amp < 0) { return 0; }
        return Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceHelmetLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_HELMET);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceUnderwaterLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_UNDERWATER);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceReverbLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_REVERB);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceSynthLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_SYNTH);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceDistortionLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_DISTORTION);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceChorusLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_CHORUS);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceTremoloLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_TREMOLO);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceStutterLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_STUTTER);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceReverseLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_REVERSE);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static int getVoiceHeliumLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_HELIUM);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }
    public static boolean pierceDeath = false;
    public static void init() {
        org.agmas.noellesroles.voice.VoiceEffectSync.init();
        io.wifi.starrailexpress.content.item.DisguiseEffectSync.init();
        org.agmas.noellesroles.init.FootstepVanishEffectSync.init();
        NostalgistBackworldEffectSync.init();
        BackworldOutlineEffectSync.init();
        WraithDimensionEffectSync.init();
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (pierceDeath) {
                pierceDeath = false;
                return true;
            }
            if (deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)) { return true; }
            if (player.hasEffect(ModEffects.INVINCIBLE)) {
                var gameComponent = SREGameWorldComponent.KEY.get(player.level());
                if (gameComponent.isRole(killer, TMMRoles.LOOSE_END)) { return true; }
                return false;
            }
            if (deathReason.equals(Noellesroles.id("bomb_death")))
                return true;
            if (player.hasEffect(ModEffects.TAROT_ASSEMBLY)) {
                if (player.position().z >= 19000)
                    return false;
            }
            return true;
        });
    }
    public static MobEffectInstance of(Holder<MobEffect> holder, int time, int amplifier, boolean ambient,
            boolean showParticles, boolean showIcon) {
        return new MobEffectInstance(new MobEffectInstance(holder, time, amplifier, ambient, showParticles, showIcon
        ));
    }
}
