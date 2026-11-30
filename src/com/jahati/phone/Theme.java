package com.jahati.phone;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** Accent colour and font scale, applied across the app. */
public class Theme {

    /** Eight accents, the first one is the green he already had. */
    public static final int[] ACCENTS = {
            0xFF2ECC71, 0xFF3B82F6, 0xFF8B5CF6, 0xFFEC4899,
            0xFFFF4D5E, 0xFFFF9F0A, 0xFF14B8A6, 0xFF6366F1
    };

    /** Built on every call, so a language change reaches the names too. */
    public static String[] accentNames() {
        return new String[]{
                T.of("أخضر"), T.of("أزرق"), T.of("بنفسجي"), T.of("وردي"),
                T.of("أحمر"), T.of("برتقالي"), T.of("تركواز"), T.of("نيلي")
        };
    }

    /**
     * A counter that goes up whenever a display setting changes. Every screen records the
     * value it was built with and rebuilds itself on resume when the value has moved, so a
     * change on the settings screen reaches the screens that are already open.
     */
    private static int generation = 1;

    public static int generation() {
        return generation;
    }

    public static void bump() {
        generation++;
    }

    public static void markStyled(android.app.Activity a) {
        try {
            a.getIntent().putExtra("jahati_style_gen", generation);
        } catch (Throwable ignored) {
        }
    }

    public static boolean stale(android.app.Activity a) {
        try {
            int seen = a.getIntent().getIntExtra("jahati_style_gen", -1);
            return seen != generation;
        } catch (Throwable t) {
            return false;
        }
    }

    public static int accent(Context c) {
        try {
            int i = c.getSharedPreferences("jahati_display", Context.MODE_PRIVATE)
                    .getInt("accent", 0);
            if (i < 0 || i >= ACCENTS.length) i = 0;
            return ACCENTS[i];
        } catch (Throwable t) {
            return ACCENTS[0];
        }
    }

    public static void setAccent(Context c, int index) {
        try {
            c.getSharedPreferences("jahati_display", Context.MODE_PRIVATE)
                    .edit().putInt("accent", index).apply();
            bump();
        } catch (Throwable ignored) {
        }
    }

    public static float fontScale(Context c) {
        try {
            return c.getSharedPreferences("jahati_display", Context.MODE_PRIVATE)
                    .getFloat("font_scale", 1f);
        } catch (Throwable t) {
            return 1f;
        }
    }

    public static void setFontScale(Context c, float v) {
        try {
            c.getSharedPreferences("jahati_display", Context.MODE_PRIVATE)
                    .edit().putFloat("font_scale", v).apply();
            bump();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Wraps a base context so the whole app follows the chosen font size and the
     * chosen white/black theme. The light colours live in values/colors.xml and the
     * dark ones in values-night/colors.xml, so forcing the night mode here is what
     * swaps the entire palette for every layout.
     */
    public static Context wrap(Context base) {
        try {
            Configuration cfg = new Configuration(base.getResources().getConfiguration());
            boolean changed = false;
            float s = fontScale(base);
            if (Math.abs(s - 1f) >= 0.01f) {
                cfg.fontScale = s;
                changed = true;
            }
            String theme = Prefs.theme(base);
            int want;
            if (Prefs.THEME_DARK.equals(theme)) want = Configuration.UI_MODE_NIGHT_YES;
            else if (Prefs.THEME_LIGHT.equals(theme)) want = Configuration.UI_MODE_NIGHT_NO;
            else want = base.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            if (want != (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK)) {
                cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | want;
                changed = true;
            }
            // Language: values/ holds English, values-ar/ holds Arabic. Forcing the locale
            // here is what decides which folder every layout and string loads from.
            // Only two languages ship, so anything that is not English gets Arabic.
            T.bind(base);
            java.util.Locale loc = new java.util.Locale("en".equals(T.resolvedLang(base)) ? "en" : "ar");
            T.english = "en".equals(loc.getLanguage());
            if (!loc.getLanguage().equals(cfg.locale == null ? "" : cfg.locale.getLanguage())) {
                cfg.setLocale(loc);
                changed = true;
            }
            if (!changed) return base;
            return base.createConfigurationContext(cfg);
        } catch (Throwable t) {
            return base;
        }
    }


    public static final int NAV_CALLS = 0, NAV_CONTACTS = 1, NAV_KEYPAD = 2;

    /**
     * Paints all five tabs of the floating bar. Every screen calls this, so a tab can
     * never be left with the layout's default colour and disappear into the bar.
     */
    public static void paintNav(android.app.Activity a, int selected) {
        try {
            int on = accent(a);
            int off = a.getColor(R.color.text_dim);
            int[] icons = {R.id.icNavCalls, R.id.icNavContacts, R.id.icNavKeypad};
            int[] slots = {R.id.navCalls, R.id.navContacts, R.id.navKeypad};
            int[] labels = {R.id.tvNavCalls, R.id.tvNavContacts, R.id.tvNavKeypad};
            for (int i = 0; i < icons.length; i++) {
                boolean sel = i == selected;
                android.view.View slot = a.findViewById(slots[i]);
                if (slot != null) {
                    if (sel) {
                        // the same soft pill behind whichever tab is open
                        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                        g.setColor((on & 0x00FFFFFF) | 0x22000000);
                        g.setCornerRadius(Ui.dp(a, 22));
                        int in = Ui.dp(a, 9);
                        slot.setBackground(new android.graphics.drawable.InsetDrawable(g, in, in, in, in));
                    } else {
                        slot.setBackground(null);
                    }
                }
                android.widget.ImageView iv = a.findViewById(icons[i]);
                if (iv != null) {
                    iv.setColorFilter(sel ? on : off);
                    iv.setAlpha(sel ? 1f : 0.92f);
                }
                android.widget.TextView tv = a.findViewById(labels[i]);
                if (tv != null) {
                    tv.setTextColor(sel ? on : off);
                    tv.setTypeface(null, sel ? android.graphics.Typeface.BOLD
                            : android.graphics.Typeface.NORMAL);
                    tv.setAlpha(sel ? 1f : 0.92f);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Tapping a tab from another screen opens that screen. */
    public static void navClicks(android.app.Activity a, int selected) {
        try {
            int[] items = {R.id.navCalls, R.id.navContacts, R.id.navKeypad};
            Class<?>[] targets = {CallsActivity.class, MainActivity.class,
                    DialerActivity.class};
            for (int i = 0; i < items.length; i++) {
                final int idx = i;
                android.view.View v = a.findViewById(items[i]);
                if (v == null) continue;
                v.setOnClickListener(x -> {
                    if (idx == selected) return;
                    android.content.Intent it = new android.content.Intent(a, targets[idx]);
                    it.addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    a.startActivity(it);
                });
            }
        } catch (Throwable ignored) {
        }
    }

    /** Paints a round or pill view in the chosen accent colour. */
    public static void tintCircle(View v, Context c) {
        if (v == null) return;
        try {
            v.setBackgroundTintList(ColorStateList.valueOf(accent(c)));
        } catch (Throwable ignored) {
        }
    }

    /** A rounded panel filled with the accent, used for the primary buttons. */
    public static GradientDrawable pill(Context c, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(accent(c));
        g.setCornerRadius(Ui.dp(c, radiusDp));
        return g;
    }
}
