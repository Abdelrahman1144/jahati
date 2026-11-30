package com.jahati.phone;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.provider.CallLog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** iPhone-style bottom sheet for placing a second call: search, recents, contacts. */
public class SecondCallSheet {

    private static class Row {
        String name;
        String number;
        String photo;
    }

    public static void show(final Activity a) {
        final Dialog dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF111827);
        bg.setCornerRadii(new float[]{Ui.dp(a, 26), Ui.dp(a, 26), Ui.dp(a, 26), Ui.dp(a, 26), 0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(Ui.dp(a, 16), Ui.dp(a, 10), Ui.dp(a, 16), Ui.dp(a, 10));

        View handle = new View(a);
        GradientDrawable hb = new GradientDrawable();
        hb.setColor(0xFF3A4252);
        hb.setCornerRadius(Ui.dp(a, 3));
        handle.setBackground(hb);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        handle.setLayoutParams(hp);
        root.addView(handle);

        TextView title = new TextView(a);
        title.setText(T.of("مكالمة تانية"));
        title.setTextSize(18);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(Ui.text(a));
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 6));
        root.addView(title);

        final EditText search = new EditText(a);
        search.setHint(T.of("اكتب اسم أو رقم"));
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(Ui.text(a));
        search.setHintTextColor(Ui.dim(a));
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(a.getColor(R.color.card2));
        sb.setCornerRadius(Ui.dp(a, 14));
        search.setBackground(sb);
        search.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10));
        root.addView(search);

        final ListView list = new ListView(a);
        list.setDivider(null);
        list.setDividerHeight(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.topMargin = Ui.dp(a, 8);
        list.setLayoutParams(lp);
        root.addView(list);

        final List<Row> all = new ArrayList<>();
        final List<Row> shown = new ArrayList<>();
        loadRecents(a, all);
        loadContacts(a, all);

        final BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return shown.size();
            }

            @Override
            public Object getItem(int i) {
                return shown.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View reuse, ViewGroup parent) {
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8));
                Row r = shown.get(i);

                ImageView photo = new ImageView(a);
                LinearLayout.LayoutParams pp =
                        new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44));
                photo.setLayoutParams(pp);
                Bitmap bmp = null;
                try {
                    if (r.photo != null) bmp = Ui.circle(Ui.loadPhoto(a, r.photo, Ui.dp(a, 88)), Ui.dp(a, 88));
                } catch (Throwable ignored) {
                }
                if (bmp == null) bmp = Ui.letterAvatar(r.name, r.number, Ui.dp(a, 88));
                photo.setImageBitmap(bmp);
                row.addView(photo);

                LinearLayout texts = new LinearLayout(a);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tp.setMarginStart(Ui.dp(a, 12));
                texts.setLayoutParams(tp);
                TextView nm = new TextView(a);
                nm.setText(r.name == null || r.name.trim().isEmpty() ? r.number : r.name);
                nm.setTextSize(15);
                nm.setTextColor(Ui.text(a));
                texts.addView(nm);
                TextView num = new TextView(a);
                num.setText(MainActivity.formatNumber(r.number));
                num.setTextSize(12);
                num.setTextColor(Ui.dim(a));
                num.setTextDirection(View.TEXT_DIRECTION_LTR);
                texts.addView(num);
                row.addView(texts);

                ImageView call = new ImageView(a);
                call.setImageResource(R.drawable.ic_call);
                call.setColorFilter(Theme.accent(a));
                LinearLayout.LayoutParams cp =
                        new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22));
                call.setLayoutParams(cp);
                row.addView(call);

                row.setOnClickListener(v -> {
                    if (!CallManager.addCall(a, r.number)) {
                        android.widget.Toast.makeText(a, T.of("مش قادر أفتح مكالمة تانية"),
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                    dlg.dismiss();
                });
                return row;
            }
        };
        list.setAdapter(adapter);

        final Runnable filter = () -> {
            String q = search.getText() == null ? "" : search.getText().toString().trim();
            shown.clear();
            if (q.isEmpty()) {
                shown.addAll(all);
            } else {
                String low = q.toLowerCase();
                String digits = q.replaceAll("[^0-9]", "");
                for (Row r : all) {
                    String nm = r.name == null ? "" : r.name.toLowerCase();
                    String num = r.number == null ? "" : r.number.replaceAll("[^0-9]", "");
                    if (nm.contains(low) || (!digits.isEmpty() && num.contains(digits))) {
                        shown.add(r);
                    }
                }
            }
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a1, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter.run();
            }
        });
        filter.run();

        dlg.setContentView(root);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams params = w.getAttributes();
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.78f);
            w.setAttributes(params);
        }
        dlg.show();
    }

    private static void loadRecents(Context c, List<Row> out) {
        Set<String> seen = new HashSet<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER},
                    null, null, CallLog.Calls.DATE + " DESC");
            if (cur != null) {
                while (cur.moveToNext() && out.size() < 12) {
                    String num = cur.getString(1);
                    if (num == null || num.trim().isEmpty()) continue;
                    String key = num.replaceAll("[^0-9]", "");
                    if (!seen.add(key)) continue;
                    Row r = new Row();
                    r.name = cur.getString(0);
                    r.number = num;
                    out.add(r);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
    }

    private static void loadContacts(Context c, List<Row> out) {
        try {
            List<ContactItem> items = ContactsRepo.isFresh() ? ContactsRepo.cached() : ContactsRepo.load(c);
            if (items == null) return;
            Set<String> seen = new HashSet<>();
            for (ContactItem it : items) {
                if (it == null || it.number == null) continue;
                String key = it.number.replaceAll("[^0-9]", "");
                if (!seen.add(key)) continue;
                Row r = new Row();
                r.name = it.name;
                r.number = it.number;
                r.photo = it.photoUri;
                out.add(r);
                if (out.size() > 400) break;
            }
        } catch (Throwable ignored) {
        }
    }
}
