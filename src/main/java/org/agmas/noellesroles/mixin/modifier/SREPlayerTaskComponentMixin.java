// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.modifier;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
@Mixin(SREPlayerTaskComponent.class)
public abstract class SREPlayerTaskComponentMixin {
    private static final ConcurrentHashMap<UUID, Long> WORKAHOLIC_START_TIME = new ConcurrentHashMap<>();
    @Inject(method = "serverTick", at = @At(value = "FIELD", target = "Lio/wifi/starrailexpress/cca/SREPlayerTaskComponent;nextTaskTimer:I", ordinal = 0, shift = At.Shift.AFTER))
    public void onWorkaholicTaskRefresh(CallbackInfo ci) {
        SREPlayerTaskComponent self = (SREPlayerTaskComponent) (Object) this;
        if (self.getPlayer() instanceof ServerPlayer player) {
            if (self.nextTaskTimer > 2) {
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
                if (modifiers.isModifier(player.getUUID(), TraitorAndModifiers.WORKAHOLIC)) {
                    long currentGameTime = player.serverLevel().getGameTime();
                    UUID uuid = player.getUUID();
                    if (!WORKAHOLIC_START_TIME.containsKey(uuid)) {
                        WORKAHOLIC_START_TIME.put(uuid, currentGameTime);
                    } else {
                        long startTime = WORKAHOLIC_START_TIME.get(uuid);
                        long elapsed = currentGameTime - startTime;
                        if (elapsed >= 20) {
                            WORKAHOLIC_START_TIME.remove(uuid);
                            self.nextTaskTimer = (int) (self.nextTaskTimer * 0.5);
                            self.nextTaskTimer = Math.max(self.nextTaskTimer, 1);
                        }
                    }
                }
            }
        }
    }
}
