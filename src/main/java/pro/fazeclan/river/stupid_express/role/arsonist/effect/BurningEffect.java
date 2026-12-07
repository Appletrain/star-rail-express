// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.arsonist.effect;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.flag.FeatureFlagSet;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEEffects;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
import java.util.UUID;
public class BurningEffect extends MobEffect {
    public BurningEffect() { super(MobEffectCategory.HARMFUL, 0xFF6A00); }
    @Override public boolean isEnabled(FeatureFlagSet featureFlagSet) { return true; }
    @Override public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return true; }
    @Override public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!(entity.level() instanceof ServerLevel serverLevel)) { return super.applyEffectTick(entity, amplifier); }
        if (entity instanceof ServerPlayer victim) {
            SREGameWorldComponent gwc = SREGameWorldComponent.KEY.getNullable(serverLevel);
            if (gwc == null || !gwc.isRunning() || !GameUtils.isPlayerAliveAndSurvival(victim)) {
                victim.setRemainingFireTicks(0);
                DousedPlayerComponent doused = DousedPlayerComponent.KEY.getNullable(victim);
                if (doused != null) { doused.setBurningKiller(null); }
                return false;
            }
            victim.setRemainingFireTicks(40);
            MobEffectInstance instance = victim.getEffect(SEEffects.BURNING);
            if (instance != null && instance.getDuration() <= 1) { scheduleBurnDeath(victim); }
        } else {
            entity.setRemainingFireTicks(40);
        }
        return super.applyEffectTick(entity, amplifier);
    }
    private void scheduleBurnDeath(ServerPlayer victim) {
        if (victim.getServer() == null) { return; }
        DousedPlayerComponent doused = DousedPlayerComponent.KEY.getNullable(victim);
        UUID killerId = doused != null ? doused.getBurningKiller() : null;
        if (doused != null) { doused.setBurningKiller(null); }
        victim.getServer().execute(() -> {
            SREGameWorldComponent gwc = SREGameWorldComponent.KEY.getNullable(victim.serverLevel());
            if (gwc == null || !gwc.isRunning() || !GameUtils.isPlayerAliveAndSurvival(victim)) {
                victim.setRemainingFireTicks(0);
                return;
            }
            ServerPlayer killer = killerId != null && victim.getServer() != null
                    ? victim.getServer().getPlayerList().getPlayer(killerId)
                    : null;
            victim.setRemainingFireTicks(0);
            GameUtils.killPlayer(victim, true, killer, StupidExpress.id("ignited"));
        });
    }
}
