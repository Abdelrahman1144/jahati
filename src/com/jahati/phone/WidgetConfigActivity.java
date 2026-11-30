package com.jahati.phone;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** The widget's own page: what this widget does, and which people it shows. */
public class WidgetConfigActivity extends Activity {

    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private int mode = WidgetStore.MODE_CONTACT;
    private final List<ContactItem> picked = new ArrayList<>();
    private List<ContactItem> contacts = new ArrayList<>();
    private LinearLayout modeBox;
    private LinearLayout listBox;
    private TextView listTitle;
    private boolean loaded = false;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(RESULT_CANCELED);
        widgetId = getIntent() == null ? AppWidgetManager.INVALID_APPWIDGET_ID
                : getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }
        mode = WidgetStore.mode(this, widgetId);
        picked.addAll(WidgetStore.items(this, widgetId));
        buildUi();
        loadContacts();
    }

    private void buildUi() {
        // The save button lives in a fixed bar above the scrolling page, always visible.
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(getColor(R.color.bg));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.bg));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 24));
        scroll.addView(root);
        setContentView(outer);

        TextView title = new TextView(this);
        title.setText(T.of("إعدادات الوجت"));
        title.setTextSize(22);
        title.setTextColor(getColor(R.color.text));
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText(T.of("اختار الوجت يعمل إيه، وبعدين اضغط حفظ"));
        hint.setTextSize(13);
        hint.setTextColor(getColor(R.color.text_dim));
        hint.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 12));
        root.addView(hint);

        modeBox = new LinearLayout(this);
        modeBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(modeBox);

        listTitle = new TextView(this);
        listTitle.setTextSize(15);
        listTitle.setTextColor(getColor(R.color.text));
        listTitle.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 8));
        root.addView(listTitle);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        TextView save = new TextView(this);
        save.setText(T.of("حفظ"));
        save.setTextSize(16);
        save.setGravity(Gravity.CENTER);
        save.setTextColor(getColor(R.color.on_accent));
        save.setBackgroundResource(R.drawable.bg_widget_btn);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 48));
        slp.setMargins(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 6));
        save.setLayoutParams(slp);
        save.setOnClickListener(v -> save());
        outer.addView(save);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        renderModes();
        renderList();
    }

    private void renderModes() {
        modeBox.removeAllViews();
        String[] labels = new String[]{
                T.of("جهة واحدة — اتصال بلمسة"),
                T.of("مفضلة — لحد ٦ جهات"),
                T.of("أحدث المكالمات"),
                T.of("فتح جهاتي")};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            boolean on = i == mode;
            TextView row = new TextView(this);
            row.setText((on ? "●  " : "○  ") + labels[i]);
            row.setTextSize(15);
            row.setTextColor(getColor(on ? R.color.accent : R.color.text));
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
            if (on) row.setBackgroundResource(R.drawable.bg_ring);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 8);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                mode = index;
                renderModes();
                renderList();
            });
            modeBox.addView(row);
        }
    }

    private void renderList() {
        boolean need = mode == WidgetStore.MODE_CONTACT || mode == WidgetStore.MODE_FAVOURITES;
        listTitle.setVisibility(need ? View.VISIBLE : View.GONE);
        listBox.setVisibility(need ? View.VISIBLE : View.GONE);
        if (!need) return;
        listTitle.setText(mode == WidgetStore.MODE_CONTACT
                ? T.of("اختار جهة واحدة")
                : T.of("اختار لحد ٦ جهات") + " (" + picked.size() + "/6)");
        listBox.removeAllViews();
        if (!loaded) {
            TextView l = new TextView(this);
            l.setText(T.of("بيتم تحميل الجهات..."));
            l.setTextSize(14);
            l.setTextColor(getColor(R.color.text_dim));
            l.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            listBox.addView(l);
            return;
        }
        if (contacts.isEmpty()) {
            TextView l = new TextView(this);
            l.setText(T.of("مفيش جهات على الجهاز"));
            l.setTextSize(14);
            l.setTextColor(getColor(R.color.text_dim));
            l.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            listBox.addView(l);
            return;
        }
        int shown = 0;
        for (ContactItem it : contacts) {
            if (shown >= 400) break;
            shown++;
            final ContactItem item = it;
            boolean on = contains(item);
            TextView row = new TextView(this);
            String name = item.display();
            String num = item.number == null ? "" : item.number;
            row.setText((on ? "✓  " : "") + name + (num.isEmpty() ? "" : "   " + num));
            row.setTextSize(14);
            row.setTextColor(getColor(on ? R.color.accent : R.color.text));
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 11), Ui.dp(this, 10), Ui.dp(this, 11));
            row.setMaxLines(1);
            row.setEllipsize(TextUtils.TruncateAt.END);
            row.setOnClickListener(v -> pick(item));
            listBox.addView(row);
        }
    }

    private boolean contains(ContactItem it) {
        for (ContactItem p : picked) {
            if (it.id > 0 && p.id == it.id) return true;
            if (it.id <= 0 && p.number != null && p.number.equals(it.number)) return true;
        }
        return false;
    }

    private void pick(ContactItem it) {
        if (mode == WidgetStore.MODE_CONTACT) {
            picked.clear();
            picked.add(it);
            renderList();
            return;
        }
        for (int i = 0; i < picked.size(); i++) {
            ContactItem p = picked.get(i);
            if ((it.id > 0 && p.id == it.id)
                    || (it.id <= 0 && p.number != null && p.number.equals(it.number))) {
                picked.remove(i);
                renderList();
                return;
            }
        }
        if (picked.size() >= 6) {
            Toast.makeText(this, T.of("٦ جهات كفاية"), Toast.LENGTH_SHORT).show();
            return;
        }
        picked.add(it);
        renderList();
    }

    private void save() {
        List<ContactItem> keep = new ArrayList<>();
        if (mode == WidgetStore.MODE_CONTACT) {
            if (picked.isEmpty()) {
                Toast.makeText(this, T.of("اختار جهة الأول"), Toast.LENGTH_SHORT).show();
                return;
            }
            keep.add(picked.get(0));
        } else if (mode == WidgetStore.MODE_FAVOURITES) {
            if (picked.isEmpty()) {
                Toast.makeText(this, T.of("اختار جهة الأول"), Toast.LENGTH_SHORT).show();
                return;
            }
            keep.addAll(picked.subList(0, Math.min(6, picked.size())));
        }
        WidgetStore.setMode(this, widgetId, mode);
        WidgetStore.setItems(this, widgetId, keep);
        try {
            WidgetProvider.render(this, AppWidgetManager.getInstance(this), widgetId);
        } catch (Throwable ignored) {
        }
        Intent r = new Intent();
        r.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        setResult(RESULT_OK, r);
        finish();
    }

    private void loadContacts() {
        new Thread(() -> {
            List<ContactItem> list;
            try {
                list = ContactsRepo.load(this);
            } catch (Throwable t) {
                list = new ArrayList<>();
            }
            final List<ContactItem> done = list == null ? new ArrayList<>() : list;
            runOnUiThread(() -> {
                contacts = done;
                loaded = true;
                renderList();
            });
        }).start();
    }
}
