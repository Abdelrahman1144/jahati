package com.jahati.phone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

public class CallNotifier {

    /** The last notification failure, shown in the app's own health text. */
    public static volatile String lastError = null;

    private static void note(String where, Throwable t) {
        try {
            lastError = where + ": " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " (" + t.getMessage() + ")");
        } catch (Throwable ignored) {
        }
    }

    public static final String CH_INCOMING = "jahati_incoming_v3";
    public static final String CH_ONGOING = "jahati_ongoing_v3";
    /** Silent channel used only to carry the full-screen intent, so it never heads-up. */
    public static final String CH_FSI = "jahati_fsi_v3";
    /** Heads-up used only for the pill when the overlay permission is missing. */
    public static final String CH_ACTIVE = "jahati_active_v4";
    public static final int ID_INCOMING = 1001;
    public static final int ID_ONGOING = 1002;

    public static void ensureChannels(Context ctx) {
        T.bind(ctx);
        try {
            ensureChannelsNow(ctx);
        } catch (Throwable t) {
            note("channels", t);
        }
    }

    private static void ensureChannelsNow(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel in = new NotificationChannel(CH_INCOMING, T.of("المكالمات الواردة"), NotificationManager.IMPORTANCE_HIGH);
        in.setDescription(T.of("بطاقة المكالمة الواردة مع أزرار الرد والرفض والرسالة"));
        in.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        in.enableVibration(true);
        in.setVibrationPattern(new long[]{0, 400, 300, 400});
        Uri ring = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        if (ring != null) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            in.setSound(ring, attrs);
        }
        nm.createNotificationChannel(in);

        NotificationChannel on = new NotificationChannel(CH_ONGOING, T.of("المكالمة الجارية"),
                NotificationManager.IMPORTANCE_DEFAULT);
        on.setShowBadge(false);
        // Public on the lock screen: a live call must show its name and buttons there,
        // not a collapsed "1 notification".
        on.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        on.setSound(null, null);
        on.enableVibration(false);
        nm.createNotificationChannel(on);

        NotificationChannel act = new NotificationChannel(CH_ACTIVE, T.of("بيل المكالمة"),
                NotificationManager.IMPORTANCE_HIGH);
        act.setDescription(T.of("بيل المكالمة الجارية"));
        act.setShowBadge(false);
        act.setSound(null, null);
        act.enableVibration(false);
        act.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(act);

        NotificationChannel fsi = new NotificationChannel(CH_FSI, T.of("شاشة المكالمة"), NotificationManager.IMPORTANCE_LOW);
        fsi.setDescription(T.of("تشغيل شاشة المكالمة الواردة من غير بانر"));
        fsi.setShowBadge(false);
        fsi.setSound(null, null);
        fsi.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(fsi);
        try {
            nm.deleteNotificationChannel("jahati_incoming");
            nm.deleteNotificationChannel("jahati_ongoing");
            nm.deleteNotificationChannel("jahati_fsi");
            nm.deleteNotificationChannel("jahati_incoming_v2");
            nm.deleteNotificationChannel("jahati_ongoing_v2");
            nm.deleteNotificationChannel("jahati_fsi_v2");
        } catch (Throwable ignored) {
        }
        }

    private static PendingIntent action(Context ctx, String act, int code) {
        Intent i = new Intent(ctx, CallActionReceiver.class).setAction(act);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(ctx, code, i, flags);
    }

    private static PendingIntent activity(Context ctx, Class<?> cls, int code, boolean fullScreen) {
        Intent i = new Intent(ctx, cls);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (fullScreen) i.putExtra("fromBanner", true);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(ctx, code, i, flags);
    }

    /**
     * @param fullScreen true when the full call screen is (or will be) on display. The
     *                   notification then goes on the silent channel and only carries the
     *                   full-screen intent, so the phone never shows a banner and the full
     *                   screen at the same time.
     */
    public static void showIncoming(Context ctx, String name, String number, Bitmap photo,
                                    boolean fullScreen, boolean locked, boolean quiet) {
        showIncoming(ctx, name, number, photo, fullScreen, locked, quiet, false);
    }

    public static void showIncoming(Context ctx, String name, String number, Bitmap photo,
                                    boolean fullScreen, boolean locked, boolean quiet,
                                    boolean pill) {
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        final String title = name == null || name.trim().isEmpty() ? number : name;
        PendingIntent decline = action(ctx, CallActionReceiver.ACTION_DECLINE, 31);
        PendingIntent answer = action(ctx, CallActionReceiver.ACTION_ANSWER, 33);

        // The pill as our own overlay window: no notification card around it at all.
        if (pill && CallOverlay.willShow(ctx)) {
            CallOverlay.showIncoming(ctx, title, number, photo);
            quietCall(ctx, nm, title, number, photo, decline, answer, fullScreen);
            return;
        }

        if (!fullScreen && CallOverlay.willShow(ctx)) {
            CallOverlay.showIncoming(ctx, title, number, photo);
            quietCall(ctx, nm, title, number, photo, decline, answer, false);
            return;
        }

        // The banner he asked for: our own pill (avatar, name over number, green answer,
        // red decline) instead of the system call card. CallStyle below stays as the
        // fallback for the full-screen case and for anything this fails on.
        if (!fullScreen && !quiet && Build.VERSION.SDK_INT >= 24) {
            try {
                android.widget.RemoteViews rv = banner(ctx, title, number, photo, decline, answer);
                Notification.Builder bb = new Notification.Builder(ctx, CH_INCOMING);
                bb.setCustomContentView(rv)
                        .setCustomHeadsUpContentView(rv)
                        .setSmallIcon(R.drawable.ic_call)
                        .setCategory(Notification.CATEGORY_CALL)
                        .setPriority(Notification.PRIORITY_MAX)
                        .setOngoing(true)
                        .setAutoCancel(false)
                        .setVisibility(Notification.VISIBILITY_PUBLIC)
                        .setColor(Theme.accent(ctx))
                        .setContentIntent(activity(ctx, IncomingCallActivity.class, 20, true))
                        .setShowWhen(false);
                nm.notify(ID_INCOMING, bb.build());
                lastError = null;
                return;
            } catch (Throwable t) {
                note("banner", t);
            }
        }

        // Android 12 and newer: the system call style draws the one red Decline and one
        // green Answer, big, with the photo and the name. Its labels follow the phone's
        // language (English here), which is exactly what his reference shows. No extra
        // actions are added: adding our own on top is what once produced three buttons.
        if (Build.VERSION.SDK_INT >= 31) {
            Notification.Builder b = new Notification.Builder(ctx, quiet ? CH_FSI : CH_INCOMING);
            android.app.Person person = new android.app.Person.Builder()
                    .setName(title)
                    .setImportant(true)
                    .setUri("tel:" + (number == null ? "" : number))
                    .build();
            b.setStyle(Notification.CallStyle.forIncomingCall(person, decline, answer))
                    .setSmallIcon(R.drawable.ic_call)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setColor(0xFF2ECC71)
                    .setContentIntent(activity(ctx, IncomingCallActivity.class, 20, true));
            if (photo != null) b.setLargeIcon(photo);
            if (fullScreen) b.setFullScreenIntent(activity(ctx, IncomingCallActivity.class, 21, true), true);
            try {
                nm.notify(ID_INCOMING, b.build());
                lastError = null;
                return;
            } catch (Throwable t) {
                // The system call style failed on this phone: a call must never be
                // invisible, so fall through to the plain notification below.
                note("notification", t);
            }
        }

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, quiet ? CH_FSI : CH_INCOMING)
                : new Notification.Builder(ctx);

        // Older Android: the iPhone-style capsule banner with two round buttons.
        try {
            if (fullScreen || quiet) throw new IllegalStateException("no banner here");
            android.widget.RemoteViews rv = new android.widget.RemoteViews(ctx.getPackageName(),
                    R.layout.notification_incoming);
            rv.setTextViewText(R.id.nName, title);
            rv.setTextViewText(R.id.nSub, number);
            Bitmap round = photo;
            if (round == null) round = Ui.letterAvatar(title, number, 140);
            rv.setImageViewBitmap(R.id.nPhoto, round);
            rv.setOnClickPendingIntent(R.id.nDecline, decline);
            rv.setOnClickPendingIntent(R.id.nAnswer, answer);
            b.setCustomContentView(rv);
            b.setCustomHeadsUpContentView(rv);
        } catch (Throwable ignored) {
        }

        b.setContentTitle(title)
                .setContentText(T.of("مكالمة واردة · ") + number)
                .setSmallIcon(R.drawable.ic_call)
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setOngoing(true)
                .setAutoCancel(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(0xFF2ECC71)
                .setContentIntent(activity(ctx, IncomingCallActivity.class, 20, true))
                .addAction(new Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_end), T.of("رفض"),
                        decline).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(ctx, R.drawable.ic_call), T.of("رد"),
                        answer).build());

        if (fullScreen) {
            b.setFullScreenIntent(activity(ctx, IncomingCallActivity.class, 21, true), true);
        }
        if (Build.VERSION.SDK_INT >= 26 && !fullScreen && !quiet) {
            b.setColorized(true);
        }
        if (photo != null) {
            b.setLargeIcon(photo);
        }
        try {
            nm.notify(ID_INCOMING, b.build());
        } catch (Throwable ignored) {
        }
    }

    /**
     * Posted the moment an outgoing call starts, with a full-screen intent, so the
     * in-call screen always comes up even when the app cannot start an activity directly.
     */
    public static void showOutgoing(Context ctx, String name, String number) {
        ensureChannels(ctx);
        T.sync(ctx);
        // When the phone lets us draw the pill, the pill is the only face a call has:
        // a loud heads-up here is what used to appear next to it (or instead of it).
        if (CallOverlay.canShow(ctx)) {
            quietOngoing(ctx, name, number, 0);
            return;
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        final String title = name == null || name.trim().isEmpty() ? number : name;
        PendingIntent open = activity(ctx, InCallActivity.class, 41, false);
        PendingIntent end = action(ctx, CallActionReceiver.ACTION_HANGUP, 63);
        // High importance and silent: while the screen is unlocked the system will not
        // launch a full-screen intent, it pops the notification instead, so this is what
        // has to be visible. A normal-importance channel just sat silently in the shade.
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CH_ACTIVE)
                : new Notification.Builder(ctx);
        if (Build.VERSION.SDK_INT >= 31) {
            android.app.Person person = new android.app.Person.Builder()
                    .setName(title)
                    .setImportant(true)
                    .setUri("tel:" + (number == null ? "" : number))
                    .build();
            b.setStyle(Notification.CallStyle.forOngoingCall(person, end));
        }
        b.setContentTitle(title)
                .setContentText(T.of("بيتصل… اضغط لشاشة المكالمة"))
                .setSmallIcon(R.drawable.ic_call)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setFullScreenIntent(activity(ctx, InCallActivity.class, 42, true), true)
                .setColor(Theme.accent(ctx));
        if (Build.VERSION.SDK_INT >= 26) b.setColorized(true);
        try {
            nm.notify(ID_ONGOING, b.build());
        } catch (Throwable ignored) {
        }
    }


    /**
     * Right after an incoming call is answered: a notification whose full-screen intent
     * opens the in-call screen. Used as the fallback when a plain startActivity is
     * refused because the app is in the background.
     */
    public static void showAnswered(Context ctx, String name, String number) {
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CH_ONGOING)
                : new Notification.Builder(ctx);
        b.setContentTitle(name == null || name.trim().isEmpty() ? number : name)
                .setContentText(T.of("المكالمة جارية · اضغط لشاشة المكالمة"))
                .setSmallIcon(R.drawable.ic_call)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(activity(ctx, InCallActivity.class, 51, false))
                .setFullScreenIntent(activity(ctx, InCallActivity.class, 52, true), true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(0xFF2ECC71);
        if (Build.VERSION.SDK_INT >= 26) b.setColorized(true);
        try {
            nm.notify(ID_ONGOING, b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void showOngoing(Context ctx, String name, String number, long since) {
        ensureChannels(ctx);
        // Banner style: our own overlay pill carries the call. When the full screen is
        // open the pill steps aside, but the notification still stays quiet so no card
        // ever lands on top of the call screen.
        if (CallOverlay.bannerStyle(ctx) && CallOverlay.canShow(ctx)) {
            if (CallManager.inCallVisible) {
                CallOverlay.hide(ctx);
            } else {
                CallOverlay.showActive(ctx, name, number, since);
            }
            quietOngoing(ctx, name, number, since);
            return;
        }
        if (wantBanner(ctx)) {
            showActiveBanner(ctx, name, number, since);
            return;
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CH_ONGOING)
                : new Notification.Builder(ctx);
        // Compact capsule while the call is running: photo, name, live timer.
        try {
            android.widget.RemoteViews rv = new android.widget.RemoteViews(ctx.getPackageName(),
                    R.layout.notification_call_capsule);
            String title = name == null || name.trim().isEmpty() ? number : name;
            rv.setTextViewText(R.id.cName, title);
            Bitmap round = null;
            try {
                String uri = CallManager.getPhotoUri();
                if (uri != null) round = Ui.circle(Ui.loadPhoto(ctx, uri, 120), 120);
            } catch (Throwable ignored) {
            }
            if (round == null) round = Ui.letterAvatar(title, number, 120);
            rv.setImageViewBitmap(R.id.cPhoto, round);
            // Chronometer counts from a SystemClock.elapsedRealtime() base, not wall clock.
            if (since > 0) {
                long base = android.os.SystemClock.elapsedRealtime()
                        - Math.max(0, System.currentTimeMillis() - since);
                rv.setOnClickPendingIntent(R.id.cSpeaker,
                    action(ctx, CallActionReceiver.ACTION_SPEAKER, 61));
            rv.setOnClickPendingIntent(R.id.cMute,
                    action(ctx, CallActionReceiver.ACTION_MUTE, 62));
            rv.setOnClickPendingIntent(R.id.cEnd,
                    action(ctx, CallActionReceiver.ACTION_HANGUP, 63));
            boolean spk = CallManager.isSpeaker();
            boolean mute = CallManager.isMuted();
            rv.setInt(R.id.cSpeaker, "setBackgroundResource",
                    spk ? R.drawable.bg_circle_accent : R.drawable.bg_frosted);
            rv.setInt(R.id.cMute, "setBackgroundResource",
                    mute ? R.drawable.bg_circle_accent : R.drawable.bg_frosted);
            rv.setInt(R.id.cSpeaker, "setImageAlpha", spk ? 255 : 190);
            rv.setInt(R.id.cMute, "setImageAlpha", mute ? 255 : 190);
            rv.setChronometer(R.id.cTimer, base, null, true);
            } else {
                rv.setOnClickPendingIntent(R.id.cSpeaker,
                    action(ctx, CallActionReceiver.ACTION_SPEAKER, 61));
            rv.setOnClickPendingIntent(R.id.cMute,
                    action(ctx, CallActionReceiver.ACTION_MUTE, 62));
            rv.setOnClickPendingIntent(R.id.cEnd,
                    action(ctx, CallActionReceiver.ACTION_HANGUP, 63));
            boolean spk = CallManager.isSpeaker();
            boolean mute = CallManager.isMuted();
            rv.setInt(R.id.cSpeaker, "setBackgroundResource",
                    spk ? R.drawable.bg_circle_accent : R.drawable.bg_frosted);
            rv.setInt(R.id.cMute, "setBackgroundResource",
                    mute ? R.drawable.bg_circle_accent : R.drawable.bg_frosted);
            rv.setInt(R.id.cSpeaker, "setImageAlpha", spk ? 255 : 190);
            rv.setInt(R.id.cMute, "setImageAlpha", mute ? 255 : 190);
            rv.setChronometer(R.id.cTimer, android.os.SystemClock.elapsedRealtime(), null, false);
                rv.setTextViewText(R.id.cTimer, T.of("جاري الاتصال"));
            }
            b.setCustomContentView(rv);
        } catch (Throwable ignored) {
        }
        b.setContentTitle(name)
                .setContentText(T.of("مكالمة جارية · اضغط للرجوع"))
                .setSmallIcon(R.drawable.ic_call)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(activity(ctx, InCallActivity.class, 40, false))
                // Pressing power during a call brings the call screen back over the lock.
                .setFullScreenIntent(activity(ctx, InCallActivity.class, 43, true), true)
                .setColor(0xFF2ECC71);
        if (Build.VERSION.SDK_INT >= 26) b.setColorized(true);
        if (since > 0) b.setWhen(since).setShowWhen(true);
        try {
            nm.notify(ID_ONGOING, b.build());
        } catch (Throwable t) {
            note("ongoing", t);
            // Last resort: a plain notification, no custom layout.
            try {
                Notification.Builder plain = Build.VERSION.SDK_INT >= 26
                        ? new Notification.Builder(ctx, CH_ONGOING)
                        : new Notification.Builder(ctx);
                plain.setContentTitle(name == null || name.trim().isEmpty() ? number : name)
                        .setContentText(T.of("مكالمة جارية"))
                        .setSmallIcon(R.drawable.ic_call)
                        .setCategory(Notification.CATEGORY_CALL)
                        .setOngoing(true)
                        .setVisibility(Notification.VISIBILITY_PUBLIC)
                        .setContentIntent(activity(ctx, InCallActivity.class, 44, false));
                nm.notify(ID_ONGOING, plain.build());
            } catch (Throwable t2) {
                note("ongoing-plain", t2);
            }
        }
    }

    /** Posted when he declines with "remind", so he has one tap back to the number. */
    public static void showCallback(Context ctx, String name, String number) {
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent call = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number == null ? "" : number)));
        call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(ctx, 55, call,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(ctx, CH_ONGOING)
                : new Notification.Builder(ctx);
        b.setContentTitle(T.of("تذكير: كلّم ") + (name == null || name.trim().isEmpty() ? number : name))
                .setContentText(T.of("دوس ترجع تكلمه"))
                .setSmallIcon(R.drawable.ic_call)
                .setCategory(Notification.CATEGORY_CALL)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pi);
        try {
            nm.notify(56, b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void cancelIncoming(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_INCOMING);
    }

    public static void cancelAll(Context ctx) {
        CallOverlay.hide(ctx);
        CallOverlay.reset();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.cancel(ID_INCOMING);
        nm.cancel(ID_ONGOING);
    }

    /** A ringing notification that never heads-up, so the overlay pill is all he sees. */
    private static void quietCall(Context ctx, NotificationManager nm, String title, String number,
                                  Bitmap photo, PendingIntent decline, PendingIntent answer,
                                  boolean fullScreen) {
        try {
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, CH_FSI)
                    : new Notification.Builder(ctx);
            if (Build.VERSION.SDK_INT >= 31) {
                android.app.Person person = new android.app.Person.Builder()
                        .setName(title)
                        .setImportant(true)
                        .setUri("tel:" + (number == null ? "" : number))
                        .build();
                b.setStyle(Notification.CallStyle.forIncomingCall(person, decline, answer));
            }
            b.setContentTitle(title)
                    .setContentText(T.of("مكالمة واردة"))
                    .setSmallIcon(R.drawable.ic_call)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setOnlyAlertOnce(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentIntent(activity(ctx, IncomingCallActivity.class, 20, true));
            if (photo != null) b.setLargeIcon(photo);
            if (fullScreen) {
                b.setFullScreenIntent(activity(ctx, IncomingCallActivity.class, 21, true), true);
            }
            nm.notify(ID_INCOMING, b.build());
            lastError = null;
        } catch (Throwable t) {
            note("quiet-call", t);
        }
    }

    /** The running call's notification while the pill is drawn as an overlay: silent, no card. */
    public static void quietOngoing(Context ctx, String name, String number, long since) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, CH_FSI)
                    : new Notification.Builder(ctx);
            b.setContentTitle(name == null || name.trim().isEmpty() ? number : name)
                    .setContentText(T.of("مكالمة جارية"))
                    .setSmallIcon(R.drawable.ic_call)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setOnlyAlertOnce(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentIntent(activity(ctx, InCallActivity.class, 40, false))
                    // Pressing power during a call still brings the call screen back.
                    .setFullScreenIntent(activity(ctx, InCallActivity.class, 43, true), true);
            if (since > 0) b.setWhen(since).setShowWhen(true);
            nm.notify(ID_ONGOING, b.build());
        } catch (Throwable t) {
            note("quiet-ongoing", t);
        }
    }

    /** Re-posts the ongoing capsule so the speaker and mute buttons show their state. */
    public static void refreshOngoing(Context ctx) {
        try {
            if (ctx == null || !CallManager.hasCall()) return;
            showOngoing(ctx, CallManager.getName(), CallManager.getNumber(),
                    CallManager.getConnectAt());
        } catch (Throwable ignored) {
        }
    }


    /**
     * The same pill while the call is running: the green button becomes the speaker toggle,
     * the red one ends the call, the timer replaces the number, and the pill itself opens
     * the full call screen.
     */
    public static void showActiveBanner(Context ctx, String name, String number, long since) {
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            int d = (int) ctx.getResources().getDisplayMetrics().density;
            String title = name == null || name.trim().isEmpty() ? (number == null ? "" : number) : name;
            android.widget.RemoteViews rv = new android.widget.RemoteViews(ctx.getPackageName(),
                    R.layout.notification_banner);
            rv.setTextViewText(R.id.nName, title);

            Bitmap photo = null;
            try {
                photo = Ui.callPhoto(ctx, CallManager.getContactId(), CallManager.getPhotoUri(),
                        CallManager.getNumber(), 140);
            } catch (Throwable ignored) {
            }
            rv.setImageViewBitmap(R.id.nAvatar, Ui.bannerAvatar(ctx, photo, 58 * d));

            boolean spk = CallManager.isSpeaker();
            rv.setImageViewBitmap(R.id.nAnswer, Ui.bannerButton(ctx,
                    spk ? Theme.accent(ctx) : 0xFF3A3F4B, R.drawable.ic_sf_speaker, false, 52 * d));
            rv.setImageViewBitmap(R.id.nDecline, Ui.bannerButton(ctx, 0xFFFF3B30,
                    R.drawable.ic_call, true, 52 * d));

            long base = android.os.SystemClock.elapsedRealtime()
                    - Math.max(0, System.currentTimeMillis() - since);
            if (since > 0) {
                rv.setChronometer(R.id.nSub, base, null, true);
            } else {
                rv.setTextViewText(R.id.nSub, T.of("جاري الاتصال"));
            }

            rv.setOnClickPendingIntent(R.id.nAnswer, action(ctx, CallActionReceiver.ACTION_SPEAKER, 61));
            rv.setOnClickPendingIntent(R.id.nDecline, action(ctx, CallActionReceiver.ACTION_HANGUP, 63));
            rv.setOnClickPendingIntent(R.id.bannerRoot, activity(ctx, InCallActivity.class, 40, false));

            Notification.Builder b = new Notification.Builder(ctx, CH_ACTIVE);
            b.setCustomContentView(rv)
                    .setCustomHeadsUpContentView(rv)
                    .setOnlyAlertOnce(true)
                    .setSmallIcon(R.drawable.ic_call)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setColor(Theme.accent(ctx))
                    .setShowWhen(false)
                    .setContentIntent(activity(ctx, InCallActivity.class, 40, false));
            nm.notify(ID_ONGOING, b.build());
            lastError = null;
        } catch (Throwable t) {
            note("active-banner", t);
            showOngoing(ctx, name, number, since);
        }
    }

    /** True when the running call should show the pill rather than the full screen. */
    public static boolean wantBanner(Context ctx) {
        try {
            boolean locked = false;
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) locked = km.isKeyguardLocked();
            return !locked && Prefs.MODE_BANNER.equals(Prefs.incomingMode(ctx));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Builds the pill: photo in a ring, bold name over the number, answer and decline. */
    private static android.widget.RemoteViews banner(Context ctx, String title, String number,
                                                     Bitmap photo, PendingIntent decline,
                                                     PendingIntent answer) {
        android.widget.RemoteViews rv = new android.widget.RemoteViews(ctx.getPackageName(),
                R.layout.notification_banner);
        int d = (int) (ctx.getResources().getDisplayMetrics().density);
        rv.setTextViewText(R.id.nName, title);
        rv.setTextViewText(R.id.nSub, number == null ? "" : number);
        rv.setImageViewBitmap(R.id.nAvatar, Ui.bannerAvatar(ctx, photo, 58 * d));
        rv.setImageViewBitmap(R.id.nAnswer,
                Ui.bannerButton(ctx, Theme.accent(ctx), R.drawable.ic_call, false, 52 * d));
        rv.setImageViewBitmap(R.id.nDecline,
                Ui.bannerButton(ctx, 0xFFFF3B30, R.drawable.ic_call, true, 52 * d));
        rv.setOnClickPendingIntent(R.id.nDecline, decline);
        rv.setOnClickPendingIntent(R.id.nAnswer, answer);
        rv.setOnClickPendingIntent(R.id.nAvatar, activity(ctx, IncomingCallActivity.class, 20, true));
        return rv;
    }
}
