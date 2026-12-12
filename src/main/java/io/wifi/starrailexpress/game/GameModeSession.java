package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.GameModeDefinition;

record GameModeSession(GameModeDefinition definition, GameMode runtime) {
    GameModeSession(GameModeDefinition definition) {
        this(definition, definition.createRuntime());
    }
}
