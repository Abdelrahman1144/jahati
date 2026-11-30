package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** One SMS thread: read messages and send new ones. */
public class ConversationActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private long threadId = -1;
    private String address = "";
    private String name = "";
    private LinearLayout box;
    private ScrollView scroll;
    private EditText input;
    private TextView title;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_conversation);
        box = findViewById(R.id.messagesBox);
        scroll = findViewById(R.id.scroll);
        input = findViewById(R.id.input);
        title = findViewById(R.id.title);

        Intent it = getIntent();
        if (it != null) {
            threadId = it.getLongExtra("threadId", -1L);
            address = it.getStringExtra("address");
            name = it.getStringExtra("name");
        }
        if (address == null) address = "";
        if (name == null) name = "";

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSend).setOnClickListener(v -> send());
        findViewById(R.id.btnCall).setOnClickListener(v -> {
            if (address.isEmpty()) return;
            try {
                Intent call = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(address)));
                call.putExtra("fromJahati", true);
                startActivity(call);
            } catch (Throwable t) {
                Toast.makeText(this, T.of("مش قادر أبدأ المكالمة"), Toast.LENGTH_SHORT).show();
            }
        });

        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS}, 93);
            return;
        }
        load();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 93 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) load();
    }

    private void load() {
        box.removeAllViews();
        if (address.isEmpty() && threadId > 0) address = addressOfThread(threadId);
        if (name.isEmpty() && !address.isEmpty()) name = nameOf(address);
        title.setText(!name.isEmpty() ? name : address);

        Cursor c = null;
        try {
            String sel;
            String[] args;
            if (threadId > 0) {
                sel = Telephony.Sms.THREAD_ID + "=?";
                args = new String[]{String.valueOf(threadId)};
            } else {
                sel = Telephony.Sms.ADDRESS + "=?";
                args = new String[]{address};
            }
            c = getContentResolver().query(Telephony.Sms.CONTENT_URI,
                    new String[]{Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE,
                            Telephony.Sms.THREAD_ID},
                    sel, args, Telephony.Sms.DATE + " ASC");
            int lastDay = -1;
            if (c != null) {
                while (c.moveToNext()) {
                    String body = c.getString(0);
                    long date = c.getLong(1);
                    int type = c.getInt(2);
                    if (threadId <= 0) threadId = c.getLong(3);
                    int day = dayKey(date);
                    if (day != lastDay) {
                        box.addView(dayDivider(date));
                        lastDay = day;
                    }
                    boolean outgoing = type == Telephony.Sms.MESSAGE_TYPE_SENT
                            || type == Telephony.Sms.MESSAGE_TYPE_OUTBOX
                            || type == Telephony.Sms.MESSAGE_TYPE_FAILED;
                    box.addView(bubble(body, outgoing));
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        MessagesActivity.markSeen(this, threadId);
        markRead();
        try {
            android.widget.ImageView conv = findViewById(R.id.convAvatar);
            if (conv != null) {
                android.graphics.Bitmap p = Photos.round(this, address, null, Ui.dp(this, 36) * 2);
                if (p != null) {
                    conv.setImageBitmap(p);
                    conv.setVisibility(android.view.View.VISIBLE);
                } else {
                    conv.setVisibility(android.view.View.GONE);
                }
            }
        } catch (Throwable ignored) {
        }
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private int dayKey(long ms) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(ms);
        return cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR);
    }

    private View dayDivider(long ms) {
        TextView t = new TextView(this);
        java.util.Calendar now = java.util.Calendar.getInstance();
        java.util.Calendar then = java.util.Calendar.getInstance();
        then.setTimeInMillis(ms);
        String label;
        if (now.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR)
                && now.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR)) {
            label = T.of("النهارده");
        } else {
            label = new SimpleDateFormat("d MMM", new Locale("ar")).format(new Date(ms));
        }
        t.setText(label);
        t.setTextColor(Ui.dim(this));
        t.setTextSize(11);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));
        return t;
    }

    private View bubble(String body, boolean outgoing) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(outgoing ? Gravity.END : Gravity.START);
        wrap.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));

        TextView t = new TextView(this);
        t.setText(body == null ? "" : body);
        t.setTextSize(14);
        t.setTextColor(outgoing ? Ui.onAccent(this) : Ui.text(this));
        t.setBackgroundResource(outgoing ? R.drawable.bg_panel_green : R.drawable.bg_card);
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        int max = (int) (getResources().getDisplayMetrics().widthPixels * 0.74f);
        t.setMaxWidth(max);
        wrap.addView(t);
        return wrap;
    }

    private String addressOfThread(long tid) {
        Cursor c = null;
        try {
            c = getContentResolver().query(Telephony.Sms.CONTENT_URI,
                    new String[]{Telephony.Sms.ADDRESS},
                    Telephony.Sms.THREAD_ID + "=?", new String[]{String.valueOf(tid)},
                    Telephony.Sms.DATE + " DESC");
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return "";
    }

    private String nameOf(String addr) {
        Cursor c = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(addr));
            c = getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},
                    null, null, null);
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                return n == null ? "" : n;
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return "";
    }

    private void markRead() {
        try {
            ContentValues v = new ContentValues();
            v.put(Telephony.Sms.READ, 1);
            v.put(Telephony.Sms.SEEN, 1);
            if (threadId > 0) {
                getContentResolver().update(Telephony.Sms.CONTENT_URI, v,
                        Telephony.Sms.THREAD_ID + "=?", new String[]{String.valueOf(threadId)});
            } else if (!address.isEmpty()) {
                getContentResolver().update(Telephony.Sms.CONTENT_URI, v,
                        Telephony.Sms.ADDRESS + "=?", new String[]{address});
            }
        } catch (Throwable ignored) {
        }
    }

    private void send() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty() || address.isEmpty()) return;
        Sims.pick(this, address, true, sim -> doSend(text, sim));
    }

    private void doSend(final String text, Sims.Sim sim) {
        try {
            SmsManager sm = Sims.smsManager(this, sim);
            ArrayList<String> parts = sm.divideMessage(text);
            if (parts.size() <= 1) {
                sm.sendTextMessage(address, null, text, null, null);
            } else {
                sm.sendMultipartTextMessage(address, null, parts, null, null);
            }
            long now = System.currentTimeMillis();
            if (threadId <= 0) {
                try {
                    threadId = Telephony.Threads.getOrCreateThreadId(this, address);
                } catch (Throwable ignored) {
                }
            }
            try {
                ContentValues v = new ContentValues();
                v.put(Telephony.Sms.ADDRESS, address);
                v.put(Telephony.Sms.BODY, text);
                v.put(Telephony.Sms.DATE, now);
                v.put(Telephony.Sms.READ, 1);
                v.put(Telephony.Sms.SEEN, 1);
                v.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT);
                if (threadId > 0) v.put(Telephony.Sms.THREAD_ID, threadId);
                getContentResolver().insert(Telephony.Sms.Sent.CONTENT_URI, v);
            } catch (Throwable ignored) {
            }
            box.addView(bubble(text, true));
            input.setText("");
            scroll.post(new Runnable() {
                @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
            });
        } catch (SecurityException se) {
            Toast.makeText(this, T.of("عشان تبعت رسائل لازم جهاتي يكون تطبيق الرسائل الافتراضي"), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("الرسالة مابعتتش، جرب تاني"), Toast.LENGTH_LONG).show();
        }
    }
}
