// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.allergist;

import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.allergist.cca.AllergistComponent;

public final class AllergistConsumption {
    private AllergistConsumption() {}

    public static void consume(Player player) {
        Level world = player.level();
        var worldModifier = WorldModifierComponent.KEY.getNullable(world);
        if (worldModifier == null || !worldModifier.isModifier(player, SEModifiers.ALLERGIST)) return;
        AllergistComponent allergist = AllergistComponent.KEY.getNullable(player);
        if (allergist == null || !allergist.isAllergist()) return;
        double random = ThreadLocalRandom.current().nextDouble() * 100;
        if (random < 33) {
            return;
        } else if (random < 66) {
            SREPlayerPoisonComponent poisonComponent = SREPlayerPoisonComponent.KEY.getNullable(player);
            if (poisonComponent != null && poisonComponent.getPoisonTicks() > 0) {
                poisonComponent.setPoisonTicks(0, null);
                player.displayClientMessage(Component.translatable("hud.stupid_express.allergist.cure_poison"
                        ).withColor(SEModifiers.ALLERGIST.color()), true
                );
            } else {
                player.displayClientMessage(Component.translatable("hud.stupid_express.allergist.no_poison"
                        ).withColor(SEModifiers.ALLERGIST.color()), true
                );
            }
        } else if (random < 99) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 200, 1, false, false));
            player.displayClientMessage(Component.translatable("hud.stupid_express.allergist.speed_boost"
                    ).withColor(SEModifiers.ALLERGIST.color()), true
            );
        } else {
            GameUtils.killPlayer(player, true, null, StupidExpress.id("allergist"));
            player.displayClientMessage(Component.translatable("hud.stupid_express.allergist.death"
                    ).withColor(SEModifiers.ALLERGIST.color()), true
            );
        }
    }
}
