// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.modifier;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.events.OnShopPurchase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;
import java.util.UUID;
@Mixin(SREPlayerShopComponent.class)
public class StingyPurchaseMixin {
    @WrapOperation(method = "tryBuy", at = @At(value = "INVOKE",
            target = "Lio/wifi/starrailexpress/api/replay/GameReplayManager;recordStoreBuy(Ljava/util/UUID;Lnet/minecraft/resources/ResourceLocation;II)V"))
    private void onPurchaseSuccess(GameReplayManager instance, UUID playerUuid, ResourceLocation itemBought,
            int amount, int price, Operation<Void> original, @Local(argsOnly = true) int index) {
        original.call(instance, playerUuid, itemBought, amount, price);
        SREPlayerShopComponent self = (SREPlayerShopComponent) (Object) this;
        Player player = self.getPlayer();
        if (!(player instanceof ServerPlayer sp)) return;
        try {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(sp.serverLevel());
            if (gameWorld == null || !gameWorld.isRunning()) return;
            var role = gameWorld.getRole(sp);
            if (role == null || !GameUtils.isPlayerAliveAndSurvival(sp)) return;
            List<ShopEntry> entries = ShopContent.getShopEntries(role.getIdentifier());
            if (entries != null && index >= 0 && index < entries.size()) {
                ShopEntry entry = entries.get(index);
                OnShopPurchase.EVENT.invoker().onPurchase(sp, entry, price);
            }
        } catch (Exception ignored) {
        }
    }
}
