package com.islam.qareeb;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/** Keeps the room (network + microphone) alive while the app is in the background. */
public class RoomService extends Service {

    static final int NOTIF_ID = 41;
    static final String ACTION_STOP = "com.islam.qareeb.STOP";
    static final String ACTION_FINISH = "com.islam.qareeb.FINISH";
    static final String CH = "qareeb_room";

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

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            sendBroadcast(new Intent(ACTION_FINISH));
            try { if (net != null) net.stop(); } catch (Throwable ignored) {}
            try { if (audio != null) audio.stop(); } catch (Throwable ignored) {}
            net = null;
            audio = null;
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            startForeground(NOTIF_ID, buildNotification());
        } catch (Throwable e) {
            android.util.Log.e("Qareeb", "startForeground failed", e);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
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
                .setSmallIcon(R.mipmap.ic_launcher)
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
