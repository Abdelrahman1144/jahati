package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity implements ContactsAdapter.RowAction {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private ListView list;
    private TextView indexBubble;
    private int indexLast = -1;
    private EditText search;
    private View searchWrap;
    private ImageView btnClear;
    private View dialerPanel;
    private TextView numberView;
    private TextView empty;
    private View callBar;
    private TextView callBarText;
    private TextView callBarTime;
    private final android.os.Handler callBarTicker =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static boolean callAutoOpened = false;
    private final Runnable callBarTick = new Runnable() {
        @Override
        public void run() {
            refreshCallBar();
            callBarTicker.postDelayed(this, 1000);
        }
    };

    private TextView tabContactsLabel;
    private TextView tabDialerLabel;
    private ImageView tabContactsIcon;
    private ImageView tabDialerIcon;
    private GridLayout keypad;

    private ContactsAdapter adapter;
    private boolean selecting = false;
    private final java.util.Set<Long> selected = new java.util.HashSet<>();
    private final List<ContactItem> all = new ArrayList<>();
    private boolean dialerTab = false;
    private boolean entryTabApplied = false;
    private String healedAlias = "";

    @Override
    protected void onCreate(Bundle b) {
        final String keptDial = savedDial;
        super.onCreate(b);
        Theme.markStyled(this);
        Crash.install(this);
        setContentView(R.layout.activity_main);
        CallManager.init(this);
        CallNotifier.ensureChannels(this);

        list = findViewById(R.id.list);
        search = findViewById(R.id.search);
        searchWrap = findViewById(R.id.searchWrap);
        if (getClass() == MainActivity.class && !savedQuery.isEmpty() && search != null) search.setText(savedQuery);
        btnClear = findViewById(R.id.btnClear);
        dialerPanel = findViewById(R.id.dialerPanel);
        numberView = findViewById(R.id.number);
        empty = findViewById(R.id.empty);
        keypad = findViewById(R.id.keypad);
        callBar = findViewById(R.id.callBar);
        callBarText = findViewById(R.id.callBarText);
        callBarTime = findViewById(R.id.callBarTime);
        if (callBar != null) {
            try {
                callBar.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(Theme.accent(this)));
            } catch (Throwable ignored) {
            }
            callBar.setOnClickListener(v -> {
                try {
                    CallManager.showInCall(this);
                } catch (Throwable ignored) {
                }
            });
        }
        tabContactsLabel = findViewById(R.id.tvTabContacts);
        tabDialerLabel = findViewById(R.id.tvTabDialer);
        tabContactsIcon = findViewById(R.id.icTabContacts);
        tabDialerIcon = findViewById(R.id.icTabDialer);

        adapter = new ContactsAdapter(this, this);
        list.setAdapter(adapter);

        buildKeypad();

        findViewById(R.id.tabContacts).setOnClickListener(v -> setTab(false));
        findViewById(R.id.tabDialer).setOnClickListener(v -> setTab(true));
        findViewById(R.id.btnSetup).setOnClickListener(v -> {
            startActivity(new Intent(this, SetupActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        });
        findViewById(R.id.btnAdd).setOnClickListener(v -> addContact());
        View dup = findViewById(R.id.btnDuplicates);
        if (dup != null) {
            dup.setOnClickListener(v -> mergeMenu());
        }
        if (numberView != null) {
            if (numberView instanceof DialField) {
                ((DialField) numberView).setOnMenu(this::fieldMenu);
                ((DialField) numberView).setOnCursor((st, en) -> {
                    // A tap, a drag of the cursor handle or a selection: remember it in plain digits.
                    CharSequence cs = numberView.getText();
                    int sa = 0, sb = 0;
                    for (int i = 0; i < cs.length(); i++) {
                        if (cs.charAt(i) == ' ') continue;
                        if (i < st) sa++;
                        if (i < en) sb++;
                    }
                    if (st == en) {
                        dialSel2 = -1;
                        dialCursor = sa >= dial.length() ? -1 : sa;
                    } else {
                        dialCursor = Math.min(sa, sb);
                        dialSel2 = Math.max(sa, sb);
                    }
                });
            }
            numberView.setOnLongClickListener(v -> {
                // Empty field: the Paste/Clear sheet. With digits in it the normal text
                // selection takes over (handles, Copy / Cut / Paste).
                if (dial.length() == 0) {
                    numberMenu();
                    return true;
                }
                return false;
            });
        }
        View gbtn = findViewById(R.id.btnGoogle);
        if (gbtn != null) {
            gbtn.setOnClickListener(v -> fetchFromGoogle());
        }
        View selMerge = findViewById(R.id.selMerge);
        if (selMerge != null) selMerge.setOnClickListener(v -> mergeSelected());
        View selDelete = findViewById(R.id.selDelete);
        if (selDelete != null) selDelete.setOnClickListener(v -> deleteSelected());
        View selShare = findViewById(R.id.selShare);
        if (selShare != null) selShare.setOnClickListener(v -> shareSelected());
        View selClose = findViewById(R.id.selClose);
        if (selClose != null) selClose.setOnClickListener(v -> exitSelection());
        View btnSelect = findViewById(R.id.btnSelect);
        if (btnSelect != null) {
            btnSelect.setOnClickListener(v -> {
                selecting = true;
                selected.clear();
                refreshSelection();
            });
        }
        View selAll = findViewById(R.id.selAll);
        if (selAll != null) {
            selAll.setOnClickListener(v -> {
                if (adapter == null) return;
                int all = 0;
                for (ContactItem it : adapter.snapshot()) if (it.id > 0) all++;
                if (all > 0 && selected.size() >= all) {
                    selected.clear();
                } else {
                    selected.clear();
                    for (ContactItem it : adapter.snapshot()) if (it.id > 0) selected.add(it.id);
                }
                refreshSelection();
            });
        }
        if (adapter != null) {
            adapter.setSelectionListener(new ContactsAdapter.Selection() {
                @Override public void onEnterSelection(long id) {
                    selecting = true;
                    selected.clear();
                    selected.add(id);
                    refreshSelection();
                }

                @Override public void onMenu(final ContactItem ci) {
                    showRowMenu(ci);
                }

                @Override public void onToggle(long id) {
                    if (selected.contains(id)) selected.remove(id);
                    else selected.add(id);
                    if (selected.isEmpty()) {
                        exitSelection();
                    } else {
                        refreshSelection();
                    }
                }
            });
        }

        suggestBox = findViewById(R.id.suggestBox);
        suggestScroll = findViewById(R.id.suggestScroll);
        dialSpacer = findViewById(R.id.dialSpacer);
        keypadBlock = findViewById(R.id.keypadBlock);
        btnKeypadShow = findViewById(R.id.btnKeypadShow);
        btnKeypadShow.setOnClickListener(v -> setKeypadHidden(false));
        suggestScroll.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == android.view.MotionEvent.ACTION_MOVE && !keypadHidden
                    && suggestScroll.getVisibility() == View.VISIBLE) {
                if (Math.abs(ev.getY() - sugDownY) > 12 * getResources().getDisplayMetrics().density)
                    setKeypadHidden(true);
            } else if (ev.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                sugDownY = ev.getY();
            }
            return false;
        });
        findViewById(R.id.btnAddContact).setOnClickListener(v -> {
            try {
                Intent i = new Intent(this, EditContactActivity.class);
                // Saved number: the circle edits that contact. New number: it creates one.
                if (numberMatch != null && numberMatch.id > 0) {
                    i.putExtra("contactId", numberMatch.id);
                } else {
                    i.putExtra("contactId", -1L);
                    String d0 = dial.toString();
                    if (!d0.isEmpty()) i.putExtra("number", d0);
                }
                startActivity(i);
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت أفتح الشاشة"), Toast.LENGTH_SHORT).show();
            }
        });

        try {
            ImageView callBtn = findViewById(R.id.btnCall);
            if (callBtn != null) {
                // The circle follows the app colour and the white phone icon is set
                // explicitly, so the button can never come up empty again.
                android.graphics.drawable.GradientDrawable cg = new android.graphics.drawable.GradientDrawable();
                cg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                cg.setColor(Theme.accent(this));
                callBtn.setBackground(cg);
                callBtn.setImageResource(R.drawable.ic_call);
                callBtn.setColorFilter(0xFFFFFFFF);
                callBtn.setAlpha(1f);
            }
            // The other two keypad buttons get their icons the same way, so no icon can
            // be left blank by a stale state.
            ImageView bs = findViewById(R.id.btnBackspace);
            if (bs != null) {
                bs.setImageResource(R.drawable.ic_backspace);
                bs.setColorFilter(Ui.text(this));
            }
            ImageView add = findViewById(R.id.btnAddContact);
            if (add != null) {
                add.setImageResource(R.drawable.ic_person_add);
                add.setColorFilter(Ui.text(this));
            }
        } catch (Throwable ignored) {
        }
        findViewById(R.id.btnCall).setOnClickListener(v -> {
            String n = dial.toString().trim();
            if (!n.isEmpty()) {
                placeCall(n);
                savedDial = "";
                return;
            }
            // Empty field: the first press fills the newest number in the call log -
            // any direction, incoming, missed or outgoing - which is exactly the number
            // on the top row of Recents; the second press calls it. It used to fill the
            // last OUTGOING number only, so a call he had just received was skipped.
            new Thread(() -> {
                final String found = lastCallNumber();
                runOnUiThread(() -> {
                    if (found.isEmpty()) {
                        Toast.makeText(this, T.of("مفيش مكالمات في السجل"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    setDial(found);
                });
            }).start();
        });
        findViewById(R.id.btnBackspace).setOnClickListener(v -> {
            if (deleteSelection()) {
                renderDial();
                return;
            }
            int at = dialPos();
            if (at > 0) {
                dial.deleteCharAt(at - 1);
                dialCursor = at - 1 >= dial.length() ? -1 : at - 1;
                renderDial();
            }
        });
        findViewById(R.id.btnBackspace).setOnLongClickListener(v -> {
            dial.setLength(0);
            dialCursor = -1;
            dialSel2 = -1;
            renderDial();
            return true;
        });

        btnClear.setOnClickListener(v -> search.setText(""));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {
                filter(s.toString());
                if (btnClear != null) btnClear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
            }
            @Override public void afterTextChanged(Editable s) { }
        });

        renderDial();
        Health.checkAndPrompt(this);
        healEntryAlias();
        setTab(startsOnDialerForThisLaunch());
        if (keptDial != null && !keptDial.isEmpty() && dial.length() == 0) setDial(keptDial);
        setupStandalone();
        step(T.of("الأيقونات"), () -> IconPickerActivity.ensureIcons(this));
        step(T.of("الأذونات"), () -> askPermissions());
        step(T.of("المزامنة"), () -> Sync.request(this));
        step(T.of("متابعة التغييرات"), () -> registerContactsObserver());
        step(T.of("تحميل الجهات"), () -> loadContacts());
        step(T.of("صور الجهات"), () -> loadPhotoIndex());
        step(T.of("المكالمات المتكررة"), () -> loadFrequent());
        step(T.of("فتح الشاشة"), () -> handleIntent(getIntent()));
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
        // Each entry owns its tab on the way in: the phone entry cannot open on the
        // contacts list and the contacts entry cannot open on the keypad. Only once, so
        // that switching tabs inside the app is not undone the next time he comes back.
        if (!entryTabApplied) {
            entryTabApplied = true;
            if (!isDialLaunch(getIntent()) && !isContactsLaunch(getIntent())
                    && dialerTab != startOnDialer()) {
                setTab(startOnDialer());
            }
        }
        CallManager.appVisible = true;
        // A call is running: this screen is not where he wants to be.
        refreshCallBar();
        if (CallManager.hasCall()) {
            if (!CallManager.inCallVisible && !callAutoOpened) {
                callAutoOpened = true;
                try {
                    CallManager.showInCall(this);
                } catch (Throwable ignored) {
                }
            }
            callBarTicker.removeCallbacks(callBarTick);
            callBarTicker.postDelayed(callBarTick, 1000);
        } else {
            callAutoOpened = false;
            callBarTicker.removeCallbacks(callBarTick);
        }
        if (Duplicates.isBusy()) return;
        try {
            loadContacts();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        setKeypadHidden(false);
        try {
            if (list != null && !dialerTab && list.getChildCount() > 0) {
                savedQuery = search.getText().toString();
                savedPos = list.getFirstVisiblePosition();
                savedTop = list.getChildAt(0).getTop();
            }
        } catch (Throwable ignored) {
        }
        CallManager.appVisible = false;
        callBarTicker.removeCallbacks(callBarTick);
    }

    /** The green "return to the call" bar, on every tab, while a call is alive. */
    private void refreshCallBar() {
        if (callBar == null) return;
        try {
            if (!CallManager.hasCall()) {
                callBar.setVisibility(View.GONE);
                return;
            }
            callBar.setVisibility(View.VISIBLE);
            String name = CallManager.getName();
            if (name == null || name.trim().isEmpty()) {
                name = CallManager.getNumber();
            }
            long since = CallManager.getConnectAt();
            boolean ringing = CallManager.getState() == android.telecom.Call.STATE_RINGING;
            String label = ringing ? T.of("مكالمة جارية") : name;
            if (callBarText != null) callBarText.setText(label);
            if (callBarTime != null) {
                if (ringing) {
                    callBarTime.setText(T.of("رد"));
                } else if (since > 0) {
                    long sec = Math.max(0, (System.currentTimeMillis() - since) / 1000);
                    callBarTime.setText(String.format("%02d:%02d", sec / 60, sec % 60));
                } else {
                    callBarTime.setText(T.of("جاري الاتصال"));
                }
            }
        } catch (Throwable ignored) {
        }
    }


    // ---------- live refresh, sync, pull to refresh ----------

    private final android.database.ContentObserver contactsObserver =
            new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    long now = System.currentTimeMillis();
                    if (now - lastReload < 700L) return;
                    if (Duplicates.isBusy()) return;
                    lastReload = now;
                    try {
                        ContactsRepo.invalidate();
                        loadContacts();
                    } catch (Throwable ignored) {
                    }
                }
            };
    private long lastReload;
    private final StringBuilder dial = new StringBuilder();
    /** Where the next digit goes: -1 is the end, otherwise an index inside the number. */
    private int dialCursor = -1;
    /** End of a selected range of digits, or -1 when nothing is selected. */
    private int dialSel2 = -1;

    /** Deletes the selected digits, if any. True when something was removed. */
    private boolean deleteSelection() {
        int start = dialCursor < 0 ? dial.length() : Math.min(dialCursor, dial.length());
        if (dialSel2 > start && dialSel2 <= dial.length()) {
            dial.delete(start, dialSel2);
            dialCursor = start >= dial.length() ? -1 : start;
            dialSel2 = -1;
            return true;
        }
        dialSel2 = -1;
        return false;
    }

    private String selectedDigits() {
        int start = dialCursor < 0 ? dial.length() : Math.min(dialCursor, dial.length());
        if (dialSel2 > start && dialSel2 <= dial.length()) return dial.substring(start, dialSel2);
        return dial.toString();
    }

    private void clipDigits(String text) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText(T.of("رقم"), text));
        } catch (Throwable ignored) {
        }
    }

    private boolean fieldMenu(int id) {
        if (id == android.R.id.copy) {
            clipDigits(selectedDigits());
            return true;
        }
        if (id == android.R.id.cut) {
            clipDigits(selectedDigits());
            deleteSelection();
            renderDial();
            return true;
        }
        if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm == null || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) return true;
                CharSequence txt = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                String digits = txt == null ? "" : txt.toString().replaceAll("[^0-9*#+]", "");
                if (digits.isEmpty()) return true;
                deleteSelection();
                int at = dialPos();
                int room = Math.max(0, 20 - dial.length());
                if (digits.length() > room) digits = digits.substring(0, room);
                dial.insert(at, digits);
                dialCursor = at + digits.length() >= dial.length() ? -1 : at + digits.length();
                renderDial();
            } catch (Throwable ignored) {
            }
            return true;
        }
        return false;
    }

    private int dialPos() {
        return dialCursor < 0 || dialCursor > dial.length() ? dial.length() : dialCursor;
    }
    private LinearLayout suggestBox;
    private View suggestScroll;
    private View dialSpacer;
    private View keypadBlock;
    private View btnKeypadShow;
    private boolean keypadHidden = false;
    private String lastSugDigits = "";
    private float sugDownY = 0;

    private void setKeypadHidden(boolean hide) {
        keypadHidden = hide;
        if (keypadBlock != null) keypadBlock.setVisibility(hide ? View.GONE : View.VISIBLE);
        if (btnKeypadShow != null) btnKeypadShow.setVisibility(hide ? View.VISIBLE : View.GONE);
    }
    private long suggestToken = 0;
    private ContactItem numberMatch = null;
    private float downY = -1;
    private boolean pulling;

    private void registerContactsObserver() {
        try {
            getContentResolver().registerContentObserver(
                    android.provider.ContactsContract.Contacts.CONTENT_URI, true, contactsObserver);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        try {
            getContentResolver().unregisterContentObserver(contactsObserver);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private boolean listAtTop() {
        try {
            if (list == null || list.getVisibility() != View.VISIBLE) return false;
            if (list.getFirstVisiblePosition() != 0) return false;
            View first = list.getChildAt(0);
            return first == null || first.getTop() >= -2;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- multi-select ----------------

    private void refreshSelection() {
        try {
            View bar = findViewById(R.id.selBar);
            if (bar != null) bar.setVisibility(selecting ? View.VISIBLE : View.GONE);
            TextView cnt = findViewById(R.id.selCount);
            if (cnt != null) cnt.setText(T.of("محدد: ") + selected.size());
            View allBtn = findViewById(R.id.selAll);
            if (allBtn instanceof TextView) {
                boolean every = false;
                if (adapter != null) {
                    int rows = 0;
                    for (ContactItem it : adapter.snapshot()) if (it.id > 0) rows++;
                    every = rows > 0 && selected.size() >= rows;
                }
                ((TextView) allBtn).setText(every ? R.string.select_none : R.string.select_all);
            }
            View chip = findViewById(R.id.btnSelect);
            if (chip != null) chip.setVisibility(selecting || dialerTab ? View.GONE : View.VISIBLE);
            if (adapter != null) {
                adapter.setSelectionMode(selecting);
                adapter.setSelected(selected);
            }
        } catch (Throwable ignored) {
        }
    }

    private void exitSelection() {
        selecting = false;
        selected.clear();
        refreshSelection();
    }

    private void mergeSelected() {
        if (selected.size() < 2) {
            Toast.makeText(this, T.of("اختار جهتين على الأقل"), Toast.LENGTH_SHORT).show();
            return;
        }
        final List<Long> ids = new ArrayList<>(selected);
        Busy.show(this, T.of("بيدمج… سيب التطبيق شغال"));
        new Thread(() -> {
            int ok = 0;
            String why = "";
            long keep = ids.get(0);
            for (int i = 1; i < ids.size(); i++) {
                boolean done = Duplicates.mergeHard(this, keep, ids.get(i));
                if (!done) {
                    List<Long> pair = new ArrayList<>();
                    pair.add(Duplicates.rawIdOf(this, keep));
                    pair.add(Duplicates.rawIdOf(this, ids.get(i)));
                    done = Duplicates.merge(this, pair);
                }
                if (done) ok++;
                else why = Duplicates.lastError;
            }
            final int merged = ok;
            final String reason = why;
            runOnUiThread(() -> {
                Busy.hide();
                try {
                    exitSelection();
                    ContactsRepo.invalidate();
                    if (merged > 0) {
                        Toast.makeText(this, T.of("اتدمج ") + merged + T.of(" جهة"), Toast.LENGTH_LONG).show();
                    } else {
                        Fail.show(this, T.of("الدمج فشل"), reason);
                    }
                    loadContacts();
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    /** Long-press on a contact: Select / Delete / Merge / Share / Message / WhatsApp. */
    private void showRowMenu(final ContactItem ci) {
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add(T.of("تحديد"));
        acts.add(() -> {
            selecting = true;
            selected.clear();
            selected.add(ci.id);
            refreshSelection();
        });
        labels.add(T.of("مسح"));
        acts.add(() -> {
            selecting = true;
            selected.clear();
            selected.add(ci.id);
            refreshSelection();
            deleteSelected();
        });
        labels.add(T.of("دمج"));
        acts.add(() -> {
            selecting = true;
            selected.clear();
            selected.add(ci.id);
            refreshSelection();
            Toast.makeText(this, T.of("اختار الجهات التانية اللي عايز تدمجها وبعدين دوس دمج"), Toast.LENGTH_LONG).show();
        });
        labels.add(T.of("مشاركة"));
        acts.add(() -> {
            selected.clear();
            selected.add(ci.id);
            shareSelected();
            selected.clear();
        });
        if (ci.number != null && !ci.number.trim().isEmpty()) {
            final String num = ci.number;
            final String digits = num.replaceAll("[^0-9]", "");
            labels.add(T.of("رسالة"));
            acts.add(() -> Chooser.message(this, num));
            labels.add("WhatsApp");
            acts.add(() -> Chooser.openIn(this, "com.whatsapp", "https://wa.me/" + digits));
        }
        Sheet.show(this, ci.display() == null ? "" : ci.display(), labels, acts);
    }

    private void deleteSelected() {
        if (selected.isEmpty()) return;
        final List<Long> ids = new ArrayList<>(selected);
        new Thread(() -> {
            int done = 0;
            String why = "";
            for (Long id : ids) {
                try {
                    android.net.Uri u = android.content.ContentUris.withAppendedId(
                            android.provider.ContactsContract.Contacts.CONTENT_URI, id);
                    int n = getContentResolver().delete(u, null, null);
                    if (n > 0) done++;
                } catch (Throwable t) {
                    why = t.getClass().getSimpleName();
                }
            }
            final int deleted = done;
            final String reason = why;
            runOnUiThread(() -> {
                try {
                    exitSelection();
                    Toast.makeText(this, T.of("اتمسح ") + deleted + T.of(" جهة")
                            + (reason.isEmpty() ? "" : " · " + reason), Toast.LENGTH_LONG).show();
                    loadContacts();
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    private void shareSelected() {
        if (selected.isEmpty()) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (ContactItem c : all) {
                if (!selected.contains(c.id)) continue;
                if (sb.length() > 0) sb.append("\n");
                sb.append(c.display() == null ? "" : c.display());
                if (c.number != null && !c.number.isEmpty()) sb.append(" · ").append(c.number);
            }
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, sb.toString());
            startActivity(Intent.createChooser(i, T.of("مشاركة الجهات")));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أشارك"), Toast.LENGTH_SHORT).show();
        }
    }

    private void mergeMenu() {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(T.of("تحديد جهات للدمج"));
        actions.add(() -> {
            selecting = true;
            selected.clear();
            refreshSelection();
            Toast.makeText(this, T.of("دوس ضغطة طويلة على أي جهة، وبعدين اختار الباقي"), Toast.LENGTH_LONG).show();
        });
        labels.add(T.of("مراجعة واحدة واحدة"));
        actions.add(() -> {
            try {
                startActivity(new Intent(this, DuplicatesActivity.class));
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت أفتح شاشة التكرارات"), Toast.LENGTH_SHORT).show();
            }
        });
        labels.add(T.of("دمج تلقائي — نفس الرقم"));
        actions.add(() -> runAutoMerge(true));
        labels.add(T.of("دمج تلقائي — نفس الاسم"));
        actions.add(() -> runAutoMerge(false));
        labels.add(T.of("فصل جهة متلاصقة"));
        actions.add(() -> {
            try {
                startActivity(new Intent(this, DuplicatesActivity.class));
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت أفتح شاشة التكرارات"), Toast.LENGTH_SHORT).show();
            }
        });
        Sheet.show(this, T.of("المكررين"), labels, actions);
    }

    /** Merging touches the whole contacts provider, so it runs off the UI thread. */
    private void runAutoMerge(final boolean byNumber) {
        Busy.show(this, T.of("بيدمج… سيب التطبيق شغال"));
        new Thread(() -> {
            int n;
            String err = "";
            try {
                Duplicates.Progress prog = new Duplicates.Progress() {
                    @Override public void step(int done, int total) {
                        Busy.text(MainActivity.this, T.of("بيدمج… ") + done + "/" + total);
                    }
                };
                n = byNumber ? Duplicates.autoMergeByNumber(this, prog)
                        : Duplicates.autoMergeByName(this, prog);
                err = Duplicates.lastError;
            } catch (Throwable t) {
                n = -1;
                err = t.getClass().getSimpleName();
            }
            final int done = n;
            final String why = err;
            runOnUiThread(() -> {
                Busy.hide();
                try {
                    if (done > 0) {
                        ContactsRepo.invalidate();
                        Toast.makeText(this, T.of("اتدمج ") + done + T.of(" جهة"), Toast.LENGTH_LONG).show();
                        loadContacts();
                    } else if (done == 0) {
                        Toast.makeText(this, T.of("مفيش حاجة تتدمج") + (why.isEmpty() ? "" : ": " + why),
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, T.of("الدمج وقف: ") + why, Toast.LENGTH_LONG).show();
                    }
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    private void numberMenu() {
        final String current = dial.toString().trim();
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!current.isEmpty()) {
            labels.add(T.of("نسخ الرقم"));
            actions.add(() -> {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(T.of("رقم"), current));
                    Toast.makeText(this, T.of("اتنسخ"), Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                    Toast.makeText(this, T.of("ما قدرت أنسخ"), Toast.LENGTH_SHORT).show();
                }
            });
        }
        labels.add(T.of("لصق من الحافظة"));
        actions.add(() -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm == null || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
                    Toast.makeText(this, T.of("الحافظة فاضية"), Toast.LENGTH_SHORT).show();
                    return;
                }
                CharSequence txt = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                String digits = txt == null ? "" : txt.toString().replaceAll("[^0-9*#+]", "");
                if (digits.isEmpty()) {
                    Toast.makeText(this, T.of("مفيش رقم في الحافظة"), Toast.LENGTH_SHORT).show();
                    return;
                }
                setDial(digits);
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت ألصق"), Toast.LENGTH_SHORT).show();
            }
        });
        if (!current.isEmpty()) {
            labels.add(T.of("مسح الرقم"));
            actions.add(() -> {
                dial.setLength(0);
                renderDial();
            });
        }
        Sheet.show(this, T.of("الرقم"), labels, actions);
    }

    /**
     * The import button. Android gives no app direct access to a Google address book: the
     * only honest route is to ask the phone's own sync to run and then report what actually
     * happened. So this shows progress, waits for the sync, and says the real result.
     */
    private void fetchFromGoogle() {
        try {
            final int before = countContacts();
            int accounts = Sync.contactsAccountCount(this);
            if (accounts == 0) {
                new android.app.AlertDialog.Builder(this)
                        .setTitle(T.of("جلب الأسماء"))
                        .setMessage(T.of("مفيش حساب على الموبايل بيزامن جهات الاتصال. ضيف حساب Google من إعدادات الموبايل، وبعدين ارجع دوس الزرار تاني."))
                        .setPositiveButton(T.of("إعدادات المزامنة"), (d2, w2) -> openSyncSettings())
                        .setNegativeButton(T.of("تمام"), null)
                        .show();
                return;
            }
            final int asked = Sync.request(this, true);
            final android.app.ProgressDialog wait = new android.app.ProgressDialog(this);
            wait.setTitle(T.of("جلب الأسماء"));
            wait.setMessage(T.of("بطلب من الموبايل يزامن جهات اتصال Google…"));
            wait.setCancelable(true);
            final boolean[] cancelled = {false};
            wait.setOnCancelListener(d2 -> cancelled[0] = true);
            wait.show();

            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            final long startAt = System.currentTimeMillis();
            final boolean[] sawSync = {false};
            final Runnable[] tick = new Runnable[1];
            tick[0] = () -> {
                if (cancelled[0]) return;
                if (Sync.isSyncing(MainActivity.this)) sawSync[0] = true;
                int now = countContacts();
                long spent = System.currentTimeMillis() - startAt;
                boolean grew = now > before;
                boolean idle = !Sync.isSyncing(MainActivity.this);
                if ((grew && idle) || spent > 20000L || (sawSync[0] && idle && spent > 4000L)) {
                    try {
                        wait.dismiss();
                    } catch (Throwable ignored) {
                    }
                    finishFetch(before, now, asked, sawSync[0]);
                    return;
                }
                h.postDelayed(tick[0], 1200L);
            };
            h.postDelayed(tick[0], 1200L);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("جلب Google وقف: ") + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    /** Says exactly what the sync did: new names, nothing new, or it never ran. */
    private void finishFetch(int before, int now, int asked, boolean sawSync) {
        try {
            loadContacts();
            loadPhotoIndex();
        } catch (Throwable ignored) {
        }
        try {
            String msg;
            boolean offerSettings = false;
            if (now > before) {
                msg = String.format(T.of("تم: %d اسم جديد. الإجمالي بقى %d."), now - before, now);
            } else if (sawSync || asked > 0) {
                msg = String.format(T.of("المزامنة اشتغلت ومفيش أسماء جديدة. الإجمالي %d."), now);
                if (!sawSync) {
                    msg = String.format(T.of("طلبت المزامنة من %d حساب ومفيش أسماء جديدة وصلت. الإجمالي %d."), asked, now);
                    offerSettings = true;
                }
            } else {
                msg = T.of("المزامنة ماشتغلتش. الموبايل رفض أو أجّل طلب المزامنة — افتح إعدادات المزامنة وشوف حساب Google.");
                offerSettings = true;
            }
            android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this)
                    .setTitle(T.of("جلب الأسماء"))
                    .setMessage(msg)
                    .setNegativeButton(T.of("تمام"), null);
            if (offerSettings) {
                b.setPositiveButton(T.of("إعدادات المزامنة"), (d2, w2) -> openSyncSettings());
            }
            b.show();
        } catch (Throwable t) {
            Toast.makeText(this, T.of("جلب Google وقف: ") + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    private void openSyncSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_SYNC_SETTINGS));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    /** How many contacts the phone holds right now, whatever account they came from. */
    private int countContacts() {
        android.database.Cursor c = null;
        try {
            c = getContentResolver().query(
                    android.provider.ContactsContract.Contacts.CONTENT_URI,
                    new String[]{"_id"}, null, null, null);
            return c == null ? 0 : c.getCount();
        } catch (Throwable t) {
            return 0;
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void refreshContacts() {
        try {
            Sync.request(this, true);
            TextView cnt = findViewById(R.id.count);
            if (cnt != null) cnt.setText(T.of("بيتم تحديث الجهات..."));
            ContactsRepo.invalidate();
            Photos.reset();
            loadPhotoIndex();
            loadContacts();
            Toast.makeText(this, T.of("بيتم تحديث جهات الاتصال"), Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        try {
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downY = ev.getY();
                    pulling = listAtTop();
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (pulling && downY > 0 && ev.getY() - downY > Ui.dp(this, 120)) {
                        TextView cnt = findViewById(R.id.count);
                        if (cnt != null) cnt.setText(T.of("اسيب عشان أحدّث"));
                    }
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (pulling && downY > 0 && ev.getY() - downY > Ui.dp(this, 120)) refreshContacts();
                    pulling = false;
                    downY = -1;
                    break;
                default:
                    break;
            }
        } catch (Throwable ignored) {
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onBackPressed() {
        if (selecting) {
            exitSelection();
            return;
        }
        super.onBackPressed();
    }

    protected boolean startOnDialer() {
        return false;
    }

    /** Each launcher icon is its own screen: no cross tabs. */
    /** Runs one startup step; a failure is shown, never silent. */
    private void step(String name, Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            Toast.makeText(this, name + ": " + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    private void setupStandalone() {
        try {
            View nav = findViewById(R.id.nav);
            if (nav != null) nav.setVisibility(View.GONE);
            TextView title = findViewById(R.id.title);
            if (title != null) {
                title.setText(startsOnDialerForThisLaunch() ? R.string.phone_app : R.string.contacts_app);
            }
            if (startsOnDialerForThisLaunch()) {
                View add = findViewById(R.id.btnAdd);
                if (add != null) add.setVisibility(View.GONE);
            }
        } catch (Throwable t) {
            Toast.makeText(this, T.of("شريط التنقل مش اشتغل: ") + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
        setupPhoneNav();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // A launcher icon can land on an activity that is already open: honour the entry
        // it came from, and never leave the previous screen up.
        if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())) {
            entryTabApplied = true;
            healEntryAlias();
            setTab(entryWantsDialer(intent));
            return;
        }
        handleIntent(intent);
    }

    private String launchedComponent(Intent intent) {
        try {
            if (intent != null && intent.getComponent() != null) {
                return intent.getComponent().getClassName();
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private boolean fromContactsIcon(Intent intent) {
        return launchedComponent(intent).contains("ContactsIcon") || this.getClass().getSimpleName().equals("MainActivity");
    }

    private boolean fromPhoneIcon(Intent intent) {
        return launchedComponent(intent).contains("PhoneIcon") || startOnDialer();
    }

    /** A launch that asks us to dial: tel: links, "open the dialer", a default-dialer call. */
    private boolean isDialLaunch(Intent it) {
        if (it == null) return false;
        String a = it.getAction();
        Uri d = it.getData();
        boolean tel = d != null && "tel".equals(d.getScheme());
        if (Intent.ACTION_DIAL.equals(a)) return true;
        if (Intent.ACTION_VIEW.equals(a) && tel) return true;
        if (Intent.ACTION_CALL.equals(a)) return true;
        return false;
    }

    /** A launch that asks us for the address book, not the dialpad. */
    private boolean isContactsLaunch(Intent it) {
        if (it == null || !Intent.ACTION_VIEW.equals(it.getAction())) return false;
        Uri d = it.getData();
        return d != null && d.toString() != null && d.toString().contains("contacts");
    }

    /**
     * Which tab this launch should show. The icon it came from wins over the class default,
     * and a tel: link or a "dial this" request always lands on the keypad, not the contacts.
     */
    protected boolean startsOnDialerForThisLaunch() {
        return entryWantsDialer(getIntent());
    }

    /**
     * Which screen an entry wants. The class decides first: DialerActivity is the phone
     * entry and MainActivity is the contacts entry, so the answer no longer depends on the
     * launcher naming the alias in the intent, which ColorOS does not always do. The intent
     * only overrides it when it asks for something specific, like a tel: link.
     */
    private boolean entryWantsDialer(Intent it) {
        if (isDialLaunch(it)) return true;
        if (isContactsLaunch(it)) return false;
        String comp = launchedComponent(it);
        if (comp.contains("ContactsIcon")) return false;
        if (comp.contains("PhoneIcon")) return true;
        return startOnDialer();
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (isDialLaunch(intent)) setTab(true);
        Uri data = intent.getData();
        if (data != null && "tel".equals(data.getScheme())) {
            String n = data.getSchemeSpecificPart();
            if (n != null) {
                setTab(true);
                setDial(n);
            }
        }
    }

    /**
     * A home-screen shortcut can keep pointing at an old launcher alias after the icon
     * style changed, and that alias is disabled. ColourOS still launches it, but the entry
     * is fragile. Keep it enabled for good so the shortcut he already has keeps working.
     */
    private void healEntryAlias() {
        try {
            Intent it = getIntent();
            if (it == null) return;
            String comp = launchedComponent(it);
            if (comp.length() == 0) return;
            String cls = comp.substring(comp.lastIndexOf('.') + 1);
            boolean phone;
            if (cls.startsWith("PhoneIcon")) phone = true;
            else if (cls.startsWith("ContactsIcon")) phone = false;
            else return;
            String digits = cls.replaceAll("[^0-9]", "");
            if (digits.length() == 0) return;
            int idx = Integer.parseInt(digits) - 1;
            String[] aliases = phone ? IconSets.PHONE_ALIASES : IconSets.CONTACTS_ALIASES;
            if (idx < 0 || idx >= aliases.length) return;
            ComponentName cn = new ComponentName(getPackageName(), getPackageName() + aliases[idx]);
            int state = getPackageManager().getComponentEnabledSetting(cn);
            boolean on = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    || (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && aliasEnabledInManifest(cn));
            if (on) return;
            IconPickerActivity.keepAlias(this, phone, aliases[idx]);
            getPackageManager().setComponentEnabledSetting(cn,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            healedAlias = aliases[idx].substring(1);
        } catch (Throwable ignored) {
        }
    }

    private boolean aliasEnabledInManifest(ComponentName cn) {
        try {
            android.content.pm.ActivityInfo ai = getPackageManager().getActivityInfo(cn,
                    android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS);
            return ai != null && ai.enabled;
        } catch (Throwable t) {
            return true;
        }
    }

    private void setTab(boolean dialer) {
        dialerTab = dialer;
        setKeypadHidden(false);
        // The contacts header (title, count, the four round buttons) and the A-Z index belong
        // to the contacts list only. The keypad tab has its own title.
        View headerRow = findViewById(R.id.headerRow);
        if (headerRow != null) headerRow.setVisibility(dialer ? View.GONE : View.VISIBLE);
        View indexBar = findViewById(R.id.indexBar);
        if (indexBar != null) indexBar.setVisibility(dialer ? View.GONE : View.VISIBLE);
        dialerPanel.setVisibility(dialer ? View.VISIBLE : View.GONE);
        list.setVisibility(dialer ? View.GONE : View.VISIBLE);
        searchWrap.setVisibility(dialer ? View.GONE : View.VISIBLE);
        findViewById(R.id.hint).setVisibility(dialer ? View.GONE : View.VISIBLE);
        View selChip = findViewById(R.id.btnSelect);
        if (selChip != null) selChip.setVisibility(dialer || selecting ? View.GONE : View.VISIBLE);
        View fTitle = findViewById(R.id.frequentTitle);
        View fScroll = findViewById(R.id.frequentScroll);
        boolean showFrequent = !dialer && frequentCount > 0;
        if (fTitle != null) fTitle.setVisibility(showFrequent ? View.VISIBLE : View.GONE);
        if (fScroll != null) fScroll.setVisibility(showFrequent ? View.VISIBLE : View.GONE);
        empty.setVisibility(!dialer && all.isEmpty() ? View.VISIBLE : View.GONE);

        int on = col(R.color.accent);
        int off = col(R.color.text_dim);
        tabContactsLabel.setTextColor(dialer ? off : on);
        tabDialerLabel.setTextColor(dialer ? on : off);
        tabContactsIcon.setColorFilter(dialer ? off : on);
        tabDialerIcon.setColorFilter(dialer ? on : off);
        try {
            paintPhoneNav();
        } catch (Throwable ignored) {
        }
    }

    private int col(int id) {
        if (Build.VERSION.SDK_INT >= 23) return getResources().getColor(id, getTheme());
        return getResources().getColor(id);
    }

    private void buildKeypad() {
        keypad.removeAllViews();
        String[] digits = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
        String[] subs = {"", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", ""};
        for (int i = 0; i < digits.length; i++) {
            final String d = digits[i];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(null);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = Ui.dp(this, 74);
            lp.height = Ui.dp(this, 74);
            lp.setMargins(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            cell.setLayoutParams(lp);
            cell.setClickable(true);

            TextView t = new TextView(this);
            t.setText(d);
            t.setTextColor(Ui.text(this));
            t.setTextSize(26);
            t.setGravity(Gravity.CENTER);
            cell.addView(t);

            if (!subs[i].isEmpty()) {
                TextView s = new TextView(this);
                s.setText(subs[i]);
                s.setTextColor(Ui.dim(this));
                s.setTextSize(9);
                s.setLetterSpacing(0.18f);
                s.setGravity(Gravity.CENTER);
                cell.addView(s);
            }
            cell.setOnClickListener(v -> {
                deleteSelection();
                if (dial.length() < 20) {
                    int at = dialPos();
                    dial.insert(at, d);
                    dialCursor = at + 1 >= dial.length() ? -1 : at + 1;
                    renderDial();
                }
            });
            keypad.addView(cell);
        }
    }

    // ---------------- dialer: formatting, suggestions ----------------

    /**
     * The newest number in the call log, whatever the direction: the same entry that
     * sits on the first row of Recents. Entries with no dialable digits (a withheld or
     * private number) are skipped, because filling one would leave a dead field.
     */
    private String lastCallNumber() {
        Cursor c = null;
        try {
            c = getContentResolver().query(android.provider.CallLog.Calls.CONTENT_URI,
                    new String[]{android.provider.CallLog.Calls.NUMBER},
                    null, null, android.provider.CallLog.Calls.DATE + " DESC");
            if (c != null) {
                while (c.moveToNext()) {
                    String n = c.getString(0);
                    if (n == null) continue;
                    n = n.trim();
                    if (n.isEmpty()) continue;
                    boolean digit = false;
                    for (int i = 0; i < n.length(); i++) {
                        if (Character.isDigit(n.charAt(i))) {
                            digit = true;
                            break;
                        }
                    }
                    if (!digit) continue;
                    return n;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
        return "";
    }

    private void setDial(String raw) {
        dial.setLength(0);
        dialCursor = -1;
        dialSel2 = -1;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '0' && ch <= '9') dial.append(ch);
            else if (ch == '+' && dial.length() == 0) dial.append(ch);
        }
        renderDial();
    }

    private static String savedDial = "";

    private void renderDial() {
        String raw = dial.toString();
        savedDial = raw;
        if (raw.isEmpty()) dialCursor = -1;
        String shown = formatNumber(raw);
        int cur = dialCursor >= 0 && dialCursor < raw.length() ? dialCursor : raw.length();
        int at = shown.length();
        int seen = 0;
        if (cur < raw.length()) {
            for (int i = 0; i < shown.length(); i++) {
                if (seen == cur) { at = i; break; }
                if (shown.charAt(i) != ' ') seen++;
            }
        }
        DialField df = numberView instanceof DialField ? (DialField) numberView : null;
        if (df != null) df.internal = true;
        numberView.setText(shown);
        if (df != null) {
            try {
                df.setSelection(Math.min(at, df.getText().length()));
            } catch (Throwable ignored) {
            }
            df.internal = false;
        }
        updateSuggestions(raw);
    }

    /** Simple spacing so a long number is readable; not a full phone-number library. */
    static String formatNumber(String raw) {
        if (raw == null || raw.length() < 7) return raw == null ? "" : raw;
        boolean plus = raw.startsWith("+");
        String d = plus ? raw.substring(1) : raw;
        int cc = d.length() >= 12 ? 3 : 2;
        if (d.length() - cc < 6) cc = 0;
        StringBuilder out = new StringBuilder(plus ? "+" : "");
        if (cc > 0) {
            out.append(d, 0, cc);
            String rest = d.substring(cc);
            int i = 0;
            while (i < rest.length()) {
                int left = rest.length() - i;
                int take = left > 4 ? 3 : left;
                out.append(' ').append(rest, i, i + take);
                i += take;
            }
        } else {
            out.append(d);
        }
        return out.toString();
    }

    /** T9 digits for a name, Latin or Arabic letters, so typing 5 6 2 finds "سامي". */
    static String t9(String name) {
        if (name == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char ch = Character.toLowerCase(name.charAt(i));
            String d = null;
            if (ch >= 'a' && ch <= 'z') {
                String map = "22233344455566677778889999";
                d = String.valueOf(map.charAt(ch - 'a'));
            } else if (ch >= '0' && ch <= '9') {
                d = String.valueOf(ch);
            } else if (ch >= '\u0621' && ch <= '\u064A') {
                d = arabicKey(ch);
            }
            if (d != null) out.append(d);
        }
        return out.toString();
    }

    private static String arabicKey(char ch) {
        // ا ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي
        if (ch == 'ا' || ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ب' || ch == 'ت' || ch == 'ث') return "2";
        if (ch == 'ج' || ch == 'ح' || ch == 'خ') return "4";
        if (ch == 'د' || ch == 'ذ' || ch == 'ر' || ch == 'ز') return "3";
        if (ch == 'س' || ch == 'ش' || ch == 'ص' || ch == 'ض') return "7";
        if (ch == 'ط' || ch == 'ظ') return "8";
        if (ch == 'ع' || ch == 'غ' || ch == 'ف' || ch == 'ق') return "3";
        if (ch == 'ك' || ch == 'ل') return "5";
        if (ch == 'م' || ch == 'ن') return "6";
        if (ch == 'ه') return "5";
        if (ch == 'و') return "9";
        if (ch == 'ي' || ch == 'ى' || ch == 'ئ') return "9";
        return null;
    }

    private void updateSuggestions(final String digits) {
        if (keypadHidden && !digits.equals(lastSugDigits)) setKeypadHidden(false);
        lastSugDigits = digits;
        final long token = ++suggestToken;
        if (digits == null || digits.length() < 2) {
            showSuggestions(null);
            return;
        }
        new Thread(() -> {
            List<ContactItem> hits = new ArrayList<>();
            try {
                List<ContactItem> all0 = ContactsRepo.cached();
                if (all0 == null) {
                    all0 = ContactsRepo.load(MainActivity.this);
                }
                String needle = digits.replace("+", "");
                for (ContactItem ci : all0) {
                    if (hits.size() >= 8) break;
                    String num = ci.number == null ? "" : ci.number.replaceAll("[^0-9]", "");
                    boolean numHit = !num.isEmpty() && (num.contains(needle)
                            || num.endsWith(needle) || needle.endsWith(num));
                    String t = t9(ci.display());
                    boolean nameHit = t.startsWith(needle) || t.contains(needle);
                    if (numHit || nameHit) hits.add(ci);
                }
            } catch (Throwable ignored) {
            }
            final List<ContactItem> found = hits;
            runOnUiThread(() -> {
                if (token != suggestToken) return;
                showSuggestions(found);
            });
        }).start();
    }

    private static final android.util.LruCache<Long, Bitmap> ID_PHOTOS = new android.util.LruCache<>(60);

    /** Falls back to the contact's own photo by id, so a row never drops to a letter while the contact has one. */
    private Bitmap photoById(long id, int px) {
        if (id <= 0) return null;
        Bitmap hit = ID_PHOTOS.get(id);
        if (hit != null) return hit;
        try {
            android.net.Uri u = android.content.ContentUris.withAppendedId(
                    android.provider.ContactsContract.Contacts.CONTENT_URI, id);
            java.io.InputStream in = android.provider.ContactsContract.Contacts
                    .openContactPhotoInputStream(getContentResolver(), u, true);
            if (in == null) return null;
            Bitmap raw = android.graphics.BitmapFactory.decodeStream(in);
            in.close();
            if (raw == null) return null;
            Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(out);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
            int side = Math.min(raw.getWidth(), raw.getHeight());
            android.graphics.Rect src = new android.graphics.Rect((raw.getWidth() - side) / 2, (raw.getHeight() - side) / 2,
                    (raw.getWidth() + side) / 2, (raw.getHeight() + side) / 2);
            cv.drawCircle(px / 2f, px / 2f, px / 2f, p);
            p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
            cv.drawBitmap(raw, src, new android.graphics.Rect(0, 0, px, px), p);
            ID_PHOTOS.put(id, out);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private void showSuggestions(List<ContactItem> hits) {
        if (suggestBox == null || suggestScroll == null) return;
        suggestBox.removeAllViews();
        boolean any = hits != null && !hits.isEmpty();
        // A saved contact whose number matches what he typed turns the right-hand
        // circle into an edit button for that contact.
        numberMatch = null;
        String typed = dial.toString().replace("+", "");
        if (any && typed.length() >= 4) {
            ContactItem top = hits.get(0);
            String num = top.number == null ? "" : top.number.replaceAll("[^0-9]", "");
            if (top.id > 0 && !num.isEmpty() && num.contains(typed)) numberMatch = top;
        }
        ImageView smart = findViewById(R.id.btnAddContact);
        if (smart != null) {
            smart.setImageResource(numberMatch != null ? R.drawable.ic_edit : R.drawable.ic_person_add);
            smart.setColorFilter(numberMatch != null ? 0xFF7C5CFF : Ui.text(this));
        }
        suggestScroll.setVisibility(any ? View.VISIBLE : View.INVISIBLE);
        if (!any) return;
        for (final ContactItem ci : hits) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));

            ImageView av = new ImageView(this);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
            av.setLayoutParams(alp);
            Bitmap bmp = Photos.round(this, ci.number, ci.photoUri, Ui.dp(this, 44) * 2);
            if (bmp == null) bmp = photoById(ci.id, Ui.dp(this, 44) * 2);
            av.setImageBitmap(bmp != null ? bmp
                    : Ui.letterAvatar(ci.display(), ci.number, Ui.dp(this, 44) * 2));
            av.setOnClickListener(v -> open(ci));
            row.addView(av);

            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(Ui.dp(this, 12));
            text.setLayoutParams(tlp);

            TextView n = new TextView(this);
            String label = ci.display();
            n.setText(label == null || label.trim().isEmpty() ? ci.number : label);
            n.setTextColor(Ui.text(this));
            n.setTextSize(15);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setGravity(Gravity.LEFT);
            n.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            text.addView(n);

            TextView num = new TextView(this);
            num.setText(highlight(ci.number == null ? "" : ci.number, dial.toString().replace("+", "")));
            num.setTextColor(Ui.dim(this));
            num.setTextSize(12);
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
            num.setGravity(Gravity.LEFT);
            num.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            num.setSingleLine(true);
            text.addView(num);
            row.addView(text);

            ImageView callIc = new ImageView(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
            callIc.setLayoutParams(clp);
            callIc.setImageResource(R.drawable.ic_call);
            callIc.setColorFilter(0xFF22C55E);
            callIc.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
            row.addView(callIc);

            row.setOnClickListener(v -> {
                dial.setLength(0);
                renderDial();
                Chooser.call(MainActivity.this, ci.number);
            });
            suggestBox.addView(row);
        }
    }

    /** The digits he typed are drawn brighter inside the number. */
    private CharSequence highlight(String number, String typed) {
        if (number == null || number.isEmpty() || typed == null || typed.isEmpty()) return number;
        android.text.SpannableString sp = new android.text.SpannableString(number);
        String flat = number.replaceAll("[^0-9]", "");
        int at = flat.indexOf(typed);
        if (at < 0) return sp;
        // map the flat index back onto the displayed string
        int count = 0, start = -1, end = -1;
        for (int i = 0; i < number.length(); i++) {
            char ch = number.charAt(i);
            if (ch >= '0' && ch <= '9') {
                if (count == at && start < 0) start = i;
                if (count == at + typed.length() - 1) {
                    end = i + 1;
                    break;
                }
                count++;
            }
        }
        if (start >= 0 && end > start) {
            sp.setSpan(new android.text.style.ForegroundColorSpan(Ui.text(this)), start, end,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, end,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sp;
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.READ_CONTACTS);
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.CALL_PHONE);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 77);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        loadContacts();
    }

    private void loadContacts() {
        if (ContactsRepo.isFresh() && ContactsRepo.cached() != null) {
            // Same contacts as last time: keep the list exactly as it is. Rebuilding it on
            // every resume is what made moving between the screens feel stuck.
            if (lastFilterSig != null && shownFrom == ContactsRepo.cached()) return;
            // Instant path: same data, no provider round-trip, no list rebuild flicker.
            all.clear();
            all.addAll(ContactsRepo.cached());
            shownFrom = ContactsRepo.cached();
            filter(search.getText().toString());
            TextView cnt0 = findViewById(R.id.count);
            if (cnt0 != null) cnt0.setText(getString(R.string.contacts_count, all.size()));
            empty.setText(all.isEmpty() ? getString(R.string.no_contacts) : "");
            empty.setVisibility(!dialerTab && all.isEmpty() ? View.VISIBLE : View.GONE);
            return;
        }
        new Thread(() -> {
            final List<ContactItem> data = ContactsRepo.load(this);
            runOnUiThread(() -> {
                all.clear();
                all.addAll(data);
                shownFrom = data;
                filter(search.getText().toString());
                TextView cnt = findViewById(R.id.count);
                if (cnt != null) cnt.setText(getResources().getQuantityString(R.plurals.contacts_count, all.size(), all.size()));
                empty.setText(all.isEmpty() ? getString(R.string.no_contacts) : "");
                empty.setVisibility(!dialerTab && all.isEmpty() ? View.VISIBLE : View.GONE);
            });
        }).start();
    }

    // Where the contacts list was when the screen last left the front. It lives in the
    // process, so a screen that was destroyed in the background still reopens there.
    private boolean drewOnce = false;
    private static String savedQuery = "";
    private static int savedPos = -1;
    private static int savedTop = 0;

    private void filter(String q) {
        String query = q == null ? "" : q.trim().toLowerCase();
        String sig = query + "|" + all.size();
        if (sig.equals(lastFilterSig)) return;
        lastFilterSig = sig;
        List<ContactItem> out = new ArrayList<>();
        if (query.isEmpty()) {
            out.addAll(all);
        } else {
            for (ContactItem c : all) {
                String n = c.display() == null ? "" : c.display().toLowerCase();
                String num = c.number == null ? "" : c.number.replace(" ", "");
                if (n.contains(query) || num.contains(query)) out.add(c);
            }
        }
        // One row per person in the display: the same contact with the same number, or the
        // same name with the same number written differently. Nothing is merged or
        // deleted; the Merge tool still does the real work.
        out = ContactsRepo.collapse(out);
        adapter.setData(out);
        boolean firstDraw = !drewOnce && !out.isEmpty();
        if (firstDraw) drewOnce = true;
        if (firstDraw && savedPos >= 0 && query.equals(savedQuery.trim().toLowerCase()) && out.size() > savedPos && list != null) {
            final int pos = savedPos, top = savedTop;
            savedPos = -1;
            list.setSelectionFromTop(pos, top);
            list.post(() -> list.setSelectionFromTop(pos, top));
        }
        buildIndex(out);
        TextView cnt0 = findViewById(R.id.count);
        if (cnt0 != null) cnt0.setText(getResources().getQuantityString(R.plurals.contacts_count, out.size(), out.size()));
        if (empty != null) {
            if (!dialerTab && out.isEmpty()) {
                empty.setText(getString(R.string.no_contacts));
                empty.setVisibility(View.VISIBLE);
            } else {
                empty.setVisibility(View.GONE);
            }
        }
    }

    /** Alphabet strip beside the list, the way Google Contacts does it. */
    private void buildIndex(List<ContactItem> data) {
        LinearLayout bar = findViewById(R.id.indexBar);
        if (bar == null) return;
        bar.removeAllViews();
        final java.util.LinkedHashMap<String, Integer> at = new java.util.LinkedHashMap<>();
        for (int i = 0; i < data.size(); i++) {
            String key = indexKey(data.get(i).display());
            if (!at.containsKey(key)) at.put(key, i);
        }
        if (at.size() < 2 || dialerTab) {
            bar.setVisibility(View.GONE);
            hideIndexBubble();
            return;
        }
        bar.setVisibility(View.VISIBLE);
        // Draw the strip above the cards, otherwise the row backgrounds cross the letters.
        try {
            bar.bringToFront();
        } catch (Throwable ignored) {
        }

        final String[] keys = at.keySet().toArray(new String[0]);
        final int[] where = new int[keys.length];
        for (int i = 0; i < keys.length; i++) where[i] = at.get(keys[i]);

        for (String key : keys) {
            TextView t = new TextView(this);
            t.setText(key);
            t.setTextSize(10f);
            t.setTypeface(null, android.graphics.Typeface.BOLD);
            t.setTextColor(Ui.dim(this));
            t.setGravity(android.view.Gravity.CENTER);
            t.setIncludeFontPadding(false);
            // every letter takes an equal share of the strip, so the whole alphabet always fits
            bar.addView(t, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        // Touch and drag: the list follows the finger along the strip, the letter shows in a
        // bubble in the middle of the screen and ticks once per letter. A tap jumps too.
        bar.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                case android.view.MotionEvent.ACTION_MOVE: {
                    float h = Math.max(1, v.getHeight());
                    int idx = (int) (ev.getY() / h * keys.length);
                    if (idx < 0) idx = 0;
                    if (idx >= keys.length) idx = keys.length - 1;
                    if (idx != indexLast) {
                        indexLast = idx;
                        if (list != null) list.setSelection(where[idx]);
                        showIndexBubble(keys[idx]);
                        try {
                            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        } catch (Throwable ignored) {
                        }
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    indexLast = -1;
                    hideIndexBubble();
                    return true;
                default:
                    return false;
            }
        });
    }

    /** The big letter that floats while the finger is on the strip. */
    private void showIndexBubble(String key) {
        try {
            if (indexBubble == null) {
                int size = Ui.dp(this, 76);
                TextView b = new TextView(this);
                android.graphics.drawable.GradientDrawable g =
                        new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(Theme.accent(this));
                b.setBackground(g);
                b.setTextColor(Ui.onAccent(this));
                b.setTextSize(28);
                b.setTypeface(null, android.graphics.Typeface.BOLD);
                b.setGravity(android.view.Gravity.CENTER);
                b.setElevation(Ui.dp(this, 10));
                android.widget.FrameLayout.LayoutParams lp =
                        new android.widget.FrameLayout.LayoutParams(size, size);
                lp.gravity = android.view.Gravity.CENTER;
                addContentView(b, lp);
                indexBubble = b;
            }
            indexBubble.setText(key);
            indexBubble.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
        }
    }

    private void hideIndexBubble() {
        try {
            if (indexBubble != null) indexBubble.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
    }

    private String indexKey(String name) {
        if (name == null || name.trim().isEmpty()) return "#";
        char c = name.trim().charAt(0);
        if (c >= 'a' && c <= 'z') return String.valueOf((char) (c - 32));
        if (c >= 'A' && c <= 'Z') return String.valueOf(c);
        if (c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ') return "ا";
        if (c == 'ة') return "ه";
        if (c == 'ى') return "ي";
        if (c >= 0x0621 && c <= 0x064A) return String.valueOf(c);
        return "#";
    }

    @Override
    public void call(ContactItem item) {
        Chooser.call(this, item.number);
    }

    @Override
    public void message(ContactItem item) {
        Chooser.message(this, item.number);
    }

    @Override
    public void open(ContactItem item) {
        try {
            Intent i = new Intent(this, ContactDetailActivity.class);
            i.putExtra("contactId", item.id);
            i.putExtra("number", item.number);
            startActivity(i);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Throwable t) {
            android.util.Log.e("Jahati", "open detail failed", t);
            Toast.makeText(this, T.of("ما قدرت أفتح صفحة الجهة"), Toast.LENGTH_SHORT).show();
            final String[] opts = {T.of("اتصال"), T.of("رسالة")};
            new AlertDialog.Builder(this)
                    .setTitle(item.display())
                    .setItems(opts, (d, which) -> {
                        if (which == 0) placeCall(item.number);
                        else openSms(item.number);
                    })
                    .show();
        }
    }

    private void placeCall(String number) {
        if (number == null || number.trim().isEmpty()) return;
        Sims.call(this, number.trim(), null);
    }


    private void setupPhoneNav() {
        View nav = findViewById(R.id.phoneNav);
        if (nav == null) {
            Toast.makeText(this, T.of("شريط التنقل مش موجود في الشاشة"), Toast.LENGTH_LONG).show();
            return;
        }
        nav.setVisibility(View.VISIBLE);
        try {
            View favAdd = findViewById(R.id.btnFavAdd);
            if (favAdd != null) favAdd.setVisibility(View.GONE);
            View calls = findViewById(R.id.navCalls);
            if (calls != null) calls.setOnClickListener(v -> go(CallsActivity.class));
            View contacts = findViewById(R.id.navContacts);
            if (contacts != null) contacts.setOnClickListener(v -> setTab(false));
            View keypad = findViewById(R.id.navKeypad);
            if (keypad != null) keypad.setOnClickListener(v -> setTab(true));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("التنقل: ") + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
        paintPhoneNav();
    }

    /** Opens another screen of the app in this same task, never a silent no-op. */
    private void go(Class<?> target) {
        try {
            Intent i = new Intent(this, target);
            // Reuse the screen that is already open instead of rebuilding it: rebuilding
            // the recents list from the call log on every tab tap is what made it lag.
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("مش قادر أفتح الشاشة: ") + t.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
    }

    private void paintPhoneNav() {
        int sel = dialerTab ? Theme.NAV_KEYPAD : Theme.NAV_CONTACTS;
        Theme.paintNav(this, sel);
    }

    // ---------- most-called contacts ----------

    private int frequentCount;
    private long frequentAt = 0;
    private String lastFilterSig = null;
    private List<ContactItem> shownFrom = null;

    /** Builds the number-to-photo index off the main thread, then repaints the strip. */
    private void loadPhotoIndex() {
        if (Photos.isLoaded()) return;
        new Thread(() -> {
            Photos.load(this);
            runOnUiThread(() -> {
                try {
                    loadFrequent();
                    filter(search.getText().toString());
                } catch (Throwable ignored) {
                }
            });
        }).start();
    }

    private void loadFrequent() {
        final LinearLayout row = findViewById(R.id.frequentRow);
        final View title = findViewById(R.id.frequentTitle);
        final View scroll = findViewById(R.id.frequentScroll);
        if (row == null) return;
        row.removeAllViews();
        frequentCount = 0;
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            if (title != null) title.setVisibility(View.GONE);
            if (scroll != null) scroll.setVisibility(View.GONE);
            return;
        }
        if (System.currentTimeMillis() - frequentAt < 6000 && frequentCount > 0) {
            boolean showNow = !dialerTab;
            if (title != null) title.setVisibility(showNow ? View.VISIBLE : View.GONE);
            if (scroll != null) scroll.setVisibility(showNow ? View.VISIBLE : View.GONE);
            return;
        }
        frequentAt = System.currentTimeMillis();
        final java.util.LinkedHashMap<String, int[]> counts = new java.util.LinkedHashMap<>();
        final java.util.LinkedHashMap<String, String> names = new java.util.LinkedHashMap<>();
        final java.util.LinkedHashMap<String, String> photos = new java.util.LinkedHashMap<>();
        final java.util.LinkedHashMap<String, String> rawNumbers = new java.util.LinkedHashMap<>();
        new Thread(() -> {
        Cursor c = null;
        try {
            long since = System.currentTimeMillis() - 120L * 24L * 60L * 60L * 1000L;
            c = getContentResolver().query(android.provider.CallLog.Calls.CONTENT_URI,
                    new String[]{
                            android.provider.CallLog.Calls.NUMBER,
                            android.provider.CallLog.Calls.CACHED_NAME,
                            android.provider.CallLog.Calls.CACHED_PHOTO_URI
                    },
                    android.provider.CallLog.Calls.DATE + ">?",
                    new String[]{String.valueOf(since)},
                    android.provider.CallLog.Calls.DATE + " DESC");
            int scanned = 0;
            if (c != null) {
                while (c.moveToNext() && scanned < 600) {
                    scanned++;
                    String num = c.getString(0);
                    String key = Duplicates.last9(num);
                    if (key.length() < 7) continue;
                    int[] box = counts.get(key);
                    if (box == null) {
                        box = new int[]{0};
                        counts.put(key, box);
                        rawNumbers.put(key, num);
                        names.put(key, c.getString(1));
                        photos.put(key, c.getString(2));
                    }
                    box[0]++;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }

        List<String> keys = new ArrayList<>(counts.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return counts.get(b)[0] - counts.get(a)[0];
            }
        });
        runOnUiThread(() -> {
            try {
                row.removeAllViews();
                int shown = 0;
                for (final String key : keys) {
                    if (shown >= 8) break;
                    final String num = rawNumbers.get(key);
                    final String name = names.get(key);
                    String photo = photos.get(key);
                    int count = counts.get(key)[0];
                    if (count < 2) break;
                    row.addView(frequentCell(name, num, photo, count));
                    shown++;
                }
                frequentCount = shown;
                boolean show = shown > 0 && !dialerTab;
                if (title != null) title.setVisibility(show ? View.VISIBLE : View.GONE);
                if (scroll != null) scroll.setVisibility(show ? View.VISIBLE : View.GONE);
            } catch (Throwable ignored) {
            }
        });
        }).start();
    }

    private View frequentCell(String name, final String num, String photo, int count) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 76), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Ui.dp(this, 6));
        cell.setLayoutParams(lp);
        cell.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));

        ImageView av = new ImageView(this);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 58), Ui.dp(this, 58));
        av.setLayoutParams(alp);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        String label0 = (name != null && !name.trim().isEmpty()) ? name : Photos.nameFor(num);
        if (label0 == null || label0.trim().isEmpty()) label0 = num;
        Bitmap bmp = Photos.round(this, num, photo, Ui.dp(this, 58) * 2);
        if (bmp == null) {
            try {
                bmp = Ui.letterAvatar(label0, num, Ui.dp(this, 58) * 2);
            } catch (Throwable ignored) {
            }
        }
        av.setImageBitmap(bmp);
        cell.addView(av);

        TextView t1 = new TextView(this);
        String label = label0;
        boolean numOnly = label != null && label.equals(num);
        t1.setText(label);
        t1.setTextDirection(numOnly ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_LOCALE);
        t1.setTextColor(Ui.text(this));
        t1.setTextSize(11);
        t1.setSingleLine(true);
        t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t1.setGravity(android.view.Gravity.CENTER);
        t1.setMaxWidth(Ui.dp(this, 74));
        cell.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(getResources().getQuantityString(R.plurals.calls_count, count, count));
        t2.setTextColor(Ui.dim(this));
        t2.setTextSize(10);
        t2.setGravity(android.view.Gravity.CENTER);
        cell.addView(t2);

        cell.setOnClickListener(v -> placeCall(num));
        return cell;
    }

    private void addContact() {
        try {
            Intent i = new Intent(this, EditContactActivity.class);
            i.putExtra("contactId", -1L);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما قدرت أفتح شاشة جهة جديدة"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openSms(String number) {
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number.trim()))));
        } catch (Throwable t) {
            Toast.makeText(this, T.of("ما في تطبيق رسائل"), Toast.LENGTH_SHORT).show();
        }
    }
}
