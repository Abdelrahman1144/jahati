package com.jahati.phone;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;

/** Single-contact widget: the photo fills the whole widget, any size. */
public class WidgetPhotoProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            try {
                render(c, m, id);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        try {
            render(c, m, id);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        WidgetStore.delete(c, ids);
    }

    static void render(Context c, AppWidgetManager mgr, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_photo);
        Bundle o = mgr.getAppWidgetOptions(id);
        int wdp = Math.max(40, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110));
        int hdp = Math.max(40, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110));
        float dens = c.getResources().getDisplayMetrics().density;
        float scale = dens;
        // Keep the bitmap small enough for the launcher (about 1.6 MB of pixels).
        while ((wdp * scale) * (hdp * scale) * 4 > 1.6e6 && scale > 0.5f) scale *= 0.85f;
        int wpx = Math.max(40, Math.round(wdp * scale));
        int hpx = Math.max(40, Math.round(hdp * scale));
        float unit = scale; // one dp in bitmap pixels

        List<ContactItem> items = WidgetStore.items(c, id);
        ContactItem it = items.isEmpty() ? null : items.get(0);
        String name = it == null ? T.of("اضغط للاختيار") : it.display();
        String number = it == null || it.number == null ? "" : it.number;

        Bitmap photo = null;
        if (it != null) {
            photo = sharp(c, it.id, it.photoUri, Math.min(1100, Math.max(wpx, hpx)));
            if (photo == null) {
                try {
                    photo = Ui.callPhoto(c, it.id, it.photoUri, number, Math.max(wpx, hpx));
                } catch (Throwable ignored) {
                }
            }
        }
        v.setImageViewBitmap(R.id.pPhoto, frame(photo, name, number, wpx, hpx, unit));

        boolean showName = wdp >= 80 && hdp >= 50;
        boolean buttons = it != null && !number.isEmpty() && wdp >= 105 && hdp >= 90;
        boolean bell = false;
        v.setViewVisibility(R.id.pName, showName ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.pName, name);
        v.setTextViewTextSize(R.id.pName, 2, wdp >= 150 ? 15 : (wdp >= 110 ? 12 : 10));
        v.setViewVisibility(R.id.pButtons, buttons ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.pBell, bell ? View.VISIBLE : View.GONE);
        if (buttons) {
            int b = Math.round(40 * dens);
            v.setImageViewBitmap(R.id.pCall, button(c, b, true));
            v.setImageViewBitmap(R.id.pMsg, button(c, b, false));
            v.setOnClickPendingIntent(R.id.pCall, callIntent(c, id, number));
            v.setOnClickPendingIntent(R.id.pMsg, smsIntent(c, id, number));
        }
        if (bell) {
            v.setImageViewBitmap(R.id.pBell, gear(Math.round(20 * dens)));
            v.setOnClickPendingIntent(R.id.pBell, WidgetProvider.configure(c, id));
        }
        PendingIntent open = it == null ? WidgetProvider.configure(c, id) : openIntent(c, id, it);
        v.setOnClickPendingIntent(R.id.pPhoto, open);
        v.setOnClickPendingIntent(R.id.pName, open);
        mgr.updateAppWidget(id, v);
    }

    /** The photo cropped to fill a rounded rectangle with a thin light border. */
    private static Bitmap frame(Bitmap photo, String name, String number, int w, int h, float unit) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        float r = Math.min(w, h) * 0.40f;
        float inset = 1f * unit;
        RectF box = new RectF(inset, inset, w - inset, h - inset);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (photo != null) {
            float s = Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight());
            float dw = photo.getWidth() * s, dh = photo.getHeight() * s;
            Bitmap scaled = Bitmap.createScaledBitmap(photo, Math.max(1, Math.round(dw)),
                    Math.max(1, Math.round(dh)), true);
            Bitmap crop = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cc = new Canvas(crop);
            cc.drawBitmap(scaled, (w - scaled.getWidth()) / 2f, (h - scaled.getHeight()) / 2f, null);
            p.setShader(new BitmapShader(crop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            cv.drawRoundRect(box, r, r, p);
            p.setShader(null);
        } else {
            String key = number.isEmpty() ? name : number;
            boolean named = false;
            for (int i = 0; i < name.length(); i++) if (Character.isLetter(name.charAt(i))) { named = true; break; }
            p.setColor(named ? Ui.colorFor(key) : 0xFFB91C1C);
            cv.drawRoundRect(box, r, r, p);
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(0x55FFFFFF);
            t.setTextAlign(Paint.Align.CENTER);
            t.setFakeBoldText(true);
            t.setTextSize(Math.min(w, h) * 0.5f);
            String l = "؟";
            for (int i = 0; i < name.length(); i++) {
                if (Character.isLetter(name.charAt(i))) {
                    l = String.valueOf(name.charAt(i)).toUpperCase();
                    break;
                }
            }
            Paint.FontMetrics fm = t.getFontMetrics();
            cv.drawText(l, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, t);
        }
        // Soft dark fade at top and bottom so the white name and buttons read on any photo.
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(new LinearGradient(0, 0, 0, h * 0.4f, 0x88000000, 0x00000000, Shader.TileMode.CLAMP));
        cv.save();
        Path clip = new Path();
        clip.addRoundRect(box, r, r, Path.Direction.CW);
        cv.clipPath(clip);
        cv.drawRect(0, 0, w, h * 0.4f, g);
        Paint g2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        g2.setShader(new LinearGradient(0, h * 0.65f, 0, h, 0x00000000, 0x66000000, Shader.TileMode.CLAMP));
        cv.drawRect(0, h * 0.65f, w, h, g2);
        cv.restore();
        Paint b = new Paint(Paint.ANTI_ALIAS_FLAG);
        b.setStyle(Paint.Style.STROKE);
        b.setStrokeWidth(Math.max(1f, unit));
        b.setColor(0x99FFFFFF);
        cv.drawRoundRect(box, r, r, b);
        return out;
    }

    private static Bitmap button(Context c, int px, boolean call) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF1E3A8A);
        cv.drawCircle(px / 2f, px / 2f, px / 2f, p);
        try {
            android.graphics.drawable.Drawable d = c.getDrawable(call ? R.drawable.ic_call : R.drawable.ic_msg).mutate();
            int in = Math.round(px * 0.26f);
            d.setBounds(in, in, px - in, px - in);
            d.draw(cv);
        } catch (Throwable ignored) {
        }
        return b;
    }

    /**
     * The full contact photo, never the 96px thumbnail: the display photo of the contact
     * first, then the stored uri, sampled so it is at least targetPx on its short side
     * and cropped square-safe by the caller.
     */
    static Bitmap sharp(Context c, long cid, String uri, int targetPx) {
        Bitmap b = null;
        if (cid > 0) {
            try {
                Uri u = Uri.withAppendedPath(android.content.ContentUris.withAppendedId(
                        android.provider.ContactsContract.Contacts.CONTENT_URI, cid),
                        android.provider.ContactsContract.Contacts.Photo.DISPLAY_PHOTO);
                b = decode(c, u, targetPx);
            } catch (Throwable ignored) {
            }
        }
        if (b == null && uri != null && !uri.trim().isEmpty()) {
            try {
                b = decode(c, Uri.parse(uri), targetPx);
            } catch (Throwable ignored) {
            }
        }
        return b;
    }

    private static Bitmap decode(Context c, Uri u, int targetPx) throws Exception {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        java.io.InputStream in = c.getContentResolver().openInputStream(u);
        if (in == null) return null;
        android.graphics.BitmapFactory.decodeStream(in, null, o);
        in.close();
        int shortSide = Math.min(o.outWidth, o.outHeight);
        if (shortSide <= 0) return null;
        int sample = 1;
        while (shortSide / (sample * 2) >= targetPx) sample *= 2;
        android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options();
        o2.inSampleSize = sample;
        in = c.getContentResolver().openInputStream(u);
        if (in == null) return null;
        Bitmap bm = android.graphics.BitmapFactory.decodeStream(in, null, o2);
        in.close();
        return bm;
    }

    private static Bitmap gear(int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x66000000);
        cv.drawCircle(px / 2f, px / 2f, px / 2f, p);
        p.setColor(0xCCFFFFFF);
        cv.drawCircle(px / 2f, px / 2f, px * 0.14f, p);
        return b;
    }

    private static PendingIntent callIntent(Context c, int id, String number) {
        Intent i = new Intent(c, WidgetActionActivity.class);
        i.putExtra(WidgetProvider.EXTRA_NUMBER, number);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        return PendingIntent.getActivity(c, id * 100 + 71, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent smsIntent(Context c, int id, String number) {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, id * 100 + 72, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openIntent(Context c, int id, ContactItem it) {
        Intent i = new Intent(c, ContactDetailActivity.class);
        i.putExtra("contactId", it.id);
        i.putExtra("number", it.number);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, id * 100 + 70, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
