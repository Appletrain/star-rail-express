// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.sre.client.utils.VTModePlayerSkin;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in local skin pool for the {@code jeb_} modifier.
 *
 * <p>Guarantees that {@code jeb_} always has instant, network-free local skins available
 * (18 official Minecraft 1.21.1 player skins + 5 bundled SRE disguise skins + any local
 * {@link VTModePlayerSkin} pack entries) without ever depending on Mojang profile fetches
 * or leaking the player's own skin during empty-cache / solo / mid-round windows.</p>
 */
@Environment(EnvType.CLIENT)
public final class JebBuiltInSkins {
    private static final String[] VANILLA_CHARACTERS = {
            "alex", "ari", "efe", "kai", "makena", "noor", "steve", "sunny", "zuri"
    };

    private static final String[] SRE_DISGUISE_TEXTURES = {
            "starrailexpress:textures/entity/disguise/disguise_skin_1.png",
            "starrailexpress:textures/entity/disguise/disguise_skin_2.png",
            "starrailexpress:textures/entity/disguise/disguise_skin_3.png",
            "starrailexpress:textures/entity/disguise/disguise_skin_black.png",
            "starrailexpress:textures/entity/disguise/disguise_skin_white.png"
    };

    private static final List<PlayerSkin> BASE_BUILT_IN_SKINS = buildBasePool();
    private static final Map<UUID, PlayerSkin> ACTIVE_BUILT_IN_SKINS = new ConcurrentHashMap<>();

    private JebBuiltInSkins() {}

    private static List<PlayerSkin> buildBasePool() {
        List<PlayerSkin> pool = new ArrayList<>(VANILLA_CHARACTERS.length * 2 + SRE_DISGUISE_TEXTURES.length);
        for (String name : VANILLA_CHARACTERS) {
            pool.add(localSkin(ResourceLocation.withDefaultNamespace("textures/entity/player/wide/" + name + ".png"), false));
            pool.add(localSkin(ResourceLocation.withDefaultNamespace("textures/entity/player/slim/" + name + ".png"), true));
        }
        for (String path : SRE_DISGUISE_TEXTURES) {
            ResourceLocation id = ResourceLocation.tryParse(path);
            if (id != null) {
                pool.add(localSkin(id, false));
            }
        }
        return List.copyOf(pool);
    }

    private static PlayerSkin localSkin(ResourceLocation texture, boolean slim) {
        return new PlayerSkin(
                texture,
                null,
                null,
                null,
                slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE,
                true
        );
    }

    public static List<PlayerSkin> getAvailableSkins() {
        Map<String, PlayerSkin> dedup = new LinkedHashMap<>();
        for (PlayerSkin skin : BASE_BUILT_IN_SKINS) {
            dedup.put(skin.texture() + "|" + skin.model(), skin);
        }
        try {
            if (VTModePlayerSkin.LOCAL_VT_PLAYER_SKINS != null) {
                for (VTModePlayerSkin.LocalPlayerSkin extra : VTModePlayerSkin.LOCAL_VT_PLAYER_SKINS) {
                    if (extra == null || extra.path == null || extra.path.isBlank()) {
                        continue;
                    }
                    ResourceLocation id = ResourceLocation.tryParse(extra.path);
                    if (id != null) {
                        PlayerSkin skin = localSkin(id, extra.is_slim);
                        dedup.putIfAbsent(skin.texture() + "|" + skin.model(), skin);
                    }
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Optional sre-lib pool unavailable in unit tests; base pool always works.
        }
        return List.copyOf(dedup.values());
    }

    public static PlayerSkin getOrAssign(UUID playerUuid) {
        if (playerUuid == null) {
            return BASE_BUILT_IN_SKINS.get(0);
        }
        return ACTIVE_BUILT_IN_SKINS.computeIfAbsent(playerUuid, id -> {
            List<PlayerSkin> pool = getAvailableSkins();
            int idx = Math.floorMod(id.hashCode(), pool.size());
            return pool.get(idx);
        });
    }

    public static boolean hasEntry(UUID playerUuid) {
        return playerUuid != null && ACTIVE_BUILT_IN_SKINS.containsKey(playerUuid);
    }

    public static PlayerSkin rotate(UUID playerUuid, RandomSource random) {
        List<PlayerSkin> pool = getAvailableSkins();
        if (pool.isEmpty()) {
            return BASE_BUILT_IN_SKINS.get(0);
        }
        PlayerSkin previous = playerUuid == null ? null : ACTIVE_BUILT_IN_SKINS.get(playerUuid);
        int chosenIdx = random == null
                ? Math.floorMod(System.identityHashCode(playerUuid), pool.size())
                : random.nextInt(pool.size());
        PlayerSkin chosen = pool.get(chosenIdx);
        if (pool.size() > 1 && previous != null && previous.texture().equals(chosen.texture())) {
            chosen = pool.get((chosenIdx + 1) % pool.size());
        }
        if (playerUuid != null) {
            ACTIVE_BUILT_IN_SKINS.put(playerUuid, chosen);
        }
        return chosen;
    }

    public static void retainOnly(Set<UUID> activeJebPlayers) {
        if (activeJebPlayers == null || activeJebPlayers.isEmpty()) {
            ACTIVE_BUILT_IN_SKINS.clear();
            return;
        }
        ACTIVE_BUILT_IN_SKINS.keySet().removeIf(id -> !activeJebPlayers.contains(id));
    }

    public static void clear() {
        ACTIVE_BUILT_IN_SKINS.clear();
    }
}
