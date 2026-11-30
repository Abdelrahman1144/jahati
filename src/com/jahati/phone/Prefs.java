package com.jahati.phone;

import android.content.Context;
import android.content.SharedPreferences;

/** The two display choices he asked for, kept between runs. */
public class Prefs {

    public static final String MODE_FULL = "full";
    public static final String MODE_BANNER = "banner";
    public static final String SLIDE_ALWAYS = "always";
    public static final String SLIDE_LOCKED = "locked";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("jahati_display", Context.MODE_PRIVATE);
    }

    /** How an incoming call appears while the phone is unlocked: full screen or banner. */
    public static String incomingMode(Context c) {
        try {
            return sp(c).getString("incoming_mode", MODE_FULL);
        } catch (Throwable t) {
            return MODE_FULL;
        }
    }

    public static void setIncomingMode(Context c, String v) {
        try {
            sp(c).edit().putString("incoming_mode", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    public static String slideMode(Context c) {
        try {
            return sp(c).getString("slide_mode", SLIDE_ALWAYS);
        } catch (Throwable t) {
            return SLIDE_ALWAYS;
        }
    }

    public static void setSlideMode(Context c, String v) {
        try {
            sp(c).edit().putString("slide_mode", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    /** Liquid Glass: translucent frosted circles instead of solid dark ones. */
    /** Removed: kept only so old saved values do not break anything. */
    public static boolean glass(Context c) {
        try {
            return sp(c).getBoolean("glass", false);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setGlass(Context c, boolean v) {
        try {
            sp(c).edit().putBoolean("glass", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    /** Which built-in background a call from an unsaved number shows. */
    public static int callBg(Context c) {
        try {
            return sp(c).getInt("call_bg", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void setCallBg(Context c, int v) {
        try {
            sp(c).edit().putInt("call_bg", v).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 0 circles, 1 slide, 2 two pills, 3 circles with a slider, 4 big circles, 5 text pills. */
    public static int answerStyle(Context c) {
        try {
            return sp(c).getInt("answer_style", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void setAnswerStyle(Context c, int v) {
        try {
            sp(c).edit().putInt("answer_style", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    /** Unsaved numbers get the red "spam?" screen. On by default, as he asked. */
    public static boolean spamUnsaved(Context c) {
        try {
            return sp(c).getBoolean("spam_unsaved", true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setSpamUnsaved(Context c, boolean v) {
        try {
            sp(c).edit().putBoolean("spam_unsaved", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    private static String key(String number) {
        if (number == null) return "";
        String d = number.replaceAll("[^0-9]", "");
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    /** A number he told us is not spam, so it gets the normal incoming screen. */
    public static boolean isTrusted(Context c, String number) {
        try {
            java.util.Set<String> set = sp(c).getStringSet("trusted_numbers", null);
            return set != null && set.contains(key(number));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void trust(Context c, String number) {
        try {
            java.util.Set<String> old = sp(c).getStringSet("trusted_numbers", null);
            java.util.Set<String> set = new java.util.HashSet<>();
            if (old != null) set.addAll(old);
            set.add(key(number));
            sp(c).edit().putStringSet("trusted_numbers", set).apply();
        } catch (Throwable ignored) {
        }
    }

    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";
    public static final String THEME_SYSTEM = "system";
    /** White or black: the whole app follows this, light is the default. */
    public static String theme(Context c) {
        try {
            String t = sp(c).getString("theme", THEME_DARK);
            return t.startsWith("g_") ? THEME_DARK : t;
        } catch (Throwable t) {
            return THEME_LIGHT;
        }
    }

    public static void setTheme(Context c, String v) {
        try {
            sp(c).edit().putString("theme", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    public static final String LANG_SYSTEM = "system";
    public static final String LANG_AR = "ar";
    public static final String LANG_EN = "en";

    /** Which language the app speaks: the phone's own language unless he picked one. */
    public static String lang(Context c) {
        try {
            return sp(c).getString("lang", LANG_AR);
        } catch (Throwable t) {
            return LANG_SYSTEM;
        }
    }

    public static void setLang(Context c, String v) {
        try {
            sp(c).edit().putString("lang", v).apply();
            Theme.bump();
        } catch (Throwable ignored) {
        }
    }

    /** He already said "don't remind me" about the background permission dialog. */
    public static boolean hideHealthPrompt(Context c) {
        try {
            return sp(c).getBoolean("hide_health", false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setHideHealthPrompt(Context c, boolean v) {
        try {
            sp(c).edit().putBoolean("hide_health", v).apply();
        } catch (Throwable ignored) {
        }
    }

    /** Slide to answer on this screen, right now? */
    public static boolean showSlide(Context c, boolean locked) {
        return !SLIDE_LOCKED.equals(slideMode(c)) || locked;
    }
}
