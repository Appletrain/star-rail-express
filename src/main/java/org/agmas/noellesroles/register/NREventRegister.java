// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.register;
import org.agmas.noellesroles.handler.AAAHandlerFather;
import org.agmas.noellesroles.init.ModEventsRegister;
public class NREventRegister {
    public static void registerWorldSystemsAndEvents() {
        org.agmas.noellesroles.game.c4.C4Detonation.register();
        org.agmas.noellesroles.game.c4.PliersDefuseManager.register();
        org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.register();
        org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager.register();
        ModEventsRegister.registerEvents();
        AAAHandlerFather.register();
        org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaEventHandler.register();
        org.agmas.noellesroles.game.roles.neutral.amon.AmonEventHandler.register();
        org.agmas.noellesroles.game.roles.neutral.infected.InfectedWinChecker.registerEvent();
        org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent.registerEvents();
    }
}
