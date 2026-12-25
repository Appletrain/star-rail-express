// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.ma_chen_xu;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.role.RoleRuntime;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.rules.ArmorRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class MaChenXuEventHandler {
    public static final int HIT_SELF_LOCK_TICKS = 30;
    public static final int GHOST_CURSE_DURATION = 45 * 20;

    static boolean bypassesOtherworldProtection(ResourceLocation deathReason) {
        if (deathReason == null) return false;
        return ArmorRules.bypassesPsychoArmor(deathReason)
                || GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)
                || GameConstants.DeathReasons.DISCONNECT.equals(deathReason)
                || GameConstants.DeathReasons.DEATH_AFK.equals(deathReason);
    }

    public static void register() {
        // SRE eliminations bypass vanilla damage. Veto them before either kind of shield is spent,
        // while keeping voodoo, lover, arsonist, and system eliminations lethal.
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer player)) return true;
            if (bypassesOtherworldProtection(deathReason)) return true;
            var game = SREGameWorldComponent.KEY.get(player.level());
            return !game.isRunning() || !game.isRole(player, ModRoles.MA_CHEN_XU) || !RoleRuntime.inOtherworld(player);
        });
        AfterShieldAllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim == null || victim.level().isClientSide())
                return true;
            if (bypassesOtherworldProtection(deathReason))
                return true;
            SREGameWorldComponent sreGameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (sreGameWorldComponent == null || !sreGameWorldComponent.isRunning())
                return true;
            if (sreGameWorldComponent.isRole(victim, ModRoles.MA_CHEN_XU)) {
                var compc = MaChenXuPlayerComponent.KEY.get(victim);
                if (compc.permanentShield) {
                    compc.permanentShield = false;
                    compc.sync();
                    SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                    victim.displayClientMessage(Component.translatable("message.noellesroles.ma_chen_xu.trigger_shield")
                            .withStyle(ChatFormatting.GOLD), true);
                    return false;
                }
            }
            return true;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim == null || victim.level().isClientSide())
                return;
            SREGameWorldComponent sreGameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (sreGameWorldComponent == null || !sreGameWorldComponent.isRunning())
                return;
            if (sreGameWorldComponent.isRole(victim, ModRoles.MA_CHEN_XU)) {
                var compc = MaChenXuPlayerComponent.KEY.getNullable(victim);
                if (compc != null) {
                    compc.cleanupActiveEffectsOnStop();
                }
                if (sreGameWorldComponent.isSkillAvailable) {
                    RoleUtils.changeRole(victim, TMMRoles.DISCOVERY_CIVILIAN);
                }
            }
        });
    }
}
