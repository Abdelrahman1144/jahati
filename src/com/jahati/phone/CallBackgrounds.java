package com.jahati.phone;

/**
 * The built-in backgrounds for a call from a number nobody has saved. All of them are drawn
 * here, in the app - nothing is downloaded and no photo of anyone is used.
 */
public class CallBackgrounds {

    /** index -> drawable, in the order the settings screen shows them. */
    private static final int[] DRAWABLES = {
            R.drawable.bg_unsaved_1,
            R.drawable.bg_unsaved_2,
            R.drawable.bg_unsaved_3,
            R.drawable.bg_unsaved_4,
            R.drawable.bg_unsaved_5,
            R.drawable.bg_unsaved_6,
            R.drawable.bg_unsaved_7,
    };

    public static int count() {
        return DRAWABLES.length;
    }

    public static int res(int index) {
        if (index < 0 || index >= DRAWABLES.length) return DRAWABLES[0];
        return DRAWABLES[index];
    }

    public static String label(int index) {
        switch (index) {
            case 1: return T.of("بحر");
            case 2: return T.of("ليل");
            case 3: return T.of("نعناع");
            case 4: return T.of("ورد");
            case 5: return T.of("رمل");
            case 6: return T.of("إنذار أحمر");
            default: return T.of("غروب");
        }
    }
}
