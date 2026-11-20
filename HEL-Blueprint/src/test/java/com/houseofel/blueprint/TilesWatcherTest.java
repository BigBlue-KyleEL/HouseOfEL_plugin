package com.houseofel.blueprint;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

import static com.houseofel.blueprint.BlueprintSelectorTest.*;
import static org.junit.jupiter.api.Assertions.*;

class TilesWatcherTest {

    @TempDir
    Path dir;

    private static void bump(Path file) throws Exception {
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000));
    }

    @Test
    void reloadsOnlyWhenTheModifiedTimeChanges() throws Exception {
        Path file = dir.resolve("tiles.json");
        Files.writeString(file, "{\"tiles\": {" + T01_JSON + "}}");
        TilesWatcher w = new TilesWatcher(file, m -> fail(m));
        assertEquals(1, w.load().size());
        assertNull(w.poll(), "unchanged");

        Files.writeString(file, TILES);
        bump(file);
        assertEquals(2, w.poll().size());
        assertNull(w.poll());
    }

    @Test
    void halfWrittenFileKeepsTheOldTilesWarnsOnceAndRetries() throws Exception {
        Path file = dir.resolve("tiles.json");
        Files.writeString(file, TILES);
        List<String> warnings = new ArrayList<>();
        TilesWatcher w = new TilesWatcher(file, warnings::add);
        assertNotNull(w.load());

        Files.writeString(file, "{\"tiles\": {");
        bump(file);
        assertNull(w.poll());
        assertNull(w.poll());
        assertEquals(1, warnings.size(), "same error reported once");
        assertNotNull(w.error());

        Files.writeString(file, TILES);   // same mtime is fine: the bad read never counted
        assertEquals(2, w.poll().size());
        assertNull(w.error());
    }

    @Test
    void missingFileIsNoChange() {
        assertNull(new TilesWatcher(dir.resolve("nope.json"), m -> { }).poll());
    }

    /** The whole hot-reload path: a tile added to tiles.json while it is shared turns on with no command. */
    @Test
    void addedTileThatIsAlreadySharedActivates() throws Exception {
        Path file = dir.resolve("tiles.json");
        Files.writeString(file, "{\"tiles\": {" + T01_JSON + "}}");
        TilesWatcher w = new TilesWatcher(file, m -> { });
        BlueprintSelector s = new BlueprintSelector();
        s.update(read(T01, T02), w.load());
        assertEquals(List.of("SnowyIsland_A2_T01"), activeIds(s));

        Files.writeString(file, TILES);
        bump(file);
        BlueprintSelector.Decision d = s.update(s.lastPlacements(), w.poll());
        assertEquals(List.of("SnowyIsland_A2_T02"), ids(d.started()));
        assertEquals(List.of("SnowyIsland_A2_T01", "SnowyIsland_A2_T02"), activeIds(s));
    }
}
