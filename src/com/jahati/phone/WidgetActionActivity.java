package com.jahati.phone;

import android.app.Activity;
import android.os.Bundle;

/** One tap on a widget slot: place the call through the app's normal SIM path. */
public class WidgetActionActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String number = getIntent() == null ? null
                : getIntent().getStringExtra(WidgetProvider.EXTRA_NUMBER);
        try {
            if (number != null && !number.trim().isEmpty()) {
                Sims.call(this, number.trim(), null);
            }
        } catch (Throwable ignored) {
        }
        finish();
        try {
            overridePendingTransition(0, 0);
        } catch (Throwable ignored) {
        }
    }
}
