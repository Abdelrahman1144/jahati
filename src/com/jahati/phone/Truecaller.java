package com.jahati.phone;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/**
 * Opens Truecaller for a number. Truecaller has no public API that hands data back,
 * so the app can only take the user there - it never reads Truecaller's data.
 */
public class Truecaller {

    public static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo("com.truecaller", 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void open(Context c, String number) {
        String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (digits.startsWith("00")) digits = digits.substring(2);
        if (digits.startsWith("0")) digits = "2" + digits;
        String cc = digits.length() > 2 ? digits.substring(0, 2) : "20";
        String rest = digits.length() > 2 ? digits.substring(2) : digits;

        try {
            Intent launch = c.getPackageManager().getLaunchIntentForPackage("com.truecaller");
            if (launch != null) {
                copy(c, number);
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(launch);
                Toast.makeText(c, T.of("الرقم اتنسخ، الصقه في بحث تروكولر"), Toast.LENGTH_LONG).show();
                return;
            }
        } catch (Throwable ignored) {
        }
        Toast.makeText(c, T.of("تروكولر مش مثبّت"), Toast.LENGTH_SHORT).show();
    }

    private static void copy(Context c, String number) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && number != null) {
                cm.setPrimaryClip(ClipData.newPlainText("number", number));
            }
        } catch (Throwable ignored) {
        }
    }
}
