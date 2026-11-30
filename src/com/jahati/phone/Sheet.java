package com.jahati.phone;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** A bottom sheet with plain rows — used for copy/paste and the merge menu. */
public class Sheet {

    public static void show(final Activity a, String title, List<String> labels, List<Runnable> actions) {
        show(a, title, null, labels, actions, null);
    }

    /** Same sheet, with an optional number shown left-to-right and an icon per row. */
    public static void show(final Activity a, String title, String number,
                            List<String> labels, List<Runnable> actions, List<Drawable> icons) {
        try {
            final Dialog d = new Dialog(a);
            LinearLayout root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundResource(R.drawable.bg_sheet);
            root.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 18));

            LinearLayout head = new LinearLayout(a);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 20), Ui.dp(a, 10));

            TextView t = new TextView(a);
            t.setText(title);
            t.setTextColor(Ui.dim(a));
            t.setTextSize(12);
            head.addView(t);

            if (number != null && !number.trim().isEmpty()) {
                TextView num = new TextView(a);
                num.setText(" " + number.trim());
                num.setTextColor(Ui.dim(a));
                num.setTextSize(12);
                // The number is its own view, forced left-to-right, so a leading "+"
                // can never jump to the end of the line.
                num.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
                head.addView(num);
            }
            root.addView(head);

            for (int i = 0; i < labels.size(); i++) {
                final Runnable r = actions.get(i);
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(a, 20), Ui.dp(a, 12), Ui.dp(a, 20), Ui.dp(a, 12));

                ImageView icon = new ImageView(a);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 28));
                ilp.setMarginEnd(Ui.dp(a, 14));
                icon.setLayoutParams(ilp);
                Drawable dr = icons != null && i < icons.size() ? icons.get(i) : null;
                if (dr != null) {
                    icon.setImageDrawable(dr);
                } else {
                    // No icon of its own: leave no empty square behind.
                    icon.setVisibility(android.view.View.GONE);
                    ilp.width = 0;
                    ilp.setMarginEnd(0);
                    icon.setLayoutParams(ilp);
                }
                row.addView(icon);

                TextView label = new TextView(a);
                label.setText(labels.get(i));
                label.setTextColor(Ui.text(a));
                label.setTextSize(15);
                label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                label.setLayoutParams(llp);
                row.addView(label);

                row.setOnClickListener(v -> {
                    try {
                        d.dismiss();
                    } catch (Throwable ignored) {
                    }
                    try {
                        if (r != null) r.run();
                    } catch (Throwable e) {
                        Toast.makeText(a, T.of("ما قدرت أنفّذ: ") + e.getClass().getSimpleName(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
                root.addView(row);
            }

            d.setContentView(root);
            Window w = d.getWindow();
            if (w != null) {
                w.setGravity(Gravity.BOTTOM);
                w.setBackgroundDrawable(new ColorDrawable(0));
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            d.show();
        } catch (Throwable t) {
            Toast.makeText(a, T.of("ما قدرت أفتح القائمة: ") + t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
        }
    }
}
