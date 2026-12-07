// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.modifier.taxed;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.modifier.NRModifiers;
public final class TaxedModifier {
    private TaxedModifier() {
    }
    private static final float COIN_REDUCTION = 0.25f;
    public static void init() {
    }
    public static int applyTax(int amount) {
        if (amount <= 0) { return amount; }
        return (int) Math.floor(amount * (1.0f - COIN_REDUCTION));
    }
    public static boolean shouldApplyTax(ServerPlayer player) {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        net.minecraft.server.level.ServerLevel world = player.serverLevel();
        var gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning()) { return false; }
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(world);
        return worldModifierComponent.isModifier(player, NRModifiers.TAXED);
    }
}
