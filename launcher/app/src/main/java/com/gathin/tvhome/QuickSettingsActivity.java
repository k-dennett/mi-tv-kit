package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** Standalone host over another task. Back returns to that task without showing Home. */
public final class QuickSettingsActivity extends Activity {
    private static final String FROM_HOME = "com.gathin.tvhome.PANEL_FROM_HOME";
    private QuickSettingsPanel panel;

    static Intent intent(Context context) {
        // Capture the previous activity before Android pauses Home for this window.
        return new Intent(context, QuickSettingsActivity.class)
                .putExtra(FROM_HOME, MainActivity.inFront())
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setFinishOnTouchOutside(true);
        boolean fromHome = state == null && getIntent().getBooleanExtra(FROM_HOME, false);
        panel = new QuickSettingsPanel(this, getWindow(), fromHome, this::finish);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onPause() {
        panel.close();
        super.onPause();
        if (!isFinishing()) finish();
        overridePendingTransition(0, 0);
    }
}
