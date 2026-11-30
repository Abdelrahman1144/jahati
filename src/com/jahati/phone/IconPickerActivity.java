package com.jahati.phone;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Pick the launcher icon for the phone entry and the contacts entry: eight shapes and six
 * colours for each, chosen separately, applied by switching the launcher alias.
 */
public class IconPickerActivity extends Activity {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }

    private static final String PREFS = "jahati_icons";
    private static final String KEY_PHONE_STYLE = "phone_style";
    private static final String KEY_PHONE_COLOUR = "phone_colour";
    private static final String KEY_CONTACTS_STYLE = "contacts_style";
    private static final String KEY_CONTACTS_COLOUR = "contacts_colour";
    private static final String KEY_KEPT_PHONE = "kept_phone";
    private static final String KEY_KEPT_CONTACTS = "kept_contacts";

    private static String[] styleNames() {
        return new String[]{T.of("مربع دائري"), T.of("دائرة"), T.of("سكويركل"), T.of("لمعة"),
                T.of("خطوط"), T.of("زجاج"), T.of("شارة"), T.of("لونين")};
    }

    private static String[] colourNames() {
        return new String[]{T.of("أخضر"), T.of("أزرق"), T.of("بنفسجي"), T.of("كحلي"),
                T.of("أبيض"), T.of("أحمر")};
    }

    private LinearLayout phoneBox;
    private LinearLayout contactsBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_icons);
        phoneBox = findViewById(R.id.gridPhone);
        contactsBox = findViewById(R.id.gridContacts);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        build(phoneBox, true);
        build(contactsBox, false);
    }

    /** Keeps the stored icon applied after an app update resets the aliases. */
    public static void ensureIcons(Context ctx) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            apply(ctx, true, IconSets.PHONE_ALIASES, index(sp.getInt(KEY_PHONE_STYLE, 0), sp.getInt(KEY_PHONE_COLOUR, 0)));
            apply(ctx, false, IconSets.CONTACTS_ALIASES, index(sp.getInt(KEY_CONTACTS_STYLE, 0), sp.getInt(KEY_CONTACTS_COLOUR, 0)));
        } catch (Throwable ignored) {
        }
    }

    private static int index(int style, int colour) {
        return style * IconSets.COLOURS + colour;
    }

    /**
     * A launcher alias that a home-screen shortcut still points at. It stays enabled for
     * good: disabling it is what made the old shortcut open the wrong screen.
     */
    public static void keepAlias(Context ctx, boolean phone, String alias) {
        try {
            String key = phone ? KEY_KEPT_PHONE : KEY_KEPT_CONTACTS;
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            java.util.Set<String> s = sp.getStringSet(key, null);
            java.util.Set<String> next = s == null
                    ? new java.util.HashSet<String>() : new java.util.HashSet<String>(s);
            if (next.add(alias)) {
                sp.edit().putStringSet(key, next).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static java.util.Set<String> kept(Context ctx, boolean phone) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            java.util.Set<String> s = sp.getStringSet(phone ? KEY_KEPT_PHONE : KEY_KEPT_CONTACTS, null);
            if (s != null) return new java.util.HashSet<String>(s);
        } catch (Throwable ignored) {
        }
        return new java.util.HashSet<String>();
    }

    private static void apply(Context ctx, boolean phone, String[] aliases, int index) {
        PackageManager pm = ctx.getPackageManager();
        java.util.Set<String> keep = kept(ctx, phone);
        for (int i = 0; i < aliases.length; i++) {
            ComponentName cn = new ComponentName(ctx.getPackageName(), ctx.getPackageName() + aliases[i]);
            int state = (i == index || keep.contains(aliases[i]))
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            try {
                pm.setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
            } catch (Throwable ignored) {
            }
        }
    }

    private void build(LinearLayout box, boolean phone) {
        box.removeAllViews();
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        int style = sp.getInt(phone ? KEY_PHONE_STYLE : KEY_CONTACTS_STYLE, 0);
        int colour = sp.getInt(phone ? KEY_PHONE_COLOUR : KEY_CONTACTS_COLOUR, 0);
        final int[][] set = phone ? IconSets.PHONE : IconSets.CONTACTS;
        final String[] aliases = phone ? IconSets.PHONE_ALIASES : IconSets.CONTACTS_ALIASES;
        final boolean isPhone = phone;

        // the icon as it looks right now, big
        ImageView big = new ImageView(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96));
        blp.topMargin = Ui.dp(this, 4);
        blp.bottomMargin = Ui.dp(this, 10);
        big.setLayoutParams(blp);
        big.setImageResource(set[style][colour]);
        LinearLayout bigRow = new LinearLayout(this);
        bigRow.setOrientation(LinearLayout.HORIZONTAL);
        bigRow.setGravity(Gravity.CENTER);
        bigRow.addView(big);
        box.addView(bigRow);

        // shapes: four per row, the name under each
        TextView sh = new TextView(this);
        sh.setText(T.of("شكل الأيقونة"));
        sh.setTextSize(14);
        sh.setTextColor(getColor(R.color.text_dim));
        sh.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        box.addView(sh);

        String[] styles = styleNames();
        LinearLayout row = null;
        for (int i = 0; i < IconSets.STYLES; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                box.addView(row);
            }
            final int styleIndex = i;
            LinearLayout cell = new LinearLayout(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cell.setLayoutParams(clp);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
            if (i == style) cell.setBackgroundResource(R.drawable.bg_ring);

            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54)));
            iv.setImageResource(set[i][colour]);
            cell.addView(iv);

            TextView tv = new TextView(this);
            tv.setText(styles[i]);
            tv.setTextColor(i == style ? getColor(R.color.text) : getColor(R.color.text_dim));
            tv.setTextSize(11);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(this, 6);
            tv.setLayoutParams(tlp);
            cell.addView(tv);

            cell.setOnClickListener(v -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putInt(isPhone ? KEY_PHONE_STYLE : KEY_CONTACTS_STYLE, styleIndex).apply();
                apply(this, isPhone, aliases, index(styleIndex, currentColour(isPhone)));
                build(box, isPhone);
                Toast.makeText(this, T.of("تم تغيير الأيقونة"), Toast.LENGTH_SHORT).show();
            });
            if (row != null) row.addView(cell);
        }

        // colours: one row of six
        TextView ch = new TextView(this);
        ch.setText(T.of("لون الأيقونة"));
        ch.setTextSize(14);
        ch.setTextColor(getColor(R.color.text_dim));
        ch.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 8));
        box.addView(ch);

        String[] colours = colourNames();
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setPadding(0, 0, 0, Ui.dp(this, 10));
        for (int i = 0; i < IconSets.COLOURS; i++) {
            final int colourIndex = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cell.setLayoutParams(clp);
            cell.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));

            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
            iv.setImageResource(set[style][i]);
            if (i == colour) iv.setBackgroundResource(R.drawable.bg_ring);
            cell.addView(iv);

            TextView tv = new TextView(this);
            tv.setText(colours[i]);
            tv.setTextSize(10);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(i == colour ? getColor(R.color.text) : getColor(R.color.text_dim));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(this, 5);
            tv.setLayoutParams(tlp);
            cell.addView(tv);

            cell.setOnClickListener(v -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putInt(isPhone ? KEY_PHONE_COLOUR : KEY_CONTACTS_COLOUR, colourIndex).apply();
                apply(this, isPhone, aliases, index(currentStyle(isPhone), colourIndex));
                build(box, isPhone);
                Toast.makeText(this, T.of("تم تغيير الأيقونة"), Toast.LENGTH_SHORT).show();
            });
            dots.addView(cell);
        }
        box.addView(dots);
    }

    private int currentStyle(boolean phone) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        return sp.getInt(phone ? KEY_PHONE_STYLE : KEY_CONTACTS_STYLE, 0);
    }

    private int currentColour(boolean phone) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        return sp.getInt(phone ? KEY_PHONE_COLOUR : KEY_CONTACTS_COLOUR, 0);
    }
}
