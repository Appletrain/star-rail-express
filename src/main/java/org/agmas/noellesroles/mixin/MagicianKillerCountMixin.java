// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import java.util.List;
@Mixin(io.wifi.starrailexpress.game.modes.SREMurderGameMode.class)
public class MagicianKillerCountMixin {
    @ModifyArgs(
        method = "assignRole", at = @At(value = "INVOKE",
            target = "Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking;send(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"
        )
    )
    private static void modifyAnnounceWelcomePayload(Args args, ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        args.get(0);
        Object payload = args.get(1);
        if (payload instanceof AnnounceWelcomePayload announcePayload) {
            long magicianCount = players.stream().filter(p -> gameWorldComponent.isRole(p, ModRoles.MAGICIAN)).count();
            if (magicianCount > 0) {
                int originalKillers = announcePayload.killers();
                int modifiedKillers = originalKillers + (int) magicianCount;
                AnnounceWelcomePayload modifiedPayload = new AnnounceWelcomePayload(announcePayload.role(), modifiedKillers,
                    announcePayload.targets()
                );
                args.set(1, modifiedPayload);
            }
        }
    }
}
