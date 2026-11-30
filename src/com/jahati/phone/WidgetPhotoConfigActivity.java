package com.jahati.phone;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Pick the one contact a photo widget shows. */
public class WidgetPhotoConfigActivity extends Activity {

    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private List<ContactItem> contacts = new ArrayList<>();
    private LinearLayout listBox;
    private EditText search;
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 8));
        TextView title = new TextView(this);
        title.setText(T.of("اختار الجهة"));
        title.setTextSize(22);
        title.setTextColor(getColor(R.color.text));
        root.addView(title);
        search = new EditText(this);
        search.setHint(T.of("ابحث بالاسم أو الرقم"));
        search.setSingleLine(true);
        search.setTextColor(getColor(R.color.text));
        search.setHintTextColor(getColor(R.color.text_dim));
        root.addView(search);
        ScrollView sv = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listBox);
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) { render(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        render();
        new Thread(() -> {
            List<ContactItem> list;
            try {
                list = ContactsRepo.load(this);
            } catch (Throwable t) {
                list = new ArrayList<>();
            }
            final List<ContactItem> done = list == null ? new ArrayList<ContactItem>() : list;
            runOnUiThread(() -> {
                contacts = done;
                loaded = true;
                render();
            });
        }).start();
    }

    private void render() {
        listBox.removeAllViews();
        if (!loaded) {
            listBox.addView(line(T.of("بيتم تحميل الجهات..."), false, null));
            return;
        }
        String q = search.getText().toString().trim().toLowerCase();
        int shown = 0;
        for (ContactItem it : contacts) {
            String hay = (it.display() + " " + (it.number == null ? "" : it.number)).toLowerCase();
            if (!q.isEmpty() && !hay.contains(q)) continue;
            if (shown++ >= 200) break;
            final ContactItem item = it;
            listBox.addView(line(it.display() + (it.number == null || it.number.isEmpty()
                    ? "" : "   " + it.number), true, item));
        }
        if (shown == 0) listBox.addView(line(T.of("مفيش نتيجة"), false, null));
    }

    private TextView line(String text, boolean tappable, final ContactItem item) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(15);
        row.setTextColor(getColor(tappable ? R.color.text : R.color.text_dim));
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 13), Ui.dp(this, 10), Ui.dp(this, 13));
        row.setMaxLines(1);
        row.setEllipsize(TextUtils.TruncateAt.END);
        if (tappable) row.setOnClickListener((View v) -> save(item));
        return row;
    }

    private void save(ContactItem it) {
        List<ContactItem> one = new ArrayList<>();
        one.add(it);
        WidgetStore.setMode(this, widgetId, WidgetStore.MODE_CONTACT);
        WidgetStore.setItems(this, widgetId, one);
        try {
            WidgetPhotoProvider.render(this, AppWidgetManager.getInstance(this), widgetId);
        } catch (Throwable ignored) {
        }
        Intent r = new Intent();
        r.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        setResult(RESULT_OK, r);
        finish();
    }
}
