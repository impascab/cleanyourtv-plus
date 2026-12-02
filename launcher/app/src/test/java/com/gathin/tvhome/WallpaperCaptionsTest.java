package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Map;

import org.junit.Test;

public class WallpaperCaptionsTest {

    @Test
    public void readsFilenameTabName() {
        Map<String, String> names = WallpaperCaptions.parse(Arrays.asList(
                "001.jpg\tRed Spider Nebula · Hubble",
                "002.jpg\t  Falcon 9 at sunset  "));
        assertEquals("Red Spider Nebula · Hubble", names.get("001.jpg"));
        assertEquals("Falcon 9 at sunset", names.get("002.jpg"));
    }

    @Test
    public void skipsCommentsBlankAndMalformedLines() {
        Map<String, String> names = WallpaperCaptions.parse(Arrays.asList(
                "# captions for the collection", "", "   ", "no-tab-here.jpg Dusk", "\tno file", "003.jpg\t", null));
        assertTrue(names.isEmpty());
    }

    @Test
    public void cutsVeryLongNames() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 30; i++) longName.append("word ");
        Map<String, String> names = WallpaperCaptions.parse(Arrays.asList("004.jpg\t" + longName));
        assertTrue(names.get("004.jpg").length() <= WallpaperCaptions.MAX_LENGTH);
    }

    @Test
    public void laterLineWinsForTheSameFile() {
        Map<String, String> names = WallpaperCaptions.parse(Arrays.asList("005.jpg\tOld", "005.jpg\tNew"));
        assertEquals("New", names.get("005.jpg"));
        assertFalse(names.containsKey("006.jpg"));
    }

    @Test
    public void aByteOrderMarkBeforeTheFirstLineIsDropped() {
        Map<String, String> names = WallpaperCaptions.parse(Arrays.asList("\uFEFF001.jpg\tDusk", "002.jpg\tDawn"));
        assertEquals("Dusk", names.get("001.jpg"));
        assertEquals("Dawn", names.get("002.jpg"));
    }

    @Test
    public void missingFolderHasNoNames() {
        assertTrue(WallpaperCaptions.read(null).isEmpty());
    }

    @Test
    public void tidiesFileNames() {
        org.junit.Assert.assertEquals("Moon lake", WallpaperCaptions.tidy("03-moon-lake.jpg"));
        org.junit.Assert.assertEquals("Lake Louise", WallpaperCaptions.tidy("Lake_Louise.jpeg"));
        org.junit.Assert.assertEquals("Photo 1", WallpaperCaptions.tidy("mine-001.jpg"));
    }

    @Test
    public void nameModeUsesNamesFile() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("caps").toFile();
        java.io.File pic = new java.io.File(dir, "mine-001.jpg");
        java.nio.file.Files.write(pic.toPath(), new byte[]{1});
        java.nio.file.Files.write(new java.io.File(dir, "names.txt").toPath(),
                "mine-001.jpg\tSunset at Banff\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        java.nio.file.Files.write(new java.io.File(dir, "captions.txt").toPath(),
                "mine-001.jpg\tBy someone\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        java.util.List<java.io.File> pics = java.util.Collections.singletonList(pic);
        org.junit.Assert.assertEquals("Sunset at Banff",
                WallpaperCaptions.forPictures(pics, WallpaperCaptions.TEXT_NAME).get("mine-001.jpg"));
        org.junit.Assert.assertEquals("By someone",
                WallpaperCaptions.forPictures(pics, WallpaperCaptions.TEXT_CAPTION).get("mine-001.jpg"));
    }
}
