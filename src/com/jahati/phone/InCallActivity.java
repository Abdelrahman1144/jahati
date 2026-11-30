package com.jahati.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telecom.Call;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.Gravity;

public class InCallActivity extends Activity implements CallManager.Listener {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private TextView status;
    private ImageView icMute;
    private TextView btnHold;
    private ImageView icSpeaker;
    private ImageView bgPhoto;
    private String liveKey = null;
    private FrameLayout confBox;
    private String confKey = null;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CallManager.setInCallVisible(true);
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        setContentView(R.layout.activity_incall);
        CallOverlay.hide(this);
        try {
            View root = findViewById(android.R.id.content);
            root.setAlpha(0f);
            root.animate().alpha(1f).setDuration(220).start();
        } catch (Throwable ignored) {
        }
        CallManager.init(this);

        status = findViewById(R.id.status);
        icMute = findViewById(R.id.icMute);
        icSpeaker = findViewById(R.id.icSpeaker);
        TextView name = findViewById(R.id.name);
        TextView num = findViewById(R.id.number);

        String n = CallManager.getName();
        boolean nIsNumber = n != null && n.matches("[+0-9 ()-]+");
        name.setText(n == null || n.isEmpty() ? getString(R.string.unknown) : n);
        name.setTextDirection(nIsNumber ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);
        String raw = CallManager.getNumber();
        num.setText(raw == null ? "" : MainActivity.formatNumber(raw));

        // The contact's own photo fills the whole screen, edge to edge.
        bgPhoto = findViewById(R.id.bgPhoto);
        confBox = findViewById(R.id.confBox);
        loadLivePhoto();

        findViewById(R.id.btnEnd).setOnClickListener(v -> {
            CallManager.hangup();
            finish();
        });
        setToggle(icMute, CallManager.isMuted());
        setToggle(icSpeaker, CallManager.isSpeaker());
        findViewById(R.id.btnMute).setOnClickListener(v -> {
            boolean m = CallManager.toggleMute();
            setToggle(icMute, m);
        });
        findViewById(R.id.btnSpeaker).setOnClickListener(v -> {
            boolean sp = CallManager.toggleSpeaker();
            setToggle(icSpeaker, sp);
        });
        btnHold = findViewById(R.id.btnHold);
        if (btnHold != null) {
            setHoldChip(CallManager.isHeld());
            btnHold.setOnClickListener(v -> onHoldTap());
        }
        findViewById(R.id.btnKeypad).setOnClickListener(v -> showKeypad());
        findViewById(R.id.btnMeet).setOnClickListener(v -> launchMeet());
        findViewById(R.id.btnContacts).setOnClickListener(v -> openContacts());
        findViewById(R.id.btnAddCall).setOnClickListener(v -> askSecondNumber());

        View hSwap = findViewById(R.id.hSwap);
        if (hSwap != null) {
            hSwap.setOnClickListener(v -> {
                if (!CallManager.swap()) {
                    Toast.makeText(this, T.of("مش قادر أبدّل المكالمتين"), Toast.LENGTH_SHORT).show();
                }
                refreshWaiting();
            });
        }
        View hMerge = findViewById(R.id.hMerge);
        if (hMerge != null) {
            hMerge.setOnClickListener(v -> {
                if (!CallManager.merge()) {
                    Toast.makeText(this, T.of("الشبكة مش بتسمح بدمج المكالمات"), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, T.of("بيتم الدمج…"), Toast.LENGTH_SHORT).show();
                }
                refreshWaiting();
            });
        }

