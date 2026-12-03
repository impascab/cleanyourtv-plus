package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

/** The Settings screen lists every option once: no two rows share a name or a setting key. */
public class SettingsRowsTest {

    private static String source() throws Exception {
        return new String(Files.readAllBytes(Paths.get("src/main/java/com/gathin/tvhome/AppearanceActivity.java")),
                StandardCharsets.UTF_8);
    }

    @Test
    public void noTwoRowsShareAName() throws Exception {
        String s = source().substring(source().indexOf("private void buildSections"));
        Matcher m = Pattern.compile("new (?:Toggle|Cycle|PrefCycle|PrefStringCycle|PrefToggle|ListPick|FontPick|TextEdit|"
                + "ColourKey|StrengthOnly|ToggleChoice|Action|Opener)\\(\"([^\"]+)\"").matcher(s);
        Set<String> seen = new HashSet<>();
        List<String> repeated = new ArrayList<>();
        while (m.find()) if (!seen.add(m.group(1))) repeated.add(m.group(1));
        assertTrue("repeated rows: " + repeated, repeated.isEmpty());
        assertTrue("found too few rows to trust the check: " + seen.size(), seen.size() > 60);
    }

    @Test
    public void noTwoTogglesWriteTheSameKey() throws Exception {
        String s = source().substring(source().indexOf("private void buildSections"));
        Matcher m = Pattern.compile("new Toggle\\(\"[^\"]+\", \"[^\"]*\", ([A-Za-z.\"_]+),").matcher(s);
        Set<String> seen = new HashSet<>();
        List<String> repeated = new ArrayList<>();
        while (m.find()) if (!seen.add(m.group(1))) repeated.add(m.group(1));
        assertTrue("keys set by two rows: " + repeated, repeated.isEmpty());
    }

    @Test
    public void theSidebarFitsAndNamesEachSectionOnce() throws Exception {
        Matcher m = Pattern.compile("section\\(\"([^\"]+)\", SectionIcon\\.([A-Z]+)").matcher(source());
        Set<String> names = new HashSet<>(), icons = new HashSet<>();
        int n = 0;
        while (m.find()) {
            n++;
            names.add(m.group(1));
            icons.add(m.group(2));
        }
        assertTrue("found too few sections to trust the check: " + n, n >= 8);
        // 13 sidebar items fit a 1080p TV (540 dp tall) without scrolling, with the sidebar's 4 dp item padding.
        assertTrue("too many sections for the sidebar: " + n, n <= 13);
        assertEquals("a section name used twice", n, names.size());
        assertEquals("a section icon used twice", n, icons.size());
    }
}
