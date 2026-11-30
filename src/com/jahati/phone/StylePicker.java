package com.jahati.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The settings previews: a whole phone screen in miniature for every choice, with the part
 * that the choice changes ringed and pointed at, so it is clear what changes and where.
 */
public class StylePicker {

    public interface OnPick {
        void pick(int index);
    }

    public static final int KIND_INCOMING = 0;
    public static final int KIND_SLIDE = 1;
    public static final int KIND_BUTTONS = 2;

    public static String[] labels(int kind) {
        // Read on every call so the labels follow the language without a restart.
        if (kind == KIND_INCOMING) return new String[]{T.of("شاشة كاملة"), T.of("بانر")};
        if (kind == KIND_SLIDE) return new String[]{T.of("دايمًا"), T.of("لما يكون مقفول")};
        return new String[]{
                T.of("دوائر"), T.of("شريط سحب"), T.of("كبسولتين"),
                T.of("دوائر وشريط"), T.of("دوائر كبيرة"), T.of("أزرار نص")
        };
    }

    public static View row(Context c, int kind, int selected, final OnPick onPick) {
        LinearLayout all = new LinearLayout(c);
        all.setOrientation(LinearLayout.VERTICAL);
        String[] names = labels(kind);
        LinearLayout line = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(c);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setPadding(0, Ui.dp(c, 8), 0, 0);
                all.addView(line);
            }
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Ui.dp(c, 5));
            lp.setMarginStart(Ui.dp(c, 5));
            line.addView(card(c, kind, i, names[i], i == selected, onPick), lp);
        }
        if (names.length % 2 == 1) {
            View filler = new View(c);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Ui.dp(c, 5));
            lp.setMarginStart(Ui.dp(c, 5));
            line.addView(filler, lp);
        }
        return all;
    }

    private static View card(final Context c, final int kind, final int index, String label,
                             boolean selected, final OnPick onPick) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        MiniPreview mini = new MiniPreview(c, kind, index, selected);
        LinearLayout.LayoutParams mp =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 290));
        mini.setLayoutParams(mp);
        box.addView(mini);

        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(selected ? Theme.accent(c) : Ui.dim(c));
        t.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 12));
        box.addView(t);

        box.setOnClickListener(v -> {
            if (onPick != null) onPick.pick(index);
        });
        return box;
    }

    /** One whole phone screen, drawn small. */
    public static class MiniPreview extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path tri = new Path();
        private final int kind;
        private final int index;
        private final boolean selected;

        MiniPreview(Context c, int kind, int index, boolean selected) {
            super(c);
            this.kind = kind;
            this.index = index;
            this.selected = selected;
        }

        private float dp(float v) {
            return Ui.dp(getContext(), v);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            // the phone body and its screen
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF12172A);
            r.set(0, 0, w, h);
            cv.drawRoundRect(r, dp(18), dp(18), p);

            float bez = dp(3);
            RectF scr = new RectF(bez, bez, w - bez, h - bez);
            p.setColor(0xFF0C1120);
            cv.drawRoundRect(scr, dp(16), dp(16), p);

            drawStatus(cv, scr);

            if (kind == KIND_INCOMING) drawIncoming(cv, scr);
            else if (kind == KIND_SLIDE) drawCall(cv, scr, index == 1);
            else drawCall(cv, scr, false);

            // the chosen card is ringed in the app colour
            if (selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2.5f));
                p.setColor(Theme.accent(getContext()));
                r.set(0, 0, w, h);
                cv.drawRoundRect(r, dp(18), dp(18), p);
                p.setStyle(Paint.Style.FILL);
            }
        }

        private void drawStatus(Canvas cv, RectF scr) {
            p.setColor(0x99FFFFFF);
            p.setTextSize(dp(6.5f));
            p.setTextAlign(Paint.Align.LEFT);
            p.setFakeBoldText(true);
            cv.drawText("9:41", scr.left + dp(11), scr.top + dp(11), p);
            p.setFakeBoldText(false);
            p.setColor(0x66FFFFFF);
            r.set(scr.right - dp(24), scr.top + dp(6.5f), scr.right - dp(11), scr.top + dp(10));
            cv.drawRoundRect(r, dp(2), dp(2), p);
            p.setColor(0x66FFFFFF);
            cv.drawCircle(scr.right - dp(30), scr.top + dp(8), dp(2), p);
            // the notch
            p.setColor(0xFF12172A);
            r.set(scr.centerX() - dp(16), scr.top - dp(1), scr.centerX() + dp(16), scr.top + dp(6));
            cv.drawRoundRect(r, dp(4), dp(4), p);
        }

        /** What he sees when the call arrives: whole screen, or a card over what he was doing. */
        private void drawIncoming(Canvas cv, RectF scr) {
            if (index == 0) {
                drawPhoto(cv, scr.left, scr.top, scr.right, scr.top + scr.height() * 0.74f);
                drawName(cv, scr, 0.30f);
                float barY = scr.top + scr.height() * 0.66f;
                drawSlideBar(cv, scr, barY, false);
                drawDeclineAndMessage(cv, scr, barY + dp(30));
                ring(cv, new RectF(scr.left + dp(3), scr.top + dp(3), scr.right - dp(3), scr.bottom - dp(3)));
                tag(cv, scr.centerX(), scr.bottom - dp(22), T.of("الشاشة كلها"));
            } else {
                // the app he was using, dimmed, with the banner pill floating on top
                p.setColor(0xFF141B2E);
                r.set(scr.left, scr.top + dp(14), scr.right, scr.bottom);
                cv.drawRoundRect(r, dp(14), dp(14), p);
                for (int i = 0; i < 7; i++) {
                    float y = scr.top + dp(20) + i * dp(20);
                    p.setColor(0xFF1E2740);
                    cv.drawCircle(scr.left + dp(18), y + dp(7), dp(7), p);
                    p.setColor(0xFF222C48);
                    r.set(scr.left + dp(30), y + dp(2), scr.right - dp(16), y + dp(12));
                    cv.drawRoundRect(r, dp(3), dp(3), p);
                }
                // the pill: black, full width, avatar ring, name over number, two buttons
                RectF pill = new RectF(scr.left + dp(4), scr.top + dp(22),
                        scr.right - dp(4), scr.top + dp(22) + dp(46));
                p.setColor(0xFF121212);
                cv.drawRoundRect(pill, dp(23), dp(23), p);

                float av = pill.top + pill.height() / 2f;
                float ar = dp(14);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.2f));
                p.setColor(0xCCFFFFFF);
                cv.drawCircle(pill.left + dp(10) + ar, av, ar, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xCCFFFFFF);
                cv.drawCircle(pill.left + dp(10) + ar, av - dp(3), dp(3.4f), p);
                r.set(pill.left + dp(10) + ar - dp(5), av + dp(2),
                        pill.left + dp(10) + ar + dp(5), av + dp(8));
                cv.drawRoundRect(r, dp(3), dp(3), p);

                p.setColor(0xFFFFFFFF);
                p.setTextSize(dp(7.6f));
                p.setTextAlign(Paint.Align.LEFT);
                p.setFakeBoldText(true);
                cv.drawText(T.of("سامي الخطيب"), pill.left + dp(10) + ar * 2 + dp(8), av - dp(2), p);
                p.setFakeBoldText(false);
                p.setTextSize(dp(6));
                p.setColor(0xFF9AA0A6);
                cv.drawText(T.of("0100 000 0000"), pill.left + dp(10) + ar * 2 + dp(8), av + dp(7), p);

                p.setColor(Theme.accent(getContext()));
                cv.drawCircle(pill.right - dp(46), av, dp(11), p);
                p.setColor(0xFFFF3B30);
                cv.drawCircle(pill.right - dp(20), av, dp(11), p);
                p.setColor(0xFFFFFFFF);
                cv.drawCircle(pill.right - dp(46), av, dp(2.2f), p);
                cv.drawCircle(pill.right - dp(20), av, dp(2.2f), p);

                ring(cv, pill);
                tag(cv, pill.centerX(), pill.bottom + dp(6), T.of("الكارت فوق الشاشة"));
            }
        }

        /** A normal incoming screen with the answer area the chosen option draws. */
        private void drawCall(Canvas cv, RectF scr, boolean locked) {
            drawPhoto(cv, scr.left, scr.top, scr.right, scr.top + scr.height() * 0.74f);
            drawName(cv, scr, 0.26f);
            if (kind == KIND_SLIDE) {
                float barY = scr.top + scr.height() * 0.62f;
                drawSlideBar(cv, scr, barY, locked);
                ring(cv, new RectF(scr.left + dp(10), barY - dp(6), scr.right - dp(10), barY + dp(30)));
                tag(cv, scr.centerX(), barY + dp(38),
                        locked ? T.of("الشريط + قفل") : T.of("شريط السحب"));
            } else {
                float cy = scr.top + scr.height() * 0.66f;
                drawButtons(cv, scr, cy);
                ring(cv, new RectF(scr.left + dp(8), cy - dp(20), scr.right - dp(8), cy + dp(20)));
                tag(cv, scr.centerX(), cy + dp(26), T.of("أزرار الرد"));
            }
        }

        private void drawPhoto(Canvas cv, float l, float t, float rgt, float bot) {
            p.setShader(new android.graphics.LinearGradient(l, t, rgt, bot,
                    0xFF3E6E6A, 0xFF16202E, android.graphics.Shader.TileMode.CLAMP));
            r.set(l, t, rgt, bot);
            cv.drawRoundRect(r, dp(14), dp(14), p);
            p.setShader(null);
            p.setColor(0x88000000);
            r.set(l, bot - dp(90), rgt, bot);
            cv.drawRoundRect(r, dp(14), dp(14), p);
        }

        private void drawName(Canvas cv, RectF scr, float at) {
            float y = scr.top + scr.height() * at;
            p.setColor(0xFFFFFFFF);
            p.setTextSize(dp(12));
            p.setTextAlign(Paint.Align.CENTER);
            p.setFakeBoldText(true);
            cv.drawText(T.of("أمي"), scr.centerX(), y, p);
            p.setFakeBoldText(false);
            p.setTextSize(dp(7.5f));
            p.setColor(0xDDFFFFFF);
            cv.drawText(T.of("مكالمة واردة"), scr.centerX(), y + dp(13), p);
        }

        private void drawSlideBar(Canvas cv, RectF scr, float barY, boolean locked) {
            float left = scr.left + dp(10), right = scr.right - dp(10);
            p.setColor(0x55FFFFFF);
            r.set(left, barY, right, barY + dp(30));
            cv.drawRoundRect(r, dp(15), dp(15), p);
            p.setColor(0xFFFFFFFF);
            cv.drawCircle(left + dp(15), barY + dp(15), dp(12), p);
            p.setColor(Theme.accent(getContext()));
            cv.drawCircle(left + dp(15), barY + dp(15), dp(6), p);
            p.setColor(0xCCFFFFFF);
            p.setTextSize(dp(7));
            p.setTextAlign(Paint.Align.CENTER);
            cv.drawText(T.of("اسحب للرد"), (left + right) / 2f, barY + dp(18), p);
            if (locked) {
                // the padlock: the bar only shows while the phone is locked
                float lx = right - dp(26), ly = barY + dp(9);
                p.setColor(0xE6FFFFFF);
                r.set(lx, ly, lx + dp(14), ly + dp(11));
                cv.drawRoundRect(r, dp(2), dp(2), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                r.set(lx + dp(3), ly - dp(7), lx + dp(11), ly + dp(2));
                cv.drawArc(r, 180, 180, false, p);
                p.setStyle(Paint.Style.FILL);
            }
        }

        private void drawDeclineAndMessage(Canvas cv, RectF scr, float y) {
            p.setColor(0xFFFF4D5E);
            cv.drawCircle(scr.left + dp(34), y + dp(10), dp(14), p);
            p.setColor(0x33FFFFFF);
            cv.drawCircle(scr.centerX(), y + dp(10), dp(12), p);
            p.setColor(Theme.accent(getContext()));
            cv.drawCircle(scr.right - dp(34), y + dp(10), dp(14), p);
        }

        private void drawButtons(Canvas cv, RectF scr, float cy) {
            int accent = Theme.accent(getContext());
            float w = scr.width();
            float l = scr.left;
            float big = dp(15);
            float small = dp(11);
            switch (index) {
                case 0: // two circles
                    p.setColor(0xFFFF4D5E);
                    cv.drawCircle(l + w * 0.30f, cy, small, p);
                    p.setColor(accent);
                    cv.drawCircle(l + w * 0.70f, cy, small, p);
                    break;
                case 1: // slide pill
                    p.setColor(0x552A3348);
                    r.set(l + w * 0.14f, cy - small, l + w * 0.86f, cy + small);
                    cv.drawRoundRect(r, small, small, p);
                    p.setColor(0xFFFFFFFF);
                    cv.drawCircle(l + w * 0.22f, cy, small * 0.8f, p);
                    break;
                case 2: // two pills
                    p.setColor(accent);
                    r.set(l + w * 0.12f, cy - small, l + w * 0.47f, cy + small);
                    cv.drawRoundRect(r, small, small, p);
                    p.setColor(0xFFFF4D5E);
                    r.set(l + w * 0.53f, cy - small, l + w * 0.88f, cy + small);
                    cv.drawRoundRect(r, small, small, p);
                    break;
                case 3: // circles with a slider line
                    p.setColor(0xFFFF4D5E);
                    cv.drawCircle(l + w * 0.22f, cy, small, p);
                    p.setColor(0xFF4A5570);
                    r.set(l + w * 0.36f, cy - dp(1.5f), l + w * 0.64f, cy + dp(1.5f));
                    cv.drawRoundRect(r, dp(2), dp(2), p);
                    p.setColor(accent);
                    cv.drawCircle(l + w * 0.78f, cy, small, p);
                    break;
                case 4: // big circles
                    p.setColor(0xFFFF4D5E);
                    cv.drawCircle(l + w * 0.28f, cy, big, p);
                    p.setColor(accent);
                    cv.drawCircle(l + w * 0.72f, cy, big, p);
                    break;
                default: // text pills
                    p.setColor(accent);
                    r.set(l + w * 0.10f, cy - small, l + w * 0.48f, cy + small);
                    cv.drawRoundRect(r, small, small, p);
                    p.setColor(0xFFFF4D5E);
                    r.set(l + w * 0.52f, cy - small, l + w * 0.90f, cy + small);
                    cv.drawRoundRect(r, small, small, p);
                    p.setColor(0xFFFFFFFF);
                    p.setTextSize(dp(8));
                    p.setTextAlign(Paint.Align.CENTER);
                    cv.drawText(T.of("رد"), l + w * 0.29f, cy + dp(3), p);
                    cv.drawText(T.of("رفض"), l + w * 0.71f, cy + dp(3), p);
                    break;
            }
        }

        /** The accent ring that says "this is the part that changes". */
        private void ring(Canvas cv, RectF area) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.6f));
            p.setColor(Theme.accent(getContext()));
            r.set(area);
            cv.drawRoundRect(r, dp(8), dp(8), p);
            p.setStyle(Paint.Style.FILL);
        }

        /** A small accent label with an arrow pointing at the ringed part. */
        private void tag(Canvas cv, float cx, float top, String text) {
            p.setTextSize(dp(6.5f));
            p.setTextAlign(Paint.Align.CENTER);
            p.setFakeBoldText(true);
            float tw = p.measureText(text) + dp(10);
            p.setColor(Theme.accent(getContext()));
            r.set(cx - tw / 2f, top, cx + tw / 2f, top + dp(11));
            cv.drawRoundRect(r, dp(5.5f), dp(5.5f), p);
            p.setColor(Ui.onAccent(getContext()));
            cv.drawText(text, cx, top + dp(7.8f), p);
            p.setFakeBoldText(false);
        }
    }
}
