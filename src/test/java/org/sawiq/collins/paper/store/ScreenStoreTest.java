package org.sawiq.collins.paper.store;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.model.Viewing;
import org.sawiq.collins.paper.room.PrivateRoom;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ScreenStoreTest {

    private static final UUID ANN = UUID.randomUUID();
    private static final Screen TV = new Screen("Tv", "world", 1, 2, 3, 4, 5, 3, (byte) 0, "u", true, false, 1f, 720);

    @TempDir
    Path folder;
    private Path file;

    @BeforeEach
    void file() {
        file = folder.resolve("collins").resolve("screens.yml");
    }

    private ScreenStore store() {
        return new ScreenStore(file.toFile(), Logger.getLogger("test"), () -> 720);
    }

    @Test
    void keepsWhoHearsAScreenAndTheServerWideSettings() {
        ScreenStore s = store();
        s.put(TV);
        BitSet blocks = new BitSet();
        blocks.set(3, 50);
        PrivateRoom room = new PrivateRoom(-5, -60, 7, 4, 3, 5, blocks);
        s.setViewing("tV", new Viewing(true, room, ANN, "Ann", -1));
        s.setGlobalVolume(0.7f);
        s.setHearRadius(30);
        s.save();
        assertEquals(0.7, YamlConfiguration.loadConfiguration(file.toFile()).getDouble("globalVolume"));

        ScreenStore again = store();
        again.load();
        assertEquals(TV, again.get("tv"));
        assertEquals(new Viewing(true, room, ANN, "Ann", -1), again.viewing("TV"));
        assertEquals(0.7f, again.globalVolume());
        assertEquals(30, again.hearRadius());

        again.remove("Tv");
        assertEquals(Viewing.DEFAULT, again.viewing("Tv"), "a new screen of the same name starts afresh");
    }

    @Test
    void aFileFrom1_10_0() throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                screens:
                  dHY:
                    name: tv
                    world: world
                    x1: 1
                    y1: 2
                    z1: 3
                    x2: 4
                    y2: 5
                    z2: 3
                    axis: 0
                    mp4Url: u
                    playing: false
                    loop: true
                    volume: 1.0
                    youtubeQuality: 480
                """);
        ScreenStore s = store();
        s.load();
        assertEquals(480, s.get("tv").youtubeQuality());
        assertEquals(Viewing.DEFAULT, s.viewing("tv"));
        assertNull(s.globalVolume());
        assertNull(s.hearRadius());
    }

    @Test
    void withNothingChosenTheFileLooksAsBefore() {
        ScreenStore s = store();
        s.put(TV);
        s.save();
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals(1, cfg.getKeys(false).size());
        for (String key : cfg.getKeys(true)) {
            assertFalse(key.endsWith("private") || key.endsWith("speaker") || key.endsWith("front"), key);
        }
    }

    @Test
    void brokenValuesDoNoHarm() throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                globalVolume: 9
                hearRadius: -4
                screens:
                  dHY:
                    name: tv
                    private: true
                    privateRoom: 1,2,3,4,5,6,AAAA
                    speaker: nobody
                    front: 7
                """);
        ScreenStore s = store();
        s.load();
        assertEquals(new Viewing(true, null, null, "", 1), s.viewing("tv"));
        assertEquals(2f, s.globalVolume());
        assertEquals(1, s.hearRadius());
    }
}
