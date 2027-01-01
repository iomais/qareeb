package com.islam.qareeb;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * The room ring: the phone's own ringtone plus vibration, running until the
 * sender lets go of the bell. A hard stop after MAX_MS makes sure a lost
 * "stop" packet can never leave a device ringing forever.
 */
public class Ring {

    private static final long MAX_MS = 20000;
    private static final long[] PATTERN = {0, 400, 250, 400, 250, 400, 250, 400, 250, 400};

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Runnable STOP = new Runnable() {
        @Override public void run() { stop(); }
    };

    private static Vibrator vib;
    private static MediaPlayer mp;
    private static boolean ringing;

    public static synchronized void start(final Context ctx) {
        if (ctx == null || ringing) return;
        ringing = true;
        final Context app = ctx.getApplicationContext();
        H.post(new Runnable() {
            @Override public void run() {
                vibrate(app);
                playTone(app);
                H.removeCallbacks(STOP);
                H.postDelayed(STOP, MAX_MS);
            }
        });
    }

    public static synchronized void stop() {
        ringing = false;
        H.removeCallbacks(STOP);
        H.post(new Runnable() {
            @Override public void run() {
                stopVibration();
                stopTone();
            }
        });
    }

    private static void vibrate(Context c) {
        try {
            vib = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (vib == null || !vib.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                vib.vibrate(VibrationEffect.createWaveform(PATTERN, 0));
            } else {
                vib.vibrate(PATTERN, 0);
            }
        } catch (Throwable ignored) {}
    }

    private static void stopVibration() {
        try { if (vib != null) vib.cancel(); } catch (Throwable ignored) {}
        vib = null;
    }

    private static void playTone(Context c) {
        stopTone();
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        // the owner's own ring tone, shipped in res/raw and looped while the bell is held
        try {
            MediaPlayer p = new MediaPlayer();
            p.setAudioAttributes(attrs);
            android.content.res.AssetFileDescriptor afd = c.getResources().openRawResourceFd(R.raw.ring);
            p.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            p.setLooping(true);
            p.prepare();
            p.seekTo(0);
            p.start();
            mp = p;
            return;
        } catch (Throwable ignored) {}
        // fallback: the phone's own ring tone
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            if (uri == null) return;
            MediaPlayer p = new MediaPlayer();
            p.setAudioAttributes(attrs);
            p.setDataSource(c, uri);
            p.setLooping(true);
            p.prepare();
            p.seekTo(0);
            p.start();
            mp = p;
        } catch (Throwable ignored) {}
    }

    private static void stopTone() {
        MediaPlayer old = mp;
        mp = null;
        if (old == null) return;
        try { if (old.isPlaying()) old.stop(); } catch (Throwable ignored) {}
        try { old.reset(); } catch (Throwable ignored) {}
        try { old.release(); } catch (Throwable ignored) {}
    }
}
