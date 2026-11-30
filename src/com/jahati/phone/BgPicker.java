package com.jahati.phone;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The backgrounds for an unsaved number, each drawn as a whole little call screen instead
 * of a colour chip, so the choice shows what it actually does. The card that is in use is
 * ringed in green.
 */
public class BgPicker {

    public interface OnPick {
        void pick(int index);
    }

    private static final int GREEN = 0xFF16A34A;

    public static View row(Context c, int selected, final OnPick onPick) {
        LinearLayout all = new LinearLayout(c);
        all.setOrientation(LinearLayout.VERTICAL);
        final int cols = 3;
        int n = CallBackgrounds.count();
        LinearLayout line = null;
        for (int i = 0; i < n; i++) {
            if (i % cols == 0) {
                line = new LinearLayout(c);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setPadding(0, Ui.dp(c, 8), 0, 0);
                all.addView(line);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginStart(Ui.dp(c, 4));
            lp.setMarginEnd(Ui.dp(c, 4));
            line.addView(card(c, i, i == selected, onPick), lp);
        }
        int rem = n % cols;
        if (rem != 0 && line != null) {
            for (int i = 0; i < cols - rem; i++) {
                View filler = new View(c);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 1), 1f);
                lp.setMarginStart(Ui.dp(c, 4));
                lp.setMarginEnd(Ui.dp(c, 4));
                line.addView(filler, lp);
            }
        }
        return all;
    }

    private static View card(final Context c, final int index, boolean selected,
                             final OnPick onPick) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout phone = new FrameLayout(c);
        GradientDrawable frame = new GradientDrawable();
        frame.setShape(GradientDrawable.RECTANGLE);
        frame.setCornerRadius(Ui.dp(c, 16));
        frame.setColor(0xFF0B0F17);
        frame.setStroke(Ui.dp(c, selected ? 2.5f : 1f), selected ? GREEN : 0x33FFFFFF);
        phone.setBackground(frame);
        phone.setPadding(Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3));
        phone.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 134)));

        // The screen of the little phone is the very drawable the call screen paints.
        FrameLayout screen = new FrameLayout(c);
        try {
            screen.setBackground(c.getDrawable(CallBackgrounds.res(index)));
        } catch (Throwable ignored) {
        }
        screen.setClipToOutline(true);
        screen.setOutlineProvider(new ViewOutline());
        phone.addView(screen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Sample data only: a made-up name, never a real contact.
        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView who = new TextView(c);
        who.setText(T.of("أمي"));
        who.setTextColor(0xFFFFFFFF);
        who.setTextSize(11);
        who.setTypeface(null, Typeface.BOLD);
        who.setGravity(Gravity.CENTER);
        names.addView(who);
        TextView sub = new TextView(c);
        sub.setText(T.of("مكالمة واردة"));
        sub.setTextColor(0xCCFFFFFF);
        sub.setTextSize(7);
        sub.setGravity(Gravity.CENTER);
        names.addView(sub);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        nlp.topMargin = Ui.dp(c, 24);
        screen.addView(names, nlp);

        LinearLayout answers = new LinearLayout(c);
        answers.setOrientation(LinearLayout.HORIZONTAL);
        answers.setGravity(Gravity.CENTER);
        answers.addView(dot(c, 0xFFE11D48));
        answers.addView(dot(c, 0x00000000));
        answers.addView(dot(c, 0xFF16A34A));
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        alp.bottomMargin = Ui.dp(c, 10);
        screen.addView(answers, alp);

        box.addView(phone);

        TextView lab = new TextView(c);
        lab.setText(CallBackgrounds.label(index));
        lab.setTextSize(12);
        lab.setTextColor(selected ? GREEN : Ui.dim(c));
        lab.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        lab.setGravity(Gravity.CENTER);
        lab.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 10));
        box.addView(lab);

        box.setOnClickListener(v -> {
            if (onPick != null) onPick.pick(index);
        });
        return box;
    }

    private static View dot(Context c, int color) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        v.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14));
        lp.setMarginStart(Ui.dp(c, 8));
        lp.setMarginEnd(Ui.dp(c, 8));
        v.setLayoutParams(lp);
        return v;
    }

    private static class ViewOutline extends android.view.ViewOutlineProvider {
        @Override
        public void getOutline(View v, android.graphics.Outline o) {
            o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(v.getContext(), 13));
        }
    }
}
