package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * A screensaver's own options, shown in the launcher's look (Settings › Screensaver › <its name>). The screensaver
 * settings contract, version 1: a screensaver app that wants this offers a provider on the authority
 * "<package>.screensaver_options" whose call("rows") lists its options and call("set", key, {"value"}) saves one.
 * The launcher draws whatever rows it gets and knows no option by name, so a screensaver can add options without
 * a launcher change. A row may depend on another: "needs" (its key: that row must be on), or with "needs_in" one of
 * its values instead and "needs_why" the note meanwhile; "why" on a row is its dependents' note while it is off. Rows of a kind it doesn't know are left out; a screensaver without the provider gets its
 * standard settings screen instead (TvScreensaver.settingsActivity).
 */
final class ScreensaverLook {
    static final int VERSION = 1;
    static final String CHOICE = "choice", SWITCH = "switch", OPEN = "open";

    private ScreensaverLook() {
    }

    /** One option row as the screensaver described it. */
    static final class Item {
        String section = "", key = "", label = "", sub, kind = "", needs, intent, button;
        /** With needs: the values of that row that count (instead of it being on), and the note while it has none. */
        String[] needsIn;
        String needsWhy;
        /** On a row others depend on: their note while it is off ("Needs <label> on" when not given). */
        String why;
        String[] labels = new String[0], values = new String[0];
        int index;
        boolean on;
        /** Its current value as saved: a choice's value, a switch's "true" or "false"; null for an "open" row. */
        String saved() {
            if (SWITCH.equals(kind)) return String.valueOf(on);
            if (CHOICE.equals(kind) && index >= 0 && index < values.length) return values[index];
            return null;
        }

        /** A choice of exactly "off" and "on" drawn as a switch. */
        boolean asSwitch;

        boolean isOn() {
            if (SWITCH.equals(kind)) return on;
            return CHOICE.equals(kind) && index > 0;
        }

        /** Its current value for a summary: a choice's label, "On" or "Off"; null for an "open" row. */
        String value() {
            if (SWITCH.equals(kind) || asSwitch) return isOn() ? "On" : "Off";
            if (CHOICE.equals(kind) && index >= 0 && index < labels.length) return labels[index];
            return null;
        }
    }

    /** What a screensaver answered: its name for the title and its rows. */
    static final class Answer {
        final String title;
        final List<Item> items;
        Answer(String title, List<Item> items) { this.title = title; this.items = items; }
    }

    static String authority(String pkg) {
        return pkg + ".screensaver_options";
    }

    private static Uri uri(String pkg) {
        return Uri.parse("content://" + authority(pkg));
    }

    /** The screensaver's rows, or null when it doesn't offer the contract (or a newer one this launcher can't read). */
    static Answer rows(Context ctx, String pkg) {
        Bundle b;
        try {
            b = ctx.getContentResolver().call(uri(pkg), "rows", null, null);
        } catch (RuntimeException e) {   // no such provider, refused, or the app went away
            return null;
        }
        if (b == null || b.getInt("version", 0) != VERSION) return null;
        ArrayList<Bundle> raw = b.getParcelableArrayList("rows");
        if (raw == null) return null;
        List<Item> items = new ArrayList<>();
        for (Bundle r : raw) {
            Item it = new Item();
            it.section = r.getString("section", "");
            it.key = r.getString("key", "");
            it.label = r.getString("label", "");
            it.sub = r.getString("sub");
            it.kind = r.getString("kind", "");
            it.needs = r.getString("needs");
            it.needsIn = r.getStringArray("needs_in");
            it.needsWhy = r.getString("needs_why");
            it.why = r.getString("why");
            it.intent = r.getString("intent");
            it.button = r.getString("button");
            String[] labels = r.getStringArray("labels"), values = r.getStringArray("values");
            if (labels != null) it.labels = labels;
            if (values != null) it.values = values;
            it.index = r.getInt("index", 0);
            it.on = r.getBoolean("on", false);
            it.asSwitch = r.getBoolean("switch", false);
            if (usable(it)) items.add(it);
        }
        return new Answer(b.getString("title", ""), items);
    }

    /** Saves one value; false when the screensaver refused it or couldn't be reached. */
    static boolean set(Context ctx, String pkg, String key, String value) {
        Bundle extras = new Bundle();
        extras.putString("value", value);
        try {
            Bundle b = ctx.getContentResolver().call(uri(pkg), "set", key, extras);
            return b != null && b.getBoolean("ok", false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Whether a row can be drawn: a known kind, with what that kind needs. */
    static boolean usable(Item it) {
        if (it.key.isEmpty() || it.label.isEmpty()) return false;
        switch (it.kind) {
            case CHOICE:
                return it.labels.length > 0 && it.labels.length == it.values.length
                        && it.index >= 0 && it.index < it.labels.length;
            case SWITCH:
                return true;
            case OPEN:
                return it.intent != null && it.button != null;
            default:
                return false;
        }
    }

    /**
     * The row a row depends on is on, or has one of the values in needs_in (or there is none); a missing row counts
     * as off. Only this one step: the launcher chains the steps itself (AppearanceActivity.lookItems).
     */
    static boolean needsMet(List<Item> items, Item it) {
        if (it.needs == null) return true;
        for (Item o : items) {
            if (!o.key.equals(it.needs)) continue;
            if (it.needsIn == null) return o.isOn();
            String v = o.saved();
            for (String ok : it.needsIn) if (ok.equals(v)) return true;
            return false;
        }
        return false;
    }

    /** The label of the row another one depends on, for its "Needs … on" note. */
    static String needsLabel(List<Item> items, Item it) {
        for (Item o : items) if (o.key.equals(it.needs)) return o.label;
        return it.needs;
    }

    /**
     * Whether an "open" row may be started: only one of the screensaver's own screens, or Android's all-files
     * access screen for that same app, so a screensaver can't use the launcher to open anything else.
     */
    static boolean allowed(String pkg, String targetPackage, String action, String dataPackage) {
        if (targetPackage != null) return targetPackage.equals(pkg);
        return Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION.equals(action) && pkg.equals(dataPackage);
    }

    /** The intent of an "open" row, or null when it can't be read or isn't allowed. */
    static Intent intent(String pkg, Item it) {
        try {
            Intent i = Intent.parseUri(it.intent, Intent.URI_INTENT_SCHEME);
            String target = i.getComponent() != null ? i.getComponent().getPackageName() : i.getPackage();
            String data = i.getData() != null && "package".equals(i.getData().getScheme())
                    ? i.getData().getSchemeSpecificPart() : null;
            if (!allowed(pkg, target, i.getAction(), data)) return null;
            return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        } catch (Exception e) {   // an unreadable intent URI, or one this TV can't resolve
            return null;
        }
    }

    /** A short line of the first values, for the row that opens the page: "Fill screen · 5 min · In order". */
    static String summary(List<Item> items, int max) {
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (Item it : items) {
            String v = it.value();
            if (v == null || n == max) continue;
            if (s.length() > 0) s.append(" · ");
            s.append(v);
            n++;
        }
        return s.toString();
    }
}
