// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.ma_chen_xu;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class MaChenXuEventHandler {
    public static final int HIT_SELF_LOCK_TICKS = 30;
    public static final int GHOST_CURSE_DURATION = 45 * 20;
    public static void register() {
        AfterShieldAllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim == null || victim.level().isClientSide())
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
                if (compc.otherworldActive) { return false; }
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
