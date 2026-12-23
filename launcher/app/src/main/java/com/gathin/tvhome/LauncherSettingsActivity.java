package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

public final class LauncherSettingsActivity extends Activity {
    static final String EXTRA_CAN_REORDER = "com.gathin.tvhome.extra.CAN_REORDER";
    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Config config = Config.load(this);
        setContentView(LauncherSettings.layout(config));
        View root = findViewById(android.R.id.content);
        NightMode.bind(root);
        new LauncherSettings(this, root, config, getIntent().getBooleanExtra(EXTRA_CAN_REORDER, false) ? () -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        } : null);
    }
}
