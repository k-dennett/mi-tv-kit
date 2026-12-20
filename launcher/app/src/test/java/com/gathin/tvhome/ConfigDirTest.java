package com.gathin.tvhome;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/** Config.dir: the primary folder once it exists, so getExternalFilesDir (slow on some USB drives, #4868) is skipped. */
public class ConfigDirTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void anExistingPrimaryFolderSkipsTheFallback() throws Exception {
        File primary = tmp.newFolder("files");
        assertSame(primary, Config.dir(primary, () -> {
            throw new AssertionError("getExternalFilesDir must not run when the folder exists");
        }));
    }

    @Test public void aMissingPrimaryFolderAsksTheFallback() {
        File fallback = new File(tmp.getRoot(), "fallback");
        assertSame(fallback, Config.dir(new File(tmp.getRoot(), "missing"), () -> fallback));
    }

    @Test public void aFileInPlaceOfTheFolderAsksTheFallback() throws Exception {
        File notAFolder = tmp.newFile("files");
        assertEquals(new File("x"), Config.dir(notAFolder, () -> new File("x")));
    }

    @Test public void unavailableStorageStaysNull() {
        assertNull(Config.dir(new File(tmp.getRoot(), "missing"), () -> null));
    }

    @Test public void themeResetMountAndChoicesInvalidateTheSnapshot() {
        File dir = tmp.getRoot();
        Config.Choices prefs = Config.Choices.from(Map.of("columns", 6));
        Config.Inputs key = new Config.Inputs(null, dir, true, "a", "1", "b", 10, prefs, true);
        assertEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10,
                Config.Choices.from(Map.of("columns", 6, "unrelated", "value")), true));
        assertNotEquals(key, new Config.Inputs(null, dir, false, "a", "1", "b", 10, prefs, true));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "2", "b", 10, prefs, true));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "c", "1", "b", 10, prefs, true));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 11, prefs, true));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10,
                Config.Choices.from(Map.of()), true));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10, prefs, false));
    }

    @Test public void everyChoiceReadDuringBuildInvalidatesTheSnapshot() {
        Config.Choices defaults = Config.Choices.from(Map.of());
        Map.of("columns", 6, Config.ROWS_BELOW_DOCK_KEY, 1, "animations", false,
               "advanced_effects", true, Config.DOCK_OPACITY_KEY, 80, Config.CLOCK_FORMAT_KEY, "24",
               Config.WALLPAPER_CHOICE_KEY, "image.jpg").forEach((key, value) ->
                assertNotEquals(key, defaults, Config.Choices.from(Map.of(key, value))));
    }

    @Test public void identicalOverlayDoesNotRewriteTheOfflineCopy() throws Exception {
        File copy = tmp.newFile("config.json");
        byte[] content = {1, 2, 3};
        Config.keepCopy(copy, content);
        Files.setLastModifiedTime(copy.toPath(), java.nio.file.attribute.FileTime.fromMillis(100000));
        long stamp = copy.lastModified();
        Config.keepCopy(copy, content);
        assertEquals(stamp, copy.lastModified());
        byte[] replacement = {1, 9, 3};
        Config.keepCopy(copy, replacement);
        assertArrayEquals(replacement, Files.readAllBytes(copy.toPath()));
    }
}
