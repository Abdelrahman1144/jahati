package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class SetupActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private TextView roleStatus;
    private TextView notifStatus;
    private TextView permStatus;
    private Button btnRole;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_setup);
        roleStatus = findViewById(R.id.roleStatus);
        notifStatus = findViewById(R.id.notifStatus);
        permStatus = findViewById(R.id.permStatus);
        btnRole = findViewById(R.id.btnRole);

        btnRole.setOnClickListener(v -> requestDialerRole());
        findViewById(R.id.btnSim).setOnClickListener(v -> Sims.showDefaultDialog(this, this::refresh));
        android.widget.Switch rememberSim = findViewById(R.id.switchRemember);
        rememberSim.setChecked(Sims.remember(this));
        rememberSim.setOnCheckedChangeListener((btn, on) -> Sims.setRemember(this, on));
        findViewById(R.id.btnNotif).setOnClickListener(v -> openNotifSettings());
        findViewById(R.id.btnIcon).setOnClickListener(v -> {
            try {
                startActivity(new Intent(this, IconPickerActivity.class));
            } catch (Throwable t) {
                Toast.makeText(this, T.of("ما قدرت أفتح الإعداد"), Toast.LENGTH_SHORT).show();
            }
        });
        buildDisplayCard();
        addVersionLine();
        findViewById(R.id.btnPerms).setOnClickListener(v -> {
            List<String> need = new ArrayList<>();
            need.add(Manifest.permission.READ_CONTACTS);
            need.add(Manifest.permission.WRITE_CONTACTS);
            need.add(Manifest.permission.CALL_PHONE);
            need.add(Manifest.permission.READ_PHONE_NUMBERS);
            need.add(Manifest.permission.READ_PHONE_STATE);
            if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(need.toArray(new String[0]), 55);
        });
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        // Back from the system's overlay switch: the row must show the new state.
        refreshDisplayCard();
    }

    private boolean isDefaultDialer() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = getSystemService(RoleManager.class);
            return rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER);
        }
        String def = Settings.Secure.getString(getContentResolver(), "dialer_default_application");
        return getPackageName().equals(def);
    }

    private void refresh() {
        boolean def = isDefaultDialer();
        roleStatus.setText(def ? R.string.setup_role_on : R.string.setup_role_off);
        roleStatus.setTextColor(def ? 0xFF2ECC71 : Ui.dim(this));
        btnRole.setEnabled(!def);
        btnRole.setText(def ? T.of("مفعّل") : getString(R.string.setup_set_role));

        View simCard = findViewById(R.id.simCard);
        java.util.List<Sims.Sim> activeSims = Sims.list(this);
        boolean dual = activeSims.size() >= 2;
        if (simCard != null) simCard.setVisibility(dual ? View.VISIBLE : View.GONE);
        TextView simStatus = findViewById(R.id.simStatus);
        if (simStatus != null && dual) simStatus.setText(Sims.statusLabel(this));


        boolean notif = true;
        if (Build.VERSION.SDK_INT >= 33) {
            notif = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        notifStatus.setText(notif ? T.of("الإشعارات مفعّلة ✓") : getString(R.string.setup_notif_off));
        notifStatus.setTextColor(notif ? 0xFF2ECC71 : Ui.dim(this));

        StringBuilder sb = new StringBuilder();
        sb.append(checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                ? T.of("جهات الاتصال ✓") : T.of("جهات الاتصال ✗"));
        sb.append("   ");
        sb.append(checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                ? T.of("الاتصال ✓") : T.of("الاتصال ✗"));
        sb.append("   ");
        sb.append(checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
                ? T.of("الرسائل ✓") : T.of("الرسائل ✗"));
        permStatus.setText(sb.toString());
    }

    private void requestDialerRole() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = getSystemService(RoleManager.class);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), 11);
                    return;
                }
            }
            Intent i = new Intent("android.telecom.action.CHANGE_DEFAULT_DIALER");
            i.putExtra("android.telecom.extra.CHANGE_DEFAULT_DIALER_PACKAGE_NAME", getPackageName());
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    private void openNotifSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        refresh();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        refresh();
    }

    private android.view.ViewGroup pageGroup() {
        try {
            android.view.ViewGroup root = (android.view.ViewGroup)
                    ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
            return (android.view.ViewGroup) root.getChildAt(0);
        } catch (Throwable t) {
            return null;
        }
    }

    private android.widget.LinearLayout cardBox() {
        android.widget.LinearLayout card = new android.widget.LinearLayout(this);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        int p = Ui.dp(this, 16);
        card.setPadding(p, p, p, Ui.dp(this, 6));
        android.widget.LinearLayout.LayoutParams lp =
                new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 14);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView sectionTitle(android.widget.LinearLayout card, String text, int icon) {
        TextView head = new TextView(this);
        head.setText(text);
        head.setTextSize(17);
        head.setTextColor(getColor(R.color.text));
        head.setPadding(0, 0, 0, Ui.dp(this, 6));
        try {
            head.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
            head.setCompoundDrawablePadding(Ui.dp(this, 10));
            if (head.getCompoundDrawablesRelative()[0] != null) {
                head.getCompoundDrawablesRelative()[0].setTint(Theme.accent(this));
            }
        } catch (Throwable ignored) {
        }
        card.addView(head);
        return head;
    }

    /**
     * The card at the top of the display options. It is drawn from the settings every time,
     * so the answer area, the accent colour and the line under the name all follow the taps.
     */
    private void addPreview(android.widget.LinearLayout card) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 10));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Ui.circle(this));
        bg.setCornerRadius(Ui.dp(this, 18));
        box.setBackground(bg);
        android.widget.LinearLayout.LayoutParams lp =
                new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 14);
        box.setLayoutParams(lp);

        android.widget.LinearLayout top = new android.widget.LinearLayout(this);
        top.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView avatar = new TextView(this);
        avatar.setText(T.of("س"));
        avatar.setTextColor(Ui.onAccent(this));
        avatar.setTextSize(18);
        avatar.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(Theme.accent(this));
        avatar.setBackground(circle);
        avatar.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                Ui.dp(this, 46), Ui.dp(this, 46)));
        top.addView(avatar);

        android.widget.LinearLayout texts = new android.widget.LinearLayout(this);
        texts.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams tp =
                new android.widget.LinearLayout.LayoutParams(0,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.setMarginStart(Ui.dp(this, 12));
        texts.setLayoutParams(tp);

        TextView nm = new TextView(this);
        nm.setText(T.of("سامي الخطيب"));
        nm.setTextColor(getColor(R.color.text));
        nm.setTextSize(16);
        nm.setTypeface(null, android.graphics.Typeface.BOLD);
        texts.addView(nm);

        TextView sub = new TextView(this);
        boolean full = Prefs.MODE_FULL.equals(Prefs.incomingMode(this));
        String styleName = StylePicker.labels(StylePicker.KIND_BUTTONS)[Prefs.answerStyle(this)];
        sub.setText(T.of("معاينة") + " · " + (full ? T.of("شاشة كاملة") : T.of("بانر"))
                + " · " + styleName);
        sub.setTextColor(getColor(R.color.text_dim));
        sub.setTextSize(12);
        texts.addView(sub);
        top.addView(texts);
        box.addView(top);

        box.addView(answerArea());
        card.addView(box);
    }

    /** The answer part of the incoming screen, drawn the way the chosen style draws it. */
    private View answerArea() {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        android.widget.LinearLayout.LayoutParams rlp =
                new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56));
        row.setLayoutParams(rlp);

        int accent = Theme.accent(this);
        int red = getColor(R.color.red);
        int style = Prefs.answerStyle(this);

        java.util.function.BiFunction<Integer, Integer, View> dot = (size, color) -> {
            View v = new View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(color);
            v.setBackground(g);
            android.widget.LinearLayout.LayoutParams p =
                    new android.widget.LinearLayout.LayoutParams(Ui.dp(this, size), Ui.dp(this, size));
            p.setMarginStart(Ui.dp(this, 8));
            p.setMarginEnd(Ui.dp(this, 8));
            v.setLayoutParams(p);
            return v;
        };

        if (style == 0) {
            row.addView(dot.apply(40, red));
            row.addView(dot.apply(40, accent));
        } else if (style == 1) {
            android.widget.LinearLayout bar = new android.widget.LinearLayout(this);
            bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(Ui.circle(this));
            g.setCornerRadius(Ui.dp(this, 22));
            bar.setBackground(g);
            bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            android.widget.LinearLayout.LayoutParams bp =
                    new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 230), Ui.dp(this, 44));
            bar.setLayoutParams(bp);
            bar.addView(dot.apply(36, accent));
            TextView hint = new TextView(this);
            hint.setText(T.of("اسحب للرد"));
            hint.setTextColor(getColor(R.color.text_dim));
            hint.setTextSize(12);
            hint.setPadding(Ui.dp(this, 12), 0, 0, 0);
            bar.addView(hint);
            row.addView(bar);
        } else if (style == 2 || style == 5) {
            for (int i = 0; i < 2; i++) {
                TextView pill = new TextView(this);
                pill.setText(i == 0 ? T.of("رد") : T.of("رفض"));
                pill.setTextSize(13);
                pill.setGravity(android.view.Gravity.CENTER);
                pill.setTextColor(0xFFFFFFFF);
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setColor(i == 0 ? accent : red);
                g.setCornerRadius(Ui.dp(this, 20));
                pill.setBackground(g);
                android.widget.LinearLayout.LayoutParams p =
                        new android.widget.LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f);
                p.setMarginStart(Ui.dp(this, 6));
                p.setMarginEnd(Ui.dp(this, 6));
                pill.setLayoutParams(p);
                row.addView(pill);
            }
        } else if (style == 3) {
            row.addView(dot.apply(40, red));
            View line = new View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(Ui.circle(this));
            g.setCornerRadius(Ui.dp(this, 3));
            line.setBackground(g);
            android.widget.LinearLayout.LayoutParams lp2 =
                    new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 70), Ui.dp(this, 6));
            lp2.setMarginStart(Ui.dp(this, 12));
            lp2.setMarginEnd(Ui.dp(this, 12));
            line.setLayoutParams(lp2);
            row.addView(line);
            row.addView(dot.apply(40, accent));
        } else {
            row.addView(dot.apply(56, red));
            row.addView(dot.apply(56, accent));
        }
        return row;
    }

    private View switchRow(String title, String desc, boolean checked,
                           android.widget.CompoundButton.OnCheckedChangeListener listener) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));

        android.widget.LinearLayout line = new android.widget.LinearLayout(this);
        line.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.text));
        t.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(t);

        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(checked);
        sw.setButtonDrawable(null);
        sw.setThumbResource(R.drawable.sw_thumb);
        sw.setTrackResource(R.drawable.sw_track);
        sw.setBackground(null);
        sw.setOnCheckedChangeListener(listener);
        line.addView(sw);
        box.addView(line);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(getColor(R.color.text_dim));
        d.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        box.addView(d);
        return box;
    }

    private View chevronRow(String title, String value, String desc, Runnable tap) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));

        android.widget.LinearLayout line = new android.widget.LinearLayout(this);
        line.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.text));
        t.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(t);
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(14);
        v.setTextColor(getColor(R.color.text_dim));
        line.addView(v);
        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setRotation(180);
        chev.setColorFilter(getColor(R.color.text_dim));
        android.widget.LinearLayout.LayoutParams cp =
                new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
        cp.setMarginStart(Ui.dp(this, 6));
        chev.setLayoutParams(cp);
        line.addView(chev);
        box.addView(line);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(getColor(R.color.text_dim));
        d.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        box.addView(d);

        box.setOnClickListener(x -> tap.run());
        return box;
    }

    private android.widget.LinearLayout languageRow() {
        android.widget.LinearLayout box = cardBox();
        box.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 2));
        TextView t = new TextView(this);
        t.setText(T.of("اللغة / Language"));
        t.setTextColor(Ui.text(this));
        t.setTextSize(15);
        box.addView(t);
        TextView d0 = new TextView(this);
        d0.setText(T.of("زي الموبايل يعني يتبع لغة الجهاز"));
        d0.setTextSize(12);
        d0.setTextColor(Ui.dim(this));
        box.addView(d0);

        final String[] values = {Prefs.LANG_SYSTEM, Prefs.LANG_AR, Prefs.LANG_EN};
        final String[] names = {T.of(T.of("زي الموبايل")), T.of("العربية"), "English"};
        String cur = Prefs.lang(this);
        android.widget.LinearLayout seg = new android.widget.LinearLayout(this);
        seg.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        seg.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        for (int i = 0; i < values.length; i++) {
            final String v = values[i];
            TextView b = new TextView(this);
            b.setText(names[i]);
            b.setTextSize(13);
            b.setGravity(android.view.Gravity.CENTER);
            boolean on = cur.equals(v);
            b.setTextColor(on ? Ui.onAccent(this) : Ui.text(this));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(on ? Theme.accent(this) : Ui.circle(this));
            g.setCornerRadius(Ui.dp(this, 16));
            b.setBackground(g);
            b.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            android.widget.LinearLayout.LayoutParams lp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Ui.dp(this, 6));
            b.setLayoutParams(lp);
            b.setOnClickListener(x -> {
                Prefs.setLang(this, v);
                recreate();
            });
            seg.addView(b);
        }
        box.addView(seg);
        return box;
    }

    private android.widget.LinearLayout themeRow() {
        android.widget.LinearLayout box = cardBox();
        TextView t = new TextView(this);
        t.setText(T.of("الثيم"));
        t.setTextColor(Ui.text(this));
        t.setTextSize(15);
        box.addView(t);
        TextView d0 = new TextView(this);
        d0.setText(T.of("أبيض أو أسود — بيتغير على طول"));
        d0.setTextSize(12);
        d0.setTextColor(Ui.dim(this));
        box.addView(d0);

        final String[] values = {Prefs.THEME_LIGHT, Prefs.THEME_DARK, Prefs.THEME_SYSTEM};
        final String[] names = {T.of(T.of("أبيض")), T.of(T.of("أسود")), T.of(T.of("زي الموبايل"))};
        String cur = Prefs.theme(this);
        android.widget.LinearLayout seg = new android.widget.LinearLayout(this);
        seg.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        seg.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        for (int i = 0; i < values.length; i++) {
            final String v = values[i];
            TextView b = new TextView(this);
            b.setText(names[i]);
            b.setTextSize(13);
            b.setGravity(android.view.Gravity.CENTER);
            boolean on = cur.equals(v);
            b.setTextColor(on ? Ui.onAccent(this) : Ui.text(this));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(on ? Theme.accent(this) : Ui.circle(this));
            g.setCornerRadius(Ui.dp(this, 16));
            b.setBackground(g);
            b.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            android.widget.LinearLayout.LayoutParams lp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Ui.dp(this, 6));
            b.setLayoutParams(lp);
            b.setOnClickListener(x -> {
                Prefs.setTheme(this, v);
                recreate();
            });
            seg.addView(b);
        }
        box.addView(seg);
        return box;
    }

    private View fontRow() {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));
        TextView t = new TextView(this);
        t.setText(T.of("حجم الخط"));
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.text));
        box.addView(t);

        final float[] sizes = {0.9f, 1.0f, 1.15f, 1.3f};
        final String[] names = {T.of(T.of("صغير")), T.of(T.of("متوسط")), T.of(T.of("كبير")), T.of(T.of("أكبر"))};
        android.widget.LinearLayout seg = new android.widget.LinearLayout(this);
        seg.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        seg.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        float cur = Theme.fontScale(this);
        for (int i = 0; i < sizes.length; i++) {
            final float v = sizes[i];
            TextView b = new TextView(this);
            b.setText(names[i]);
            b.setTextSize(13);
            b.setGravity(android.view.Gravity.CENTER);
            boolean on = Math.abs(cur - v) < 0.02f;
            b.setTextColor(on ? Ui.onAccent(this) : getColor(R.color.text));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(on ? Theme.accent(this) : Ui.circle(this));
            g.setCornerRadius(Ui.dp(this, 16));
            b.setBackground(g);
            b.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            android.widget.LinearLayout.LayoutParams lp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(Ui.dp(this, 6));
            b.setLayoutParams(lp);
            b.setOnClickListener(x -> {
                Theme.setFontScale(this, v);
                recreate();
            });
            seg.addView(b);
        }
        box.addView(seg);
        TextView d = new TextView(this);
        d.setText(T.of("بيغيّر حجم كل الكلام في التطبيق"));
        d.setTextSize(12);
        d.setTextColor(getColor(R.color.text_dim));
        d.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        box.addView(d);
        return box;
    }

    private View accentRow() {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));
        TextView t = new TextView(this);
        t.setText(T.of("لون التطبيق"));
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.text));
        box.addView(t);

        android.widget.LinearLayout dots = new android.widget.LinearLayout(this);
        dots.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        dots.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        int cur = 0;
        try {
            cur = getSharedPreferences("jahati_display", MODE_PRIVATE).getInt("accent", 0);
        } catch (Throwable ignored) {
        }
        for (int i = 0; i < Theme.ACCENTS.length; i++) {
            final int idx = i;
            TextView dot = new TextView(this);
            dot.setText("");
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(Theme.ACCENTS[i]);
            if (i == cur) {
                g.setStroke(Ui.dp(this, 3), 0xFFFFFFFF);
            }
            dot.setBackground(g);
            android.widget.LinearLayout.LayoutParams lp =
                    new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32));
            lp.setMarginEnd(Ui.dp(this, 8));
            dot.setLayoutParams(lp);
            dot.setOnClickListener(x -> {
                Theme.setAccent(this, idx);
                recreate();
            });
            dots.addView(dot);
        }
        box.addView(dots);
        TextView d = new TextView(this);
        d.setText(T.of("بيتغير لونه زرار الرد والاتصال والأيقونات"));
        d.setTextSize(12);
        d.setTextColor(getColor(R.color.text_dim));
        d.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 14));
        box.addView(d);
        return box;
    }

    private android.widget.LinearLayout displayCard;

    private void buildDisplayCard() {
        try {
            android.view.ViewGroup page = pageGroup();
            if (page == null) return;
            displayCard = cardBox();
            fillDisplayCard(displayCard);
            page.addView(displayCard);
        } catch (Throwable ignored) {
        }
    }

    /** Redraws the display card where it stands, so the page does not jump to the top. */
    private void refreshDisplayCard() {
        try {
            if (displayCard == null) {
                buildDisplayCard();
                return;
            }
            displayCard.removeAllViews();
            fillDisplayCard(displayCard);
        } catch (Throwable ignored) {
        }
    }

    private void fillDisplayCard(android.widget.LinearLayout card) {
        sectionTitle(card, T.of("خيارات العرض"), R.drawable.ic_gear);
        addPreview(card);

        card.addView(languageRow());
        card.addView(themeRow());
        card.addView(fontRow());
        card.addView(accentRow());
        card.addView(pickerSection(T.of("المكالمات الواردة"),
                T.of("بتظهر إزاي والمكالمة جاية وأنت بتستخدم الموبايل"),
                StylePicker.KIND_INCOMING,
                Prefs.MODE_FULL.equals(Prefs.incomingMode(this)) ? 0 : 1,
                idx -> {
                    Prefs.setIncomingMode(this,
                            idx == 0 ? Prefs.MODE_FULL : Prefs.MODE_BANNER);
                    refreshDisplayCard();
                    if (idx == 1 && !CallOverlay.canShow(this)) askOverlayPermission();
                }));
        card.addView(overlayRow());
        card.addView(callBgSection());
        card.addView(pickerSection(T.of("اسحب للرد"),
                T.of("شريط السحب بدل زر الرد"),
                StylePicker.KIND_SLIDE,
                Prefs.SLIDE_LOCKED.equals(Prefs.slideMode(this)) ? 1 : 0,
                idx -> {
                    Prefs.setSlideMode(this,
                            idx == 0 ? Prefs.SLIDE_ALWAYS : Prefs.SLIDE_LOCKED);
                    refreshDisplayCard();
                }));
        // While the slide bar is the answer method, the shape of the buttons below does
        // nothing, and saying so is better than leaving a setting that looks dead.
        String buttonsDesc = Prefs.SLIDE_LOCKED.equals(Prefs.slideMode(this))
                ? T.of("شكل الرد والرفض على شاشة المكالمة الواردة لما الشريط مش ظاهر")
                : T.of("الشريط هو اللي شغال دلوقتي. اختار (لما يكون مقفول) فوق، وبعدين الأزرار دي هتظهر.");
        card.addView(pickerSection(T.of("شكل أزرار الرد"),
                buttonsDesc,
                StylePicker.KIND_BUTTONS,
                Prefs.answerStyle(this),
                idx -> {
                    Prefs.setAnswerStyle(this, idx);
                    refreshDisplayCard();
                }));
        card.addView(switchRow(T.of("الأرقام المش محفوظة تظهر كسبام"),
                T.of("رقم مش محفوظ مش معناه سبام (دكاترة، دليفري). فيه زرار «مش سبام» على الشاشة."),
                Prefs.spamUnsaved(this),
                (btn, on) -> Prefs.setSpamUnsaved(this, on)));

    }

    /**
     * Backgrounds for a call from a number nobody saved. The contact's own photo still wins
     * whenever there is one; this is only what shows when there is no photo at all.
     */
    private View callBgSection() {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 6));

        TextView title = new TextView(this);
        title.setText(T.of("خلفية الأرقام المش محفوظة"));
        title.setTextSize(16);
        title.setTextColor(getColor(R.color.text));
        box.addView(title);

        TextView desc = new TextView(this);
        desc.setText(T.of("الخلفية اللي بتظهر في شاشة المكالمة والرقم مش محفوظ. "
                + "أول ما تحفظ الرقم، صورة الجهة بتحل محلها."));
        desc.setTextSize(12);
        desc.setTextColor(getColor(R.color.text_dim));
        desc.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        box.addView(desc);

        box.addView(BgPicker.row(this, Prefs.callBg(this), idx -> {
            Prefs.setCallBg(this, idx);
            refreshDisplayCard();
        }));

        TextView hint = new TextView(this);
        hint.setText(T.of("الكارت اللي حواليه إطار أخضر هو اللي شغال دلوقتي"));
        hint.setTextSize(11);
        hint.setTextColor(getColor(R.color.text_dim));
        hint.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 14));
        box.addView(hint);
        return box;
    }

    private View overlayRow() {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));

        android.widget.LinearLayout line = new android.widget.LinearLayout(this);
        line.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView t = new TextView(this);
        t.setText(T.of("البيل فوق أي تطبيق"));
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.text));
        t.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(t);

        final boolean ok = CallOverlay.canShow(this);
        TextView btn = new TextView(this);
        btn.setText(ok ? T.of("مفعّل") : T.of("اسمح"));
        btn.setTextSize(14);
        btn.setTextColor(ok ? getColor(R.color.text_dim) : getColor(R.color.text));
        btn.setBackgroundResource(ok ? 0 : R.drawable.bg_pill);
        btn.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        if (!ok) {
            btn.setOnClickListener(v -> askOverlayPermission());
        }
        line.addView(btn);
        box.addView(line);

        TextView d = new TextView(this);
        d.setText(T.of("من غير الإذن ده الأندرويد بيرسم البيل جوه كارت رمادي فيه اسم التطبيق. "
                + "لما تسمح، البيل الأسود بيظهر لوحده فوق أي تطبيق، زي شاشة القفل."));
        d.setTextSize(12);
        d.setTextColor(getColor(R.color.text_dim));
        d.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        box.addView(d);
        return box;
    }

    /** Explains the permission once and opens the system switch for it. */
    private void askOverlayPermission() {
        try {
            new android.app.AlertDialog.Builder(this)
                    .setTitle(T.of("البيل فوق أي تطبيق"))
                    .setMessage(T.of("عشان البيل يظهر لوحده من غير الكارت الرمادي، الأندرويد محتاج إذن "
                            + "«العرض فوق التطبيقات التانية». الإذن ده بيلزم البيل بس، وبيتاخد مرة واحدة."))
                    .setPositiveButton(T.of("افتح الإعدادات"), (dlg, w) -> openOverlaySettings())
                    .setNegativeButton(T.of("مش دلوقتي"), null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (Throwable ignored) {
            }
        }
    }

    private void pickIncomingMode() {
        final String[] labels = {T.of("شاشة كاملة"), T.of("بانر")};
        final String[] values = {Prefs.MODE_FULL, Prefs.MODE_BANNER};
        int current = Prefs.MODE_FULL.equals(Prefs.incomingMode(this)) ? 0 : 1;
        new android.app.AlertDialog.Builder(this)
                .setTitle(T.of("المكالمات الواردة (والموبايل مفتوح)"))
                .setSingleChoiceItems(labels, current, (dlg, which) -> {
                    Prefs.setIncomingMode(this, values[which]);
                    dlg.dismiss();
                    recreate();
                })
                .show();
    }

    private void pickSlideMode() {
        final String[] labels = {T.of("دايمًا"), T.of("لما يكون مقفول بس")};
        final String[] values = {Prefs.SLIDE_ALWAYS, Prefs.SLIDE_LOCKED};
        int current = Prefs.SLIDE_LOCKED.equals(Prefs.slideMode(this)) ? 1 : 0;
        new android.app.AlertDialog.Builder(this)
                .setTitle(T.of("اسحب للرد"))
                .setSingleChoiceItems(labels, current, (dlg, which) -> {
                    Prefs.setSlideMode(this, values[which]);
                    dlg.dismiss();
                    recreate();
                })
                .show();
    }

    /** So he can tell us which build he is actually running. */
    private void addVersionLine() {
        try {
            android.content.pm.PackageInfo pi =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            TextView v = new TextView(this);
            v.setText(T.of("الإصدار ") + pi.versionName + " (" + pi.versionCode + ")");
            v.setTextSize(12);
            v.setTextColor(getColor(R.color.text_dim));
            v.setGravity(android.view.Gravity.CENTER);
            v.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
            android.view.ViewGroup root = (android.view.ViewGroup)
                    ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
            android.view.ViewGroup page = (android.view.ViewGroup) root.getChildAt(0);
            page.addView(v);
        } catch (Throwable ignored) {
        }
    }

    /** A titled strip of live preview cards: tap a card to pick that style. */
    private View pickerSection(String title, String desc, int kind, int selected,
                               StylePicker.OnPick onPick) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTextColor(getColor(R.color.text));
        box.addView(t);
        box.addView(StylePicker.row(this, kind, selected, onPick));
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(getColor(R.color.text_dim));
        d.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 16));
        box.addView(d);
        return box;
    }
}
