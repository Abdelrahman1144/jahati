package com.jahati.phone;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telephony.PhoneNumberUtils;

import java.util.ArrayList;
import java.util.List;

public class ContactsRepo {

    /** Kept in memory so coming back to a tab does not re-read thousands of rows. */
    private static List<ContactItem> cache;
    private static long cacheAt;
    private static final long TTL = 20000L;

    public static boolean isFresh() {
        return cache != null && System.currentTimeMillis() - cacheAt < TTL;
    }

    public static List<ContactItem> cached() {
        return cache;
    }

    public static void invalidate() {
        cache = null;
        cacheAt = 0;
    }

    public static List<ContactItem> load(Context ctx) {
        List<ContactItem> fresh = loadNow(ctx);
        cache = fresh;
        cacheAt = System.currentTimeMillis();
        return fresh;
    }

    private static List<ContactItem> loadNow(Context ctx) {
        List<ContactItem> out = new ArrayList<>();
        String[] proj = new String[]{
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI
        };
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    proj, null, null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC");
            if (c != null) {
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String name = c.getString(1);
                    String num = c.getString(2);
                    String photo = c.getString(4) != null && !c.getString(4).trim().isEmpty() ? c.getString(4) : c.getString(3);
                    if (num == null || num.trim().isEmpty()) continue;
                    out.add(new ContactItem(id, name, num, photo));
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        fillMissingPhotos(ctx, out);
        return out;
    }

    private static void fillMissingPhotos(Context ctx, List<ContactItem> items) {
        boolean any = false;
        for (ContactItem i : items) if (i.photoUri == null) { any = true; break; }
        if (!any) return;
        java.util.HashMap<Long, String> photos = new java.util.HashMap<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID,
                            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
                            ContactsContract.Contacts.PHOTO_URI},
                    ContactsContract.Contacts.HAS_PHONE_NUMBER + "=1", null, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String p = c.getString(2) != null ? c.getString(2) : c.getString(1);
                    if (p != null) photos.put(c.getLong(0), p);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        for (int i = 0; i < items.size(); i++) {
            ContactItem it = items.get(i);
            if (it.photoUri == null) {
                String p = photos.get(it.id);
                if (p != null) items.set(i, new ContactItem(it.id, it.name, it.number, p));
            }
        }
    }

    /**
     * The contact behind a number, tried in its usual spellings: a call handle often
     * carries the country code while the contact stores the number without it, and the
     * first query then finds nothing - which is how a call with a saved photo ended up
     * with a placeholder.
     */
    /**
     * Display-only de-duplication: one row per person. Two rows collapse when they point
     * at the same contact with the same number, or carry the same name and the same number
     * written in another format ("011 44751946" and "01144751946"). Numbers are compared on
     * their last nine digits, so a country code or a leading zero makes no difference.
     * Nothing is merged or deleted - the Merge tool still does that.
     */
    public static List<ContactItem> collapse(List<ContactItem> in) {
        if (in == null || in.size() < 2) return in;
        java.util.LinkedHashMap<String, Integer> at = new java.util.LinkedHashMap<>();
        List<ContactItem> out = new ArrayList<>(in.size());
        for (ContactItem it : in) {
            String key = collapseKey(it);
            if (key == null) {
                out.add(it);
                continue;
            }
            Integer prevAt = at.get(key);
            if (prevAt == null) {
                at.put(key, out.size());
                out.add(it);
            } else {
                ContactItem kept = out.get(prevAt);
                if (score(it) > score(kept)) out.set(prevAt, it);
            }
        }
        return out;
    }

    /** A photo beats none, a saved contact beats a bare number, a full number beats a short one. */
    private static int score(ContactItem it) {
        int s = 0;
        if (it.photoUri != null && !it.photoUri.trim().isEmpty()) s += 4;
        if (it.id > 0) s += 2;
        if (digits(it.number).length() > 9) s += 1;
        return s;
    }

    private static String digits(String number) {
        if (number == null) return "";
        StringBuilder b = new StringBuilder(number.length());
        for (int i = 0; i < number.length(); i++) {
            char ch = number.charAt(i);
            if (ch >= '0' && ch <= '9') b.append(ch);
        }
        return b.toString();
    }

    private static String collapseKey(ContactItem it) {
        String d = digits(it.number);
        if (d.isEmpty()) return null;
        String tail = d.length() > 9 ? d.substring(d.length() - 9) : d;
        String who;
        if (it.id > 0) {
            who = "id:" + it.id;
        } else {
            String name = it.display();
            name = name == null ? "" : name.trim().toLowerCase();
            if (name.isEmpty()) return null;
            who = "nm:" + name;
        }
        return who + "|" + tail;
    }

    public static ContactItem lookup(Context ctx, String number) {
        if (number == null) return null;
        for (String form : Ui.numberForms(number)) {
            ContactItem found = lookupOne(ctx, form, number);
            if (found != null) return found;
        }
        return null;
    }

    private static ContactItem lookupOne(Context ctx, String form, String number) {
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(form));
        String[] proj = new String[]{
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                ContactsContract.PhoneLookup.PHOTO_URI,
                ContactsContract.PhoneLookup.CONTACT_ID
        };
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, proj, null, null, null);
            if (c != null && c.moveToFirst()) {
                String full = c.getString(2);
                String thumb = c.getString(1);
                return new ContactItem(c.getLong(3), c.getString(0), number,
                        full != null && !full.trim().isEmpty() ? full : thumb);
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    public static String lookupEmail(Context ctx, String number) {
        if (number == null) return null;
        long id = -1;
        Cursor c = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            c = ctx.getContentResolver().query(uri,
                    new String[]{ContactsContract.PhoneLookup.CONTACT_ID}, null, null, null);
            if (c != null && c.moveToFirst()) id = c.getLong(0);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        if (id < 0) return null;
        Cursor e = null;
        try {
            e = ctx.getContentResolver().query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Email.ADDRESS},
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID + "=?",
                    new String[]{String.valueOf(id)}, null);
            if (e != null && e.moveToFirst()) return e.getString(0);
        } catch (Throwable ignored) {
        } finally {
            if (e != null) e.close();
        }
        return null;
    }

    public static boolean same(String a, String b) {
        try {
            return PhoneNumberUtils.compare(a, b);
        } catch (Throwable t) {
            return a != null && a.equals(b);
        }
    }

    /** Ids of the contacts he starred, for the Favorites tab. */
    /** Stars or unstars a contact, so the Favorites tab can be filled from the app. */
    public static void setStarred(android.content.Context ctx, long id, boolean on) {
        try {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(ContactsContract.Contacts.STARRED, on ? 1 : 0);
            ctx.getContentResolver().update(ContactsContract.Contacts.CONTENT_URI, v,
                    ContactsContract.Contacts._ID + "=?", new String[]{String.valueOf(id)});
            invalidate();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isStarred(android.content.Context ctx, long id) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(
                    android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
                    new String[]{ContactsContract.Contacts.STARRED}, null, null, null);
            return c != null && c.moveToFirst() && c.getInt(0) == 1;
        } catch (Throwable t) {
            return false;
        } finally {
            if (c != null) c.close();
        }
    }

    public static java.util.Set<Long> starredIds(android.content.Context ctx) {
        java.util.Set<Long> out = new java.util.HashSet<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID},
                    ContactsContract.Contacts.STARRED + "=1", null, null);
            if (c != null) {
                while (c.moveToNext()) out.add(c.getLong(0));
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }
}
