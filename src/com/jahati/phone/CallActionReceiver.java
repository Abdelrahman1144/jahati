package com.jahati.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CallActionReceiver extends BroadcastReceiver {

    public static final String ACTION_ANSWER = "com.jahati.phone.ANSWER";
    public static final String ACTION_DECLINE = "com.jahati.phone.DECLINE";
    public static final String ACTION_SPEAKER = "com.jahati.phone.SPEAKER";
    public static final String ACTION_MUTE = "com.jahati.phone.MUTE";
    public static final String ACTION_HANGUP = "com.jahati.phone.HANGUP";

    @Override
    public void onReceive(Context context, Intent intent) {
        CallManager.init(context);
        String a = intent.getAction();
        if (a == null) return;
        if (ACTION_ANSWER.equals(a)) {
            CallManager.answer();
            try {
                android.app.KeyguardManager km =
                        (android.app.KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardLocked()) {
                    Intent ui = new Intent(context, InCallActivity.class);
                    ui.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    context.startActivity(ui);
                }
            } catch (Throwable ignored) {
            }
        } else if (ACTION_DECLINE.equals(a)) {
            CallManager.reject();
        } else if (ACTION_SPEAKER.equals(a)) {
            CallManager.toggleSpeaker();
            CallNotifier.refreshOngoing(context);
        } else if (ACTION_MUTE.equals(a)) {
            CallManager.toggleMute();
            CallNotifier.refreshOngoing(context);
        } else if (ACTION_HANGUP.equals(a)) {
            CallManager.hangup();
        }
    }
}
