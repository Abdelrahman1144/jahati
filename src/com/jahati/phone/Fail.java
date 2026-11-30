package com.jahati.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.widget.Toast;

/** Shows the real reason something failed, with the text ready to paste. */
public class Fail {

    public static void show(final Activity a, String what, Throwable t) {
        String body;
        if (t == null) {
            body = T.of("بدون تفاصيل");
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append(t.getClass().getName());
            if (t.getMessage() != null) sb.append("\n").append(t.getMessage());
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < st.length && i < 6; i++) {
                sb.append("\n  at ").append(st[i].toString());
            }
            body = sb.toString();
        }
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Activity.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText(T.of("خطأ"), what + "\n" + body));
        } catch (Throwable ignored) {
        }
        try {
            new AlertDialog.Builder(a)
                    .setTitle(what)
                    .setMessage(body)
                    .setPositiveButton(T.of("نسخ"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            Toast.makeText(a, T.of("اتنسخ — الصقه في تليجرام"), Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton(T.of("تم"), null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    public static void show(final Activity a, String what, String message) {
        show(a, what, new RuntimeException(message == null ? "" : message));
    }
}
