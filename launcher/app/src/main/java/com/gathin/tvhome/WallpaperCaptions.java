package com.gathin.tvhome;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Names for a wallpaper collection (wallpaper_captions): {@code wallpapers/captions.txt}, one
 * "filename<TAB>name" per line. Blank lines, lines starting with # and lines without a tab are skipped; a name
 * is cut to {@link #MAX_LENGTH} characters. No Android types, so it is tested on the JVM.
 */
final class WallpaperCaptions {
    static final String FILE_NAME = "captions.txt";
    /** The original names of "Your pictures", written when they are copied (same format as captions.txt). */
    static final String NAMES_FILE = "names.txt";
    /** wallpaper_caption_text: the captions file (falling back to the picture's name), or the picture's name. */
    static final String TEXT_CAPTION = "caption", TEXT_NAME = "name";
    static final int MAX_LENGTH = 80;

    private WallpaperCaptions() { }

    static Map<String, String> parse(List<String> lines) {
        Map<String, String> names = new HashMap<>();
        boolean first = true;
        for (String line : lines) {
            if (first && line != null && line.startsWith("\uFEFF")) line = line.substring(1);   // Windows editors add a BOM
            first = false;
            if (line == null || line.trim().isEmpty() || line.trim().startsWith("#")) continue;
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String file = line.substring(0, tab).trim();
            String name = line.substring(tab + 1).trim();
            if (file.isEmpty() || name.isEmpty()) continue;
            if (name.length() > MAX_LENGTH) name = name.substring(0, MAX_LENGTH).trim();
            names.put(file, name);
        }
        return names;
    }

    /** The names in {@code folder}/captions.txt, or none when the file is missing or unreadable. */
    static Map<String, String> read(File folder) {
        File file = folder == null ? null : new File(folder, FILE_NAME);
        if (file == null || !file.isFile() || file.length() > 256 * 1024) return Collections.emptyMap();
        try {
            return parse(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /** The names in {@code folder}/names.txt, or none. */
    static Map<String, String> readNames(File folder) {
        return folder == null ? Collections.emptyMap() : readFile(new File(folder, NAMES_FILE));
    }

    private static Map<String, String> readFile(File file) {
        if (!file.isFile() || file.length() > 256 * 1024) return Collections.emptyMap();
        try {
            return parse(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /**
     * The text for every picture: with {@link #TEXT_NAME} its name (names.txt, else the tidied file name); otherwise
     * the captions file, a picture without a caption falling back to its name only when the folder has no captions.
     */
    static Map<String, String> forPictures(List<File> pictures, String mode) {
        if (pictures.isEmpty()) return Collections.emptyMap();
        File folder = pictures.get(0).getParentFile();
        Map<String, String> names = readNames(folder);
        Map<String, String> out = new HashMap<>();
        if (!TEXT_NAME.equals(mode)) {
            Map<String, String> captions = read(folder);
            if (!captions.isEmpty()) return captions;
        }
        for (File f : pictures) {
            String n = names.get(f.getName());
            out.put(f.getName(), n != null ? n : tidy(f.getName()));
        }
        return out;
    }

    /** "03-moon-lake.jpg" to "Moon lake": no extension, no leading number, dashes and underscores as spaces. */
    static String tidy(String fileName) {
        String s = fileName;
        int dot = s.lastIndexOf('.');
        if (dot > 0) s = s.substring(0, dot);
        // "Your pictures" copied before their names were kept: mine-005 reads as "Photo 5".
        java.util.regex.Matcher mine = java.util.regex.Pattern.compile("mine-0*([0-9]+)").matcher(s);
        if (mine.matches()) return "Photo " + mine.group(1);
        s = s.replaceFirst("^[0-9]+[-_ .]+", "").replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
        if (s.isEmpty()) return fileName;
        if (s.length() > MAX_LENGTH) s = s.substring(0, MAX_LENGTH).trim();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
