// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.backworld;

import org.agmas.noellesroles.init.SyncedPlayerEffectService;

public final class BackworldOutlineEffectSync {
    private BackworldOutlineEffectSync() {
    }

    public static void init() {
        SyncedPlayerEffectService.init();
    }
}
