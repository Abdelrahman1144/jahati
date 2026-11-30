package com.jahati.phone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.preference.PreferenceManager;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows incoming messages and pulls verification codes out of them. */
public class OtpNotifier {

    public static final String CHANNEL_SMS = "jahati_sms";
    public static final String CHANNEL_OTP = "jahati_otp";
    public static final String PREFS = "jahati_sms_prefs";
    public static final String KEY_AUTO_COPY = "auto_copy_otp";

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            NotificationChannel sms = new NotificationChannel(CHANNEL_SMS, T.of("الرسائل"), NotificationManager.IMPORTANCE_HIGH);
            sms.enableVibration(true);
            nm.createNotificationChannel(sms);
            NotificationChannel otp = new NotificationChannel(CHANNEL_OTP, T.of("أكواد التحقق"), NotificationManager.IMPORTANCE_HIGH);
            otp.enableVibration(true);
            nm.createNotificationChannel(otp);
        } catch (Throwable ignored) {
        }
    }

    public static boolean autoCopy(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_COPY, true);
    }

    public static void setAutoCopy(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_COPY, on).apply();
    }

    /** 4-8 digit code, preferring 6 digits, ignoring years and prices. */
    public static String findCode(String body) {
        if (body == null) return null;
        String best = null;
        try {
            Matcher m = Pattern.compile("(?<!\\d)(\\d{4,8})(?!\\d)").matcher(body);
            while (m.find()) {
                String code = m.group(1);
                if (code.length() == 6) return code;
                if (best == null && code.length() >= 4) best = code;
            }
        } catch (Throwable ignored) {
        }
        return best;
    }

    public static void notifyMessage(Context c, String from, String body, long threadId) {
        ensureChannels(c);
        try {
            Intent open = new Intent(c, ConversationActivity.class);
            open.putExtra("threadId", threadId);
            open.putExtra("address", from);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(c, (int) (threadId & 0x7fffffff), open, flags);

            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL_SMS)
                    : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_chat)
                    .setContentTitle(from == null ? T.of("رسالة جديدة") : from)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify((int) (threadId & 0x7fffffff), b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void notifyOtp(Context c, String from, String code, long threadId) {
        ensureChannels(c);
        try {
            if (autoCopy(c)) copy(c, code);
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm == null) return;

            Intent copy = new Intent(c, CopyOtpReceiver.class);
            copy.setAction("com.jahati.phone.COPY_OTP");
            copy.putExtra("code", code);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent copyPi = PendingIntent.getBroadcast(c, code.hashCode(), copy, flags);

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL_OTP)
                    : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_shield)
                    .setContentTitle(T.of("كود التحقق: ") + code)
                    .setContentText(from == null ? T.of("من رسالة") : from)
                    .setStyle(new Notification.BigTextStyle().bigText(code))
                    .setAutoCancel(true)
                    .addAction(new Notification.Action.Builder(null, T.of("نسخ الكود"), copyPi).build());
            nm.notify(9001, b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void copy(Context c, String code) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("code", code));
        } catch (Throwable ignored) {
        }
    }
}
