package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.junit.Test;

public class ThemePacksTest {

    private static void write(File f, String text) throws IOException {
        f.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes("UTF-8"));
        }
    }

    @Test
    public void listsOnlyFoldersWithAConfigByName() throws IOException {
        File base = Files.createTempDirectory("packs").toFile();
        write(new File(base, "theme-packs/scenes/config.json"), "{}");
        write(new File(base, "theme-packs/Aurora/config.json"), "{}");
        write(new File(base, "theme-packs/minimal-glass/config.json"), "{}");
        new File(base, "theme-packs/empty").mkdirs();                       // no config.json
        write(new File(base, "theme-packs/.hidden/config.json"), "{}");     // hidden
        write(new File(base, "theme-packs/zero/config.json"), "");          // empty config
        write(new File(base, "theme-packs/stray.txt"), "x");                // a file
        List<ThemePacks.Pack> packs = ThemePacks.list(base);
        assertEquals(3, packs.size());
        assertEquals("Aurora", packs.get(0).id);
        assertEquals("minimal-glass", packs.get(1).id);
        assertEquals("Minimal glass", packs.get(1).name);
        assertEquals("scenes", packs.get(2).id);
        assertTrue(ThemePacks.list(new File(base, "nowhere")).isEmpty());
        assertTrue(ThemePacks.list(null).isEmpty());
    }

    @Test
    public void displayNamesAreReadable() {
        assertEquals("Glass gallery", ThemePacks.displayName("glass-gallery"));
        assertEquals("Istanbul v2", ThemePacks.displayName("istanbul_v2"));
        assertEquals("Onyx", ThemePacks.displayName("onyx"));
    }

    @Test
    public void activeDirFallsBackToTheBaseTheme() throws IOException {
        File base = Files.createTempDirectory("packs").toFile();
        write(new File(base, "theme-packs/glass/config.json"), "{}");
        assertEquals(new File(base, "theme-packs/glass"), ThemePacks.activeDir(base, "glass"));
        assertEquals(base, ThemePacks.activeDir(base, null));             // none chosen
        assertEquals(base, ThemePacks.activeDir(base, "removed"));        // pack gone
        assertEquals(base, ThemePacks.activeDir(base, "../escape"));      // no path tricks
        assertEquals(base, ThemePacks.activeDir(base, ".hidden"));
    }

    @Test
    public void theTvsOwnKeysAreProtected() {
        for (String key : new String[]{"app_keys", "stock_home_redirect", "dock_apps", "launcher_settings_button",
                "power_on_home", "restore_key_services", "live_tv_package", "hidden_apps"}) {
            assertTrue(key, ThemePacks.DEVICE_KEYS.contains(key));
        }
    }

    @Test
    public void aBaseThemePushUnderAPackClearsTheTvsChoices() {
        // the active theme (a pack's) unchanged, nothing recorded for the base yet (a launcher update): unchanged
        assertFalse(Config.themeChanged("10@1:abc", "10@1:abc", null, "20@2:r1"));
        // the base theme pushed or reset while the pack is shown
        assertTrue(Config.themeChanged("10@1:abc", "10@1:abc", "20@2:r1", "20@3:r2"));
        assertFalse(Config.themeChanged("10@1:abc", "10@1:abc", "20@2:r1", "20@2:r1"));
        // the active theme changed (a push, or another pack)
        assertTrue(Config.themeChanged("10@1:abc", "11@4:abd", "20@2:r1", "20@2:r1"));
        assertTrue(Config.themeChanged(null, "11@4:abd", null, "20@2:r1"));
    }
}
