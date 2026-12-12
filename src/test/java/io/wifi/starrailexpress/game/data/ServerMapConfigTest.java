package io.wifi.starrailexpress.game.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ServerMapConfigTest {
    @AfterEach
    void reset() { ServerMapConfig.reset(); }

    @Test
    void switchingSavesAndReopeningOneSaveReloadsMapsAndForgetsVoteOptions(@TempDir Path directory) throws IOException {
        Path first = Files.createDirectory(directory.resolve("first"));
        Path second = Files.createDirectory(directory.resolve("second"));
        Files.writeString(first.resolve("train_vote_maps.json"), "{\"maps\":[{\"id\":\"alpha\"}]}");
        Files.writeString(second.resolve("train_vote_maps.json"), "{\"maps\":[{\"id\":\"beta\"}]}");
        var original = ServerMapConfig.forWorld(first);
        assertNotNull(original.getMapById("alpha"));
        assertFalse(MapConfig.gson.toJson(original).contains("configPath"));
        assertSame(original, ServerMapConfig.forWorld(first.resolve(".")));
        ServerMapConfig.cache_maps = original.getMaps().subList(0, 1);
        var next = ServerMapConfig.forWorld(second);
        assertNull(next.getMapById("alpha"));
        assertNotNull(next.getMapById("beta"));
        assertTrue(ServerMapConfig.cache_maps.isEmpty());
        assertEquals(1, original.getMaps().size());
        ServerMapConfig.reset();
        Files.writeString(second.resolve("train_vote_maps.json"), "{\"maps\":[{\"id\":\"new\"}]}");
        assertNotNull(ServerMapConfig.forWorld(second).getMapById("new"));
    }
}
