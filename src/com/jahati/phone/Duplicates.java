package com.jahati.phone;

import android.content.ContentValues;
import android.content.ContentProviderOperation;
import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds contacts that Google (or another app) glued together out of several raw contacts,
 * so they can be split back into separate people.
 */
public class Duplicates {

    public static class RawEntry {
        public long rawId;
        public long contactId;
        public String name;
        public String account;
        public final List<String> numbers = new ArrayList<>();

        public String numbersText() {
            StringBuilder sb = new StringBuilder();
            for (String n : numbers) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(n);
            }
            return sb.toString();
        }
    }

    public static class JoinedGroup {
        public long contactId;
        public String label;
        public final List<RawEntry> raws = new ArrayList<>();
    }

    /**
     * Contacts that hold more than one raw contact, i.e. several people glued into one.
     * Three bulk queries total - never one query per contact, which is what made this
     * screen crawl on a 5000-contact book.
     */
    public static List<JoinedGroup> findJoined(Context c) {
        LinkedHashMap<Long, List<RawEntry>> byContact = new LinkedHashMap<>();
        LinkedHashMap<Long, RawEntry> byRaw = new LinkedHashMap<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                    new String[]{
                            ContactsContract.RawContacts._ID,
                            ContactsContract.RawContacts.CONTACT_ID,
                            ContactsContract.RawContacts.ACCOUNT_TYPE
                    },
                    ContactsContract.RawContacts.DELETED + "=0", null,
                    ContactsContract.RawContacts.CONTACT_ID + " ASC");
            if (cur != null) {
                while (cur.moveToNext()) {
                    RawEntry r = new RawEntry();
                    r.rawId = cur.getLong(0);
                    r.contactId = cur.getLong(1);
                    String acc = cur.getString(2);
                    r.account = acc == null ? T.of("الجهاز") : (acc.contains("google") ? "Google" : acc);
                    byRaw.put(r.rawId, r);
                    List<RawEntry> list = byContact.get(r.contactId);
                    if (list == null) {
                        list = new ArrayList<>();
                        byContact.put(r.contactId, list);
                    }
                    list.add(r);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }

        // Names and numbers for every raw contact in one pass.
        Cursor d = null;
        try {
            d = c.getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{
                            ContactsContract.Data.RAW_CONTACT_ID,
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.Data.DATA1
                    },
                    ContactsContract.Data.MIMETYPE + " IN (?,?)",
                    new String[]{
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    }, null);
            if (d != null) {
                while (d.moveToNext()) {
                    RawEntry r = byRaw.get(d.getLong(0));
                    if (r == null) continue;
                    String mime = d.getString(1);
                    String v = d.getString(2);
                    if (v == null || v.trim().isEmpty()) continue;
                    if (ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE.equals(mime)) {
                        r.name = v;
                    } else if (!r.numbers.contains(v)) {
                        r.numbers.add(v);
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (d != null) d.close();
        }

        List<JoinedGroup> out = new ArrayList<>();
        for (Map.Entry<Long, List<RawEntry>> e : byContact.entrySet()) {
            List<RawEntry> raws = e.getValue();
            if (raws.size() < 2) continue;
            JoinedGroup g = new JoinedGroup();
            g.contactId = e.getKey();
            for (RawEntry r : raws) {
                if (r.name == null || r.name.trim().isEmpty()) {
                    r.name = r.numbers.isEmpty() ? "" : r.numbers.get(0);
                }
                g.raws.add(r);
            }
            g.label = raws.get(0).name;
            out.add(g);
        }
        return out;
    }

    private static String displayName(Context c, long contactId) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(
                    android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
                    new String[]{ContactsContract.Contacts.DISPLAY_NAME}, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                String n = cur.getString(0);
                return n == null ? "" : n;
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return "";
    }

    private static RawEntry rawEntry(Context c, long contactId, long rawId, String fallbackName) {
        RawEntry r = new RawEntry();
        r.rawId = rawId;
        r.contactId = contactId;
        r.name = fallbackName;
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.Data.DATA1
                    },
                    ContactsContract.Data.RAW_CONTACT_ID + "=?",
                    new String[]{String.valueOf(rawId)}, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    String mime = cur.getString(0);
                    String v = cur.getString(1);
                    if (mime == null) continue;
                    if (mime.equals(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)) {
                        if (v != null && !v.trim().isEmpty()) r.name = v;
                    } else if (mime.equals(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)) {
                        if (v != null && !v.trim().isEmpty() && !r.numbers.contains(v)) r.numbers.add(v);
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        Cursor a = null;
        try {
            a = c.getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                    new String[]{ContactsContract.RawContacts.ACCOUNT_TYPE},
                    ContactsContract.RawContacts._ID + "=?", new String[]{String.valueOf(rawId)}, null);
            if (a != null && a.moveToFirst()) {
                String t = a.getString(0);
                r.account = t == null ? T.of("الجهاز") : (t.contains("google") ? "Google" : t);
            }
        } catch (Throwable ignored) {
        } finally {
            if (a != null) a.close();
        }
        return r;
    }

    /** Keep this raw contact separate from the rest of the glued group. */
    public static boolean split(Context c, long rawId, List<Long> others) {
        try {
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            for (Long other : others) {
                if (other == null || other == rawId) continue;
                ops.add(separate(rawId, other));
            }
            if (ops.isEmpty()) return false;
            c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            List<Long> all = new ArrayList<>();
            all.add(rawId);
            all.addAll(others);
            touch(c, all);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Keep every raw contact of the group apart from every other one. */
    public static boolean splitAll(Context c, List<Long> raws) {
        try {
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            for (int i = 0; i < raws.size(); i++) {
                for (int j = i + 1; j < raws.size(); j++) {
                    ops.add(separate(raws.get(i), raws.get(j)));
                }
            }
            if (ops.isEmpty()) return false;
            c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            touch(c, raws);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Mark the raw contacts dirty so the account's sync adapter uploads them, then ask for a sync. */
    private static void touch(Context c, List<Long> rawIds) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        for (Long id : rawIds) {
            if (id == null) continue;
            ops.add(ContentProviderOperation.newUpdate(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.DIRTY, 1)
                    .withSelection(ContactsContract.RawContacts._ID + "=?",
                            new String[]{String.valueOf(id)})
                    .build());
        }
        for (int i = 0; i < ops.size(); i += 100) {
            try {
                int end = Math.min(ops.size(), i + 100);
                c.getContentResolver().applyBatch(ContactsContract.AUTHORITY,
                        new ArrayList<>(ops.subList(i, end)));
            } catch (Throwable ignored) {
            }
        }
        if (!bulk) {
            try {
                Sync.request(c, true);
            } catch (Throwable ignored) {
            }
        }
    }

    private static ContentProviderOperation separate(long a, long b) {
        return ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                .withValue(ContactsContract.AggregationExceptions.TYPE,
                        ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE)
                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, a)
                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, b)
                .build();
    }


    public static class NameGroup {
        public String label;
        public final List<Entry> entries = new ArrayList<>();
    }

    /** Different contacts that share the same name. */
    public static List<NameGroup> sameNameGroups(Context c) {
        Map<String, List<Entry>> byName = new LinkedHashMap<>();
        for (Entry e : loadAll(c).values()) {
            if (e.name == null) continue;
            String k = normName(e.name);
            if (k.length() < 2) continue;
            List<Entry> l = byName.get(k);
            if (l == null) {
                l = new ArrayList<>();
                byName.put(k, l);
            }
            l.add(e);
        }
        List<NameGroup> out = new ArrayList<>();
        for (List<Entry> l : byName.values()) {
            if (l.size() < 2) continue;
            NameGroup g = new NameGroup();
            g.label = l.get(0).name;
            g.entries.addAll(l);
            out.add(g);
        }
        return out;
    }

    /** Glue these raw contacts into one contact. */
    public static String lastError = "";

    /** Called from the worker thread so a progress dialog can follow along. */
    public interface Progress {
        void step(int done, int total);
    }

    private static final int CHUNK = 25;
    private static volatile boolean bulk = false;

    /** True while a merge runs, so screens do not kick off a full reload on every provider change. */
    private static volatile boolean busy = false;
    private static int busyDepth = 0;

    public static synchronized void enter() {
        busyDepth++;
        busy = true;
    }

    public static synchronized void exit() {
        if (busyDepth > 0) busyDepth--;
        if (busyDepth == 0) busy = false;
    }

    public static boolean isBusy() {
        return busy;
    }

    public static void beginBulk() {
        bulk = true;
    }

    public static void endBulk(Context c) {
        bulk = false;
        try {
            Sync.request(c, true);
        } catch (Throwable ignored) {
        }
    }

    public static boolean merge(Context c, List<Long> rawIds) {
        return merge(c, rawIds, null);
    }

    public static boolean merge(Context c, List<Long> rawIds, Progress p) {
        lastError = "";
        enter();
        try {
            List<Long> raws = new ArrayList<>();
            for (Long id : rawIds) {
                if (id != null && id > 0 && !raws.contains(id)) raws.add(id);
            }
            if (raws.size() < 2) return false;
            long primary = raws.get(0);
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            for (int i = 1; i < raws.size(); i++) {
                ops.add(ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                        .withValue(ContactsContract.AggregationExceptions.TYPE,
                                ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, primary)
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, raws.get(i))
                        .build());
            }
            int total = ops.size();
            for (int i = 0; i < total; i += CHUNK) {
                int end = Math.min(total, i + CHUNK);
                ArrayList<ContentProviderOperation> part = new ArrayList<>(ops.subList(i, end));
                c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, part);
                if (p != null) p.step(end, total);
            }
            touch(c, raws);
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : ": " + t.getMessage());
            return false;
        } finally {
            exit();
        }
    }

    /**
     * Fallback merge for when the aggregation route is refused: copy the drop contact's rows
     * into the kept raw contact, then delete the duplicate.
     */
    public static boolean mergeHard(Context c, long keepContactId, long dropContactId) {
        lastError = "";
        Cursor cur = null;
        enter();
        try {
            long keepRaw = rawIdOf(c, keepContactId);
            if (keepRaw <= 0) {
                lastError = T.of("مفيش raw contact للجهة الأساسية");
                return false;
            }
            String[] cols = new String[]{
                    ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3,
                    ContactsContract.Data.DATA4, ContactsContract.Data.DATA5, ContactsContract.Data.DATA6,
                    ContactsContract.Data.DATA7, ContactsContract.Data.DATA8, ContactsContract.Data.DATA9,
                    ContactsContract.Data.DATA10, ContactsContract.Data.DATA15
            };
            String[] proj = new String[cols.length + 1];
            proj[0] = ContactsContract.Data.MIMETYPE;
            System.arraycopy(cols, 0, proj, 1, cols.length);

            cur = c.getContentResolver().query(ContactsContract.Data.CONTENT_URI, proj,
                    ContactsContract.Data.CONTACT_ID + "=?",
                    new String[]{String.valueOf(dropContactId)}, null);
            int copied = 0;
            if (cur != null) {
                while (cur.moveToNext()) {
                    String mime = cur.getString(0);
                    if (mime == null) continue;
                    if (mime.equals(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)) continue;
                    if (mime.equals(ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)) continue;
                    if (mime.startsWith("vnd.android.cursor.item/vnd.")) continue;
                    ContentValues v = new ContentValues();
                    v.put(ContactsContract.Data.RAW_CONTACT_ID, keepRaw);
                    v.put(ContactsContract.Data.MIMETYPE, mime);
                    boolean any = false;
                    for (int k = 0; k < cols.length; k++) {
                        if (cur.isNull(k + 1)) continue;
                        String val = cur.getString(k + 1);
                        if (val == null) continue;
                        v.put(cols[k], val);
                        any = true;
                    }
                    if (!any) continue;
                    try {
                        c.getContentResolver().insert(ContactsContract.Data.CONTENT_URI, v);
                        copied++;
                    } catch (Throwable t) {
                        lastError = T.of("نسخ بيانات: ") + t.getClass().getSimpleName();
                    }
                }
            }
            int deleted = 0;
            try {
                deleted = c.getContentResolver().delete(ContactsContract.RawContacts.CONTENT_URI,
                        ContactsContract.RawContacts.CONTACT_ID + "=?",
                        new String[]{String.valueOf(dropContactId)});
            } catch (Throwable t) {
                lastError = T.of("مسح المكرر: ") + t.getClass().getSimpleName();
            }
            if (deleted <= 0) {
                if (lastError.isEmpty()) lastError = T.of("ما قدرت أمسح المكرر");
                return false;
            }
            touch(c, java.util.Collections.singletonList(keepRaw));
            return true;
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
            return false;
        } finally {
            if (cur != null) cur.close();
            exit();
        }
    }

    /** Merge every group of contacts that share the same number. Returns how many were merged. */
    public static int autoMergeByNumber(Context c) {
        return autoMergeByNumber(c, null);
    }

    public static int autoMergeByNumber(Context c, Progress p) {
        int merged = 0;
        beginBulk();
        try {
            java.util.LinkedHashMap<String, List<Long>> byNumber = new java.util.LinkedHashMap<>();
            Cursor cur = c.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    long id = cur.getLong(0);
                    String num = cur.getString(1);
                    String key = norm(num);
                    if (key == null || key.length() < 6) continue;
                    List<Long> ids = byNumber.get(key);
                    if (ids == null) {
                        ids = new ArrayList<>();
                        byNumber.put(key, ids);
                    }
                    if (!ids.contains(id)) ids.add(id);
                }
                cur.close();
            }
            int groups = byNumber.size();
            int seen = 0;
            for (List<Long> ids : byNumber.values()) {
                seen++;
                if (p != null) p.step(seen, groups);
                if (ids.size() < 2) continue;
                long keep = ids.get(0);
                for (int i = 1; i < ids.size(); i++) {
                    List<Long> pair = new ArrayList<>();
                    pair.add(rawIdOf(c, keep));
                    pair.add(rawIdOf(c, ids.get(i)));
                    boolean ok = merge(c, pair);
                    if (!ok) ok = mergeHard(c, keep, ids.get(i));
                    if (ok) merged++;
                }
            }
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName();
        } finally {
            endBulk(c);
        }
        return merged;
    }

    /** Merge contacts that carry exactly the same display name. */
    public static int autoMergeByName(Context c) {
        return autoMergeByName(c, null);
    }

    public static int autoMergeByName(Context c, Progress p) {
        int merged = 0;
        beginBulk();
        try {
            java.util.LinkedHashMap<String, List<Long>> byName = new java.util.LinkedHashMap<>();
            Cursor cur = c.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME},
                    null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    long id = cur.getLong(0);
                    String n = cur.getString(1);
                    if (n == null) continue;
                    n = n.trim().toLowerCase(Locale.ROOT);
                    if (n.length() < 2) continue;
                    List<Long> ids = byName.get(n);
                    if (ids == null) {
                        ids = new ArrayList<>();
                        byName.put(n, ids);
                    }
                    if (!ids.contains(id)) ids.add(id);
                }
                cur.close();
            }
            int groups = byName.size();
            int seen = 0;
            for (List<Long> ids : byName.values()) {
                seen++;
                if (p != null) p.step(seen, groups);
                if (ids.size() < 2) continue;
                long keep = ids.get(0);
                for (int i = 1; i < ids.size(); i++) {
                    List<Long> pair = new ArrayList<>();
                    pair.add(rawIdOf(c, keep));
                    pair.add(rawIdOf(c, ids.get(i)));
                    boolean ok = merge(c, pair);
                    if (!ok) ok = mergeHard(c, keep, ids.get(i));
                    if (ok) merged++;
                }
            }
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName();
        } finally {
            endBulk(c);
        }
        return merged;
    }

    private static String norm(String num) {
        if (num == null) return null;
        String d = num.replaceAll("[^0-9]", "");
        if (d.startsWith("00")) d = d.substring(2);
        if (d.startsWith("0") && d.length() > 9) d = d.substring(1);
        return d;
    }

    public static long rawIdOf(Context c, long contactId) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                    new String[]{ContactsContract.RawContacts._ID},
                    ContactsContract.RawContacts.CONTACT_ID + "=? AND " + ContactsContract.RawContacts.DELETED + "=0",
                    new String[]{String.valueOf(contactId)}, null);
            if (cur != null && cur.moveToFirst()) return cur.getLong(0);
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return -1;
    }

    // ---------- used by the contact page ----------

    public static class Entry {
        public long contactId;
        public String name;
        public final List<String> numbers = new ArrayList<>();

        public String numbersText() {
            StringBuilder sb = new StringBuilder();
            for (String n : numbers) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(n);
            }
            return sb.toString();
        }
    }

    public static List<Entry> sameName(Context c, long excludeId, String name) {
        List<Entry> out = new ArrayList<>();
        String key = normName(name);
        if (key.length() < 2) return out;
        for (Entry e : loadAll(c).values()) {
            if (e.contactId == excludeId) continue;
            if (e.name != null && normName(e.name).equals(key)) out.add(e);
        }
        return out;
    }

    private static LinkedHashMap<Long, Entry> loadAll(Context c) {
        LinkedHashMap<Long, Entry> byId = new LinkedHashMap<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER
                    }, null, null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC");
            if (cur != null) {
                while (cur.moveToNext()) {
                    long id = cur.getLong(0);
                    String name = cur.getString(1);
                    String num = cur.getString(2);
                    Entry e = byId.get(id);
                    if (e == null) {
                        e = new Entry();
                        e.contactId = id;
                        e.name = name;
                        byId.put(id, e);
                    }
                    if (num != null && !num.trim().isEmpty() && !e.numbers.contains(num)) e.numbers.add(num);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return byId;
    }

    public static String normName(String s) {
        if (s == null) return "";
        return s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static String last9(String raw) {
        if (raw == null) return "";
        String d = raw.replaceAll("[^0-9]", "");
        if (d.startsWith("00")) d = d.substring(2);
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }
}
