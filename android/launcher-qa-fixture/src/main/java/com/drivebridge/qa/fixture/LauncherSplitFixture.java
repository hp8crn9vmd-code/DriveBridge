package com.drivebridge.qa.fixture;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.widget.TextView;

/** Framework-only fixture for a separate test APK process. */
public final class LauncherSplitFixture extends Activity {
    private static final String TAG = "DriveBridgeSplit";
    private boolean touched;

    private void trace(String event) {
        Display screen = getDisplay();
        Log.i(TAG, "fixture-" + event + "; display=" +
                (screen == null ? -1 : screen.getDisplayId()) + "; finishing=" + isFinishing());
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        trace("onCreate");
        touched = state != null && state.getBoolean("touched");
        TextView view = new TextView(this);
        view.setGravity(Gravity.CENTER);
        view.setTextSize(24f);
        view.setTextColor(Color.WHITE);
        update(view);
        view.setOnClickListener(v -> {
            touched = !touched;
            update(view);
            trace("touch");
        });
        setContentView(view);
    }

    private void update(TextView view) {
        view.setText(touched ? "QA touch received" : "QA split window");
        view.setBackgroundColor(touched ? Color.rgb(168, 45, 145) : Color.rgb(12, 89, 56));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("touched", touched);
    }

    @Override protected void onResume() { super.onResume(); trace("onResume"); }
    @Override protected void onPause() { trace("onPause"); super.onPause(); }
    @Override protected void onStop() { trace("onStop"); super.onStop(); }
    @Override protected void onDestroy() { trace("onDestroy"); super.onDestroy(); }
}
