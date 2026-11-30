package com.jahati.phone;

import android.app.Activity;
import android.app.ProgressDialog;

/** A blocking progress dialog for work that runs off the UI thread. */
public class Busy {

    private static ProgressDialog dialog;

    public static void show(Activity a, String msg) {
        try {
            hide();
            ProgressDialog d = new ProgressDialog(a);
            d.setMessage(msg);
            d.setIndeterminate(true);
            d.setCancelable(false);
            d.show();
            dialog = d;
        } catch (Throwable ignored) {
        }
    }

    public static void text(final Activity a, final String msg) {
        try {
            a.runOnUiThread(new Runnable() {
                @Override public void run() {
                    try {
                        if (dialog != null) dialog.setMessage(msg);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static void hide() {
        try {
            if (dialog != null && dialog.isShowing()) dialog.dismiss();
        } catch (Throwable ignored) {
        }
        dialog = null;
    }
}
