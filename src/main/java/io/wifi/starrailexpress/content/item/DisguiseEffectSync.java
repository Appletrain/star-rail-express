// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;

import org.agmas.noellesroles.init.SyncedPlayerEffectService;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DisguiseEffectSync {
    private DisguiseEffectSync() {
    }

    public static final Map<UUID, Boolean> HAD_DISGUISE = new ConcurrentHashMap<>();

    public static void init() {
        SyncedPlayerEffectService.init();
    }
}
