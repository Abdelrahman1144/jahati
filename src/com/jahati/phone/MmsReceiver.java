package com.jahati.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Required so جهاتي can be chosen as the default SMS app. MMS payloads are acknowledged here. */
public class MmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        // Nothing to store yet; being declared is what the system checks.
    }
}
