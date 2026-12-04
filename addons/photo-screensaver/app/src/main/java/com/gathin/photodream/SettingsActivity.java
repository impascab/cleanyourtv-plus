package com.gathin.photodream;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * The settings, TV style: grouped rows, each with its value on the right. Left/Right change a value in place, OK
 * toggles a switch or opens what the row names. Reached from the TV's screensaver settings and by holding OK or
 * pressing Menu in the slideshow.
 *
 * The rows are OptionList's, the same list a launcher shows in its own settings (OptionsProvider), so both always
 * offer the same options. A row that depends on another greys out with the reason, as in the launcher.
 */
public class SettingsActivity extends Activity {

    private SharedPreferences preferences;
    private LinearLayout list;
    private Choices.Choice[] choices;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = Options.preferences(this);
        choices = OptionList.choices(this);
        int pad = Ui.dp(this, 40);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(pad * 3, pad, pad * 3, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.PAGE);
        scroll.addView(list);
        setContentView(scroll);
        build(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Back from the picture browser, the access screen or the location question; or changed in the launcher.
        View f = getCurrentFocus();
        build(f != null && f.getTag() instanceof String ? (String) f.getTag() : null);
    }

    /** Draws every row again from OptionList, the focus back on the row with this key (the first row for null). */
    private void build(String focusKey) {
        list.removeAllViews();
        TextView title = Ui.text(this, 30, Ui.TEXT);
        title.setText(R.string.settings_title);
        list.addView(title);
        TextView help = Ui.text(this, 15, Ui.MUTED);
        help.setText(R.string.settings_help);
        help.setPadding(0, Ui.dp(this, 4), 0, 0);
        list.addView(help);

        List<OptionRows.Row> rows = OptionList.build(this);
        String section = null;
        View first = null, focus = null;
        for (OptionRows.Row r : rows) {
            if (!r.section.equals(section)) {
                section = r.section;
                list.addView(Ui.heading(this, section));
            }
            String why = OptionRows.whyOff(rows, r);
            View line = row(r, why);
            list.addView(line);
            if (why == null && first == null) first = line;
            if (why == null && r.key.equals(focusKey)) focus = line;
        }
        View target = focus != null ? focus : first;
        if (target != null) target.requestFocus();
    }

    /** One row: label (and its note) on the left, the value, a switch or a button on the right. */
    private View row(OptionRows.Row r, String why) {
        boolean usable = why == null;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setTag(r.key);
        row.setFocusable(usable);
        row.setBackground(Ui.rowBackground(this));
        int h = Ui.dp(this, 20), v = Ui.dp(this, 12);
        row.setPadding(h, v, h, v);
        row.setMinimumHeight(Ui.dp(this, 64));
        row.setAlpha(usable ? 1f : 0.38f);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, 20, Ui.TEXT);
        name.setText(r.label);
        text.addView(name);
        String note = !usable && !why.isEmpty() ? why : r.sub;
        if (note != null) {
            TextView sub = Ui.text(this, 14, Ui.MUTED);
            sub.setText(note);
            text.addView(sub);
        }
        row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        boolean isSwitch = OptionRows.SWITCH.equals(r.kind) || r.asSwitch;
        if (OptionRows.OPEN.equals(r.kind)) {
            TextView button = Ui.text(this, 18, Ui.MUTED);
            button.setText(r.button + "  ›");
            row.addView(button);
            row.setOnFocusChangeListener((view, focused) -> button.setTextColor(focused ? Ui.TEXT : Ui.MUTED));
            row.setOnClickListener(view -> open(r.intent));
        } else if (isSwitch) {
            Ui.ToggleView toggle = new Ui.ToggleView(this);
            toggle.setOn(r.isOn(), false);
            row.addView(toggle);
            Runnable flip = () -> {
                boolean now = !r.isOn();
                save(r, r.asSwitch ? r.values[now ? 1 : 0] : String.valueOf(now));
            };
            row.setOnClickListener(view -> flip.run());
            row.setOnKeyListener((view, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                flip.run();
                return true;
            });
        } else {
            Ui.ChoiceView picker = new Ui.ChoiceView(this);
            picker.set(r.labels[r.index], r.index, r.labels.length);
            picker.setFocusedLook(false);
            row.addView(picker);
            row.setOnFocusChangeListener((view, focused) -> picker.setFocusedLook(focused));
            row.setOnClickListener(view -> step(r, 1));
            row.setOnKeyListener((view, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                step(r, keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        row.setLayoutParams(lp);
        return row;
    }

    private void step(OptionRows.Row r, int direction) {
        int n = r.values.length;
        save(r, r.values[((r.index + direction) % n + n) % n]);
    }

    /** Saves through the same check the launcher's changes go through, then draws the rows again. */
    private void save(OptionRows.Row r, String value) {
        OptionRows.set(preferences, r.key, value, choices);
        build(r.key);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            if (android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION.equals(intent.getAction())) {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (ActivityNotFoundException ignored) {
                    // No such screen on this TV: it is turned on from the computer (see the browser's note).
                }
            }
        }
    }
}
