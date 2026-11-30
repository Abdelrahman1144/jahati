package com.jahati.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks the three things a phone app must have before an incoming call can
 * actually appear on screen, and walks the user to the right switch.
 */
public class Health {

    public static boolean notificationsOn(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.areNotificationsEnabled();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean fullScreenOk(Context c) {
        if (Build.VERSION.SDK_INT < 34) return true;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.canUseFullScreenIntent();
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * ColorOS reports "not exempt from battery saving" even when the user already
     * allowed background usage, so the exemption flag alone gives false alarms.
     * We only call it a problem when Android also reports a real background
     * restriction, and we never guess from the settings screen.
     */
    public static boolean batteryOk(Context c) {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return true;
            if (pm.isIgnoringBatteryOptimizations(c.getPackageName())) return true;
            android.app.ActivityManager am =
                    (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            // Android's own "background restricted" flag is the only honest signal.
            // When it is false the app is not being blocked, whatever the exemption
            // flag says, so we stay quiet instead of nagging.
            boolean restricted = false;
            try {
                restricted = am != null && am.isBackgroundRestricted();
            } catch (Throwable ignored) {
            }
            return !restricted;
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean isDialer(Context c) {
        if (Build.VERSION.SDK_INT < 29) return true;
        try {
            RoleManager rm = (RoleManager) c.getSystemService(Context.ROLE_SERVICE);
            return rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER);
        } catch (Throwable t) {
            return true;
        }
    }

    private static List<String> problems(Context c) {
        List<String> out = new ArrayList<>();
        if (!isDialer(c)) out.add(T.of("Jahati مش هو تطبيق التليفون الافتراضي"));
        if (!notificationsOn(c)) out.add(T.of("الإشعارات مقفولة لجاهاتي"));
        if (!fullScreenOk(c)) out.add(T.of("شاشة المكالمة مش مسموح لها تظهر فوق القفل"));
        if (out.isEmpty() && !batteryOk(c)) out.add(T.of("الموبايل بيمنع جاهاتي يشتغل في الخلفية"));
        String err = CallNotifier.lastError;
        if (err != null && !err.isEmpty()) out.add(T.of("آخر مشكلة في الإشعارات: ") + err);
        return out;
    }

    /** Opens the exact settings screen for the first thing that is switched off. */
    public static void openFix(Activity a) {
        try {
            if (!isDialer(a)) {
                if (Build.VERSION.SDK_INT >= 29) {
                    RoleManager rm = (RoleManager) a.getSystemService(Context.ROLE_SERVICE);
                    if (rm != null) {
                        a.startActivity(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER));
                        return;
                    }
                }
            }
            if (!notificationsOn(a)) {
                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                i.putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
                a.startActivity(i);
                return;
            }
            if (outIsBatteryOnly(a)) {
                Intent direct = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                direct.setData(Uri.parse("package:" + a.getPackageName()));
                try {
                    a.startActivity(direct);
                } catch (Throwable t) {
                    a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
                return;
            }
            if (!fullScreenOk(a)) {
                if (Build.VERSION.SDK_INT >= 34) {
                    Intent i = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
                    i.setData(Uri.parse("package:" + a.getPackageName()));
                    a.startActivity(i);
                    return;
                }
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + a.getPackageName()));
                a.startActivity(i);
            }
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + a.getPackageName()));
                a.startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean outIsBatteryOnly(Context c) {
        return isDialer(c) && notificationsOn(c) && fullScreenOk(c) && !batteryOk(c);
    }

    /** One short dialog, only when something is actually off, and only once. */
    public static void checkAndPrompt(final Activity a) {
        if (Prefs.hideHealthPrompt(a)) return;
        List<String> p = problems(a);
        if (p.isEmpty()) return;
        StringBuilder sb = new StringBuilder(T.of("عشان المكالمة الواردة تظهر على الشاشة محتاج:"));
        for (String s : p) sb.append("\n• ").append(s);
        try {
            new AlertDialog.Builder(a)
                    .setTitle(T.of("مكالمات مش هتظهر"))
                    .setMessage(sb.toString())
                    .setPositiveButton(T.of("افتح الإعدادات"), (d, w) -> {
                        // One prompt is enough: he opened the switch himself, we stop asking.
                        Prefs.setHideHealthPrompt(a, true);
                        openFix(a);
                    })
                    .setNeutralButton(T.of("متذكرنيش تاني"), (d, w) -> Prefs.setHideHealthPrompt(a, true))
                    .setNegativeButton(T.of("بعدين"), null)
                    .show();
        } catch (Throwable ignored) {
        }
    }
}
