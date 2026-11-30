package com.jahati.phone;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Chronometer;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * The call pill, drawn by us as an overlay window on top of everything.
 *
 * A notification can never lose the grey card the system wraps around it, so while the
 * phone is unlocked and the pill is the chosen style this window is what he sees: only the
 * black capsule. The notification stays, silently, because the call service needs it.
 * Without the "display over other apps" permission nothing here shows and the heads-up
 * notification from CallNotifier is used instead.
 */
public class CallOverlay {

    private static WindowManager wm;
    private static View view;
    private static WindowManager.LayoutParams params;
    private static boolean dismissed = false;
    private static boolean ringing = false;
    private static boolean dialing = false;
    private static int lastState = -2;
    private static boolean lastSpeaker = false;
    // One lookup per number: the pill is rebuilt on every state change, and a fresh
    // contact query each time would be wasted work.
    private static volatile String photoNum;
    /** Where he dragged the pill to: kept across rebuilds so it never jumps back to the top. */
    private static boolean hasPos = false;
    private static int posX = 0, posY = 0;
    private static volatile Bitmap photoBmp;
    private static volatile boolean photoTried;

    /** Keeps the pill honest: it disappears with the call and follows every state change. */
    private static final android.os.Handler ticker =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                Context c = CallManager.ctx();
                if (c == null) {
                    ticker.postDelayed(this, 1000);
                    return;
                }
                if (!CallManager.hasCall() || CallManager.inCallVisible || dismissed) {
                    hide(c);
                    return;
                }
                int st = CallManager.getState();
                boolean spk = CallManager.isSpeaker();
                // The window can be taken away by the system (battery savers do it):
                // a missing window is a reason to draw it again, not to give up.
                boolean attached = view != null && view.getParent() != null;
                if (attached && st == lastState && spk != lastSpeaker
                        && st != android.telecom.Call.STATE_RINGING && !ringing) {
                    // Only the speaker changed: repaint that one button, keep the window.
                    try {
                        ImageView sp = view.findViewById(R.id.oAnswer);
                        int d0 = (int) c.getResources().getDisplayMetrics().density;
                        sp.setImageBitmap(Ui.bannerButton(c,
                                spk ? Theme.accent(c) : 0xFF3A3F4B, R.drawable.ic_sf_speaker, false, 52 * d0));
                        lastSpeaker = spk;
                    } catch (Throwable ignored) {
                    }
                }
                boolean changed = st != lastState || !attached;
                if (st == android.telecom.Call.STATE_RINGING) {
                    if (changed) {
                        showIncoming(c, CallManager.getName(), CallManager.getNumber(), null);
                    }
                } else if (CallManager.getConnectAt() > 0) {
                    if (changed) {
                        showActive(c, CallManager.getName(), CallManager.getNumber(),
                                CallManager.getConnectAt());
                    }
                } else if (changed) {
                    showOutgoing(c, CallManager.getName(), CallManager.getNumber());
                }
            } catch (Throwable ignored) {
            }
            ticker.postDelayed(this, 1000);
        }
    };

    private static void startTicker() {
        ticker.removeCallbacks(tick);
        ticker.postDelayed(tick, 1000);
    }

    private static void stopTicker() {
        ticker.removeCallbacks(tick);
        lastState = -2;
        lastSpeaker = false;
    }

    /** True when the phone allows us to draw over other apps. */
    public static boolean canShow(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 23) return Settings.canDrawOverlays(c);
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when the pill should be an overlay right now: allowed, banner style, unlocked. */
    public static boolean willShow(Context c) {
        if (c == null) return false;
        try {
            if (!canShow(c)) return false;
            if (CallManager.inCallVisible) return false;
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) return false;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Banner style chosen and the phone unlocked, whatever draws the pill. */
    public static boolean bannerStyle(Context c) {
        try {
            if (!Prefs.MODE_BANNER.equals(Prefs.incomingMode(c))) return false;
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
            return km == null || !km.isKeyguardLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    /** A call is ringing: green answer, red decline, number under the name. */
    public static void showIncoming(Context c, String name, String number, Bitmap photo) {
        if (!willShow(c)) {
            hide(c);
            return;
        }
        dismissed = false;
        ringing = true;
        dialing = false;
        build(c, name, number, photo, 0);
    }

    /** The call is up: the green button becomes the speaker toggle and the timer runs. */
    public static void showActive(Context c, String name, String number, long since) {
        if (!willShow(c) || dismissed) {
            hide(c);
            return;
        }
        ringing = false;
        dialing = false;
        Bitmap photo = null;
        try {
            photo = Ui.callPhoto(c, CallManager.getContactId(), CallManager.getPhotoUri(),
                    number, 140);
        } catch (Throwable ignored) {
        }
        build(c, name, number, photo, since);
    }

    /** An outgoing call before it is answered: "calling", and only the red end button. */
    public static void showOutgoing(Context c, String name, String number) {
        if (!willShow(c) || dismissed) {
            return;
        }
        ringing = false;
        dialing = true;
        build(c, name, number, null, 0);
    }

    /** Rebuilds the pill from the live call state (used after speaker, mute, hold). */
    public static void refresh(Context c) {
        if (c == null) return;
        try {
            if (!CallManager.hasCall()) {
                hide(c);
                return;
            }
            if (CallManager.getState() == android.telecom.Call.STATE_RINGING) {
                showIncoming(c, CallManager.getName(), CallManager.getNumber(), null);
            } else {
                showActive(c, CallManager.getName(), CallManager.getNumber(),
                        CallManager.getConnectAt());
            }
        } catch (Throwable ignored) {
        }
    }

    public static void hide(Context c) {
        try {
            if (wm == null && c != null) {
                wm = (WindowManager) c.getApplicationContext()
                        .getSystemService(Context.WINDOW_SERVICE);
            }
            if (wm != null && view != null) wm.removeViewImmediate(view);
        } catch (Throwable ignored) {
        }
        view = null;
        if (wm == null || view == null) stopTicker();
    }

    /** The call ended: forget the dismissal so the next call shows its pill again. */
    public static void reset() {
        dismissed = false;
        hasPos = false;
        ringing = false;
        // A new call re-reads the contact photo, so a changed picture is never stale.
        photoNum = null;
        photoBmp = null;
        photoTried = false;
    }

    private static void dismiss() {
        dismissed = true;
        hide(null);
    }

    private static void build(Context c, String name, String number, Bitmap photo, long since) {
        try {
            Context ctx = c.getApplicationContext();
            if (wm == null) wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return;
            // The old pill stays up until the new one is drawn, so a state change swaps
            // them without a blink (removing first is what made the pill flash).
            final View oldView = view;

            final int d = (int) ctx.getResources().getDisplayMetrics().density;
            View v = android.view.LayoutInflater.from(ctx)
                    .inflate(R.layout.overlay_call_pill, null);

            String title = name == null || name.trim().isEmpty()
                    ? (number == null ? "" : number) : name;
            ((TextView) v.findViewById(R.id.oName)).setText(title);
            final ImageView avatarView = v.findViewById(R.id.oAvatar);
            final int avSize = 58 * d;
            final String avNum = number;
            Bitmap shown = photo;
            if (shown == null && avNum != null && !avNum.trim().isEmpty()) {
                // Reuse the answer for this number if we already looked it up.
                if (photoTried && avNum.equals(photoNum)) shown = photoBmp;
            }
            avatarView.setImageBitmap(Ui.bannerAvatar(ctx, shown, avSize));
            if (photo == null && avNum != null && !avNum.trim().isEmpty()
                    && !(photoTried && avNum.equals(photoNum))) {
                // An outgoing call used to reach here with a null photo every time, so the
                // pill always showed the outline person. Look the contact up by number off
                // the main thread and repaint this avatar when the answer lands.
                final long cid = CallManager.getContactId();
                new Thread(() -> {
                    final Bitmap found = Ui.callPhoto(ctx, cid, null, avNum, avSize);
                    photoNum = avNum;
                    photoBmp = found;
                    photoTried = true;
                    if (found == null) return;
                    ticker.post(() -> {
                        try {
                            if (view == null) return;
                            ImageView now = view.findViewById(R.id.oAvatar);
                            if (now == avatarView) {
                                now.setImageBitmap(Ui.bannerAvatar(ctx, found, avSize));
                            }
                        } catch (Throwable ignored) {
                        }
                    });
                }).start();
            }

            Chronometer sub = v.findViewById(R.id.oSub);
            TextView subText = v.findViewById(R.id.oSubText);
            if (ringing || since <= 0) {
                sub.setVisibility(View.GONE);
                subText.setVisibility(View.VISIBLE);
                subText.setText(ringing
                        ? (number == null ? "" : number)
                        : T.of("جاري الاتصال"));
            } else {
                subText.setVisibility(View.GONE);
                sub.setVisibility(View.VISIBLE);
                sub.setBase(SystemClock.elapsedRealtime()
                        - Math.max(0, System.currentTimeMillis() - since));
                sub.start();
            }

            final ImageView answer = v.findViewById(R.id.oAnswer);
            final ImageView decline = v.findViewById(R.id.oDecline);
            if (ringing) {
                answer.setImageBitmap(Ui.bannerButton(ctx, Theme.accent(ctx),
                        R.drawable.ic_call, false, 52 * d));
                decline.setImageBitmap(Ui.bannerButton(ctx, 0xFFFF3B30,
                        R.drawable.ic_call, true, 52 * d));
            } else {
                boolean spk = CallManager.isSpeaker();
                answer.setImageBitmap(Ui.bannerButton(ctx,
                        spk ? Theme.accent(ctx) : 0xFF3A3F4B, R.drawable.ic_sf_speaker, false, 52 * d));
                decline.setImageBitmap(Ui.bannerButton(ctx, 0xFFFF3B30,
                        R.drawable.ic_call, true, 52 * d));
            }

            answer.setOnClickListener(x -> {
                try {
                    if (ringing) {
                        CallManager.answer();
                    } else {
                        CallManager.toggleSpeaker();
                    }
                } catch (Throwable ignored) {
                }
                refresh(ctx);
            });
            decline.setOnClickListener(x -> {
                try {
                    if (ringing) {
                        CallManager.reject();
                    } else {
                        CallManager.hangup();
                    }
                } catch (Throwable ignored) {
                }
                hide(ctx);
            });

            // Drag it anywhere, swipe it up to dismiss, tap the body for the full screen.
            final int[] startX = {0};
            final int[] startY = {0};
            final float[] downX = {0};
            final float[] downY = {0};
            final boolean[] moved = {false};
            v.setOnTouchListener((x, ev) -> {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX[0] = params == null ? 0 : params.x;
                        startY[0] = params == null ? 0 : params.y;
                        downX[0] = ev.getRawX();
                        downY[0] = ev.getRawY();
                        moved[0] = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = ev.getRawX() - downX[0];
                        float dy = ev.getRawY() - downY[0];
                        if (Math.abs(dx) > 6 * d || Math.abs(dy) > 6 * d) moved[0] = true;
                        if (moved[0] && params != null && wm != null && view != null) {
                            int nx = startX[0] + (int) dx;
                            int ny = Math.max(0, startY[0] + (int) dy);
                            if (nx != params.x || ny != params.y) {
                                params.x = nx;
                                params.y = ny;
                                posX = nx;
                                posY = ny;
                                hasPos = true;
                                try {
                                    wm.updateViewLayout(view, params);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP: {
                        float dy = ev.getRawY() - downY[0];
                        if (!moved[0]) {
                            openFull(ctx);
                        } else if (dy < -40 * d) {
                            dismiss();
                        }
                        return true;
                    }
                    default:
                        return true;
                }
            });

            params = new WindowManager.LayoutParams();
            params.type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            params.format = PixelFormat.TRANSLUCENT;
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.y = statusBarHeight(ctx) + 4 * d;
            if (hasPos) {
                params.x = posX;
                params.y = posY;
            }

            wm.addView(v, params);
            view = v;
            if (oldView != null) {
                try {
                    wm.removeViewImmediate(oldView);
                } catch (Throwable ignored) {
                }
            }
            lastState = CallManager.getState();
            lastSpeaker = CallManager.isSpeaker();
            startTicker();
        } catch (Throwable t) {
            CallNotifier.lastError = "overlay: " + t.getClass().getSimpleName();
            hide(c);
        }
    }

    private static void openFull(Context ctx) {
        try {
            Class<?> cls = ringing ? IncomingCallActivity.class : InCallActivity.class;
            Intent i = new Intent(ctx, cls);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
        hide(ctx);
    }

    private static int statusBarHeight(Context c) {
        try {
            int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (id > 0) return c.getResources().getDimensionPixelSize(id);
        } catch (Throwable ignored) {
        }
        return (int) (24 * c.getResources().getDisplayMetrics().density);
    }
}
