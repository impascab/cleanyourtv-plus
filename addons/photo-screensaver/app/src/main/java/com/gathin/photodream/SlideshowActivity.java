package com.gathin.photodream;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;

/**
 * The module card on cleanyourtv's Home: the same scene as the screensaver, right away, until Back. Holding OK
 * or pressing Menu opens the settings. The screen stays on while it shows.
 */
public class SlideshowActivity extends Activity {

    private Scene scene;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Built again on every start, so options changed in the settings show at once.
        scene = new Scene(this);
        setContentView(scene.root);
        scene.start();
    }

    @Override
    protected void onStop() {
        if (scene != null) scene.stop();
        scene = null;
        super.onStop();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS) {
            openSettings();
            return true;
        }
        if (isOk(keyCode)) {
            // Not every remote has a Menu key that reaches apps, so holding OK opens the settings too.
            // A short press pauses or resumes, on key-up (see onKeyUp).
            event.startTracking();
            return true;
        }
        if (scene != null) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    scene.step(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    scene.step(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (event.getRepeatCount() == 0) scene.cycleScale(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (event.getRepeatCount() == 0) scene.cycleScale(-1);
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                case KeyEvent.KEYCODE_MEDIA_PLAY:
                case KeyEvent.KEYCODE_MEDIA_PAUSE:
                    if (event.getRepeatCount() == 0) scene.togglePause();
                    return true;
                default:
                    break;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (isOk(keyCode)) {
            openSettings();
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (isOk(keyCode)) {
            // A held OK already opened the settings (onKeyLongPress), and its key-up says so.
            boolean held = (event.getFlags() & KeyEvent.FLAG_CANCELED_LONG_PRESS) != 0 || event.isCanceled();
            if (!held && scene != null) scene.togglePause();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private static boolean isOk(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }
}
