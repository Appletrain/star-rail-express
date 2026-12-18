// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.magnate;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
public class MagnatePassiveIncomeHandler {
    private static final int PASSIVE_INCOME_INTERVAL_TICKS = 1200;
    private static final int PASSIVE_INCOME_AMOUNT = 25;
    public static void init() { ServerTickEvents.END_SERVER_TICK.register(MagnatePassiveIncomeHandler::onServerTick); }
    private static void onServerTick(MinecraftServer server) {
        long gameTime = server.overworld().getGameTime();
        if (gameTime % PASSIVE_INCOME_INTERVAL_TICKS != 0) { return; }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.serverLevel());
            WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(player.serverLevel());
            if (!modifierComponent.isModifier(player, SEModifiers.MAGNATE)) { continue; }
            SRERole role = gameWorld.getRole(player);
            if (role == null) { continue; }
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            shop.award(PASSIVE_INCOME_AMOUNT, LedgerCategory.ROLE_PASSIVE_INCOME);
            shop.sync();
        }
    }
}
