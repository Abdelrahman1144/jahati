package com.jahati.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class CopyOtpReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            String code = intent == null ? null : intent.getStringExtra("code");
            if (code != null) {
                OtpNotifier.copy(ctx, code);
                Toast.makeText(ctx, T.of("اتنسخ الكود ") + code, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }
}
