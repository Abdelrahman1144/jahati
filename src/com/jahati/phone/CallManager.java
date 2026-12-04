/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-jahati-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.jahati.phone;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.telecom.VideoProfile;

import java.util.ArrayList;
import java.util.List;

/** Holds the live call state shared by the service, the banner and the call screens. */
public class CallManager {

    /** Ownership marker: ABDO-OWN-jahati-2026 */
    public static final String OWNER_MARK = "ABDO-OWN-jahati-2026";


    public interface Listener {
        void onCallChanged(int state);
    }

    /** One live call: the telecom Call plus the contact details we resolved for it. */
    public static class CallInfo {
        public Call call;
        public String name = "";
        public String number = "";
        public String photoUri = null;
        public long contactId = -1;
        public int state = -1;
        public long connectAt = 0;
    }

    private static final List<Listener> listeners = new ArrayList<>();
    private static final List<CallInfo> infos = new ArrayList<>();
    private static Context appCtx;
    private static InCallService service;
    private static CallInfo active;    // the call the main screen shows
    private static CallInfo waiting;   // a second call ringing while the first is up
    private static boolean muted = false;
    private static boolean speaker = false;
    public static volatile boolean appVisible = false;
    /** True while InCallActivity is on screen, so it is not launched twice. */
    public static volatile boolean inCallVisible = false;

    public static void setInCallVisible(boolean v) {
        inCallVisible = v;
    }

