package com.jahati.phone;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Shows what actually broke instead of closing silently, and keeps the trace for the next report. */
public class Crash {

    private static boolean installed = false;

    public static void install(final Context ctx) {
        if (installed) return;
        installed = true;
        try {
            final Context app = ctx.getApplicationContext();
            final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread t, final Throwable e) {
                    try {
                        StringWriter sw = new StringWriter();
                        e.printStackTrace(new PrintWriter(sw));
                        FileOutputStream fos = new FileOutputStream(new File(app.getFilesDir(), "last_crash.txt"));
                        fos.write(sw.toString().getBytes("UTF-8"));
                        fos.close();
                        final String full = sw.toString();
                        final String msg = e.getClass().getSimpleName()
                                + (e.getMessage() == null ? "" : ": " + e.getMessage());
                        try {
                            android.content.ClipboardManager cm =
                                    (android.content.ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(T.of("خطأ جهاتي"), full));
                        } catch (Throwable ignored) {
                        }
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            @Override public void run() {
                                try {
                                    Toast.makeText(app, T.of("خطأ في جهاتي: ") + msg + T.of(" — التفاصيل اتنسخت، الصقها هنا"),
                                            Toast.LENGTH_LONG).show();
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                        try {
                            Thread.sleep(2600);
                        } catch (Throwable ignored) {
                        }
                    } catch (Throwable ignored) {
                    }
                    if (prev != null) prev.uncaughtException(t, e);
                }
            });
        } catch (Throwable ignored) {
        }
    }
}
