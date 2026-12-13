// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;

import org.agmas.noellesroles.init.SyncedPlayerEffectService;

public final class VoiceEffectSync {
    private VoiceEffectSync() {
    }

    public static void init() {
        SyncedPlayerEffectService.init();
    }
}
