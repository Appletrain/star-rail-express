// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.nostalgist;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(KnifeStabPayload.Receiver.class)
public class NostalgistKnifeImmuneMixin {
    @Inject(method = "receive", at = @At("HEAD"), cancellable = true)
    private void noe$nostalgistMeleeImmune(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer attacker = context.player();
        if (attacker == null) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.serverLevel());
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        if (attacker.serverLevel().getEntity(payload.target()) instanceof ServerPlayer target) {
            NostalgistPlayerComponent comp = NostalgistPlayerComponent.KEY.getNullable(target);
            if (comp != null && comp.isActiveBackWorld()) { ci.cancel(); }
        }
    }
}
