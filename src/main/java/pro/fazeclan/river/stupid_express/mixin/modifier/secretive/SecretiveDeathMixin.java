// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.mixin.modifier.secretive;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.secretive.cca.SecretiveComponent;
@Mixin(ServerPlayer.class)
public class SecretiveDeathMixin {
    @Inject(method = "die", at = @At("TAIL"))
    private void onDeath(DamageSource damageSource, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        var worldModifier = WorldModifierComponent.KEY.getNullable(player.level());
        if (worldModifier == null || !worldModifier.isModifier(player, SEModifiers.SECRETIVE))
            return;
        SecretiveComponent secretiveComponent = SecretiveComponent.KEY.getNullable(player);
        if (secretiveComponent != null && secretiveComponent.isSecretive()) {
            ServerLevel serverLevel = player.serverLevel();
            serverLevel.getServer().execute(() -> {
                serverLevel.getAllEntities().forEach(entity -> {
                    if (entity instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity body) {
                        if (body.getPlayerUuid() != null && body.getPlayerUuid().equals(player.getUUID())) {
                            body.setCustomName(Component.literal("???"));
                            body.setCustomNameVisible(true);
                        }
                    }
                });
            });
        }
    }
}
