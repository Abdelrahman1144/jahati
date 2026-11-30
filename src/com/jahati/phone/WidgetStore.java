package com.jahati.phone;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** What each home-screen widget shows, kept per widget id. */
public class WidgetStore {

    private static final String PREFS = "jahati_widgets";

    public static final int MODE_CONTACT = 0;
    public static final int MODE_FAVOURITES = 1;
    public static final int MODE_RECENTS = 2;
    public static final int MODE_OPEN = 3;

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int mode(Context c, int id) {
        try {
            return sp(c).getInt("w" + id + "_mode", MODE_CONTACT);
        } catch (Throwable t) {
            return MODE_CONTACT;
        }
    }

    public static void setMode(Context c, int id, int mode) {
        sp(c).edit().putInt("w" + id + "_mode", mode).apply();
    }

    public static List<ContactItem> items(Context c, int id) {
        List<ContactItem> out = new ArrayList<>();
        try {
            String raw = sp(c).getString("w" + id + "_items", "");
            if (raw == null || raw.isEmpty()) return out;
            for (String line : raw.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split("\u0001", -1);
                if (p.length < 4) continue;
                long cid = 0;
                try {
                    cid = Long.parseLong(p[0]);
                } catch (Throwable ignored) {
                }
                out.add(new ContactItem(cid, p[1], p[2], p[3]));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void setItems(Context c, int id, List<ContactItem> items) {
        StringBuilder sb = new StringBuilder();
        for (ContactItem it : items) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(it.id).append('\u0001')
                    .append(clean(it.name)).append('\u0001')
                    .append(clean(it.number)).append('\u0001')
                    .append(clean(it.photoUri));
        }
        sp(c).edit().putString("w" + id + "_items", sb.toString()).apply();
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace('\n', ' ').replace('\u0001', ' ');
    }

    public static void delete(Context c, int[] ids) {
        SharedPreferences.Editor e = sp(c).edit();
        for (int id : ids) {
            e.remove("w" + id + "_mode");
            e.remove("w" + id + "_items");
        }
        e.apply();
    }
}
