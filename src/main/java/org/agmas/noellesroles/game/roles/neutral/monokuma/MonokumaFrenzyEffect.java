// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.monokuma;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.flag.FeatureFlagSet;
import org.agmas.noellesroles.Noellesroles;
public class MonokumaFrenzyEffect extends MobEffect {
    public MonokumaFrenzyEffect() {
        super(MobEffectCategory.HARMFUL, 0x808080);
        this.addAttributeModifier(Attributes.MOVEMENT_SPEED, Noellesroles.id("monokuma_frenzy_slow"), -0.20,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
    }
    @Override public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return true; }
    @Override public boolean isEnabled(FeatureFlagSet featureFlagSet) { return true; }
    @Override public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        return super.applyEffectTick(entity, amplifier);
    }
}
