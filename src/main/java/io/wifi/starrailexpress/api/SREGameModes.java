// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.game.modes.SREEvilWarGameMode;
import io.wifi.starrailexpress.game.modes.SREGamblerGameMode;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.SRERolePickGameMode;
import io.wifi.starrailexpress.game.modes.SRERoleRotationGameMode;
import io.wifi.starrailexpress.game.modes.SRESuperLooseEndGameMode;
import io.wifi.starrailexpress.game.modes.SRETntTagGameMode;
import net.minecraft.resources.ResourceLocation;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.function.Function;
public class SREGameModes {
    public static final HashMap<ResourceLocation, GameMode> GAME_MODES = new LinkedHashMap<>();
    public static final ResourceLocation MURDER_ID = ResourceLocation.fromNamespaceAndPath("sre", "murder");
    public static final ResourceLocation ROLE_ROTATION_ID = ResourceLocation.fromNamespaceAndPath("sre", "role_rotation");
    public static final ResourceLocation TNT_TAG_ID = ResourceLocation.fromNamespaceAndPath("sre", "tnt_tag");
    public static final ResourceLocation EVIL_WAR_ID = ResourceLocation.fromNamespaceAndPath("sre", "evil_war");
    public static final ResourceLocation SUPER_LOOSE_END_ID = ResourceLocation.fromNamespaceAndPath("sre", "super_loose_end");
    public static final ResourceLocation GAMBLER_ID = ResourceLocation.fromNamespaceAndPath("sre", "gambler");
    public static final ResourceLocation ROLE_PICK_ID = ResourceLocation.fromNamespaceAndPath("sre", "role_pick");

    public static final GameMode MURDER = registerGameMode(MURDER_ID, SREMurderGameMode::new);
    public static final GameMode ROLE_ROTATION = registerGameMode(ROLE_ROTATION_ID, SRERoleRotationGameMode::new);
    public static final GameMode TNT_TAG = registerGameMode(TNT_TAG_ID, SRETntTagGameMode::new);
    public static final GameMode EVIL_WAR = registerGameMode(EVIL_WAR_ID, SREEvilWarGameMode::new);
    public static final GameMode SUPER_LOOSE_END = registerGameMode(SUPER_LOOSE_END_ID, SRESuperLooseEndGameMode::new);
    public static final GameMode GAMBLER = registerGameMode(GAMBLER_ID, SREGamblerGameMode::new);
    public static final GameMode ROLE_PICK = registerGameMode(ROLE_PICK_ID, SRERolePickGameMode::new);

    public static GameMode registerGameMode(ResourceLocation id, Function<ResourceLocation, ? extends GameMode> factory) {
        GameMode registered = factory.apply(id);
        if (!id.equals(registered.identifier)) throw new IllegalArgumentException("Unexpected mode id: " + registered.identifier);
        registered.definition = new GameModeDefinition(registered, () -> factory.apply(id));
        return registerGameMode(registered);
    }

    public static GameMode registerGameMode(GameMode gameMode) {
        GAME_MODES.put(gameMode.identifier, gameMode);
        return gameMode;
    }
}
