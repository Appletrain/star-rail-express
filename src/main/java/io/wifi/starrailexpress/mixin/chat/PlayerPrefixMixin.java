// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.chat;
import net.exmo.sre.nametag.NameTagInventoryComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Player.class)
public class PlayerPrefixMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void sre$prefix(CallbackInfoReturnable<Component> cir) {
        Player player = (Player) (Object) this;
        if (!(player instanceof ServerPlayer) && !io.wifi.starrailexpress.contract.record.TitleProviderSpi.EVENT.invoker().publicTitle()) return;
        var tags = NameTagInventoryComponent.KEY.maybeGet(player).orElse(null);
        if (tags == null) return;
        MutableComponent prefix = tags.generate();
        Component base = cir.getReturnValue() == null ? player.getName() : cir.getReturnValue();
        if (prefix != null && !base.getString().startsWith(prefix.getString().trim())) cir.setReturnValue(prefix.append(base));
    }
}
