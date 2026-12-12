// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates cooperating reload keybindings across Appletrain mods (e.g. SRE sniper reload,
 * QiHai firearm reload, and Habitrain Skins pistol reload animation) so sharing {@code R} never
 * drops clicks in vanilla Minecraft's single-entry {@code KeyMapping.MAP}.
 */
public final class SharedReloadKeySupport {
    private static final Set<String> SHARED_RELOAD_KEYS = ConcurrentHashMap.newKeySet();

    static {
        SHARED_RELOAD_KEYS.add("key.starrailexpress.sniper_reload");
        SHARED_RELOAD_KEYS.add("key.qihai.reload");
        SHARED_RELOAD_KEYS.add("key.habitrain_skins.pistol_reload");
    }

    private SharedReloadKeySupport() {}

    public static void registerSharedReloadKey(String keyName) {
        if (keyName != null && !keyName.isEmpty()) {
            SHARED_RELOAD_KEYS.add(keyName);
        }
    }

    public static boolean isSharedReloadKey(String keyName) {
        return keyName != null && SHARED_RELOAD_KEYS.contains(keyName);
    }

    public static boolean areCooperatingReloadKeys(String firstKeyName, String secondKeyName) {
        return firstKeyName != null
                && secondKeyName != null
                && !firstKeyName.equals(secondKeyName)
                && SHARED_RELOAD_KEYS.contains(firstKeyName)
                && SHARED_RELOAD_KEYS.contains(secondKeyName);
    }
}
