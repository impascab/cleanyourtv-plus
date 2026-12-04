package com.gathin.photodream;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * Asks Android once for the TV's rough location, for the weather, and turns the weather on when it is allowed.
 * Opened by a launcher's own settings screen (OptionsProvider's Weather row), since only this app can ask; it shows
 * nothing but Android's own question and goes back at once.
 */
public class AskLocationActivity extends Activity {
    private static final int ASK = 1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Weather.permitted(this)) {
            done(true);
            return;
        }
        if (state == null) requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, ASK);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        done(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED);
    }

    private void done(boolean allowed) {
        if (allowed) Options.preferences(this).edit().putBoolean(Options.WEATHER, true).apply();
        finish();
        overridePendingTransition(0, 0);
    }
}