        View wEnd = findViewById(R.id.wEndAccept);
        if (wEnd != null) {
            wEnd.setOnClickListener(v -> {
                if (!CallManager.answerWaiting(true)) {
                    Toast.makeText(this, T.of("مش قادر يرد على المكالمة المنتظرة"), Toast.LENGTH_SHORT).show();
                }
                refreshWaiting();
            });
        }
        View wHold = findViewById(R.id.wHoldAccept);
        if (wHold != null) {
            wHold.setOnClickListener(v -> {
                if (!CallManager.answerWaiting(false)) {
                    Toast.makeText(this, T.of("الشبكة مش بتسمح بتعليق المكالمة"), Toast.LENGTH_SHORT).show();
                }
                refreshWaiting();
            });
        }
        View wDec = findViewById(R.id.wDecline);
        if (wDec != null) {
            wDec.setOnClickListener(v -> {
                CallManager.rejectWaiting();
                refreshWaiting();
            });
        }
        View wMsg = findViewById(R.id.wMessage);
        if (wMsg != null) {
            wMsg.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(this, QuickReplyActivity.class));
                } catch (Throwable ignored) {
                }
                CallManager.rejectWaiting();
                refreshWaiting();
            });
        }
        View wRem = findViewById(R.id.wRemind);
        if (wRem != null) {
            wRem.setOnClickListener(v -> {
                try {
                    CallNotifier.showCallback(this, CallManager.getWaitingName(),
                            CallManager.getWaitingNumber());
                } catch (Throwable ignored) {
                }
                CallManager.rejectWaiting();
                refreshWaiting();
            });
        }

        updateStatus();
        refreshWaiting();
    }

    /**
     * Loads the live caller's photo, or the background picked for unsaved numbers.
     * Called again whenever the live call changes, so a swap brings the other caller's
     * photo and name with it instead of leaving the first one on screen.
     */
    private void loadLivePhoto() {
        if (bgPhoto == null) return;
        final String uri = CallManager.getPhotoUri();
        final long cid = CallManager.getContactId();
        final String num = CallManager.getNumber();
        final String key = cid + "|" + (uri == null ? "" : uri) + "|" + (num == null ? "" : num);
        if (key.equals(liveKey)) return;
        liveKey = key;
        final int maxPx = Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        new Thread(() -> {
            Bitmap found = Ui.photoFull(InCallActivity.this, cid, uri, maxPx);
            if (found == null) {
                // No URI and no contact id: look the number up, in its usual spellings.
                found = Ui.photoByNumber(InCallActivity.this, num, maxPx);
            }
            final Bitmap big = found;
            runOnUiThread(() -> {
                if (bgPhoto == null) return;
                try {
                    if (big == null) {
                        bgPhoto.setImageResource(CallBackgrounds.res(Prefs.callBg(InCallActivity.this)));
                        bgPhoto.setScaleType(ImageView.ScaleType.FIT_XY);
                    } else {
                        bgPhoto.setImageBitmap(big);
                        bgPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    }
                    bgPhoto.setVisibility(View.VISIBLE);
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    /** Shows the waiting-call overlay and hides the normal call controls while it is up. */
    private void refreshWaiting() {
        try {
            View box = findViewById(R.id.waitingBox);
            if (box == null) return;
            boolean waiting = CallManager.hasWaiting();
            box.setVisibility(waiting ? View.VISIBLE : View.GONE);
            int[] normal = {R.id.btnSpeaker, R.id.btnMeet, R.id.btnMute, R.id.btnAddCall,
                    R.id.btnKeypad, R.id.btnContacts, R.id.btnEnd};
            for (int id : normal) {
                View v = findViewById(id);
                if (v != null) v.setVisibility(waiting ? View.GONE : View.VISIBLE);
            }

            View hb = findViewById(R.id.heldBox);
            if (hb != null) {
                boolean other = CallManager.hasOther();
                hb.setVisibility(other && !waiting ? View.VISIBLE : View.GONE);
                if (other) {
                    TextView hn = findViewById(R.id.hName);
                    if (hn != null) {
                        String nm = CallManager.getOtherName();
                        String st = CallManager.isOtherHeld() ? T.of("على الانتظار") : T.of("مكالمة تانية");
                        hn.setText(st + ": " + (nm == null || nm.trim().isEmpty() ? T.of("رقم") : nm));
                    }
                }
            }

            TextView name = findViewById(R.id.name);
            TextView num = findViewById(R.id.number);
            if (!waiting) {
                if (status != null) status.setVisibility(View.VISIBLE);
                if (num != null) num.setVisibility(View.VISIBLE);
                if (name != null) {
                    String nm = CallManager.getName();
                    boolean isNum = nm != null && nm.matches("[+0-9 ()-]+");
                    name.setText(nm == null || nm.trim().isEmpty() ? getString(R.string.unknown) : nm);
                    name.setTextDirection(isNum ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);
                }
                loadLivePhoto();
                if (num != null) {
                    String raw = CallManager.getNumber();
                    num.setText(raw == null ? "" : MainActivity.formatNumber(raw));
                }
                updateStatus();
                return;
            }
            // While a second call waits, the screen shows the waiting caller over the photo.
            if (name != null) {
                String nm = CallManager.getWaitingName();
                name.setText(nm == null || nm.trim().isEmpty() ? getString(R.string.unknown) : nm);
            }
            if (num != null) {
                String raw = CallManager.getWaitingNumber();
                num.setText(raw == null ? "" : MainActivity.formatNumber(raw));
            }
            // The reference shows only the big name while a call waits.
            if (status != null) status.setVisibility(View.GONE);
            if (num != null) num.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
    }

    /** One tap holds the call, one tap takes it off again, with a small haptic tick. */
    private void onHoldTap() {
        try {
            btnHold.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Throwable ignored) {
        }
        // The chip follows the tap at once and then the call's own state; the manager
        // keeps the intent on screen until the network confirms it.
        CallManager.requestHold();
        setHoldChip(CallManager.isHeldForUi());
        handler.postDelayed(() -> setHoldChip(CallManager.isHeldForUi()), 350);
        handler.postDelayed(() -> setHoldChip(CallManager.isHeldForUi()), 1200);
    }

    /** White filled circle with a dark glyph when on, thin outline when off. */
    private void setToggle(ImageView iv, boolean on) {
        if (iv == null) return;
        iv.setBackgroundResource(on ? R.drawable.bg_circle_white : R.drawable.bg_circle_outline);
        iv.setColorFilter(on ? 0xFF141210 : 0xFFFFFFFF);
    }

    /** Hold chip: outlined while live, filled while the call is held. */
    private void setHoldChip(boolean held) {
        if (btnHold == null) return;
        btnHold.setText(R.string.hold);
        btnHold.setBackgroundResource(held ? R.drawable.bg_circle_white : R.drawable.bg_chip_outline);
        btnHold.setTextColor(held ? 0xFF141210 : 0xE6FFFFFF);
    }

    private static final String PKG_MEET = "com.google.android.apps.tachyon";
    private static final String PKG_MEET2 = "com.google.android.apps.meetings";

    /**
     * Google Meet (the old Duo app) straight on this person, ready to call.
     *
     * Android 11+ hides other apps from us unless the manifest declares them, so nothing
     * here is decided by asking "is it installed". Every step is tried by actually starting
     * it, and the store is the last resort, only when every start threw.
     */
    private void launchMeet() {
        String raw = CallManager.getNumber();
        long cid = CallManager.getContactId();

        // 1. The contact's own Meet rows, whatever Meet called them, phone first.
        if (cid > 0 && checkSelfPermission(android.Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED) {
            for (Uri row : meetRows(cid)) {
                if (tryStart(new Intent(Intent.ACTION_VIEW, row).setPackage(PKG_MEET))) return;
                if (tryStart(new Intent(Intent.ACTION_VIEW, row).setPackage(PKG_MEET2))) return;
            }
        }

        // 2. The number handed to Meet, as a call and as a dial.
        if (raw != null && raw.trim().length() > 0) {
            Uri tel = Uri.parse("tel:" + Uri.encode(raw.trim()));
            for (String pkg : new String[]{PKG_MEET, PKG_MEET2}) {
                if (tryStart(new Intent(Intent.ACTION_VIEW, tel).setPackage(pkg))) return;
            }
            for (String pkg : new String[]{PKG_MEET, PKG_MEET2}) {
                if (tryStart(new Intent(Intent.ACTION_DIAL, tel).setPackage(pkg))) return;
            }
        }

        // 3. Meet would not take the person: open it and put the number on the clipboard,
        //    so one paste is all that is left.
        for (String pkg : new String[]{PKG_MEET, PKG_MEET2}) {
            try {
                Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null && tryStart(launch)) {
                    copyNumber(raw);
                    Toast.makeText(this, T.of("فتحت Meet — الرقم متنسخ، الصقه هناك"),
                            Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (Throwable ignored) {
            }
        }

        // 4. Not installed: the store page.
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + PKG_MEET));
            i.setPackage("com.android.vending");
            startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + PKG_MEET)));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("مفيش متجر على الجهاز ده"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Every Meet/Duo row this contact has, phone rows before video rows. */
    private java.util.List<Uri> meetRows(long cid) {
        java.util.List<Uri> phone = new java.util.ArrayList<>();
        java.util.List<Uri> video = new java.util.ArrayList<>();
        java.util.List<Uri> other = new java.util.ArrayList<>();
        android.database.Cursor cur = null;
        try {
            cur = getContentResolver().query(
                    android.provider.ContactsContract.Data.CONTENT_URI,
                    new String[]{android.provider.ContactsContract.Data._ID,
                            android.provider.ContactsContract.Data.MIMETYPE},
                    android.provider.ContactsContract.Data.CONTACT_ID + "=? AND "
                            + android.provider.ContactsContract.Data.MIMETYPE + " LIKE ?",
                    new String[]{String.valueOf(cid),
                            "vnd.android.cursor.item/vnd.com.google.android.apps.tachyon%"},
                    null);
            while (cur != null && cur.moveToNext()) {
                Uri row = ContentUris.withAppendedId(
                        android.provider.ContactsContract.Data.CONTENT_URI, cur.getLong(0));
                String mime = cur.getString(1) == null ? "" : cur.getString(1);
                if (mime.endsWith(".phone") || mime.endsWith(".call")) phone.add(row);
                else if (mime.endsWith(".video")) video.add(row);
                else other.add(row);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) {
                try {
                    cur.close();
                } catch (Throwable ignored) {
                }
            }
        }
        // Second net: rows can hang off the lookup key rather than the contact id.
        if (phone.isEmpty() && video.isEmpty() && other.isEmpty()) {
            String lookup = null;
            android.database.Cursor lc = null;
            try {
                lc = getContentResolver().query(
                        android.provider.ContactsContract.Contacts.CONTENT_URI,
                        new String[]{android.provider.ContactsContract.Contacts.LOOKUP_KEY},
                        android.provider.ContactsContract.Contacts._ID + "=?",
                        new String[]{String.valueOf(cid)}, null);
                if (lc != null && lc.moveToFirst()) lookup = lc.getString(0);
            } catch (Throwable ignored) {
            } finally {
                if (lc != null) {
                    try {
                        lc.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (lookup != null) {
                android.database.Cursor dc = null;
                try {
                    dc = getContentResolver().query(
                            android.provider.ContactsContract.Data.CONTENT_URI,
                            new String[]{android.provider.ContactsContract.Data._ID,
                                    android.provider.ContactsContract.Data.MIMETYPE},
                            android.provider.ContactsContract.Data.LOOKUP_KEY + "=? AND "
                                    + android.provider.ContactsContract.Data.MIMETYPE + " LIKE ?",
                            new String[]{lookup,
                                    "vnd.android.cursor.item/vnd.com.google.android.apps.tachyon%"},
                            null);
                    while (dc != null && dc.moveToNext()) {
                        Uri row = ContentUris.withAppendedId(
                                android.provider.ContactsContract.Data.CONTENT_URI, dc.getLong(0));
                        String mime = dc.getString(1) == null ? "" : dc.getString(1);
                        if (mime.endsWith(".phone") || mime.endsWith(".call")) phone.add(row);
                        else if (mime.endsWith(".video")) video.add(row);
                        else other.add(row);
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (dc != null) {
                        try {
                            dc.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }
        phone.addAll(video);
        phone.addAll(other);
        return phone;
    }

    private void copyNumber(String raw) {
        try {
            if (raw == null || raw.trim().isEmpty()) return;
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(
                    android.content.ClipData.newPlainText("phone", raw.trim()));
        } catch (Throwable ignored) {
        }
    }

    /** Starts an activity and says whether it actually opened. */
    private boolean tryStart(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The phone's contact list, so he can look somebody up without leaving the call. */
    private void openContacts() {
        try {
            Intent i = new Intent(Intent.ACTION_PICK,
                    android.provider.ContactsContract.Contacts.CONTENT_URI);
            startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            startActivity(new Intent(this, MainActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("مش قادر أفتح جهات الاتصال"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Small keypad over the call, sends DTMF tones. */
    private void showKeypad() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        final TextView typed = new TextView(this);
        typed.setTextColor(0xFFF4F6FF);
        typed.setTextSize(24);
        typed.setGravity(Gravity.CENTER);
        typed.setTextDirection(View.TEXT_DIRECTION_LTR);
        typed.setPadding(0, 0, 0, Ui.dp(this, 12));
        box.addView(typed);
        final android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(this)
                .setView(box).setNegativeButton(T.of("تم"), null).create();
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
        for (String k : keys) {
            TextView b = new TextView(this);
            b.setText(k);
            b.setTextSize(22);
            b.setTextColor(0xFFF4F6FF);
            b.setGravity(Gravity.CENTER);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = Ui.dp(this, 76);
            lp.height = Ui.dp(this, 62);
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            b.setLayoutParams(lp);
            b.setBackgroundResource(R.drawable.bg_circle_dark);
            b.setOnClickListener(v -> {
                typed.append(k);
                CallManager.dtmf(k.charAt(0));
            });
            grid.addView(b);
        }
        box.addView(grid);
        dlg.show();
    }

    /**
     * A merged call is shown as a split screen: two people, two halves; three, one over
     * two; four, a grid. Each section carries that person's own photo, name and number,
     * and an unsaved number gets the background picked in settings.
     */
    private void refreshConference() {
        if (confBox == null) return;
        java.util.List<CallManager.CallInfo> members = CallManager.isConference()
                ? CallManager.conferenceMembers() : new java.util.ArrayList<>();
        TextView nm = findViewById(R.id.name);
        TextView nu = findViewById(R.id.number);
        if (members.isEmpty()) {
            if (confBox.getVisibility() != View.GONE) {
                confBox.setVisibility(View.GONE);
                confBox.removeAllViews();
                confKey = null;
                if (bgPhoto != null) bgPhoto.setVisibility(View.VISIBLE);
                if (nm != null) nm.setVisibility(View.VISIBLE);
                if (nu != null) nu.setVisibility(View.VISIBLE);
                for (int id : new int[]{R.id.btnAddCall, R.id.btnMeet, R.id.btnContacts}) {
                    View v = findViewById(id);
                    if (v != null) v.setVisibility(View.VISIBLE);
                }
                loadLivePhoto();
            }
            return;
        }
        confBox.setVisibility(View.VISIBLE);
        if (bgPhoto != null) bgPhoto.setVisibility(View.GONE);
        if (nm != null) nm.setVisibility(View.GONE);
        if (nu != null) nu.setVisibility(View.GONE);
        // One row of controls is enough while everybody is on the split screen, and it
        // gives the faces the room they need.
        for (int id : new int[]{R.id.btnAddCall, R.id.btnMeet, R.id.btnContacts}) {
            View v = findViewById(id);
            if (v != null) v.setVisibility(View.GONE);
        }
        StringBuilder k = new StringBuilder();
        for (CallManager.CallInfo m : members) k.append(m.number).append('|');
        if (k.toString().equals(confKey)) return;
        confKey = k.toString();
        buildConfGrid(members);
    }

    private void buildConfGrid(java.util.List<CallManager.CallInfo> members) {
        confBox.removeAllViews();
        int n = members.size();
        java.util.List<java.util.List<CallManager.CallInfo>> rows = new java.util.ArrayList<>();
        if (n <= 2) {
            for (CallManager.CallInfo m : members) rows.add(java.util.Collections.singletonList(m));
        } else if (n == 3) {
            rows.add(java.util.Collections.singletonList(members.get(0)));
            java.util.List<CallManager.CallInfo> two = new java.util.ArrayList<>();
            two.add(members.get(1));
            two.add(members.get(2));
            rows.add(two);
        } else {
            for (int i = 0; i < n; i += 2) {
                java.util.List<CallManager.CallInfo> row = new java.util.ArrayList<>();
                row.add(members.get(i));
                if (i + 1 < n) row.add(members.get(i + 1));
                rows.add(row);
            }
        }
        float d = getResources().getDisplayMetrics().density;
        int gap = Math.max(2, (int) (2 * d));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFF000000);
        col.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        for (java.util.List<CallManager.CallInfo> row : rows) {
            LinearLayout rl = new LinearLayout(this);
            rl.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
            rlp.bottomMargin = gap;
            rl.setLayoutParams(rlp);
            for (CallManager.CallInfo m : row) {
                View cell = confCell(m);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                clp.setMarginEnd(gap);
                cell.setLayoutParams(clp);
                rl.addView(cell);
            }
            col.addView(rl);
        }
        confBox.addView(col);
    }

    /** One person in the split screen: their photo, their name, their number. */
    private View confCell(final CallManager.CallInfo m) {
        float d = getResources().getDisplayMetrics().density;
        FrameLayout cell = new FrameLayout(this);
        final ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cell.addView(photo, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        View veil = new View(this);
        veil.setBackgroundColor(0x40000000);
        cell.addView(veil, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding((int) (12 * d), 0, (int) (12 * d), (int) (12 * d));
        String display = m.name == null ? "" : m.name.trim();
        String num = m.number == null ? "" : m.number.trim();
        TextView nm = new TextView(this);
        nm.setTextColor(0xFFFFFFFF);
        nm.setTextSize(18);
        nm.setTypeface(null, android.graphics.Typeface.BOLD);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        boolean nameIsNumber = display.matches("[+0-9 ()-]+");
        nm.setText(display.isEmpty() ? getString(R.string.unknown) : display);
        nm.setTextDirection(nameIsNumber ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);
        TextView nu = new TextView(this);
        nu.setTextColor(0xD9FFFFFF);
        nu.setTextSize(12);
        nu.setTextDirection(View.TEXT_DIRECTION_LTR);
        nu.setText(MainActivity.formatNumber(num));
        texts.addView(nm);
        texts.addView(nu);
        cell.addView(texts, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));

        final String uri = m.photoUri;
        final long cid = m.contactId;
        final String rawNum = num;
        final int px = Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels) / 2;
        new Thread(() -> {
            Bitmap bm = Ui.photoFull(InCallActivity.this, cid, uri, px);
            if (bm == null) bm = Ui.photoByNumber(InCallActivity.this, rawNum, px);
            final Bitmap found = bm;
            runOnUiThread(() -> {
                try {
                    if (found == null) {
                        photo.setImageResource(CallBackgrounds.res(Prefs.callBg(InCallActivity.this)));
                        photo.setScaleType(ImageView.ScaleType.FIT_XY);
                    } else {
                        photo.setImageBitmap(found);
                        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    }
                } catch (Throwable ignored) {
                }
            });
        }).start();
        return cell;
    }

    /** Small line under the status: Wi-Fi calling or the mobile network. */
    private void updateNet() {
        TextView net = findViewById(R.id.netInfo);
        if (net == null) return;
        boolean wifi = CallManager.isWifiCall();
        net.setText("");
        net.setContentDescription(wifi ? "WiFi calling" : "Mobile network");
        net.setCompoundDrawablesRelativeWithIntrinsicBounds(
                wifi ? R.drawable.ic_wifi_small : R.drawable.ic_signal_small, 0, 0, 0);
        net.setCompoundDrawablePadding(0);
    }

    private void updateStatus() {
        // Safety net: a call that vanished without an event still closes the screen.
        if (!CallManager.hasLiveCall()) {
            finish();
            return;
        }
        refreshConference();
        // Hold only makes sense once the other side has answered.
        if (btnHold != null) {
            boolean live = CallManager.getState() == Call.STATE_ACTIVE
                    || CallManager.getState() == Call.STATE_HOLDING;
            boolean waiting = CallManager.hasWaiting();
            btnHold.setVisibility(live && !waiting ? View.VISIBLE : View.GONE);
            setHoldChip(CallManager.isHeldForUi());
        }
        long t = CallManager.getConnectAt();
        updateNet();
        if (t <= 0) {
            status.setText(getString(R.string.calling));
            return;
        }
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        status.setText(String.format("%02d:%02d", s / 60, s % 60));
    }

    @Override
    protected void onStart() {
        super.onStart();
        // The screen listens for call changes only while it is on screen, and closes at once
        // if the call already ended before it got here.
        CallManager.addListener(this);
        if (!CallManager.hasLiveCall()) {
            finish();
            return;
        }
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onStop() {
        super.onStop();
        CallManager.removeListener(this);
        handler.removeCallbacks(ticker);
    }

    @Override
    public void onCallChanged(int state) {
        if (!CallManager.hasLiveCall()) {
            finish();
            return;
        }
        updateStatus();
        refreshWaiting();
    }

    @Override
    protected void onResume() {
        super.onResume();
        CallManager.setInCallVisible(true);
        CallOverlay.hide(this);
        if (!CallManager.hasLiveCall()) finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // He left the call screen but the call is still up: the pill must come back.
        CallManager.setInCallVisible(false);
        if (CallManager.hasCall()) CallOverlay.refresh(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Let the next call bring the screen up again, and put the pill back if the
        // call is still running and the banner style is the chosen one.
        CallManager.setInCallVisible(false);
        if (CallManager.hasCall()) CallOverlay.refresh(this);
    }

    /** Second outgoing call: the iPhone-style sheet with search, recents and contacts. */
    private void askSecondNumber() {
        try {
            SecondCallSheet.show(this);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("مش قادر أفتح قائمة الأسماء"), Toast.LENGTH_SHORT).show();
        }
    }
}
