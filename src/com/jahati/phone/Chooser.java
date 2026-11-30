package com.jahati.phone;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** "How do you want to reach this number?" — SIM plus whichever apps can take it. */
public class Chooser {

    static String digits(String number) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (d.startsWith("00")) d = d.substring(2);
        return d;
    }

    /** The installed app's own icon, or null when it is not on this phone. */
    static Drawable appIcon(Activity a, String pkg) {
        try {
            PackageManager pm = a.getPackageManager();
            return pm.getApplicationIcon(pkg);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Google Meet used to be Duo; both package names exist depending on the phone. */
    static String meetPackage(Activity a) {
        Drawable t = appIcon(a, "com.google.android.apps.tachyon");
        if (t != null) return "com.google.android.apps.tachyon";
        return "com.google.android.apps.meetings";
    }

    static Drawable meetIcon(Activity a) {
        Drawable t = appIcon(a, "com.google.android.apps.tachyon");
        return t != null ? t : appIcon(a, "com.google.android.apps.meetings");
    }

    /** Really installed? Needs the package declared in <queries> on Android 11+. */
    static boolean installed(Activity a, String pkg) {
        try {
            a.getPackageManager().getApplicationInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static Drawable systemIcon(Activity a, int res) {
        try {
            Drawable d = a.getDrawable(res);
            if (d != null) d.setTint(Ui.text(a));
            return d;
        } catch (Throwable t) {
            return null;
        }
    }

    static void open(Activity a, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(a, T.of("التطبيق مش مثبّت"), Toast.LENGTH_SHORT).show();
        }
    }

    static void openIn(Activity a, String pkg, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.setPackage(pkg);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Throwable t) {
            open(a, url);
        }
    }

    public static void call(final Activity a, final String number) {
        if (number == null || number.trim().isEmpty()) return;
        final String d = digits(number);
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        List<Drawable> icons = new ArrayList<>();

        labels.add(T.of("مكالمة عادية"));
        icons.add(systemIcon(a, R.drawable.ic_call));
        acts.add(() -> Sims.call(a, number, null));

        if (d.length() >= 6) {
            // Only the apps that are really on this phone, each with its own icon.
            if (installed(a, "com.whatsapp")) {
                labels.add(T.of("محادثة واتساب"));
                icons.add(appIcon(a, "com.whatsapp"));
                acts.add(() -> open(a, "https://wa.me/" + d));
            }
            if (installed(a, "com.whatsapp.w4b")) {
                labels.add(T.of("محادثة واتساب بزنس"));
                icons.add(appIcon(a, "com.whatsapp.w4b"));
                acts.add(() -> openIn(a, "com.whatsapp.w4b", "https://wa.me/" + d));
            }
            if (installed(a, "org.telegram.messenger")) {
                labels.add(T.of("محادثة تلجرام"));
                icons.add(appIcon(a, "org.telegram.messenger"));
                acts.add(() -> open(a, "tg://resolve?phone=" + d));
            }
            if (installed(a, "org.thoughtcrime.securesms")) {
                labels.add(T.of("محادثة سيجنال"));
                icons.add(appIcon(a, "org.thoughtcrime.securesms"));
                acts.add(() -> open(a, "https://signal.me/#p/+" + d));
            }
            if (installed(a, "com.viber.voip")) {
                labels.add(T.of("محادثة فايبر"));
                icons.add(appIcon(a, "com.viber.voip"));
                acts.add(() -> open(a, "viber://chat?number=%2B" + d));
            }
            if (installed(a, meetPackage(a))) {
                labels.add(T.of("جوجل ميت"));
                icons.add(meetIcon(a));
                acts.add(() -> openIn(a, meetPackage(a), "https://meet.google.com/"));
            }
        }

        Sheet.show(a, T.of("اتصال"), number, labels, acts, icons);
    }

    public static void message(final Activity a, final String number) {
        if (number == null || number.trim().isEmpty()) return;
        final String d = digits(number);
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        List<Drawable> icons = new ArrayList<>();

        labels.add(T.of("رسالة SMS"));
        icons.add(systemIcon(a, R.drawable.ic_msg));
        acts.add(() -> {
            try {
                a.startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))));
            } catch (Throwable t) {
                Toast.makeText(a, T.of("ما في تطبيق رسائل"), Toast.LENGTH_SHORT).show();
            }
        });

        if (d.length() >= 6) {
            if (installed(a, "com.whatsapp")) {
                labels.add(T.of("محادثة واتساب"));
                icons.add(appIcon(a, "com.whatsapp"));
                acts.add(() -> open(a, "https://wa.me/" + d));
            }
            if (installed(a, "com.whatsapp.w4b")) {
                labels.add(T.of("محادثة واتساب بزنس"));
                icons.add(appIcon(a, "com.whatsapp.w4b"));
                acts.add(() -> openIn(a, "com.whatsapp.w4b", "https://wa.me/" + d));
            }
            if (installed(a, "org.telegram.messenger")) {
                labels.add(T.of("محادثة تلجرام"));
                icons.add(appIcon(a, "org.telegram.messenger"));
                acts.add(() -> open(a, "tg://resolve?phone=" + d));
            }
            if (installed(a, "org.thoughtcrime.securesms")) {
                labels.add(T.of("محادثة سيجنال"));
                icons.add(appIcon(a, "org.thoughtcrime.securesms"));
                acts.add(() -> open(a, "https://signal.me/#p/+" + d));
            }
            if (installed(a, "com.viber.voip")) {
                labels.add(T.of("محادثة فايبر"));
                icons.add(appIcon(a, "com.viber.voip"));
                acts.add(() -> open(a, "viber://chat?number=%2B" + d));
            }
        }

        Sheet.show(a, T.of("رسالة"), number, labels, acts, icons);
    }
}
