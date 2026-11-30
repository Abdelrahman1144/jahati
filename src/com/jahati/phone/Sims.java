package com.jahati.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Dual-SIM support: which line to call or send from, with an optional remembered choice. */
public class Sims {

    public static final String PREFS = "jahati_sim_prefs";
    public static final String KEY_MODE = "mode";            // ask | default
    public static final String KEY_DEFAULT = "default_sub";  // subId
    public static final String KEY_REMEMBER = "remember";    // remember per number

    public static class Sim {
        public int subId = -1;
        public int slot = -1;
        public String name = "";
        public String number = "";
        public String carrier = "";
        public int color = 0xFF7C5CFF;
        public PhoneAccountHandle handle;

        public String title() {
            String n = name == null || name.trim().isEmpty() ? (T.of("شريحة ") + (slot + 1)) : name;
            return n;
        }

        public String sub() {
            StringBuilder sb = new StringBuilder();
            if (carrier != null && !carrier.trim().isEmpty()) sb.append(carrier);
            if (number != null && !number.trim().isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(number);
            }
            if (sb.length() == 0) sb.append(T.of("شريحة ")).append(slot + 1);
            return sb.toString();
        }
    }

    public interface OnSim {
        void onSim(Sim sim);
    }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean remember(Context c) {
        return prefs(c).getBoolean(KEY_REMEMBER, true);
    }

