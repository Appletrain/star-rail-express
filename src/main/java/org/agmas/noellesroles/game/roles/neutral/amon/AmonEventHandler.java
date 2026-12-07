// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.amon;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.role.ModRoles;
public final class AmonEventHandler {
    private AmonEventHandler() {}
    public static void register() {
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> allowDeath(player, deathReason));
        AllowShootRevolverDrop.EVENT.register((shooter, target) -> {
            if (!(shooter instanceof ServerPlayer amon)) return TrueFalseResult.PASS;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
            if (game.isRunning() && game.isRole(amon, ModRoles.AMON)) { return TrueFalseResult.FALSE; }
            return TrueFalseResult.PASS;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer amon)) return;
            AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(amon);
            if (comp != null) { comp.cleanupOnDeathOrDisconnect(); }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null) return;
            AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(sp);
            if (comp != null) { comp.cleanupOnDeathOrDisconnect(); }
        });
        ModdedRoleRemoved.EVENT.register((player, oldRole) -> {
            if (ModRoles.AMON.equals(oldRole) && player instanceof ServerPlayer amon) {
                AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(amon);
                if (comp != null) { comp.clear(); }
            }
        });
    }
    private static boolean allowDeath(Player player, ResourceLocation deathReason) {
        if (!(player instanceof ServerPlayer amon)) return true;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (!game.isRunning() || !game.isRole(amon, ModRoles.AMON)) return true;
        AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(amon);
        if (comp == null) return true;
        if (deathReason != null && (deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                || deathReason.equals(GameConstants.DeathReasons.DISCONNECT)
                || deathReason.equals(GameConstants.DeathReasons.DEATH_AFK))) {
            comp.cleanupOnDeathOrDisconnect();
            return true;
        }
        if (comp.finalePhase) {
            if (comp.tryFinaleEscape()) { return false; }
            comp.cleanupOnDeathOrDisconnect();
            return true;
        }
        if (comp.tryDeathTransfer()) { return false; }
        comp.cleanupOnDeathOrDisconnect();
        return true;
    }
}
