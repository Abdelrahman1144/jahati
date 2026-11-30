package com.jahati.phone;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The home-screen widget: up to six columns and three rows, resizable both ways. Every
 * picture is a Bitmap built here, because a widget cannot draw with the app's drawables.
 */
public class WidgetProvider extends AppWidgetProvider {

    static final String EXTRA_NUMBER = "number";

    /** One cell of the widget. */
    private static class Cell {
        String label = "";
        String number = "";
        String photo = "";
        long cid = 0;
        int glyph = 0;      // 0 none, 1 message bubble
        boolean open = false;
    }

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
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_main);
        int mode = WidgetStore.mode(c, id);
        Bundle o = mgr.getAppWidgetOptions(id);
        int wdp = Math.max(110, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110));
        int hdp = Math.max(40, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 40));
        int cols = Math.max(1, Math.min(6, Math.round((wdp + 30f) / 70f)));
        int rows = Math.max(1, Math.min(3, Math.round((hdp + 30f) / 70f)));
        int perSlot = Math.max(40, wdp / cols);
        // One row tall has no space to spare: the title and gear would eat the names.
        int gridH = Math.max(30, Math.max(70 * rows, hdp) - 10);
        int cellH = Math.max(34, gridH / rows);
        boolean labels = perSlot >= 50;

        // The gear floats over the top corner: it costs the grid no height.
        boolean gear = false;
        v.setViewVisibility(R.id.wGear, gear ? View.VISIBLE : View.GONE);
        if (gear) {
            v.setImageViewBitmap(R.id.wGear, gear(c));
            v.setOnClickPendingIntent(R.id.wGear, configure(c, id));
        }

        List<Cell> cells = new ArrayList<>();
        if (mode == WidgetStore.MODE_RECENTS) {
            cells = recents(c);
        } else if (mode == WidgetStore.MODE_OPEN) {
            Cell cell = new Cell();
            cell.label = T.of("جهاتي");
            cell.open = true;
            cells.add(cell);
        } else {
            List<ContactItem> items = WidgetStore.items(c, id);
            for (ContactItem it : items) {
                Cell cell = new Cell();
                cell.label = it.display();
                cell.number = it.number == null ? "" : it.number;
                cell.photo = it.photoUri == null ? "" : it.photoUri;
                cell.cid = it.id;
                cells.add(cell);
            }
            // A single contact: the second cell becomes the message action.
            if (false) {
                Cell msg = new Cell();
                msg.label = T.of("رسالة");
                msg.number = cells.get(0).number;
                msg.glyph = 1;
                cells.add(msg);
            }
            if (cells.isEmpty()) {
                Cell empty = new Cell();
                empty.label = T.of("اضغط للاختيار");
                cells.add(empty);
            }
        }

        // Few people in a big widget: use fewer, bigger cells so each face fills the space.
        int n = Math.max(1, cells.size());
        int effCols = Math.min(cols, n);
        int effRows = Math.min(rows, (n + effCols - 1) / effCols);
        float dens = c.getResources().getDisplayMetrics().density;
        int slotW = Math.max(40, (wdp - 10) / effCols);
        int slotH = Math.max(34, (hdp - 10) / effRows);
        boolean soloPhoto = mode == WidgetStore.MODE_CONTACT && cells.size() == 1 && cells.get(0).cid > 0;
        boolean showLabels = slotW >= 50 && !soloPhoto;
        // The text is sized first, then the face gets what is left, so the name is never cut.
        float nameSp = Math.max(8f, Math.min(14f, Math.min(slotW, slotH) / 10f));
        int reserve = showLabels ? Math.round(2 * nameSp * 1.3f + 8) : 10;
        int dp = soloPhoto
                ? Math.max(18, Math.min(170, Math.min(wdp, hdp) - 6))
                : Math.max(18, Math.min(120, Math.min(slotW - 10, slotH - reserve)));
        int px = Math.round(dp * dens);
        for (int r = 0; r < WidgetIds.ROW.length; r++) {
            v.setViewVisibility(WidgetIds.ROW[r], r < effRows ? View.VISIBLE : View.GONE);
            for (int col = 0; col < 6; col++) {
                int idx = r * effCols + col;
                boolean show = r < effRows && col < effCols && idx < cells.size();
                v.setViewVisibility(WidgetIds.SLOT[r][col], show ? View.VISIBLE : View.GONE);
                if (!show) continue;
                Cell cell = cells.get(idx);
                v.setImageViewBitmap(WidgetIds.AVA[r][col], avatar(c, cell, px));
                v.setTextViewText(WidgetIds.NAME[r][col], pretty(cell.label));
                v.setTextViewTextSize(WidgetIds.NAME[r][col], 2, nameSp);
                v.setViewVisibility(WidgetIds.NAME[r][col], showLabels ? View.VISIBLE : View.GONE);
                v.setOnClickPendingIntent(WidgetIds.SLOT[r][col], soloPhoto ? openPage(c, id, cell) : click(c, id, idx, cell));
            }
        }
        if (mode == WidgetStore.MODE_OPEN) {
            v.setOnClickPendingIntent(R.id.wRoot, click(c, id, 20, cells.get(0)));
        }
        mgr.updateAppWidget(id, v);
    }

    private static Bitmap squareCrop(Bitmap b) {
        int side = Math.min(b.getWidth(), b.getHeight());
        return Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
    }

    private static Bitmap avatar(Context c, Cell cell, int px) {
        if (cell.glyph == 1) return bubble(c, px);
        Bitmap b = null;
        try {
            Bitmap big = WidgetPhotoProvider.sharp(c, cell.cid, cell.photo, px);
            if (big != null) b = squareCrop(big);
        } catch (Throwable ignored) {
        }
        try {
            if (b == null && (cell.cid > 0 || (cell.photo != null && !cell.photo.isEmpty()))) {
                b = Ui.callPhoto(c, cell.cid, cell.photo, cell.number, px);
            }
        } catch (Throwable ignored) {
        }
        if (b == null && cell.number != null && !cell.number.trim().isEmpty()) {
            try {
                b = Ui.photoByNumber(c, cell.number, px);
            } catch (Throwable ignored) {
            }
        }
        if (b == null) b = face(cell, px);
        // Photos come back square; every face in the widget is a circle.
        if (b != null) {
            try {
                b = Ui.circle(b, px);
            } catch (Throwable ignored) {
            }
        }
        return b;
    }

    /**
     * A bare number gets spaces every four digits, so it wraps onto the second line
     * instead of being cut with an ellipsis. A name is left exactly as it is.
     */
    private static String pretty(String label) {
        if (label == null) return "";
        if (hasLetter(label)) return label;
        String digits = label.replaceAll("[^0-9+]", "");
        boolean plus = digits.startsWith("+");
        if (plus) digits = digits.substring(1);
        if (digits.length() < 7) return label;
        StringBuilder sb = new StringBuilder(plus ? "+" : "");
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && i % 4 == 0) sb.append(' ');
            sb.append(digits.charAt(i));
        }
        return sb.toString();
    }

    /** No photo: the first letter of a name, or a person shape for a bare number. */
    private static Bitmap face(Cell cell, int px) {
        String key = cell.number == null || cell.number.isEmpty() ? cell.label : cell.number;
        if (hasLetter(cell.label)) return Ui.letterAvatar(letter(cell.label), key, px);
        return person(key, px);
    }

    private static boolean hasLetter(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    private static String letter(String label) {
        if (label == null) return "؟";
        for (int i = 0; i < label.length(); i++) {
            char ch = label.charAt(i);
            if (Character.isLetter(ch)) return String.valueOf(ch).toUpperCase();
        }
        return "؟";
    }

    private static Bitmap person(String key, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFB91C1C);
        cv.drawCircle(px / 2f, px / 2f, px / 2f, p);
        p.setColor(0xFFFFFFFF);
        cv.drawCircle(px * 0.5f, px * 0.36f, px * 0.15f, p);
        RectF body = new RectF(px * 0.26f, px * 0.58f, px * 0.74f, px * 0.94f);
        cv.drawRoundRect(body, px * 0.18f, px * 0.18f, p);
        return b;
    }

    private static Bitmap bubble(Context c, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Theme.accent(c));
        float pad = px * 0.18f;
        RectF r = new RectF(pad, pad * 1.1f, px - pad, px - pad * 1.9f);
        cv.drawRoundRect(r, px * 0.22f, px * 0.22f, p);
        Path tail = new Path();
        tail.moveTo(px * 0.34f, r.bottom - 1);
        tail.lineTo(px * 0.30f, px - pad * 0.55f);
        tail.lineTo(px * 0.52f, r.bottom - 1);
        tail.close();
        cv.drawPath(tail, p);
        return b;
    }

    private static Bitmap gear(Context c) {
        int px = Math.max(12, Math.round(Ui.dp(c, 15)));
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x99FFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(px * 0.10f);
        float cx = px / 2f, cy = px / 2f;
        cv.drawCircle(cx, cy, px * 0.26f, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            float tx = (float) (cx + Math.cos(a) * px * 0.40f);
            float ty = (float) (cy + Math.sin(a) * px * 0.40f);
            cv.drawCircle(tx, ty, px * 0.07f, p);
        }
        return b;
    }

    private static List<Cell> recents(Context c) {
        List<Cell> out = new ArrayList<>();
        android.database.Cursor cur = null;
        try {
            cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                            CallLog.Calls.CACHED_PHOTO_URI},
                    null, null, CallLog.Calls.DATE + " DESC");
            Set<String> seen = new HashSet<>();
            while (cur != null && cur.moveToNext() && out.size() < 18) {
                String num = cur.getString(0);
                if (num == null || num.trim().isEmpty()) continue;
                if (!seen.add(last9(num))) continue;
                Cell cell = new Cell();
                cell.number = num;
                String nm = cur.getString(1);
                String photo = cur.getString(2);
                cell.photo = photo == null ? "" : photo;
                try {
                    cell.cid = Photos.contactIdFor(num);
                } catch (Throwable ignored) {
                }
                if (nm == null || nm.trim().isEmpty() || cell.cid <= 0) {
                    try {
                        ContactItem hit = ContactsRepo.lookup(c, num);
                        if (hit != null) {
                            cell.label = hit.display();
                            if (hit.id > 0) cell.cid = hit.id;
                            if (cell.photo.isEmpty() && hit.photoUri != null) {
                                cell.photo = hit.photoUri;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (cell.label == null || cell.label.isEmpty()) {
                    cell.label = nm == null || nm.trim().isEmpty() ? num : nm;
                }
                out.add(cell);
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                if (cur != null) cur.close();
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static String last9(String number) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    private static PendingIntent click(Context c, int id, int slot, Cell cell) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        try {
            if (cell.glyph == 1 && cell.number != null && !cell.number.isEmpty()) {
                Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(cell.number)));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return PendingIntent.getActivity(c, id * 100 + slot, i, flags);
            }
            if (cell.open) {
                Intent i = new Intent(c, MainActivity.class);
                i.setAction(Intent.ACTION_MAIN);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return PendingIntent.getActivity(c, id * 100 + slot, i, flags);
            }
            if (cell.number == null || cell.number.trim().isEmpty()) {
                return configure(c, id);
            }
            Intent i = new Intent(c, WidgetActionActivity.class);
            i.putExtra(EXTRA_NUMBER, cell.number);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            return PendingIntent.getActivity(c, id * 100 + slot, i, flags);
        } catch (Throwable t) {
            return configure(c, id);
        }
    }

    private static PendingIntent openPage(Context c, int id, Cell cell) {
        Intent i = new Intent(c, ContactDetailActivity.class);
        i.putExtra("contactId", cell.cid);
        i.putExtra("number", cell.number);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, id * 100 + 71, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent configure(Context c, int id) {
        Intent i = new Intent(c, WidgetConfigActivity.class);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, id * 100 + 90, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
