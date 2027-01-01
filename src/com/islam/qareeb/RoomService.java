package com.islam.qareeb;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;

/** Keeps the room (network + microphone) alive while the app is in the background. */
public class RoomService extends Service {

    static final int NOTIF_ID = 41;
    static final String ACTION_STOP = "com.islam.qareeb.STOP";
    static final String ACTION_TALK = "com.islam.qareeb.TALK";
    static final String ACTION_RING = "com.islam.qareeb.RING";
    static final String ACTION_FINISH = "com.islam.qareeb.FINISH";
    static final String CH = "qareeb_room_v2";      // a fresh id: importance cannot be raised on an existing channel
    static final String CH_OLD = "qareeb_room";
    static final int LOCK_NOTIF_ID = 42;
    static final String PREFS = "qareeb";
    static final String KEY_EXITED = "exited";

    static RoomService instance;
    static Net net;
    static AudioEngine audio;
    static String myName = "";

    /** what the notification says right now, and the two buttons it offers */
    static volatile boolean talking, ringing;
    static Runnable onTalkToggle, onRingToggle;

    /** The screen owns the mic and the bell, so it hands the notification buttons these two actions. */
    static void bindActions(Runnable talk, Runnable ring) {
        onTalkToggle = talk;
        onRingToggle = ring;
    }

    static void setTalking(Context c, boolean on) {
        if (talking == on) return;
        talking = on;
        refresh(c);
    }

    static void setRinging(Context c, boolean on) {
        if (ringing == on) return;
        ringing = on;
        refresh(c);
    }

    /** Redraws the ongoing notification with the current state (lock screen included). */
    static void refresh(Context c) {
        RoomService s = instance;
        if (s == null || c == null) return;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, s.buildNotification());
        } catch (Throwable ignored) {}
    }

    static void start(Context c, String name) {
        myName = name;
        Intent i = new Intent(c, RoomService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, RoomService.class));
    }

    /** True after the user closed the app from the notification or the header button. */
    static boolean exited(Context c) {
        try {
            return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_EXITED, false);
        } catch (Throwable e) {
            return false;
        }
    }

    static void clearExited(Context c) {
        try {
            c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_EXITED, false).commit();
        } catch (Throwable ignored) {}
    }

    /**
     * The one way to close the app: stop the room (network + mic), drop the
     * notification, close the screen if it is open, and leave a marker so the
     * next launch does not silently rejoin the room.
     */
    static void exitEverything(Context c) {
        try {
            c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_EXITED, true).commit();
        } catch (Throwable ignored) {}
        try { if (net != null) net.stop(); } catch (Throwable ignored) {}
        try { if (audio != null) audio.stop(); } catch (Throwable ignored) {}
        net = null;
        audio = null;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Throwable ignored) {}
        MainActivity.closeIfOpen();
        try { c.stopService(new Intent(c, RoomService.class)); } catch (Throwable ignored) {}
        // nothing may keep the room alive after an explicit exit
        try {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    // if the screen is back on screen the user reopened the app: leave it alone
                    if (MainActivity.current == null) Process.killProcess(Process.myPid());
                }
            }, 500);
        } catch (Throwable ignored) {}
    }

    private int lockSeq = 0;
    private final android.content.BroadcastReceiver screenOff = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) showLockOverlay();
        }
    };

    /**
     * Posting a notification while the screen is off is what makes the system launch the
     * full-screen intent, so the two circles appear on the lock screen without a tap.
     */
    void showLockOverlay() {
        if (exited(this)) return;
        try {
            final int id = LOCK_NOTIF_ID + (++lockSeq % 5);
            final NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            nm.notify(id, buildNotification());
            // the activity has launched by now: drop the extra notification so the shade stays clean
            new Handler(getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() { try { nm.cancel(id); } catch (Throwable ignored) {} }
            }, 2500);
        } catch (Throwable ignored) {}
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        createChannel();
        try {
            registerReceiver(screenOff, new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF));
        } catch (Throwable ignored) {}
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_TALK.equals(intent.getAction())) {
            Runnable r = onTalkToggle;
            if (r != null) r.run();
            else launchApp();          // the screen is closed: nothing to toggle, so bring it back
            return START_STICKY;
        }
        if (intent != null && ACTION_RING.equals(intent.getAction())) {
            Runnable r = onRingToggle;
            if (r != null) r.run();
            else launchApp();
            return START_STICKY;
        }
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            sendBroadcast(new Intent(ACTION_FINISH));
            exitEverything(this);
            try { stopForeground(true); } catch (Throwable ignored) {}
            stopSelf();
            return START_NOT_STICKY;
        }
        // a null intent means the system restarted us after killing the process:
        // bring the screen back so the room reconnects by itself
        if (intent == null && !exited(this)) launchApp();
        try {
            startForeground(NOTIF_ID, buildNotification());
        } catch (Throwable e) {
            android.util.Log.e("Qareeb", "startForeground failed", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    /** Opens the room screen from the background (best effort; the notification stays either way). */
    private void launchApp() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        // swiping the app out of recents must not end the room
        if (exited(this)) return;
        launchApp();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            // HIGH is what lets the system launch the full-screen intent (the two circles);
            // sound and vibration are switched off so the constant state updates stay silent
            NotificationChannel ch = new NotificationChannel(CH, "الغرفة", NotificationManager.IMPORTANCE_HIGH);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
            try { nm.deleteNotificationChannel(CH_OLD); } catch (Throwable ignored) {}
        }
    }

    private Notification buildNotification() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, LockActivity.class), flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH)
                : new Notification.Builder(this);
        String line = ringing ? "الرنين شغال — كل الأجهزة بترن"
                : talking ? "بيتكلم دلوقتي"
                : "إنت في الغرفة — النص والكلام شغالين";
        b.setContentTitle("قريب")
                .setContentText(line)
                .setSmallIcon(R.drawable.ic_stat_qareeb)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true);
        return b.build();
    }

    @Override public void onDestroy() {
        try { unregisterReceiver(screenOff); } catch (Throwable ignored) {}
        try { if (net != null) net.stop(); } catch (Exception ignored) {}
        try { if (audio != null) audio.stop(); } catch (Exception ignored) {}
        net = null;
        audio = null;
        instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
