package com.jahati.phone;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;
import android.telephony.SmsManager;

/** Lets other apps answer a call with a text while جهاتي is the default SMS app. */
public class HeadlessSmsSendService extends Service {

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (intent != null) {
                Uri data = intent.getData();
                String text = intent.getStringExtra(Intent.EXTRA_TEXT);
                if (text == null) text = intent.getStringExtra("android.intent.extra.TEXT");
                if (data != null && text != null) {
                    String num = data.getSchemeSpecificPart();
                    if (num != null && num.length() > 0) {
                        SmsManager sm = SmsManager.getDefault();
                        sm.sendTextMessage(num, null, text, null, null);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        stopSelf(startId);
        return START_NOT_STICKY;
    }
}
