// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import net.minecraft.world.effect.MobEffects;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import java.util.ArrayList;
public class ExtraEffectRole extends NormalRole {
    public ArrayList<MobEffectInstance> playerEffects = new ArrayList<>();
    public ExtraEffectRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime, ArrayList<MobEffectInstance> playerEffects) {
        this(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        this.playerEffects.addAll(playerEffects);
    }
    public ExtraEffectRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime, MobEffectInstance playerEffects) {
        this(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        this.playerEffects.add(playerEffects);
    }
    public ExtraEffectRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    public ArrayList<MobEffectInstance> getEffects() { return playerEffects; }
    public ExtraEffectRole removeEffect(MobEffectInstance effect) {
        playerEffects.remove(effect);
        return this;
    }
    public ExtraEffectRole addEffect(MobEffectInstance effect) {
        playerEffects.add(effect);
        return this;
    }
    public MobEffectInstance getNewEffectInstance(MobEffectInstance instance) { return new MobEffectInstance(instance); }
    @Override public void serverTick(ServerPlayer player) {
        int threshold = RoundRules.active().invisibilityRefreshTicks();
        if (threshold > 0 && player.isAlive()) {
            for (var effect : playerEffects) {
                if (effect.getEffect() != MobEffects.INVISIBILITY) continue;
                var current = player.getEffect(MobEffects.INVISIBILITY);
                if (current == null || current.getDuration() < threshold) player.addEffect(getNewEffectInstance(effect));
            }
        }
        if (player.level().getGameTime() % 20 == 0) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                for (var eff : playerEffects) {
                    if (!player.hasEffect(eff.getEffect()) || player.getEffect(eff.getEffect()).getDuration() <= 21) {
                        player.addEffect(getNewEffectInstance(eff));
                    }
                }
            }
        }
    }
}