    public static void setRemember(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_REMEMBER, on).apply();
    }

    public static boolean askEveryTime(Context c) {
        return "ask".equals(prefs(c).getString(KEY_MODE, "ask"));
    }

    public static int defaultSub(Context c) {
        return prefs(c).getInt(KEY_DEFAULT, -1);
    }

    public static void setDefaultSub(Context c, int subId) {
        prefs(c).edit().putInt(KEY_DEFAULT, subId).putString(KEY_MODE, "default").apply();
    }

    public static void setAsk(Context c) {
        prefs(c).edit().putString(KEY_MODE, "ask").apply();
    }

    private static String numberKey(String number) {
        if (number == null) return "";
        return number.replaceAll("[^0-9+]", "");
    }

    private static int rememberedSub(Context c, String number) {
        String k = numberKey(number);
        if (k.isEmpty()) return -1;
        return prefs(c).getInt("num_" + k, -1);
    }

    private static void rememberFor(Context c, String number, int subId) {
        String k = numberKey(number);
        if (k.isEmpty()) return;
        prefs(c).edit().putInt("num_" + k, subId).apply();
    }

    /** Active SIMs, with the phone account handle needed to place a call on each. */
    public static List<Sim> list(Context c) {
        List<Sim> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 22) return out;
        try {
            if (Build.VERSION.SDK_INT >= 23
                    && c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                return out;
            }
            SubscriptionManager sm = (SubscriptionManager) c.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return out;
            List<SubscriptionInfo> infos = sm.getActiveSubscriptionInfoList();
            if (infos == null) return out;

            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            List<PhoneAccountHandle> handles = new ArrayList<>();
            try {
                if (tm != null) handles = tm.getCallCapablePhoneAccounts();
            } catch (Throwable ignored) {
            }

            for (SubscriptionInfo info : infos) {
                Sim s = new Sim();
                s.subId = info.getSubscriptionId();
                s.slot = info.getSimSlotIndex();
                s.name = info.getDisplayName() == null ? "" : info.getDisplayName().toString();
                s.carrier = info.getCarrierName() == null ? "" : info.getCarrierName().toString();
                s.color = info.getIconTint();
                try {
                    s.number = info.getNumber() == null ? "" : info.getNumber();
                } catch (Throwable ignored) {
                }
                s.handle = handleFor(c, s.subId, info, handles);
                out.add(s);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static PhoneAccountHandle handleFor(Context c, int subId, SubscriptionInfo info,
                                                List<PhoneAccountHandle> handles) {
        if (handles == null || handles.isEmpty()) return null;
        // API 30+: ask the system which subscription a call account belongs to.
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.telephony.TelephonyManager tel =
                        (android.telephony.TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
                if (tel != null) {
                    for (PhoneAccountHandle h : handles) {
                        int sid = tel.getSubscriptionId(h);
                        if (sid == subId) return h;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // Older devices: the account id is usually the ICCID.
        try {
            String icc = info.getIccId();
            if (icc != null && !icc.isEmpty()) {
                for (PhoneAccountHandle h : handles) {
                    String id = h.getId();
                    if (id != null && (id.equals(icc) || id.contains(icc))) return h;
                }
            }
        } catch (Throwable ignored) {
        }
        // Last resort: same slot order.
        if (handles.size() == 1) return handles.get(0);
        try {
            SubscriptionManager sm = (SubscriptionManager) c.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            List<SubscriptionInfo> infos = sm == null ? null : sm.getActiveSubscriptionInfoList();
            if (infos != null) {
                for (int i = 0; i < infos.size(); i++) {
                    if (infos.get(i).getSubscriptionId() == subId && i < handles.size()) return handles.get(i);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Decides the line for this number and hands it to the callback, asking first when needed. */
    public static void pick(final Activity a, final String number, final boolean forSms, final OnSim cb) {
        List<Sim> sims = list(a);
        if (sims.isEmpty()) {
            cb.onSim(null);
            return;
        }
        if (sims.size() == 1) {
            cb.onSim(sims.get(0));
            return;
        }
        if (remember(a)) {
            int remembered = rememberedSub(a, number);
            for (Sim s : sims) {
                if (s.subId == remembered) {
                    cb.onSim(s);
                    return;
                }
            }
        }
        if (!askEveryTime(a)) {
            int want = defaultSub(a);
            for (Sim s : sims) {
                if (s.subId == want) {
                    cb.onSim(s);
                    return;
                }
            }
        }
        showChooser(a, number, forSms, sims, cb);
    }

    private static void showChooser(final Activity a, final String number, final boolean forSms,
                                    final List<Sim> sims, final OnSim cb) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6));

        final AlertDialog[] holder = new AlertDialog[1];

        final CheckBox rememberBox = new CheckBox(a);
        rememberBox.setText(T.of("افتكر الاختيار للرقم ده"));
        rememberBox.setTextColor(Ui.dim(a));
        rememberBox.setTextSize(13);
        rememberBox.setPadding(Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 2));

        for (final Sim s : sims) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));

            View dot = new View(a);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(a, 12), Ui.dp(a, 12));
            dot.setLayoutParams(dlp);
            try {
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(s.color);
                dot.setBackground(g);
            } catch (Throwable ignored) {
            }
            row.addView(dot);

            LinearLayout texts = new LinearLayout(a);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(Ui.dp(a, 12));
            texts.setLayoutParams(tlp);

            TextView t1 = new TextView(a);
            t1.setText(s.title());
            t1.setTextColor(Ui.text(a));
            t1.setTextSize(16);
            texts.addView(t1);

            TextView t2 = new TextView(a);
            t2.setText(s.carrier == null ? "" : s.carrier);
            t2.setTextColor(Ui.dim(a));
            t2.setTextSize(12);
            texts.addView(t2);

            if (s.number != null && !s.number.trim().isEmpty()) {
                TextView t3 = new TextView(a);
                t3.setText(s.number);
                t3.setTextColor(Ui.dim(a));
                t3.setTextSize(11);
                t3.setTextDirection(View.TEXT_DIRECTION_LTR);
                t3.setGravity(Gravity.START);
                texts.addView(t3);
            }
            row.addView(texts);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (rememberBox.isChecked()) rememberFor(a, number, s.subId);
                    if (holder[0] != null) holder[0].dismiss();
                    cb.onSim(s);
                }
            });
            box.addView(row);
        }
        rememberBox.setVisibility(remember(a) ? View.VISIBLE : View.GONE);
        box.addView(rememberBox);

        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle(forSms ? T.of("ابعت من أنهي خط؟") : T.of("اتصل من أنهي خط؟"))
                .setView(box)
                .setNegativeButton(T.of("إلغاء"), null)
                .create();
        holder[0] = d;
        d.show();
    }

    public static void placeCall(final Activity a, final String number, final Sim sim) {
        try {
            if (sim != null && sim.handle != null) {
                TelecomManager tm = (TelecomManager) a.getSystemService(Context.TELECOM_SERVICE);
                if (tm != null) {
                    Bundle extras = new Bundle();
                    extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sim.handle);
                    tm.placeCall(Uri.parse("tel:" + Uri.encode(number)), extras);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number)));
            i.putExtra("fromJahati", true);
            a.startActivity(i);
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void call(final Activity a, final String number, final String label) {
        if (number == null || number.trim().isEmpty()) return;
        if (Build.VERSION.SDK_INT >= 23
                && a.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            try {
                a.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
            } catch (Throwable ignored) {
            }
            return;
        }
        pick(a, number, false, sim -> placeCall(a, number, sim));
    }

    public static SmsManager smsManager(Context c, Sim sim) {
        try {
            if (sim != null && sim.subId > 0 && Build.VERSION.SDK_INT >= 24) {
                SmsManager sm = SmsManager.getSmsManagerForSubscriptionId(sim.subId);
                if (sm != null) return sm;
            }
        } catch (Throwable ignored) {
        }
        return SmsManager.getDefault();
    }

    /** Settings card: pick "ask every time" or a default line. */
    public static void showDefaultDialog(final Activity a, final Runnable after) {
        final List<Sim> sims = list(a);
        final List<String> labels = new ArrayList<>();
        labels.add(T.of("اسأل كل مرة"));
        for (Sim s : sims) labels.add(s.title() + " — " + s.sub());

        int checked = 0;
        int want = defaultSub(a);
        if (!askEveryTime(a)) {
            for (int i = 0; i < sims.size(); i++) {
                if (sims.get(i).subId == want) checked = i + 1;
            }
        }
        new AlertDialog.Builder(a)
                .setTitle(T.of("الشريحة الافتراضية"))
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (d, which) -> {
                    if (which == 0) {
                        setAsk(a);
                    } else {
                        setDefaultSub(a, sims.get(which - 1).subId);
                    }
                    d.dismiss();
                    if (after != null) after.run();
                })
                .setNegativeButton(T.of("إلغاء"), null)
                .show();
    }

    public static String statusLabel(Context c) {
        List<Sim> sims = list(c);
        if (sims.isEmpty()) return T.of("مفيش شرائح مقروءة — اسمح بقراءة حالة الهاتف");
        if (sims.size() == 1) return T.of("شريحة واحدة: ") + sims.get(0).title();
        if (askEveryTime(c)) return T.of("شريحتين — هسألك كل مرة");
        int want = defaultSub(c);
        for (Sim s : sims) {
            if (s.subId == want) return T.of("الشريحة الافتراضية: ") + s.title();
        }
        return T.of("شريحتين — اختار الشريحة الافتراضية");
    }
}
