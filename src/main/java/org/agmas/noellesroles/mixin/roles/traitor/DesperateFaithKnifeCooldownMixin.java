// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.traitor;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
@Mixin(KnifeStabPayload.Receiver.class)
public class DesperateFaithKnifeCooldownMixin {
    @ModifyArg(method = "receive", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemCooldowns;addCooldown(Lnet/minecraft/world/item/Item;I)V",
            ordinal = 0), index = 1)
    private int modifyKnifeCooldown(int cooldown, @Local(argsOnly = true) ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        if (player == null) { return cooldown; }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(player.serverLevel());
        if (modifiers != null
                && modifiers.isModifier(player.getUUID(), TraitorAndModifiers.DESPERATE_FAITH)
                && TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.contains(player.getUUID())) {
            return Math.max(1, cooldown / 2);
        }
        return cooldown;
    }
}
