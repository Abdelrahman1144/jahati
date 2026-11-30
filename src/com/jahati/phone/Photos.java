package com.jahati.phone;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.provider.ContactsContract;
import android.util.LruCache;

import java.util.HashMap;
import java.util.Map;

/**
 * Contact photos and names for numbers that came from the call log.
 * The call log's cached photo column is empty on most modern phones, so we
 * build one index from the contacts provider and look numbers up in it.
 */
public class Photos {

    private static final Map<String, String> PHOTO = new HashMap<>();
    private static final Map<String, String> NAME = new HashMap<>();
    private static final Map<String, Long> CID = new HashMap<>();
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(400);
    private static final java.util.HashSet<String> MISS = new java.util.HashSet<>();
    private static volatile boolean loaded = false;

    /** One query over every phone number the user has, keyed by the last 9 digits. */
    public static void load(Context c) {
        Map<String, String> ph = new HashMap<>();
        Map<String, String> nm = new HashMap<>();
        Map<String, Long> ids = new HashMap<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID
                    }, null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    String num = cur.getString(0);
                    if (num == null) continue;
                    String key = Duplicates.last9(num);
                    if (key.length() < 7) continue;
                    String name = cur.getString(1);
                    String photo = cur.getString(3);
                    if (photo == null || photo.trim().isEmpty()) photo = cur.getString(2);
                    if (name != null && !name.trim().isEmpty() && !nm.containsKey(key)) nm.put(key, name);
                    if (photo != null && !photo.trim().isEmpty()) ph.put(key, photo);
                    long cid = cur.getLong(4);
                    if (cid > 0 && !ids.containsKey(key)) ids.put(key, cid);
                }
            }
            // Some phones leave the per-number photo columns empty; the contact
            // row itself still has the photo, so fill the gaps from there.
            Map<Long, String> byId = new HashMap<>();
            Cursor c2 = null;
            try {
                c2 = c.getContentResolver().query(
                        ContactsContract.Contacts.CONTENT_URI,
                        new String[]{
                                ContactsContract.Contacts._ID,
                                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
                                ContactsContract.Contacts.PHOTO_URI
                        },
                        ContactsContract.Contacts.HAS_PHONE_NUMBER + "=1", null, null);
                if (c2 != null) {
                    while (c2.moveToNext()) {
                        String p1 = c2.getString(2);
                        if (p1 == null || p1.trim().isEmpty()) p1 = c2.getString(1);
                        if (p1 != null && !p1.trim().isEmpty()) byId.put(c2.getLong(0), p1);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (c2 != null) c2.close();
            }
            for (Map.Entry<String, Long> e : ids.entrySet()) {
                if (ph.containsKey(e.getKey())) continue;
                String p1 = byId.get(e.getValue());
                if (p1 != null) ph.put(e.getKey(), p1);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        synchronized (PHOTO) {
            PHOTO.clear();
            PHOTO.putAll(ph);
            NAME.clear();
            NAME.putAll(nm);
            CID.clear();
            CID.putAll(ids);
            CACHE.evictAll();
            MISS.clear();
            loaded = true;
        }
    }

    public static void reset() {
        synchronized (PHOTO) {
            PHOTO.clear();
            NAME.clear();
            CID.clear();
            CACHE.evictAll();
            MISS.clear();
            loaded = false;
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static String photoUri(String number) {
        if (number == null) return null;
        String key = Duplicates.last9(number);
        synchronized (PHOTO) {
            return PHOTO.get(key);
        }
    }

    public static long contactIdFor(String number) {
        if (number == null) return 0;
        String key = Duplicates.last9(number);
        synchronized (PHOTO) {
            Long v = CID.get(key);
            return v == null ? 0L : v.longValue();
        }
    }

    public static String nameFor(String number) {
        if (number == null) return null;
        String key = Duplicates.last9(number);
        synchronized (NAME) {
            return NAME.get(key);
        }
    }

    /**
     * Circular photo for a number, or null when the contact has none.
     * Never touches the contacts provider on the caller's thread while the
     * index is still being built, so list drawing cannot stall.
     */
    public static Bitmap round(Context c, String number, String hintUri, int sizePx) {
        String key = number == null ? "" : Duplicates.last9(number);
        Bitmap hit = CACHE.get(key);
        if (hit != null) return hit;
        synchronized (PHOTO) {
            if (MISS.contains(key)) return null;
            if (!loaded) return null;
        }
        Bitmap bmp = null;
        try {
            String uri = photoUri(number);
            if (uri == null || uri.trim().isEmpty()) uri = hintUri;
            if (uri != null && !uri.trim().isEmpty()) bmp = Ui.loadPhoto(c, uri, sizePx);
            if (bmp == null) bmp = Ui.photoFromContact(c, contactIdFor(number), sizePx);
            if (bmp == null && number != null) bmp = Ui.photoByNumber(c, number, sizePx);
        } catch (Throwable ignored) {
        }
        if (bmp == null) {
            synchronized (PHOTO) {
                MISS.add(key);
            }
            return null;
        }
        Bitmap out = Ui.circle(bmp, sizePx);
        if (out != null) CACHE.put(key, out);
        return out;
    }

    /** Resolves photos for a batch of numbers off the main thread. */
    public static void warm(Context c, java.util.Collection<String> numbers, int sizePx) {
        if (numbers == null) return;
        for (String n : numbers) {
            try {
                round(c, n, null, sizePx);
            } catch (Throwable ignored) {
            }
        }
    }
}
