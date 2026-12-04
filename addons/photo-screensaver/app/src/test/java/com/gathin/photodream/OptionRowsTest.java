package com.gathin.photodream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** OptionsProvider's checks: only values a row offers are saved, in the keys the slideshow reads. */
public class OptionRowsTest {

    /** A SharedPreferences over a map, with an editor that writes straight into it. */
    private static SharedPreferences prefs(Map<String, Object> map) {
        SharedPreferences.Editor[] editor = new SharedPreferences.Editor[1];
        editor[0] = (SharedPreferences.Editor) Proxy.newProxyInstance(OptionRowsTest.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class}, (proxy, m, args) -> {
                    String n = m.getName();
                    if (n.startsWith("put")) map.put((String) args[0], args[1]);
                    else if (n.equals("remove")) map.remove((String) args[0]);
                    else if (n.equals("commit")) return true;
                    return n.equals("apply") ? null : editor[0];
                });
        return (SharedPreferences) Proxy.newProxyInstance(OptionRowsTest.class.getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, m, args) -> {
                    String n = m.getName();
                    if (n.equals("edit")) return editor[0];
                    if (n.equals("contains")) return map.containsKey((String) args[0]);
                    if (n.startsWith("get") && args != null && args.length == 2) {
                        Object v = map.get((String) args[0]);
                        return v != null ? v : args[1];
                    }
                    return null;
                });
    }

    @Test public void listValuesAreCheckedAgainstTheRow() {
        Map<String, Object> map = new HashMap<>();
        SharedPreferences p = prefs(map);
        assertTrue(OptionRows.set(p, "transition", "slide", Choices.TRANSITION, Choices.ORDER));
        assertEquals("slide", map.get("transition"));
        assertFalse(OptionRows.set(p, "transition", "wipe", Choices.TRANSITION));
        assertEquals("slide", map.get("transition"));
        assertFalse(OptionRows.set(p, "transition", "slide", Choices.ORDER));   // not one of the rows given
    }

    @Test public void pictureSizeAndTimePerPicture() {
        Map<String, Object> map = new HashMap<>();
        SharedPreferences p = prefs(map);
        assertTrue(OptionRows.set(p, Options.SCALE, "zoom125"));
        assertEquals("zoom125", map.get(Options.SCALE));
        assertFalse(OptionRows.set(p, Options.SCALE, "huge"));
        assertTrue(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "300"));
        assertEquals(300, map.get(Options.SECONDS_PER_PICTURE));
        assertFalse(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "2"));
        assertFalse(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "soon"));
    }

    @Test public void switchesTakeTrueOrFalse() {
        Map<String, Object> map = new HashMap<>();
        SharedPreferences p = prefs(map);
        assertTrue(OptionRows.set(p, Options.PRINTS, "true"));
        assertEquals(true, map.get(Options.PRINTS));
        assertFalse(OptionRows.set(p, Options.PRINTS, "yes"));
        assertFalse(OptionRows.set(p, "clock", "true"));   // the time is the one TIME row now
    }

    @Test public void clockChoicesAreCheckedToo() {
        Map<String, Object> map = new HashMap<>();
        SharedPreferences p = prefs(map);
        Choices.Choice[] clock = ClockOptions.all(true);
        assertTrue(OptionRows.set(p, "clock_show", "only", clock));
        assertEquals("only", map.get("clock_show"));
        assertTrue(OptionRows.set(p, "clock_move", "drift", clock));
        assertFalse(OptionRows.set(p, "clock_move", "spin", clock));
        assertTrue(OptionRows.set(p, "clock_type", "analog", clock));
        // Below Android 12 there is no analog clock to choose.
        assertFalse(OptionRows.set(p, "clock_type", "analog", ClockOptions.all(false)));
        assertFalse(OptionRows.set(p, "clock", "true", clock));   // the old switch is gone
    }

    @Test public void theOldTimeSwitchesBecomeShowOnce() {
        Map<String, Object> map = new HashMap<>();
        map.put(Options.CLOCK, true);
        map.put(Options.CLOCK_FADES, true);
        ClockOptions.migrate(prefs(map));
        assertEquals("briefly", map.get("clock_show"));   // both on meant "briefly", as before
        assertFalse(map.containsKey(Options.CLOCK));
        map.clear();
        map.put(Options.CLOCK, true);
        ClockOptions.migrate(prefs(map));
        assertEquals("pictures", map.get("clock_show"));
        map.clear();
        ClockOptions.migrate(prefs(map));
        assertEquals("off", map.get("clock_show"));
        map.put("clock_show", "only");
        map.put(Options.CLOCK, true);
        ClockOptions.migrate(prefs(map));   // Show already saved: left alone
        assertEquals("only", map.get("clock_show"));
    }

    private static OptionRows.Row row(String key, String kind, String... values) {
        OptionRows.Row r = new OptionRows.Row();
        r.key = key;
        r.label = key;
        r.kind = kind;
        r.values = values;
        r.labels = values;
        return r;
    }

    @Test public void rowsGreyOutWithTheClosestReason() {
        OptionRows.Row show = row("clock_show", OptionRows.CHOICE, "off", "pictures", "briefly", "only");
        show.why = "Needs Show: not Off";
        OptionRows.Row move = row("clock_move", OptionRows.CHOICE, "still", "shift", "drift", "hop", "float");
        move.needs = "clock_show";
        OptionRows.Row place = row("clock_place", OptionRows.CHOICE, "bottom_left", "center");
        place.needs = "clock_move";
        place.needsIn = ClockOptions.STAYS;
        place.needsWhy = "Only with Movement: Still or Small shift";
        OptionRows.Row frame = row("frame", OptionRows.CHOICE, "none", "gold");
        frame.needs = "clock_show";
        frame.needsIn = new String[]{"off", "pictures", "briefly"};
        frame.needsWhy = "Not used with Clock only";
        java.util.List<OptionRows.Row> rows = java.util.Arrays.asList(show, move, place, frame);

        show.index = 0;   // Off
        assertEquals("Needs Show: not Off", OptionRows.whyOff(rows, move));
        assertEquals("Needs Show: not Off", OptionRows.whyOff(rows, place));   // the reason higher up comes first
        assertTrue(OptionRows.usable(rows, frame));

        show.index = 3;   // Clock only
        move.index = 2;   // Drift
        assertTrue(OptionRows.usable(rows, move));
        assertEquals("Only with Movement: Still or Small shift", OptionRows.whyOff(rows, place));
        assertEquals("Not used with Clock only", OptionRows.whyOff(rows, frame));

        move.index = 1;   // Small shift
        assertTrue(OptionRows.usable(rows, place));
    }

    @Test public void followingHomesClockGreysTheLookRowsAndTheirOwn() {
        OptionRows.Row show = row("clock_show", OptionRows.CHOICE, "off", "pictures", "briefly", "only");
        show.why = "Needs Show: not Off";
        show.index = 1;
        OptionRows.Row same = row("clock_same_home", OptionRows.CHOICE, "off", "on");
        same.asSwitch = true;
        same.needs = "clock_show";
        OptionRows.Row type = row("clock_type", OptionRows.CHOICE, "digital", "analog");
        type.needs = "clock_same_home";
        type.needsIn = new String[]{"off"};
        type.needsWhy = "Follows Home's clock";
        OptionRows.Row style = row("clock_analog_style", OptionRows.CHOICE, "minimal", "classic");
        style.needs = "clock_type";
        style.needsIn = new String[]{"analog"};
        style.needsWhy = "Needs Clock type: Analog";
        java.util.List<OptionRows.Row> rows = java.util.Arrays.asList(show, same, type, style);

        assertTrue(OptionRows.usable(rows, type));
        assertEquals("Needs Clock type: Analog", OptionRows.whyOff(rows, style));
        same.index = 1;   // Same as Home's clock
        assertEquals("Follows Home's clock", OptionRows.whyOff(rows, type));
        assertEquals("Follows Home's clock", OptionRows.whyOff(rows, style));
        show.index = 0;
        assertEquals("Needs Show: not Off", OptionRows.whyOff(rows, same));
    }

    @Test public void homesLookIsLaidOverOnlyForTheClock() {
        Map<String, Object> map = new HashMap<>();
        map.put("clock_color", "#FFFFFF");
        map.put("clock_size", "large");
        Map<String, String> home = new HashMap<>();
        home.put("clock_color", "#123abc");
        home.put("clock_face", "style");
        SharedPreferences look = new HomeClock.Overlay(prefs(map), home);
        assertEquals("#123ABC", ClockOptions.hex(look, ClockOptions.COLOR));   // not a swatch, still taken
        assertEquals("style", ClockOptions.hex(look, ClockOptions.FACE));
        assertEquals("large", ClockOptions.SIZE.get(look));                   // the size stays this app's own
        assertEquals("#FFFFFF", ClockOptions.hex(prefs(map), ClockOptions.COLOR));
        map.put("clock_accent", "red");
        assertEquals("#FFB23C", ClockOptions.hex(prefs(map), ClockOptions.ACCENT));
    }

    @Test public void unknownKeysAndMissingValuesSaveNothing() {
        Map<String, Object> map = new HashMap<>();
        SharedPreferences p = prefs(map);
        assertFalse(OptionRows.set(p, "selection", "R|/storage", Choices.ORDER));
        assertFalse(OptionRows.set(p, null, "x"));
        assertFalse(OptionRows.set(p, Options.SCALE, null));
        assertTrue(map.isEmpty());
    }

    @Test public void aTimePerPictureFromSyncBecomesItsOwnChoice() {
        assertArrayEquals(Choices.SECONDS, OptionRows.secondsChoices(300));
        assertArrayEquals(Choices.SECONDS, OptionRows.secondsChoices(99999));   // out of range: just the presets
        int[] withFifteen = OptionRows.secondsChoices(15);
        assertEquals(Choices.SECONDS.length + 1, withFifteen.length);
        assertEquals(10, withFifteen[0]);
        assertEquals(15, withFifteen[1]);
        assertEquals(20, withFifteen[2]);
        assertEquals(5, OptionRows.secondsChoices(5)[0]);
        assertEquals(3000, OptionRows.secondsChoices(3000)[Choices.SECONDS.length - 1]);

        Map<String, Object> map = new HashMap<>();
        map.put(Options.SECONDS_PER_PICTURE, 15);
        SharedPreferences p = prefs(map);
        assertTrue(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "15"));   // the value in use stays choosable
        assertFalse(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "7"));   // not a choice
        assertTrue(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "20"));
        assertFalse(OptionRows.set(p, Options.SECONDS_PER_PICTURE, "15"));  // 15 was replaced: no longer listed
        assertEquals("1 min 30 s", Choices.secondsLabel(90));
        assertEquals("50 min", Choices.secondsLabel(3000));
    }
}
