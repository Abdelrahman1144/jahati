package com.jahati.phone;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.ContentResolver;
import android.content.Context;
import android.os.Bundle;
import android.provider.ContactsContract;

/** Nudge the phone to sync contacts so photos and names arrive without opening Google's app. */
public class Sync {

    private static long lastRequest;

    public static int request(Context c) {
        return request(c, false);
    }

    /** Asks every contacts account to sync now. Returns how many accounts it asked. */
    public static int request(Context c, boolean force) {
        int asked = 0;
        long now = System.currentTimeMillis();
        if (!force && now - lastRequest < 60000L) return -1;
        lastRequest = now;
        try {
            AccountManager am = AccountManager.get(c);
            Account[] accounts = am.getAccounts();
            for (Account a : accounts) {
                if (a == null || a.type == null) continue;
                String t = a.type.toLowerCase();
                boolean contactsAccount = t.contains("google") || t.contains("exchange")
                        || t.contains("davdroid") || t.contains("carddav") || t.contains("com.android.contacts");
                if (!contactsAccount) continue;
                try {
                    if (ContentResolver.getIsSyncable(a, ContactsContract.AUTHORITY) <= 0) continue;
                } catch (Throwable ignored) {
                }
                try {
                    ContentResolver.setSyncAutomatically(a, ContactsContract.AUTHORITY, true);
                } catch (Throwable ignored) {
                }
                asked++;
                try {
                    Bundle b = new Bundle();
                    b.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
                    b.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
                    b.putBoolean(ContentResolver.SYNC_EXTRAS_IGNORE_BACKOFF, true);
                    ContentResolver.requestSync(a, ContactsContract.AUTHORITY, b);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return asked;
    }

    /** True while the phone is actually running a contacts sync for any account. */
    public static boolean isSyncing(Context c) {
        try {
            for (Account a : AccountManager.get(c).getAccounts()) {
                if (a == null || a.type == null) continue;
                try {
                    if (ContentResolver.isSyncActive(a, ContactsContract.AUTHORITY)) return true;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Accounts that could carry contacts, whether or not sync is switched on for them. */
    public static int contactsAccountCount(Context c) {
        int n = 0;
        try {
            for (Account a : AccountManager.get(c).getAccounts()) {
                if (a == null || a.type == null) continue;
                String t = a.type.toLowerCase();
                if (t.contains("google") || t.contains("exchange") || t.contains("davdroid")
                        || t.contains("carddav") || t.contains("com.android.contacts")) n++;
            }
        } catch (Throwable ignored) {
        }
        return n;
    }
}
