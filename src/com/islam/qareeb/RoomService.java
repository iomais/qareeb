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
    static final String ACTION_FINISH = "com.islam.qareeb.FINISH";
    static final String CH = "qareeb_room";
    static final String PREFS = "qareeb";
    static final String KEY_EXITED = "exited";

    static RoomService instance;
    static Net net;
    static AudioEngine audio;
    static String myName = "";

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

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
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
            NotificationChannel ch = new NotificationChannel(CH, "الغرفة", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH)
                : new Notification.Builder(this);
        Intent stop = new Intent(this, RoomService.class).setAction(ACTION_STOP);
        int sflags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) sflags |= PendingIntent.FLAG_IMMUTABLE;
        b.addAction(0, "خروج", PendingIntent.getService(this, 1, stop, sflags));
        b.setContentTitle("قريب")
                .setContentText("إنت في الغرفة — النص والكلام شغالين")
                .setSmallIcon(R.drawable.ic_stat_qareeb)
                .setOngoing(true)
                .setContentIntent(pi);
        return b.build();
    }

    @Override public void onDestroy() {
        try { if (net != null) net.stop(); } catch (Exception ignored) {}
        try { if (audio != null) audio.stop(); } catch (Exception ignored) {}
        net = null;
        audio = null;
        instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
