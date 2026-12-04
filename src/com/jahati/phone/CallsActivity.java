/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-jahati-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Call history: search, filters, most-called strip, day groups. */
public class CallsActivity extends Activity {

    /** Ownership marker: ABDO-OWN-jahati-2026 */
    public static final String OWNER_MARK = "ABDO-OWN-jahati-2026";


    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private static class Item {
        String number;
        String name;
        String photo;
        int type;
        int features;
        long date;
        long duration;
        int count = 1;
    }

    private final List<Item> all = new ArrayList<>();
    private LinearLayout logContainer;
    private LinearLayout frequentRow;
    private View frequentScroll;
    private EditText search;
    private LinearLayout chips;
    private int filter = 0; // 0 all, 1 missed, 2 incoming, 3 outgoing

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Theme.markStyled(this);
        setContentView(R.layout.activity_calls);
        logContainer = findViewById(R.id.logContainer);
        frequentRow = findViewById(R.id.frequentRow);
        frequentScroll = findViewById(R.id.frequentScroll);
        search = findViewById(R.id.search);
        chips = findViewById(R.id.chips);

        findViewById(R.id.btnSetup).setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
        findViewById(R.id.btnDuplicates).setOnClickListener(v -> startActivity(new Intent(this, DuplicatesActivity.class)));

