package com.jahati.phone;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

/** Contact id for a phone number, or -1. */
public class ContactId {

    public static long of(Context c, String number) {
        if (number == null) return -1;
        Cursor cur = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            cur = c.getContentResolver().query(uri,
                    new String[]{ContactsContract.PhoneLookup.CONTACT_ID}, null, null, null);
            if (cur != null && cur.moveToFirst()) return cur.getLong(0);
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return -1;
    }
}
