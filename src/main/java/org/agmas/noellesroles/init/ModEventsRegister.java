// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.events.*;
import java.util.*;
public class ModEventsRegister {
    public static boolean isMJVerifyEnabled = false;
    public static List<Item> canThrowItems = new ArrayList<>();
    public static final int TRACK_DISTANCE = 8;
    public static void registerEvents() {
        NRDeathEvents.register();
        NRCombatEvents.register();
        NRGameStateEvents.register();
        NRInteractionEvents.register();
    }
    public static void registerPredicate() {
        NRRulePredicateEvents.register();
        canThrowItems = NRRulePredicateEvents.canThrowItems;
    }
    public static void reJudgeSpectatorsPenalty(Level level) { NRDeathEvents.reJudgeSpectatorsPenalty(level); }
}