    /** Brings up our own in-call screen, from a service or an activity alike. */
    public static void showInCall(Context c) {
        if (c == null) return;
        try {
            Intent i = new Intent(c, InCallActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            c.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    public static void init(Context c) {
        if (c == null) return;
        if (appCtx == null) appCtx = c.getApplicationContext();
    }

    public static void setService(InCallService s) {
        service = s;
        if (s != null) init(s);
    }

    private static CallInfo find(Call c) {
        for (CallInfo i : infos) {
            if (i.call == c) return i;
        }
        return null;
    }

    private static void fill(CallInfo i, Context ctx) {
        String num = "";
        String display = null;
        try {
            if (i.call.getDetails() != null && i.call.getDetails().getHandle() != null) {
                num = i.call.getDetails().getHandle().getSchemeSpecificPart();
            }
            if (i.call.getDetails() != null) display = i.call.getDetails().getCallerDisplayName();
        } catch (Throwable ignored) {
        }
        i.number = num == null ? "" : num;
        ContactItem ci = null;
        try {
            ci = ContactsRepo.lookup(ctx, i.number);
        } catch (Throwable ignored) {
        }
        if (display != null && !display.trim().isEmpty()) i.name = display;
        else if (ci != null && ci.name != null && !ci.name.trim().isEmpty()) i.name = ci.name;
        else i.name = i.number;
        i.photoUri = ci != null ? ci.photoUri : null;
        i.contactId = ci != null ? ci.id : -1;
    }

    public static void onCallAdded(InCallService s, Call c) {
        try {
            handleCallAdded(s, c);
        } catch (Throwable t) {
            CallNotifier.lastError = "onCallAdded: " + t.getClass().getSimpleName();
        }
    }

    private static void handleCallAdded(InCallService s, Call c) {
        init(s);
        service = s;
        muted = false;
        speaker = false;
        CallInfo info = new CallInfo();
        info.call = c;
        fill(info, s);
        int st = c.getState();
        info.state = st;
        infos.add(info);
        try {
            c.registerCallback(callback, new Handler(Looper.getMainLooper()));
        } catch (Throwable ignored) {
        }

        boolean otherLive = false;
        for (CallInfo i : infos) {
            if (i != info && i.state != Call.STATE_DISCONNECTED && i.state != Call.STATE_DISCONNECTING) {
                otherLive = true;
            }
        }

        if (st == Call.STATE_RINGING) {
            if (otherLive) {
                // Second call: show the waiting screen instead of a new incoming screen.
                waiting = info;
                if (!inCallVisible) showInCall(s);
            } else {
                active = info;
                ringing(s, info);
            }
        } else {
            if (otherLive && active != null && active.state == Call.STATE_ACTIVE) {
                try {
                    active.call.hold();
                } catch (Throwable ignored) {
                }
            }
            active = info;
            CallNotifier.cancelIncoming(s);
            if (st == Call.STATE_DIALING || st == Call.STATE_CONNECTING
                    || st == Call.STATE_SELECT_PHONE_ACCOUNT) {
                // Always: the system shows no in-call UI of its own because this app
                // declares IN_CALL_SERVICE_UI, so if we skip this he sees nothing.
                if (!inCallVisible && CallOverlay.bannerStyle(s) && CallOverlay.canShow(s)) {
                    // The pill is the call's face: no second copy in the shade.
                    CallOverlay.showOutgoing(s, info.name, info.number);
                    CallNotifier.quietOngoing(s, info.name, info.number, 0);
                } else {
                    CallNotifier.showOutgoing(s, info.name, info.number);
                    if (!inCallVisible) showInCall(s);
                }
                ensureVisible(s);
            }
        }
        notifyListeners(st);
    }

    /** The incoming screen: full screen or banner, never both. */
    private static void ringing(Context s, CallInfo info) {
        Bitmap bmp = null;
        try {
            int px = Ui.dp(s, 72);
            // The URI on the call, else the stored photo of the matched contact, else a
            // lookup by number: the same face the contacts list shows.
            bmp = Ui.circle(Ui.callPhoto(s, info.contactId, info.photoUri, info.number, px * 2),
                    px * 2);
        } catch (Throwable ignored) {
        }
        boolean locked = false;
        try {
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE);
            locked = km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
        }
        // One face per call, decided before anything is posted:
        // locked -> full screen; full style and our app in front -> full screen;
        // otherwise the pill when the phone lets us draw it; a loud card only when not.
        boolean fullStyle = Prefs.MODE_FULL.equals(Prefs.incomingMode(s));
        boolean canPill = !locked && CallOverlay.canShow(s);
        boolean wantFull = locked || (fullStyle && appVisible);
        boolean pill = canPill && !wantFull;
        // The notification stays silent whenever the pill can be the face, so no grey
        // card ever pops over another app.
        boolean quiet = canPill || (wantFull && !locked && appVisible);
        CallNotifier.showIncoming(s, info.name, info.number, bmp, wantFull, locked, quiet, pill);
        if (wantFull) {
            // Ask for the screen directly as well as through the full-screen intent: the
            // intent is the system's route, this is ours, and either one showing is enough.
            // Locked, the activity declares showWhenLocked so it draws over the keyguard.
            try {
                Intent ring = new Intent(s, IncomingCallActivity.class);
                ring.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                s.startActivity(ring);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void onCallRemoved(InCallService s, Call c) {
        CallInfo info = find(c);
        if (info != null) infos.remove(info);
        if (info == waiting) waiting = null;
        if (info == active) {
            active = null;
            for (CallInfo i : infos) {
                if (i.state != Call.STATE_DISCONNECTED && i.state != Call.STATE_DISCONNECTING) {
                    active = i;
                    break;
                }
            }
        }
        if (infos.isEmpty()) {
            CallOverlay.hide(s);
            CallOverlay.reset();
            CallNotifier.cancelAll(s);
            notifyListeners(Call.STATE_DISCONNECTED);
        } else {
            notifyListeners(active != null ? active.state : Call.STATE_DISCONNECTED);
        }
    }

    private static final Call.Callback callback = new Call.Callback() {
        @Override
        public void onChildrenChanged(Call c, List<Call> children) {
            syncConference();
            notifyListeners(Call.STATE_ACTIVE);
        }

        @Override
        public void onStateChanged(Call c, int state) {
            CallInfo info = find(c);
            if (info == null) return;
            info.state = state;
            if (state == Call.STATE_ACTIVE) {
                if (info == waiting) {
                    // The waiting call was answered: it is the live call now.
                    active = info;
                    waiting = null;
                }
                if (info.connectAt == 0) info.connectAt = System.currentTimeMillis();
                if (appCtx != null) {
                    CallNotifier.cancelIncoming(appCtx);
                    CallNotifier.showOngoing(appCtx, info.name, info.number, info.connectAt);
                    // In banner style the answered call turns into the pill (speaker and
                    // timer) and the phone stays where it is; opening the full screen here
                    // is what used to make the pill vanish the moment he answered.
                    if (!inCallVisible && !CallOverlay.bannerStyle(appCtx)) showInCall(appCtx);
                }
            } else if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
                if (info == waiting) waiting = null;
                if (appCtx != null && active == info) CallNotifier.cancelAll(appCtx);
            } else if (state == Call.STATE_DIALING || state == Call.STATE_CONNECTING
                    || state == Call.STATE_SELECT_PHONE_ACCOUNT) {
                if (appCtx != null && !inCallVisible) {
                    if (CallOverlay.bannerStyle(appCtx) && CallOverlay.canShow(appCtx)) {
                        // Banner style: the pill is the call's face from the first second,
                        // and the shade gets nothing that pops.
                        CallOverlay.showOutgoing(appCtx, info.name, info.number);
                        CallNotifier.quietOngoing(appCtx, info.name, info.number, 0);
                    } else {
                        showInCall(appCtx);
                        // An answered incoming call goes RINGING -> DIALING; this notification
                        // carries a full-screen intent as the fallback when a start is refused.
                        CallNotifier.showAnswered(appCtx, info.name, info.number);
                    }
                    ensureVisible(appCtx);
                }
            } else if (state == Call.STATE_RINGING) {
                if (info != active && active != null) {
                    waiting = info;
                    if (!inCallVisible) showInCall(appCtx);
                } else if (appCtx != null) {
                    active = info;
                    ringing(appCtx, info);
                }
            }
            syncConference();
            notifyListeners(state);
        }
    };

    /** The merged call becomes the one on screen, so the end button ends all of it. */
    private static void syncConference() {
        CallInfo conf = conference();
        if (conf != null && active != conf) {
            active = conf;
            if (conf.connectAt == 0) conf.connectAt = System.currentTimeMillis();
        }
    }

    private static final android.os.Handler uiHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    /**
     * A call must never be visible only as a notification. When neither the full screen
     * nor the pill managed to come up (Android blocks an activity start from the
     * background), put the pill on screen instead of leaving him in the shade.
     */
    private static void ensureVisible(Context c) {
        if (c == null) return;
        uiHandler.postDelayed(() -> {
            try {
                if (inCallVisible || !hasCall()) return;
                if (CallOverlay.canShow(c)) {
                    if (getState() == Call.STATE_RINGING) {
                        CallOverlay.showIncoming(c, getName(), getNumber(), null);
                    } else if (getConnectAt() > 0) {
                        CallOverlay.showActive(c, getName(), getNumber(), getConnectAt());
                    } else {
                        CallOverlay.showOutgoing(c, getName(), getNumber());
                    }
                    // One face per call: the shade copy goes quiet while the pill is up.
                    CallNotifier.quietOngoing(c, getName(), getNumber(), getConnectAt());
                } else if (appCtx != null) {
                    // No overlay permission: make sure the notification is the loud kind.
                    CallNotifier.showOutgoing(appCtx, getName(), getNumber());
                }
            } catch (Throwable ignored) {
            }
        }, 800);
    }

    public static boolean answer() {
        if (active == null) return false;
        try {
            active.call.answer(VideoProfile.STATE_AUDIO_ONLY);
            if (appCtx != null) CallNotifier.cancelIncoming(appCtx);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Answers the waiting call, either ending or holding the one already up. */
    public static boolean answerWaiting(boolean endCurrent) {
        if (waiting == null) return false;
        CallInfo w = waiting;
        try {
            if (active != null) {
                try {
                    if (endCurrent) active.call.disconnect();
                    else active.call.hold();
                } catch (Throwable ignored) {
                }
            }
            w.call.answer(VideoProfile.STATE_AUDIO_ONLY);
            active = w;
            waiting = null;
            if (appCtx != null) {
                CallNotifier.cancelIncoming(appCtx);
                CallNotifier.showOngoing(appCtx, w.name, w.number,
                        w.connectAt > 0 ? w.connectAt : System.currentTimeMillis());
            }
            notifyListeners(Call.STATE_ACTIVE);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void rejectWaiting() {
        if (waiting == null) return;
        try {
            waiting.call.reject(false, null);
        } catch (Throwable ignored) {
        }
        waiting = null;
        notifyListeners(active != null ? active.state : Call.STATE_DISCONNECTED);
    }

    public static void reject() {
        if (active == null) return;
        try {
            active.call.reject(false, null);
        } catch (Throwable ignored) {
        }
        if (appCtx != null) CallNotifier.cancelAll(appCtx);
    }

    public static void hangup() {
        CallInfo conf = conference();
        if (conf != null) {
            try {
                conf.call.disconnect();
            } catch (Throwable ignored) {
            }
        } else if (active != null) {
            try {
                active.call.disconnect();
            } catch (Throwable ignored) {
            }
        } else {
            return;
        }
        if (appCtx != null) CallNotifier.cancelAll(appCtx);
    }

    public static boolean toggleMute() {
        muted = !muted;
        try {
            AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) am.setMicrophoneMute(muted);
        } catch (Throwable ignored) {
        }
        return muted;
    }

    public static boolean toggleSpeaker() {
        speaker = !speaker;
        try {
            if (service != null) {
                service.setAudioRoute(speaker ? CallAudioState.ROUTE_SPEAKER : CallAudioState.ROUTE_EARPIECE);
            }
        } catch (Throwable ignored) {
        }
        try {
            AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) am.setSpeakerphoneOn(speaker);
        } catch (Throwable ignored) {
        }
        return speaker;
    }

    public static boolean isMuted() { return muted; }
    public static boolean isSpeaker() { return speaker; }
    public static boolean hasCall() { return !infos.isEmpty(); }

    /** True while at least one call is not yet disconnected. */
    public static boolean hasLiveCall() {
        for (CallInfo i : infos) {
            if (i.state != Call.STATE_DISCONNECTED && i.state != Call.STATE_DISCONNECTING) return true;
        }
        return false;
    }

    public static boolean isWifiCall() {
        try {
            if (active == null || active.call == null) return false;
            android.telecom.Call.Details d = active.call.getDetails();
            return d != null && d.hasProperty(Call.Details.PROPERTY_WIFI);
        } catch (Throwable t) {
            return false;
        }
    }
    public static boolean hasWaiting() { return waiting != null; }

    public static void dtmf(char c) {
        if (active == null) return;
        try {
            active.call.playDtmfTone(c);
        } catch (Throwable ignored) {
        }
    }

    public static boolean isHeld() {
        return active != null && active.state == Call.STATE_HOLDING;
    }

    public static volatile String lastHoldError = null;

    public static boolean toggleHold() {
        lastHoldError = null;
        if (active == null) {
            lastHoldError = "no call";
            return false;
        }
        try {
            if (active.state == Call.STATE_HOLDING) active.call.unhold();
            else active.call.hold();
            return true;
        } catch (Throwable t) {
            lastHoldError = t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " " + t.getMessage());
            return false;
        }
    }

    private static final android.os.Handler holdHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    /**
     * One tap has to hold, so a tap that lands while the call is still settling (right
     * after answering, or while the network switches to hold) is retried for a moment
     * instead of doing nothing.
     */
    private static boolean holdPending = false;
    private static boolean holdPendingValue = false;
    private static long holdPendingAt = 0;

    public static void requestHold() {
        lastHoldError = null;
        holdPendingValue = !isHeld();
        holdPending = true;
        holdPendingAt = android.os.SystemClock.uptimeMillis();
        attemptHold(0);
    }

    /**
     * What the Hold chip should show. The tap's intent holds until the call itself
     * confirms it, so a slow network callback cannot make the button look dead; after a
     * few seconds the real state wins so it can never lie for long.
     */
    public static boolean isHeldForUi() {
        if (holdPending) {
            if (isHeld() == holdPendingValue) {
                holdPending = false;
                return isHeld();
            }
            if (android.os.SystemClock.uptimeMillis() - holdPendingAt < 4000) {
                return holdPendingValue;
            }
            holdPending = false;
        }
        return isHeld();
    }

    private static void attemptHold(final int attempt) {
        if (active == null) {
            lastHoldError = "no call";
            return;
        }
        boolean ready = active.state == Call.STATE_ACTIVE || active.state == Call.STATE_HOLDING;
        if (ready) {
            if (toggleHold()) {
                notifyListeners(active.state);
                return;
            }
        }
        if (attempt < 8) {
            holdHandler.postDelayed(() -> attemptHold(attempt + 1), 300);
        }
    }

    public static int getState() { return active != null ? active.state : -1; }
    public static String getName() { return active != null ? active.name : ""; }
    public static String getNumber() { return active != null ? active.number : ""; }
    public static String getPhotoUri() { return active != null ? active.photoUri : null; }
    public static long getContactId() { return active != null ? active.contactId : -1; }
    public static long getConnectAt() { return active != null ? active.connectAt : 0; }

    public static String getWaitingName() { return waiting != null ? waiting.name : ""; }
    public static String getWaitingNumber() { return waiting != null ? waiting.number : ""; }
    public static String getWaitingPhotoUri() { return waiting != null ? waiting.photoUri : null; }
    public static long getWaitingContactId() { return waiting != null ? waiting.contactId : -1; }

    /** The conference call, once two calls have been merged. */
    public static CallInfo conference() {
        for (CallInfo i : infos) {
            if (i.state == Call.STATE_DISCONNECTED || i.state == Call.STATE_DISCONNECTING) continue;
            try {
                List<Call> ch = i.call.getChildren();
                if (ch != null && !ch.isEmpty()) return i;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static boolean isConference() { return conference() != null; }

    /** True for a leg that belongs to a conference, not a call of its own. */
    private static boolean isConferenceChild(CallInfo i) {
        try {
            return i.call.getParent() != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean sameNumber(String a, String b) {
        String x = a == null ? "" : a.replaceAll("[^0-9]", "");
        String y = b == null ? "" : b.replaceAll("[^0-9]", "");
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.length() > 9) x = x.substring(x.length() - 9);
        if (y.length() > 9) y = y.substring(y.length() - 9);
        return x.equals(y);
    }

    /**
     * Everyone on the conference, each with their own name, number and photo.
     * The legs are the children; some networks hand the conference its own number as
     * well, so it is only added when it is a real person we do not already have.
     */
    public static List<CallInfo> conferenceMembers() {
        List<CallInfo> out = new ArrayList<>();
        CallInfo c = conference();
        if (c == null) return out;
        try {
            for (Call ch : c.call.getChildren()) {
                CallInfo ci = find(ch);
                if (ci == null) {
                    ci = new CallInfo();
                    ci.call = ch;
                    try {
                        ci.state = ch.getState();
                    } catch (Throwable ignored) {
                    }
                    infos.add(ci);
                }
                if (ci.number == null || ci.number.isEmpty()) {
                    try {
                        fill(ci, appCtx);
                    } catch (Throwable ignored) {
                    }
                }
                out.add(ci);
            }
        } catch (Throwable ignored) {
        }
        if (c.number != null && !c.number.trim().isEmpty()) {
            boolean dup = false;
            for (CallInfo m : out) if (sameNumber(m.number, c.number)) dup = true;
            if (!dup) out.add(0, c);
        }
        return out;
    }


    /** The other live call, if there is one (held or waiting). */
    private static CallInfo otherLive() {
        for (CallInfo i : infos) {
            if (i != active && i.state != Call.STATE_DISCONNECTED
                    && i.state != Call.STATE_DISCONNECTING && !isConferenceChild(i)) {
                return i;
            }
        }
        return null;
    }

    public static boolean hasOther() { return otherLive() != null; }

    public static String getOtherName() {
        CallInfo o = otherLive();
        return o != null ? o.name : "";
    }

    public static String getOtherNumber() {
        CallInfo o = otherLive();
        return o != null ? o.number : "";
    }

    public static boolean isOtherHeld() {
        CallInfo o = otherLive();
        return o != null && o.state == Call.STATE_HOLDING;
    }

    /** Swap: put the call on screen on hold and bring the other one back. */
    public static boolean swap() {
        CallInfo o = otherLive();
        if (active == null || o == null) return false;
        try {
            if (active.state == Call.STATE_ACTIVE) active.call.hold();
        } catch (Throwable ignored) {
        }
        try {
            o.call.unhold();
        } catch (Throwable ignored) {
        }
        active = o;
        notifyListeners(Call.STATE_ACTIVE);
        return true;
    }

    /** Merge the two calls into one conference. Needs a carrier that allows it. */
    public static boolean merge() {
        CallInfo o = otherLive();
        if (active == null || o == null) return false;
        try {
            active.call.conference(o.call);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Really places a second outgoing call, holding the one that is up. */
    public static boolean addCall(Context c, String number) {
        try {
            if (c == null || number == null || number.trim().isEmpty()) return false;
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            if (tm == null) return false;
            if (active != null && active.state == Call.STATE_ACTIVE) {
                try {
                    active.call.hold();
                } catch (Throwable ignored) {
                }
            }
            Bundle extras = new Bundle();
            extras.putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, speaker);
            tm.placeCall(Uri.fromParts("tel", number.trim(), null), extras);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Context ctx() { return appCtx; }

    public static void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    private static void notifyListeners(int state) {
        List<Listener> copy = new ArrayList<>(listeners);
        for (Listener l : copy) {
            try {
                l.onCallChanged(state);
            } catch (Throwable ignored) {
            }
        }
    }
}