        if (savedBase != null) {
            filter = savedFilter;
            if (!savedQuery.isEmpty()) search.setText(savedQuery);
        }
        buildChips();
        wireNav();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { render(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, 91);
            return;
        }
        load();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 91) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) {
                load();
            } else {
                Toast.makeText(this, T.of("من غير السماح مش هقدر أعرض المكالمات"), Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            android.widget.ScrollView sv = logScroll();
            if (sv != null && lastBase != null) {
                savedBase = lastBase;
                savedFilter = filter;
                savedQuery = search.getText().toString();
                savedY = sv.getScrollY();
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // A display setting changed while this screen was in the background: rebuild it
        // so the new font size and colour actually show here.
        if (Theme.stale(this)) {
            recreate();
            return;
        }
        Theme.markStyled(this);
        if (Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            load();
        }
    }

    private void wireNav() {
        Theme.paintNav(this, Theme.NAV_CALLS);
        Theme.navClicks(this, Theme.NAV_CALLS);
    }

    private void buildChips() {
        String[] labels = {T.of("الكل"), T.of("فائتة"), T.of("واردة"), T.of("صادرة")};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(15);
            chip.setTypeface(null, android.graphics.Typeface.BOLD);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setMinHeight(Ui.dp(this, 42));
            chip.setPadding(Ui.dp(this, 6), Ui.dp(this, 11), Ui.dp(this, 6), Ui.dp(this, 11));
            chip.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Ui.dp(this, 8));
            chip.setLayoutParams(lp);
            chip.setTag(index);
            chip.setOnClickListener(v -> {
                filter = index;
                styleChips();
                render();
            });
            chips.addView(chip);
        }
        styleChips();
    }

    private void styleChips() {
        int accent = Theme.accent(this);
        for (int i = 0; i < chips.getChildCount(); i++) {
            TextView chip = (TextView) chips.getChildAt(i);
            boolean on = (Integer) chip.getTag() == filter;
            if (on) {
                // The selected filter follows the app colour he picked.
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(Ui.dp(this, 30));
                g.setColor(accent);
                chip.setBackground(g);
            } else {
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(Ui.dp(this, 30));
                g.setColor(Ui.circle(this));
                g.setStroke(Ui.dp(this, 1), 0x55000000 | (Ui.dim(this) & 0x00FFFFFF));
                chip.setBackground(g);
            }
            chip.setTextColor(on ? Ui.onAccent(this) : Ui.text(this));
            chip.setAlpha(on ? 1f : 0.95f);
        }
    }

    private long loadedAt = 0;
    private boolean loading = false;

    private void load() {
        if (loading) return;
        if (!all.isEmpty() && System.currentTimeMillis() - loadedAt < 4000) {
            // Coming back to this screen: reuse what is already on the list.
            render();
            return;
        }
        loading = true;
        new Thread(() -> {
            final List<Item> fresh = readLog();
            runOnUiThread(() -> {
                loading = false;
                loadedAt = System.currentTimeMillis();
                all.clear();
                all.addAll(fresh);
                buildFrequent();
                render();
                if (!Photos.isLoaded()) loadPhotos();
            });
        }).start();
    }

    /** The call log read, off the main thread: it is what made tab switching stutter. */
    private List<Item> readLog() {
        List<Item> out = new ArrayList<>();
        Cursor c = null;
        try {
            long since = System.currentTimeMillis() - 180L * 24L * 60L * 60L * 1000L;
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{
                            CallLog.Calls.NUMBER,
                            CallLog.Calls.CACHED_NAME,
                            CallLog.Calls.CACHED_PHOTO_URI,
                            CallLog.Calls.TYPE,
                            CallLog.Calls.DATE,
                            CallLog.Calls.DURATION,
                            CallLog.Calls.FEATURES
                    },
                    CallLog.Calls.DATE + ">?",
                    new String[]{String.valueOf(since)},
                    CallLog.Calls.DATE + " DESC");
            if (c != null) {
                while (c.moveToNext() && out.size() < 400) {
                    Item it = new Item();
                    it.number = c.getString(0);
                    it.name = c.getString(1);
                    it.photo = c.getString(2);
                    it.type = c.getInt(3);
                    it.date = c.getLong(4);
                    it.duration = c.getLong(5);
                    it.features = c.getInt(6);
                    if (it.number == null) it.number = "";
                    out.add(it);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    private String nameOf(Item it) {
        if (it.name != null && !it.name.trim().isEmpty()) return it.name;
        return Photos.nameFor(it.number);
    }

    /** Builds the number index off the main thread, then repaints the list. */
    private void loadPhotos() {
        new Thread(new Runnable() {
            @Override public void run() {
                Photos.load(CallsActivity.this);
                java.util.LinkedHashSet<String> nums = new java.util.LinkedHashSet<>();
                for (Item it : new ArrayList<>(all)) {
                    if (it.number != null && !it.number.trim().isEmpty()) nums.add(it.number);
                }
                Photos.warm(CallsActivity.this, nums, Ui.dp(CallsActivity.this, 44) * 2);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        buildFrequent();
                        render();
                    }
                });
            }
        }).start();
    }

    private void buildFrequent() {
        frequentRow.removeAllViews();
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, Item> sample = new LinkedHashMap<>();
        for (Item it : all) {
            String key = Duplicates.last9(it.number);
            if (key.length() < 7) continue;
            int[] box = counts.get(key);
            if (box == null) {
                box = new int[]{0};
                counts.put(key, box);
                sample.put(key, it);
            }
            box[0]++;
        }
        List<String> keys = new ArrayList<>(counts.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override public int compare(String a, String b) { return counts.get(b)[0] - counts.get(a)[0]; }
        });
        int shown = 0;
        for (String key : keys) {
            if (shown >= 8) break;
            int n = counts.get(key)[0];
            if (n < 2) break;
            frequentRow.addView(frequentCell(sample.get(key), n));
            shown++;
        }
        frequentScroll.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
    }

    private View frequentCell(final Item it, int count) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 82), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Ui.dp(this, 4));
        cell.setLayoutParams(lp);

        ImageView av = new ImageView(this);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        av.setLayoutParams(alp);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bmp = Photos.round(this, it.number, it.photo, Ui.dp(this, 64) * 2);
        if (bmp == null) bmp = Ui.letterAvatar(nameOf(it), it.number, Ui.dp(this, 64) * 2);
        av.setImageBitmap(bmp);
        cell.addView(av);

        TextView n = new TextView(this);
        String fname = nameOf(it);
        boolean nIsNum = fname == null || fname.trim().isEmpty();
        n.setText(nIsNum ? it.number : fname);
        n.setTextDirection(nIsNum ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);
        n.setTextColor(Ui.text(this));
        n.setTextSize(12);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        n.setMaxWidth(Ui.dp(this, 80));
        n.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 6);
        n.setLayoutParams(nlp);
        cell.addView(n);

        TextView s = new TextView(this);
        s.setText(getResources().getQuantityString(R.plurals.calls_count, count, count));
        s.setTextColor(Ui.dim(this));
        s.setTextSize(10);
        s.setGravity(Gravity.CENTER);
        cell.addView(s);

        cell.setOnClickListener(v -> Chooser.call(this, it.number));
        final String swipeNum = it.number;
        final float[] down = new float[2];
        cell.setOnTouchListener((v, e) -> {
            try {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        down[0] = e.getX();
                        down[1] = e.getY();
                        return true;
                    case android.view.MotionEvent.ACTION_UP: {
                        float dx = e.getX() - down[0];
                        float dy = e.getY() - down[1];
                        if (Math.abs(dx) > Ui.dp(this, 70) && Math.abs(dx) > Math.abs(dy) * 2) {
                            if (dx > 0) Sims.call(this, swipeNum, null);
                            else Chooser.message(this, swipeNum);
                        } else {
                            v.performClick();
                        }
                        return true;
                    }
                    default:
                        return true;
                }
            } catch (Throwable t) {
                return false;
            }
        });
        return cell;
    }

    private static String savedBase = null;
    private static int savedFilter = 0;
    private static String savedQuery = "";
    private static int savedY = 0;
    private String lastSig = null;
    private String lastBase = null;
    private int restoreY = 0;

    private android.widget.ScrollView logScroll() {
        try {
            return (android.widget.ScrollView) logContainer.getParent().getParent();
        } catch (Throwable t) {
            return null;
        }
    }

    private void render() {
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        // Same calls, same filter, same search as what is already drawn: leave the list
        // alone. Rebuilding it on every resume is what threw him back to the top when he
        // came back from another tab.
        String base = filter + "|" + q;
        String sig = base + "|" + all.size() + "|"
                + (all.isEmpty() ? "0" : all.get(0).date + "/" + all.get(0).type + "/" + all.get(all.size() - 1).date);
        if (sig.equals(lastSig) && logContainer.getChildCount() > 0) return;
        restoreY = 0;
        if (base.equals(lastBase) && logContainer.getChildCount() > 0) {
            android.widget.ScrollView sv = logScroll();
            if (sv != null) restoreY = sv.getScrollY();
        }
        if (lastBase == null && base.equals(savedBase) && savedY > 0) restoreY = savedY;
        if (restoreY > 0) {
            // Keep the list invisible until it is at the saved spot, so he never sees the top.
            final android.widget.ScrollView hide = logScroll();
            if (hide != null) {
                hide.setAlpha(0f);
                uiHandler.postDelayed(() -> hide.setAlpha(1f), 300);
            }
        }
        lastSig = sig;
        lastBase = base;
        logContainer.removeAllViews();

        List<Item> filtered = new ArrayList<>();
        for (Item it : all) {
            if (filter == 1 && it.type != CallLog.Calls.MISSED_TYPE) continue;
            if (filter == 2 && it.type != CallLog.Calls.INCOMING_TYPE) continue;
            if (filter == 3 && it.type != CallLog.Calls.OUTGOING_TYPE) continue;
            if (!q.isEmpty()) {
                String name = it.name == null ? "" : it.name.toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !it.number.replace(" ", "").contains(q)) continue;
            }
            filtered.add(it);
        }

        if (filtered.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(T.of("مفيش مكالمات هنا"));
            empty.setTextColor(Ui.dim(this));
            empty.setTextSize(14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 40), 0, 0);
            logContainer.addView(empty);
            return;
        }

        // Build the display entries once, then draw them in small chunks so the screen
        // is usable straight away instead of freezing while 400 rows are created.
        final List<Object> entries = new ArrayList<>();
        String lastDay = null;
        for (int i = 0; i < filtered.size(); i++) {
            Item it = filtered.get(i);
            int repeat = 0;
            for (int j = i + 1; j < filtered.size(); j++) {
                if (Duplicates.last9(filtered.get(j).number).equals(Duplicates.last9(it.number))) repeat++;
                else break;
            }
            String day = dayLabel(it.date);
            if (!day.equals(lastDay)) {
                lastDay = day;
                entries.add(day);
            }
            entries.add(new Object[]{it, repeat});
            if (repeat > 0) i += repeat;
        }
        final int token = ++renderToken;
        firstN = restoreY > 0 ? Math.min(entries.size(), restoreY / Math.max(1, Ui.dp(this, 90)) + 25) : 0;
        renderChunk(entries, 0, token);
    }

    private int renderToken = 0;
    private int firstN = 0;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private void renderChunk(final List<Object> entries, final int start, final int token) {
        if (token != renderToken) return;
        int end = Math.min(entries.size(), start + (start == 0 && firstN > 0 ? firstN : 35));
        for (int i = start; i < end; i++) {
            Object o = entries.get(i);
            if (o instanceof String) {
                logContainer.addView(dayHeader((String) o));
            } else {
                Object[] pair = (Object[]) o;
                logContainer.addView(callRow((Item) pair[0], (Integer) pair[1]));
            }
        }
        if (start == 0 && restoreY > 0) {
            final int y = restoreY;
            restoreY = 0;
            final android.widget.ScrollView sv = logScroll();
            if (sv != null) {
                sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        sv.getViewTreeObserver().removeOnPreDrawListener(this);
                        sv.scrollTo(0, y);
                        sv.setAlpha(1f);
                        return true;
                    }
                });
            }
        }
        if (end < entries.size()) {
            uiHandler.post(() -> renderChunk(entries, end, token));
        }
    }

    private String dayLabel(long ms) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(ms);
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) return T.of("اليوم");
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (y.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && y.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) return T.of("أمس");
        return new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date(ms));
    }

    private View dayHeader(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Ui.dim(this));
        tv.setTextSize(12);
        tv.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 14);
        lp.bottomMargin = Ui.dp(this, 6);
        lp.leftMargin = Ui.dp(this, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View callRow(final Item it, int repeat) {
        // The very same SwipeRow the contacts list uses: sliding green call side, sliding
        // blue message side, same thresholds, and it keeps the ScrollView from stealing
        // the horizontal drag.
        View v = getLayoutInflater().inflate(R.layout.row_call, logContainer, false);
        SwipeRow row = (SwipeRow) v;
        row.setListener(new SwipeRow.Listener() {
            @Override public void onSwipeCall() { call(it.number); }
            @Override public void onSwipeMessage() { Chooser.message(CallsActivity.this, it.number); }
        });

        int color;
        int icon = R.drawable.ic_call;
        if (it.type == CallLog.Calls.MISSED_TYPE || it.type == CallLog.Calls.REJECTED_TYPE) {
            color = 0xFFEF4444;
            icon = R.drawable.ic_call_missed;
        } else if (it.type == CallLog.Calls.OUTGOING_TYPE) {
            color = 0xFF22C55E;
        } else if (it.type == CallLog.Calls.INCOMING_TYPE) {
            color = 0xFF3B82F6;
        } else {
            color = Ui.dim(this);
        }


        ImageView dir = v.findViewById(R.id.dir);
        boolean typed = it.type == CallLog.Calls.MISSED_TYPE || it.type == CallLog.Calls.REJECTED_TYPE
                || it.type == CallLog.Calls.OUTGOING_TYPE || it.type == CallLog.Calls.INCOMING_TYPE;
        dir.setVisibility(typed ? View.VISIBLE : View.GONE);
        dir.setImageResource(it.type == CallLog.Calls.INCOMING_TYPE || it.type == CallLog.Calls.MISSED_TYPE
                || it.type == CallLog.Calls.REJECTED_TYPE ? R.drawable.ic_arrow_in : R.drawable.ic_arrow_out);
        dir.setColorFilter(color == 0xFF22C55E ? 0xFF3B82F6 : (color == 0xFF3B82F6 ? 0xFF22C55E : color));

        ImageView av = v.findViewById(R.id.avatar);
        Bitmap bmp = Photos.round(this, it.number, it.photo, Ui.dp(this, 52) * 2);
        if (bmp == null) bmp = Ui.letterAvatar(nameOf(it), it.number, Ui.dp(this, 52) * 2);
        av.setImageBitmap(bmp);

        TextView t1 = v.findViewById(R.id.name);
        String name = nameOf(it);
        boolean isNum = name == null || name.trim().isEmpty();
        if (isNum) name = it.number;
        t1.setText(name);
        t1.setTextDirection(isNum ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);

        TextView t2 = v.findViewById(R.id.sub);
        String time = new SimpleDateFormat("h:mm a", Locale.US).format(new Date(it.date));
        String extra = repeat > 0 ? " · (" + (repeat + 1) + ")" : "";
        t2.setText(time.toLowerCase(Locale.US) + extra);
        ImageView wifi = v.findViewById(R.id.wifi);
        wifi.setVisibility((it.features & CallLog.Calls.FEATURES_WIFI) != 0 ? View.VISIBLE : View.GONE);
        t2.setTextColor(color == 0xFFEF4444 ? 0xFFEF4444 : Ui.dim(this));
        t2.setTextDirection(View.TEXT_DIRECTION_LTR);

        TextView numTv = v.findViewById(R.id.num);
        if (!isNum && it.number != null && !it.number.isEmpty() && distinctNumbers(it.number) >= 2) {
            numTv.setText(it.number);
            numTv.setTextDirection(View.TEXT_DIRECTION_LTR);
            numTv.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            numTv.setVisibility(View.VISIBLE);
        } else {
            numTv.setVisibility(View.GONE);
        }

        ImageView callBtn = v.findViewById(R.id.callBtn);
        callBtn.setColorFilter(Ui.dim(this));
        callBtn.setOnClickListener(x -> call(it.number));

        v.setOnClickListener(x -> {
            try {
                Intent i = new Intent(this, ContactDetailActivity.class);
                i.putExtra("contactId", ContactId.of(this, it.number));
                i.putExtra("number", it.number);
                if (i.getLongExtra("contactId", -1) > 0) startActivity(i);
                else call(it.number);
            } catch (Throwable t) {
                call(it.number);
            }
        });
        return v;
    }

    private final java.util.HashMap<String, Integer> numCount = new java.util.HashMap<>();

    /** How many different numbers the contact behind this number has (same last 9 digits count once). */
    private int distinctNumbers(String number) {
        String key = number.replaceAll("[^0-9]", "");
        if (key.length() > 9) key = key.substring(key.length() - 9);
        Integer hit = numCount.get(key);
        if (hit != null) return hit;
        int n = 1;
        Cursor c = null;
        try {
            long cid = ContactId.of(this, number);
            if (cid > 0) {
                java.util.HashSet<String> set = new java.util.HashSet<>();
                c = getContentResolver().query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},
                        android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID + "=?",
                        new String[]{String.valueOf(cid)}, null);
                while (c != null && c.moveToNext()) {
                    String d = c.getString(0) == null ? "" : c.getString(0).replaceAll("[^0-9]", "");
                    if (d.isEmpty()) continue;
                    set.add(d.length() > 9 ? d.substring(d.length() - 9) : d);
                }
                n = Math.max(1, set.size());
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        numCount.put(key, n);
        return n;
    }

    private void call(String number) {
        Sims.call(this, number, null);
    }

    /**
     * Swipe right to call, left to message: the same gesture the contacts list uses,
     * now on the recents rows too.
     */
    private void attachSwipe(View v, final String number) {
        final float[] down = new float[2];
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down[0] = e.getX();
                    down[1] = e.getY();
                    return false;
                case android.view.MotionEvent.ACTION_UP: {
                    float dx = e.getX() - down[0];
                    float dy = e.getY() - down[1];
                    if (Math.abs(dx) > Ui.dp(this, 80) && Math.abs(dx) > Math.abs(dy) * 2) {
                        if (dx > 0) call(number);
                        else Chooser.message(this, number);
                        return true;
                    }
                    return false;
                }
                default:
                    return false;
            }
        });
    }
}
