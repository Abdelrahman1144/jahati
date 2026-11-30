package com.jahati.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.telecom.Call;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class IncomingCallActivity extends Activity implements CallManager.Listener {

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(Theme.wrap(base));
    }


    private GestureDetector gestures;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        // Deliberately no requestDismissKeyguard here: the screen shows over the secure
        // lock screen, and answering must work without unlocking the phone.
        final boolean spam = Prefs.spamUnsaved(this) && CallManager.getContactId() <= 0
                && !Prefs.isTrusted(this, CallManager.getNumber());
        setContentView(spam ? R.layout.activity_incoming_spam : R.layout.activity_incoming);
        // Smooth entrance: the screen fades in and rises a little, like the reference.
        try {
            View root = findViewById(android.R.id.content);
            root.setAlpha(0f);
            root.setTranslationY(Ui.dp(this, 26));
            root.animate().alpha(1f).translationY(0f).setDuration(260)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        } catch (Throwable ignored) {
        }
        CallManager.init(this);
        CallOverlay.hide(this);
        // The notification stays while the call rings: cancelling it here made it blink.
        // It is cancelled when the call is answered or rejected.

        TextView name = findViewById(R.id.name);
        TextView number = findViewById(R.id.number);
        ImageView bg = findViewById(R.id.bg);

        String n = CallManager.getName();
        name.setText(n == null || n.isEmpty() ? getString(R.string.unknown) : n);
        number.setText(CallManager.getNumber());

        TextView emailView = findViewById(R.id.email);
        if (emailView != null) {
            String mail = null;
            try {
                mail = ContactsRepo.lookupEmail(this, CallManager.getNumber());
            } catch (Throwable ignored) {
            }
            if (mail != null && !mail.trim().isEmpty()) {
                emailView.setText(mail);
                emailView.setVisibility(View.VISIBLE);
            }
        }
        TextView tc = findViewById(R.id.btnTruecaller);
        if (tc != null && (n == null || n.trim().isEmpty()) && Truecaller.installed(this)) {
            tc.setVisibility(View.VISIBLE);
            tc.setOnClickListener(v -> Truecaller.open(this, CallManager.getNumber()));
        }

        // The contact's photo fills the whole screen, edge to edge, in full resolution.
        final String photoUri = CallManager.getPhotoUri();
        final long cid = CallManager.getContactId();
        final int maxPx = Math.max(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        new Thread(() -> {
            Bitmap found = Ui.photoFull(IncomingCallActivity.this, cid, photoUri, maxPx);
            if (found == null) {
                // No URI and no contact id: look the number up, in its usual spellings.
                found = Ui.photoByNumber(IncomingCallActivity.this, CallManager.getNumber(), maxPx);
            }
            final Bitmap big = found;
            runOnUiThread(() -> {
                try {
                    if (big == null) {
                        // Nobody's photo: the background he picked for unsaved numbers.
                        bg.setImageResource(CallBackgrounds.res(Prefs.callBg(IncomingCallActivity.this)));
                        bg.setScaleType(ImageView.ScaleType.FIT_XY);
                    } else {
                        bg.setImageBitmap(big);
                        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    }
                    bg.setVisibility(View.VISIBLE);
                } catch (Throwable ignored) {
                }
            });
        }).start();

        View info = findViewById(R.id.btnInfo);
        if (info != null) {
            info.setOnClickListener(v -> {
                try {
                    if (CallManager.getContactId() > 0) {
                        Intent i = new Intent(this, ContactDetailActivity.class);
                        i.putExtra("contactId", CallManager.getContactId());
                        i.putExtra("number", CallManager.getNumber());
                        startActivity(i);
                    }
                } catch (Throwable ignored) {
                }
            });
        }
        View remind = findViewById(R.id.btnRemind);
        if (remind != null) {
            remind.setOnClickListener(v -> {
                try {
                    CallNotifier.showCallback(this, CallManager.getName(), CallManager.getNumber());
                } catch (Throwable ignored) {
                }
                CallManager.reject();
                Toast.makeText(this, T.of("اترفضت — هتلاقي إشعار ترجع تكلمه"), Toast.LENGTH_SHORT).show();
                finish();
            });
        }

        // Slide to answer (or the plain buttons) depending on the Display options choice.
        boolean locked = false;
        try {
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            locked = km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
        }
        int round = Ui.roundBg(this);
        int[] rids = {R.id.msgIcon, R.id.remindIcon};
        for (int id : rids) {
            View v = findViewById(id);
            if (v != null) v.setBackgroundResource(round);
        }
        View slideRow = findViewById(R.id.slideRow);
        View btnRow = findViewById(R.id.btnRow);
        android.view.ViewGroup area = findViewById(R.id.answerArea);
        int style = Prefs.answerStyle(this);
        boolean slide = Prefs.showSlide(this, locked);
        if (style == 1 || (style == 0 && slide)) style = 1;
        else if (style == 0) style = 0;

        if (style <= 1) {
            if (area != null) area.setVisibility(View.GONE);
            if (style == 1) {
                if (slideRow != null) slideRow.setVisibility(View.VISIBLE);
                if (btnRow != null) btnRow.setVisibility(View.GONE);
                SlideToAnswerView sv = findViewById(R.id.slide);
                if (sv != null) sv.setOnAnswered(this::answerNow);
                View d2 = findViewById(R.id.btnDecline2);
                if (d2 != null) d2.setOnClickListener(v -> {
                    CallManager.reject();
                    finish();
                });
            } else {
                if (slideRow != null) slideRow.setVisibility(View.GONE);
                if (btnRow != null) btnRow.setVisibility(View.VISIBLE);
            }
        } else {
            if (slideRow != null) slideRow.setVisibility(View.GONE);
            if (btnRow != null) btnRow.setVisibility(View.GONE);
            if (area != null) {
                area.setVisibility(View.VISIBLE);
                area.removeAllViews();
                area.addView(buildAnswerStyle(style));
            }
        }

        try {
            android.view.ViewGroup ans = findViewById(R.id.btnAnswer);
            if (ans != null && ans.getChildCount() > 0) {
                ans.getChildAt(0).setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(Theme.accent(this)));
            }
        } catch (Throwable ignored) {
        }
        findViewById(R.id.btnAnswer).setOnClickListener(v -> answerNow());
        findViewById(R.id.btnDecline).setOnClickListener(v -> {
            CallManager.reject();
            finish();
        });
        findViewById(R.id.btnMessage).setOnClickListener(v -> {
            startActivity(new Intent(this, QuickReplyActivity.class));
            finish();
        });

        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                float dy = e2.getY() - e1.getY();
                if (dy < -Ui.dp(IncomingCallActivity.this, 90)) {
                    answerNow();
                    return true;
                }
                if (dy > Ui.dp(IncomingCallActivity.this, 90)) {
                    CallManager.reject();
                    finish();
                    return true;
                }
                return false;
            }
        });
    }

    private boolean answered = false;

    private void answerNow() {
        boolean ok = CallManager.answer();
        if (!ok) {
            // Answering failed: stay on this screen instead of dropping him to the home
            // screen with a call running and no UI.
            Toast.makeText(this, T.of("مش قادر أرد على المكالمة، جرّب تاني"), Toast.LENGTH_SHORT).show();
            return;
        }
        answered = true;
        CallManager.showInCall(this);
        // The incoming screen is a singleInstance task of its own; finishing it in the
        // same frame as the start can pull the home task forward and hide the call.
        new android.os.Handler(getMainLooper()).postDelayed(this::finish, 450);
    }

    @Override
    protected void onResume() {
        super.onResume();
        CallManager.addListener(this);
        if (!CallManager.hasCall()) {
            finish();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        CallManager.removeListener(this);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (gestures != null && gestures.onTouchEvent(event)) return true;
        return super.onTouchEvent(event);
    }

    @Override
    public void onCallChanged(int state) {
        if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
            finish();
        } else if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING
                || state == Call.STATE_CONNECTING) {
            if (answered || CallManager.getState() == Call.STATE_ACTIVE
                    || CallManager.getState() == Call.STATE_DIALING) {
                CallManager.showInCall(this);
                new android.os.Handler(getMainLooper()).postDelayed(this::finish, 450);
            }
        }
    }



    /** The answer controls in the style he picked in Display options. */
    private View buildAnswerStyle(int style) {
        int accent = Theme.accent(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        if (style == 2 || style == 5) {
            TextView answer = pillText(T.of("رد"), accent, 0xFF0B1020);
            answer.setOnClickListener(v -> answerNow());
            TextView decline = pillText(T.of("رفض"), 0xFFFF4D5E, 0xFFFFFFFF);
            decline.setOnClickListener(v -> {
                CallManager.reject();
                finish();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    Ui.dp(this, 54), 1f);
            lp.setMarginEnd(Ui.dp(this, 12));
            answer.setLayoutParams(lp);
            decline.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 54), 1f));
            row.addView(answer);
            row.addView(decline);
            return row;
        }

        if (style == 3) {
            ImageView decline = circleButton(R.drawable.ic_end, 0xFFFF4D5E, 30);
            decline.setOnClickListener(v -> {
                CallManager.reject();
                finish();
            });
            View line = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 90), Ui.dp(this, 4));
            lp.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
            line.setLayoutParams(lp);
            line.setBackgroundColor(0xFF3A4252);
            ImageView answer = circleButton(R.drawable.ic_call, accent, 30);
            answer.setOnClickListener(v -> answerNow());
            row.addView(decline);
            row.addView(line);
            row.addView(answer);
            return row;
        }

        int size = style == 4 ? 46 : 41;
        ImageView decline = circleButton(R.drawable.ic_end, 0xFFFF4D5E, size);
        decline.setOnClickListener(v -> {
            CallManager.reject();
            finish();
        });
        ImageView answer = circleButton(R.drawable.ic_call, accent, size);
        answer.setOnClickListener(v -> answerNow());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Ui.dp(this, 40));
        decline.setLayoutParams(lp);
        row.addView(decline);
        row.addView(answer);
        return row;
    }

    private TextView pillText(String label, int bg, int fg) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(16);
        t.setGravity(android.view.Gravity.CENTER);
        t.setTextColor(fg);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(Ui.dp(this, 27));
        t.setBackground(g);
        return t;
    }

    private ImageView circleButton(int icon, int bg, int sizeDp) {
        ImageView v = new ImageView(this);
        v.setImageResource(icon);
        v.setPadding(Ui.dp(this, sizeDp / 3), Ui.dp(this, sizeDp / 3),
                Ui.dp(this, sizeDp / 3), Ui.dp(this, sizeDp / 3));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(bg);
        v.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Ui.dp(this, sizeDp), Ui.dp(this, sizeDp));
        v.setLayoutParams(lp);
        return v;
    }
}
