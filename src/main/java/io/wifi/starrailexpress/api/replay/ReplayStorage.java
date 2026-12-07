// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.event.ReplayEventsSavedCallback;
import io.wifi.starrailexpress.api.replay.event.ReplayEventsSavingCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
public final class ReplayStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String REPLAY_FILE_NAME = "game_replay.json";
    private final MinecraftServer server;
    public ReplayStorage(MinecraftServer server) { this.server = server; }
    public Path save(GameReplayData data, List<ReplayTimelineEvent> events) throws IOException {
        Path baseDir = (server != null ? server.getServerDirectory() : FabricLoader.getInstance().getGameDir())
                .toAbsolutePath().normalize();
        Path replayPath = baseDir.resolve(REPLAY_FILE_NAME);
        ReplayEventsSavingCallback.EVENT.invoker().onReplayEventsSaving(events);
        try (BufferedWriter writer = Files.newBufferedWriter(replayPath, StandardCharsets.UTF_8)) {
            GSON.toJson(data, writer);
        }
        ReplayEventsSavedCallback.EVENT.invoker().onReplayEventsSaved(replayPath, events);
        SRE.LOGGER.info("Game replay saved to {}", replayPath);
        return replayPath;
    }
}
