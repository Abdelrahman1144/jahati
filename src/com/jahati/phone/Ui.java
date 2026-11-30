package com.jahati.phone;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.util.DisplayMetrics;

import java.io.InputStream;

public class Ui {

    /** Theme-aware colours for the places that draw with code instead of a layout. */
    public static int text(android.content.Context c) { return c.getColor(R.color.text); }
    public static int dim(android.content.Context c) { return c.getColor(R.color.text_dim); }
    public static int card(android.content.Context c) { return c.getColor(R.color.card); }
    public static int onAccent(android.content.Context c) { return c.getColor(R.color.on_accent); }
    public static int circle(android.content.Context c) { return c.getColor(R.color.circle); }

    public static int dp(Context c, float v) {
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        return (int) (v * m.density + 0.5f);
    }

    public static Bitmap loadPhoto(Context c, String uri, int sizePx) {
        if (uri == null) return null;
        try {
            // A thumbnail URI is the 96 px copy. Go to the contact's full photo instead,
            // so rows are sharp from the first draw (the contact page already did this).
            long cid = thumbOwner(c, uri);
            if (cid > 0) {
                Bitmap hi = photoFromContact(c, cid, sizePx);
                if (hi != null) return hi;
            }
            Uri u = Uri.parse(uri);
            if (Build.VERSION.SDK_INT >= 29) {
                return c.getContentResolver().loadThumbnail(u, new android.util.Size(sizePx, sizePx), null);
            }
            InputStream in = c.getContentResolver().openInputStream(u);
            if (in == null) return null;
            Bitmap b = BitmapFactory.decodeStream(in);
            in.close();
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** The contact id behind a contacts thumbnail URI, or 0 when the URI is something else. */
    static long thumbOwner(Context c, String uri) {
        try {
            if (uri == null || uri.contains("display_photo")) return 0;
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("com\\.android\\.contacts/(contacts|data)/(\\d+)/photo").matcher(uri);
            if (!m.find()) return 0;
            long id = Long.parseLong(m.group(2));
            if ("contacts".equals(m.group(1))) return id;
            Cursor cur = null;
            try {
                cur = c.getContentResolver().query(
                        android.content.ContentUris.withAppendedId(
                                android.provider.ContactsContract.Data.CONTENT_URI, id),
                        new String[]{android.provider.ContactsContract.Data.CONTACT_ID}, null, null, null);
                if (cur != null && cur.moveToFirst()) return cur.getLong(0);
            } finally {
                if (cur != null) cur.close();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** Reads the stored contact photo straight from the contacts provider. */
    public static Bitmap photoFromContact(Context c, long contactId, int sizePx) {
        if (contactId <= 0) return null;
        InputStream in = null;
        try {
            Uri contactUri = android.content.ContentUris.withAppendedId(
                    android.provider.ContactsContract.Contacts.CONTENT_URI, contactId);
            in = android.provider.ContactsContract.Contacts.openContactPhotoInputStream(
                    c.getContentResolver(), contactUri, true);
            if (in == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int sample = 1;
            int max = Math.max(o.outWidth, o.outHeight);
            while (max / (sample * 2) > sizePx) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            in = android.provider.ContactsContract.Contacts.openContactPhotoInputStream(
                    c.getContentResolver(), contactUri, true);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            return b;
        } catch (Throwable t) {
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    /** Last-resort lookup: asks the contacts provider for a number's photo. */
    public static Bitmap photoByNumber(Context c, String number, int sizePx) {
        Cursor cur = null;
        try {
            android.net.Uri u = android.net.Uri.withAppendedPath(
                    android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    android.net.Uri.encode(number));
            cur = c.getContentResolver().query(u,
                    new String[]{
                            android.provider.ContactsContract.PhoneLookup._ID,
                            android.provider.ContactsContract.PhoneLookup.PHOTO_URI,
                            android.provider.ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI
                    }, null, null, null);
            if (cur != null && cur.moveToNext()) {
                // The stored photo first, the thumbnail only as a fallback: the other
                // order made every avatar soft.
                String uri = cur.getString(1);
                if (uri == null || uri.trim().isEmpty()) uri = cur.getString(2);
                Bitmap b = null;
                if (uri != null && !uri.trim().isEmpty()) b = loadPhoto(c, uri, sizePx);
                if (b == null) b = photoFromContact(c, cur.getLong(0), sizePx);
                return b;
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return null;
    }

    /**
     * The usual spellings of one number: as stored, digits only, with 00 turned into +,
     * without a leading zero, and the last nine digits. A call handle is often written
     * differently from the contact's number, and PhoneLookup misses those variants.
     */
    public static String[] numberForms(String number) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (number == null) return new String[0];
        String n = number.trim();
        if (n.isEmpty()) return new String[0];
        out.add(n);
        String digits = n.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            out.add(digits);
            if (digits.startsWith("00")) out.add("+" + digits.substring(2));
            if (digits.startsWith("0")) out.add(digits.substring(1));
            if (digits.length() > 9) out.add(digits.substring(digits.length() - 9));
        }
        return out.toArray(new String[0]);
    }

    /**
     * The photo of whoever is on a call, from whatever we already know: the URI carried
     * by the call, else the stored photo of the matched contact, else a lookup by number
     * in its usual spellings. Null only when the contact really has no photo.
     */
    public static Bitmap callPhoto(Context c, long contactId, String photoUri, String number, int sizePx) {
        Bitmap b = null;
        try {
            if (photoUri != null && !photoUri.trim().isEmpty()) b = loadPhoto(c, photoUri, sizePx);
        } catch (Throwable ignored) {
        }
        if (b == null) {
            try {
                b = photoFromContact(c, contactId, sizePx);
            } catch (Throwable ignored) {
            }
        }
        if (b == null && number != null) {
            for (String form : numberForms(number)) {
                try {
                    b = photoByNumber(c, form, sizePx);
                } catch (Throwable ignored) {
                }
                if (b != null) break;
            }
        }
        return b;
    }

    /** Full-resolution photo, sampled down to maxPx. Never the tiny thumbnail. */
    public static Bitmap photoFull(Context c, long contactId, String uri, int maxPx) {
        Bitmap b = null;
        if (uri != null && !uri.trim().isEmpty()) {
            try {
                android.net.Uri u = android.net.Uri.parse(uri);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                InputStream in = c.getContentResolver().openInputStream(u);
                if (in != null) {
                    BitmapFactory.decodeStream(in, null, o);
                    in.close();
                }
                int sample = 1;
                int max = Math.max(o.outWidth, o.outHeight);
                while (max / (sample * 2) > maxPx) sample *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                in = c.getContentResolver().openInputStream(u);
                if (in != null) {
                    b = BitmapFactory.decodeStream(in, null, o2);
                    in.close();
                }
            } catch (Throwable ignored) {
            }
        }
        if (b == null) b = photoFromContact(c, contactId, maxPx);
        return b;
    }

    public static Bitmap circle(Bitmap src, int sizePx) {
        if (src == null) return null;
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bitmap scaled = Bitmap.createScaledBitmap(src, sizePx, sizePx, true);
        paint.setShader(new BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        float r = sizePx / 2f;
        canvas.drawCircle(r, r, r, paint);
        return out;
    }

    public static int colorFor(String key) {
        int[] colors = {0xFF7C5CFF, 0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4};
        int h = key == null ? 0 : Math.abs(key.hashCode());
        return colors[h % colors.length];
    }

    public static Bitmap letterAvatar(String letter, String key, int sizePx) {
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(colorFor(key));
        float r = sizePx / 2f;
        canvas.drawCircle(r, r, r, bg);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(sizePx * 0.42f);
        tp.setFakeBoldText(true);
        String lt = letter == null ? "" : letter.trim();
        // A number-only entry (digits, plus, spaces) has no letter to show: always "?".
        String s = (lt.isEmpty() || !Character.isLetter(lt.codePointAt(0))) ? "?" : lt.substring(0, 1).toUpperCase();
        Paint.FontMetrics fm = tp.getFontMetrics();
        canvas.drawText(s, r, r - (fm.ascent + fm.descent) / 2f, tp);
        return out;
    }


    /** The avatar of the banner: the photo inside a thin white ring, or the outline person. */
    public static Bitmap bannerAvatar(android.content.Context c, Bitmap photo, int sizePx) {
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        float r = sizePx / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (photo != null) {
            Bitmap square = Bitmap.createScaledBitmap(photo, (int) sizePx, (int) sizePx, true);
            Bitmap round = Bitmap.createBitmap((int) sizePx, (int) sizePx, Bitmap.Config.ARGB_8888);
            Canvas rc = new Canvas(round);
            Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
            cp.setShader(new android.graphics.BitmapShader(square,
                    android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
            rc.drawCircle(r, r, r - sizePx * 0.05f, cp);
            canvas.drawBitmap(round, 0, 0, null);
        }
        // thin outline, the way the reference draws it
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, sizePx * 0.035f));
        p.setColor(0xCCFFFFFF);
        canvas.drawCircle(r, r, r - sizePx * 0.04f, p);
        p.setStyle(Paint.Style.FILL);
        if (photo == null) {
            // the little person glyph, drawn from the same path the app uses elsewhere
            android.graphics.drawable.Drawable d = c.getDrawable(R.drawable.ic_sf_person);
            if (d != null) {
                int in = (int) (sizePx * 0.28f);
                d.setBounds(in, in, (int) sizePx - in, (int) sizePx - in);
                d.setTint(0xFFFFFFFF);
                d.draw(canvas);
            }
        }
        return out;
    }

    /** A round action button of the banner: filled circle with the white handset on it. */
    public static Bitmap bannerButton(android.content.Context c, int fill, int iconRes,
                                      boolean rotate, int sizePx) {
        Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        float r = sizePx / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(fill);
        canvas.drawCircle(r, r, r, p);
        android.graphics.drawable.Drawable d = c.getDrawable(iconRes);
        if (d != null) {
            int in = (int) (sizePx * 0.26f);
            d.setBounds(in, in, (int) sizePx - in, (int) sizePx - in);
            d.setTint(0xFFFFFFFF);
            if (rotate) {
                canvas.save();
                canvas.rotate(135f, r, r);
                d.draw(canvas);
                canvas.restore();
            } else {
                d.draw(canvas);
            }
        }
        return out;
    }

    /** The circle behind a call-screen button, following the Liquid Glass choice. */
    public static int roundBg(android.content.Context c) {
        return R.drawable.bg_circle_dark;
    }
}
