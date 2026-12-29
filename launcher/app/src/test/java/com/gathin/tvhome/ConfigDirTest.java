package com.gathin.tvhome;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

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

    @Test public void cachedThemeWaitsOnlyUntilItsWallpapersAreAvailable() throws Exception {
        File directory = new File(tmp.getRoot(), "wallpapers");
        List<File> missing = WallpaperRotation.images(directory);
        assertTrue(Config.waitForWallpaper(false, true, true, missing));
        assertFalse(Config.waitForWallpaper(true, true, true, missing));
        assertFalse(Config.waitForWallpaper(false, false, true, missing));
        assertFalse(Config.waitForWallpaper(false, true, false, missing));

        tmp.newFolder("wallpapers");
        File day = tmp.newFile("wallpapers/dia.jpg");
        Files.write(day.toPath(), new byte[]{1});
        List<File> available = WallpaperRotation.images(directory);
        assertEquals(List.of(day), available);
        assertFalse(Config.waitForWallpaper(false, true, true, available));
        assertFalse(Config.waitForWallpaper(true, true, true, available));
    }

    @Test public void themeResetMountAndChoicesInvalidateTheSnapshot() {
        File dir = tmp.getRoot();
        Map<String, ?> prefs = Map.of("columns", 6);
        Config.Inputs key = new Config.Inputs(null, dir, true, "a", "1", "b", 10, prefs, 1);
        assertEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10, Map.of("columns", 6), 1));
        assertNotEquals(key, new Config.Inputs(null, dir, false, "a", "1", "b", 10, prefs, 1));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "2", "b", 10, prefs, 1));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "c", "1", "b", 10, prefs, 1));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 11, prefs, 1));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10, Map.of(), 1));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10, prefs, 0));
        assertNotEquals(key, new Config.Inputs(null, dir, true, "a", "1", "b", 10, prefs, 2));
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
