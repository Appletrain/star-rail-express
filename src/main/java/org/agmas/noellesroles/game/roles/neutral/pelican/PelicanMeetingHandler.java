// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.pelican;
import io.wifi.starrailexpress.event.MeetingStartEvent;
public final class PelicanMeetingHandler {
    private static boolean registered;
    public static void register() {
        if (registered) return;
        registered = true;
        MeetingStartEvent.EVENT.register((serverLevel, reporter) -> PelicanManager.onMeetingStart(serverLevel));
    }
}
