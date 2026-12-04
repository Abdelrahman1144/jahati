/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-jahati-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.jahati.phone;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Contact accounts the app can save into (Google first). */
public class Accounts {

    /** Ownership marker: ABDO-OWN-jahati-2026 */
    public static final String OWNER_MARK = "ABDO-OWN-jahati-2026";


    private static final String PREFS = "jahati_accounts";
    private static final String KEY = "account";

    public static class Item {
        public final String type;
        public final String name;
        public final String label;

        Item(String type, String name, String label) {
            this.type = type;
            this.name = name;
            this.label = label;
        }

        public boolean isLocal() {
            return type == null;
        }
    }

    public static List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        List<Item> google = new ArrayList<>();
        List<Item> others = new ArrayList<>();
        try {
            AccountManager am = AccountManager.get(c);
            Account[] all = am.getAccounts();
            for (Account a : all) {
                if (a == null || a.type == null) continue;
                String t = a.type.toLowerCase();
                if (t.contains("google")) {
                    google.add(new Item(a.type, a.name, "Google · " + a.name));
                } else if (!t.startsWith("com.whatsapp") && !t.startsWith("com.viber")
                        && !t.startsWith("org.telegram") && !t.startsWith("com.instagram")
                        && !t.startsWith("com.facebook")) {
                    others.add(new Item(a.type, a.name, a.type + " · " + a.name));
                }
            }
        } catch (Throwable ignored) {
        }
        out.addAll(google);
        out.addAll(others);
        out.add(new Item(null, null, T.of("الجهاز فقط (من غير مزامنة)")));
        return out;
    }

    public static Item chosen(Context c) {
        List<Item> all = list(c);
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = sp.getString(KEY, null);
        if (saved != null) {
            String[] parts = saved.split("\\|", -1);
            if (parts.length == 2) {
                for (Item i : all) {
                    String t = i.type == null ? "" : i.type;
                    String n = i.name == null ? "" : i.name;
                    if (t.equals(parts[0]) && n.equals(parts[1])) return i;
                }
            }
        }
        for (Item i : all) {
            if (!i.isLocal() && i.type.toLowerCase().contains("google")) return i;
        }
        return all.isEmpty() ? new Item(null, null, T.of("الجهاز فقط")) : all.get(0);
    }

    public static void remember(Context c, Item i) {
        String t = i.type == null ? "" : i.type;
        String n = i.name == null ? "" : i.name;
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, t + "|" + n).apply();
    }

    public static boolean hasGoogle(Context c) {
        for (Item i : list(c)) {
            if (!i.isLocal() && i.type.toLowerCase().contains("google")) return true;
        }
        return false;
    }
}
