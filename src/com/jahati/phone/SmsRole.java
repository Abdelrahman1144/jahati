package com.jahati.phone;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.provider.Telephony;
import android.widget.Toast;

/** Default-SMS-app helpers. */
public class SmsRole {

    public static boolean isDefault(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = c.getSystemService(RoleManager.class);
                return rm != null && rm.isRoleHeld(RoleManager.ROLE_SMS);
            }
            String def = Telephony.Sms.getDefaultSmsPackage(c);
            return c.getPackageName().equals(def);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void request(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = a.getSystemService(RoleManager.class);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                    a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_SMS), 900);
                    return;
                }
            }
            Intent i = new Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT);
            i.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, a.getPackageName());
            a.startActivity(i);
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
                Toast.makeText(a, T.of("افتح الإعدادات واختار جهاتي كتطبيق الرسائل"), Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
            }
        }
    }
}
