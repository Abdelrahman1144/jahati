package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Telephony;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** SMS inbox: threads, unread, categories, important senders, compose. */
public class MessagesActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private static class Thread {
        long id;
        String address;
        String name;
        String snippet;
        long date;
        int unread;
        int count;
        final List<Long> inboxDates = new ArrayList<>();
    }

    private final List<Thread> threads = new ArrayList<>();
    private final Map<String, String> nameCache = new HashMap<>();
    private LinearLayout container;
    private LinearLayout sendersRow;
    private View sendersScroll;
    private View sendersTitle;
    private LinearLayout chips;
    private EditText search;
    private View roleBanner;
    private int filter = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Theme.markStyled(this);
        if (openThreadFromIntent(getIntent())) {
            finish();
            return;
        }
        setContentView(R.layout.activity_messages);
        container = findViewById(R.id.threadsContainer);
        sendersRow = findViewById(R.id.sendersRow);
        sendersScroll = findViewById(R.id.sendersScroll);
        sendersTitle = findViewById(R.id.sendersTitle);
        chips = findViewById(R.id.chips);
        search = findViewById(R.id.search);
        roleBanner = findViewById(R.id.roleBanner);

        findViewById(R.id.btnCompose).setOnClickListener(v -> compose());
        // The messaging app is a separate app later; this screen never asks for the role.
        wireNav();
        buildChips();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { render(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.SEND_SMS}, 92);
            return;
        }
        load();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (openThreadFromIntent(intent)) finish();
    }

    /** A sms:/smsto: intent (from a swipe-to-message or another app) opens that thread directly. */
    private boolean openThreadFromIntent(Intent it) {
        if (it == null) return false;
        Uri d = it.getData();
        if (d == null) return false;
        String scheme = d.getScheme();
        if (scheme == null) return false;
        if (!(scheme.equals("sms") || scheme.equals("smsto") || scheme.equals("mms") || scheme.equals("mmsto"))) {
            return false;
        }
        String num = d.getSchemeSpecificPart();
        if (num != null) {
            int q = num.indexOf('?');
            if (q >= 0) num = num.substring(0, q);
        }
        if (num == null || num.trim().isEmpty()) return false;
        Intent c = new Intent(this, ConversationActivity.class);
        c.putExtra("threadId", -1L);
        c.putExtra("address", num.trim());
        startActivity(c);
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 92) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) load();
            else Toast.makeText(this, T.of("من غير السماح مش هقدر أعرض الرسائل"), Toast.LENGTH_LONG).show();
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
        if (roleBanner != null) roleBanner.setVisibility(SmsRole.isDefault(this) ? View.GONE : View.VISIBLE);
        if (Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            load();
        }
    }

    private void wireNav() {
        Theme.paintNav(this, -1);
        Theme.navClicks(this, -1);
    }

    private void buildChips() {
        String[] labels = {T.of("الكل"), T.of("غير مقروءة"), T.of("معاملات"), T.of("فواتير")};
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
        for (int i = 0; i < chips.getChildCount(); i++) {
            TextView chip = (TextView) chips.getChildAt(i);
            boolean on = (Integer) chip.getTag() == filter;
            chip.setBackgroundResource(on ? R.drawable.bg_circle_green : R.drawable.bg_circle_dark);
            chip.setTextColor(on ? Ui.onAccent(this) : Ui.text(this));
        }
    }

    private void load() {
        threads.clear();
        Map<Long, Thread> byThread = new LinkedHashMap<>();
        Cursor c = null;
        try {
            c = getContentResolver().query(Telephony.Sms.CONTENT_URI,
                    new String[]{
                            Telephony.Sms.THREAD_ID,
                            Telephony.Sms.ADDRESS,
                            Telephony.Sms.BODY,
                            Telephony.Sms.DATE,
                            Telephony.Sms.READ,
                            Telephony.Sms.TYPE
                    }, null, null, Telephony.Sms.DATE + " DESC");
            int rows = 0;
            if (c != null) {
                while (c.moveToNext() && rows < 2000) {
                    rows++;
                    long tid = c.getLong(0);
                    String addr = c.getString(1);
                    String body = c.getString(2);
                    long date = c.getLong(3);
                    boolean read = c.getInt(4) == 1;
                    int type = c.getInt(5);
                    Thread t = byThread.get(tid);
                    if (t == null) {
                        t = new Thread();
                        t.id = tid;
                        t.address = addr;
                        t.snippet = body;
                        t.date = date;
                        t.unread = 0;
                        t.count = 0;
                        byThread.put(tid, t);
                    }
                    t.count++;
                    if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                        t.inboxDates.add(date);
                        if (!read) t.unread++;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        threads.addAll(byThread.values());
        for (Thread t : threads) t.name = nameOf(t.address);
        applyUnread(threads);
        buildSenders();
        render();
        if (!Photos.isLoaded()) loadPhotoIndex();
    }

    /**
     * Unread means "arrived since he last opened this conversation in Jahati".
     * The provider's own read flag is unreliable here (the phone's stock app owns it
     * and does not always set it), which is why the badges used to show whole
     * conversation totals.
     */
    private void applyUnread(List<Thread> list) {
        android.content.SharedPreferences sp =
                getSharedPreferences("msgs", android.content.Context.MODE_PRIVATE);
        boolean firstRun = !sp.getBoolean("init", false);
        android.content.SharedPreferences.Editor ed = sp.edit();
        long now = System.currentTimeMillis();
        for (Thread t : list) {
            String key = "seen_" + t.id;
            long seen = sp.getLong(key, -1L);
            if (seen < 0) {
                // First time we see this thread: everything already here counts as read.
                seen = t.date;
                ed.putLong(key, seen);
            }
            int n = 0;
            for (Long d : t.inboxDates) {
                if (d != null && d > seen) n++;
            }
            t.unread = n;
        }
        if (firstRun) ed.putBoolean("init", true);
        ed.apply();
    }

    /** Called when a conversation is opened, so its badge clears. */
    static void markSeen(android.content.Context c, long threadId) {
        if (threadId <= 0) return;
        try {
            c.getSharedPreferences("msgs", android.content.Context.MODE_PRIVATE)
                    .edit().putLong("seen_" + threadId, System.currentTimeMillis()).apply();
        } catch (Throwable ignored) {
        }
    }

    private void loadPhotoIndex() {
        new java.lang.Thread(() -> {
            Photos.load(this);
            runOnUiThread(() -> {
                try {
                    buildSenders();
                    render();
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    private String nameOf(String address) {
        if (address == null) return "";
        String cached = nameCache.get(address);
        if (cached != null) return cached;
        String name = "";
        Cursor c = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address));
            c = getContentResolver().query(uri,
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        if (name == null) name = "";
        nameCache.put(address, name);
        return name;
    }

    private void buildSenders() {
        sendersRow.removeAllViews();
        List<Thread> unread = new ArrayList<>();
        for (Thread t : threads) if (t.unread > 0) unread.add(t);
        Collections.sort(unread, new Comparator<Thread>() {
            @Override public int compare(Thread a, Thread b) { return b.unread - a.unread; }
        });
        int shown = 0;
        for (Thread t : unread) {
            if (shown >= 6) break;
            sendersRow.addView(senderTile(t));
            shown++;
        }
        sendersTitle.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
        sendersScroll.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
    }

    private View senderTile(final Thread t) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 96), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Ui.dp(this, 8));
        cell.setLayoutParams(lp);

        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackgroundResource(R.drawable.bg_card);
        tile.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 96));
        tile.setLayoutParams(tlp);

        ImageView av = new ImageView(this);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38));
        av.setLayoutParams(alp);
        Bitmap tilePhoto = Photos.round(this, t.address, null, Ui.dp(this, 38) * 2);
        av.setImageBitmap(tilePhoto != null ? tilePhoto
                : Ui.letterAvatar(t.name, t.address, Ui.dp(this, 38) * 2));
        tile.addView(av);

        TextView n = new TextView(this);
        n.setText(display(t));
        n.setTextColor(Ui.text(this));
        n.setTextSize(11);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        n.setMaxWidth(Ui.dp(this, 84));
        n.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 6);
        n.setLayoutParams(nlp);
        tile.addView(n);

        cell.addView(tile);

        TextView badge = new TextView(this);
        badge.setText(badgeText(t.unread));
        badge.setTextColor(Ui.onAccent(this));
        badge.setTextSize(11);
        badge.setBackgroundResource(R.drawable.bg_circle_green);
        badge.setPadding(Ui.dp(this, 7), Ui.dp(this, 2), Ui.dp(this, 7), Ui.dp(this, 2));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 6);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        badge.setLayoutParams(blp);
        cell.addView(badge);

        cell.setOnClickListener(v -> openThread(t));
        return cell;
    }

    private String display(Thread t) {
        if (t.name != null && !t.name.trim().isEmpty()) return t.name;
        return t.address == null ? "" : t.address;
    }

    private void render() {
        container.removeAllViews();
        String q = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Thread> list = new ArrayList<>();
        for (Thread t : threads) {
            if (filter == 1 && t.unread == 0) continue;
            if (filter == 2 && !isTransaction(t.snippet)) continue;
            if (filter == 3 && !isBill(t.snippet)) continue;
            if (!q.isEmpty()) {
                String name = t.name == null ? "" : t.name.toLowerCase(Locale.ROOT);
                String addr = t.address == null ? "" : t.address.toLowerCase(Locale.ROOT);
                String body = t.snippet == null ? "" : t.snippet.toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !addr.contains(q) && !body.contains(q)) continue;
            }
            list.add(t);
        }
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(SmsRole.isDefault(this) ? T.of("مفيش رسائل هنا") : T.of("خلي جهاتي تطبيق الرسائل الافتراضي عشان تشوف رسايلك"));
            empty.setTextColor(Ui.dim(this));
            empty.setTextSize(14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.dp(this, 20), Ui.dp(this, 36), Ui.dp(this, 20), 0);
            container.addView(empty);
            return;
        }
        for (Thread t : list) container.addView(threadRow(t));
    }

    private boolean isTransaction(String s) {
        if (s == null) return false;
        String b = s.toLowerCase(Locale.ROOT);
        return b.contains("تحويل") || b.contains("خصم") || b.contains("شراء") || b.contains("دفع")
                || b.contains("رصيد") || b.contains("transaction") || b.contains("payment") || b.contains("purchase");
    }

    private boolean isBill(String s) {
        if (s == null) return false;
        String b = s.toLowerCase(Locale.ROOT);
        return b.contains("فاتورة") || b.contains("bill") || b.contains("استهلاك")
                || b.contains("كهرباء") || b.contains("غاز") || b.contains("مياه") || b.contains("انترنت")
                || b.contains("إنترنت");
    }

    private View threadRow(final Thread t) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));

        ImageView av = new ImageView(this);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        av.setLayoutParams(alp);
        Bitmap rowPhoto = Photos.round(this, t.address, null, Ui.dp(this, 48) * 2);
        av.setImageBitmap(rowPhoto != null ? rowPhoto
                : Ui.letterAvatar(t.name, t.address, Ui.dp(this, 48) * 2));
        row.addView(av);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 12));
        text.setLayoutParams(tlp);

        TextView n = new TextView(this);
        n.setText(display(t));
        n.setTextColor(Ui.text(this));
        n.setTypeface(null, t.unread > 0 ? android.graphics.Typeface.BOLD
                : android.graphics.Typeface.NORMAL);
        n.setTextSize(16);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(n);

        TextView s = new TextView(this);
        s.setText(t.snippet == null ? "" : t.snippet);
        s.setTextColor(Ui.dim(this));
        s.setTextSize(12);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(s);
        row.addView(text);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        right.setMinimumWidth(Ui.dp(this, 54));

        TextView time = new TextView(this);
        time.setText(timeLabel(t.date));
        time.setTextColor(Ui.dim(this));
        time.setTextSize(11);
        time.setTextDirection(View.TEXT_DIRECTION_LTR);
        right.addView(time);

        if (t.unread > 0) {
            TextView badge = new TextView(this);
            badge.setText(badgeText(t.unread));
            badge.setTextColor(Ui.onAccent(this));
            badge.setTextSize(11);
            badge.setBackgroundResource(R.drawable.bg_circle_green);
            badge.setPadding(Ui.dp(this, 7), Ui.dp(this, 1), Ui.dp(this, 7), Ui.dp(this, 1));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.topMargin = Ui.dp(this, 5);
            blp.gravity = Gravity.END;
            badge.setLayoutParams(blp);
            right.addView(badge);
        }
        row.addView(right);

        row.setOnClickListener(v -> openThread(t));
        return row;
    }

    private static String badgeText(int unread) {
        return unread > 99 ? "99+" : String.valueOf(unread);
    }

    private String timeLabel(long ms) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(ms);
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
            return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(ms));
        }
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (y.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && y.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) return T.of("أمس");
        return new SimpleDateFormat("d/M", Locale.US).format(new Date(ms));
    }

    private void openThread(Thread t) {
        markSeen(this, t.id);
        t.unread = 0;
        Intent i = new Intent(this, ConversationActivity.class);
        i.putExtra("threadId", t.id);
        i.putExtra("address", t.address);
        i.putExtra("name", t.name);
        startActivity(i);
    }

    private void compose() {
        final EditText input = new EditText(this);
        input.setHint(T.of("رقم التليفون"));
        input.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        input.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 16));
        new AlertDialog.Builder(this)
                .setTitle(T.of("رسالة جديدة"))
                .setView(input)
                .setPositiveButton(T.of("ابدأ"), (d, w) -> {
                    String num = input.getText().toString().trim();
                    if (num.isEmpty()) return;
                    Intent i = new Intent(this, ConversationActivity.class);
                    i.putExtra("threadId", -1L);
                    i.putExtra("address", num);
                    startActivity(i);
                })
                .setNegativeButton(T.of("إلغاء"), null)
                .show();
    }
}
