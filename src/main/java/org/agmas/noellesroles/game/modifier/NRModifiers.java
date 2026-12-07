// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.modifier;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modifier.expedition.ExpeditionComponent;
import org.agmas.noellesroles.game.modifier.hoarse.HoarseModifier;
import org.agmas.noellesroles.game.modifier.introverted.IntrovertedModifier;
import org.agmas.noellesroles.game.modifier.taxed.TaxedModifier;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.HashSet;
import java.util.List;
public class NRModifiers {
    public static SREModifier EXPEDITION = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("expedition"),
            new Color(210, 180, 140).getRGB(), null, null, false, false)).setDefaultEnableChance(5000);
    public static SREModifier INTROVERTED = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("introverted"),
            0x9B7FD4, null, null, false, false)).setServerGameTickEvent((p) -> IntrovertedModifier.serverTick(p))
            .setDefaultMax(2).setDefaultEnableChance(5000);
    public static SREModifier TAXED = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("taxed"), 0xFC8E26, null,
            null, false, false)).setDefaultMax(1).setDefaultEnableChance(2000);
    public static SREModifier HUNGRY = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("hungry"), 0xE05A47, null,
            null, false, false)).setDefaultMax(2).setDefaultEnableChance(5000);
    public static SREModifier HOARSE = HMLModifiers.registerModifier(new SREModifier(Noellesroles.id("hoarse"), 0x8B7355, null,
            null, false, false)).setServerGameTickEvent((p) -> HoarseModifier.serverTick(p)).setDefaultMax(2)
            .setDefaultEnableChance(5000);
    public static void init() {
        EXPEDITION.civilianOnly = true;
        EXPEDITION.cannotBeAppliedTo = new HashSet<>(List.of(ModRoles.GHOST));
        INTROVERTED.civilianOnly = true;
        excludeLeonFromAllModifiers();
        assignModifierComponents();
        TaxedModifier.init();
    }
    private static void excludeLeonFromAllModifiers() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            for (SREModifier modifier : HMLModifiers.MODIFIERS) {
                if (modifier.cannotBeAppliedTo == null) { modifier.cannotBeAppliedTo = new HashSet<>(); }
                modifier.cannotBeAppliedTo.add(ModRoles.LEON);
            }
        });
    }
    public static void assignModifierComponents() {
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!modifier.equals(EXPEDITION)) { return; }
            if (!(player instanceof ServerPlayer serverPlayer)) { return; }
            var level = serverPlayer.serverLevel();
            var gameWorld = SREGameWorldComponent.KEY.get(level);
            SRERole role = gameWorld.getRole(player);
            if (role != null && role.isInnocent() && !role.canUseKiller() && !role.isNeutrals()) {
                if (!gameWorld.isRole(player, ModRoles.GHOST)) {
                    var expeditionComponent = ExpeditionComponent.KEY.get(player);
                    expeditionComponent.sync();
                    Noellesroles.LOGGER.info("Expedition modifier assigned to player: " + player.getName().getString());
                }
            } else {
                Noellesroles.LOGGER.info("Expedition modifier not assigned to killer/neutral: " + player.getName().getString());
            }
        });
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(EXPEDITION)) {
                var expeditionComponent = ExpeditionComponent.KEY.get(player);
                if (expeditionComponent != null) {
                    expeditionComponent.clear();
                    expeditionComponent.sync();
                }
            }
        });
        ResetPlayerEvent.EVENT.register(player -> {
            try {
                var expeditionComponent = ExpeditionComponent.KEY.get(player);
                if (expeditionComponent != null) {
                    expeditionComponent.clear();
                    expeditionComponent.sync();
                }
            } catch (Exception e) {
            }
        });
    }
}
