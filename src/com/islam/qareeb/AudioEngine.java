package com.islam.qareeb;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.os.Build;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;

/** Live voice: 16 kHz mono PCM, 20 ms frames, one playback track per speaker. */
public class AudioEngine {

    public interface Sink { void onFrame(byte[] pcm, int len); }

    public static final int SR = 16000;
    public static final int FRAME = 320; // 20 ms

    private AudioRecord rec;
    private Thread capThread;
    private volatile boolean running;
    private volatile boolean openMic;
    private volatile boolean muted;
    private volatile boolean talking;
    private volatile boolean speaker = true;
    private volatile boolean outputMuted = false;
    private volatile float level = 0f; // live input level 0..1 for the on-screen meter
    private Sink sink;
    private AudioManager am;
    /** re-routes when a headset/earpiece is plugged in or a Bluetooth device comes and goes */
    private AudioDeviceCallback devCb;
    private AcousticEchoCanceler aec;
    private NoiseSuppressor ns;
    private final Map<String, Track> tracks = new ConcurrentHashMap<>();

    public void start(Context ctx, Sink sink) {
        this.sink = sink;
        am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            try {
                devCb = new AudioDeviceCallback() {
                    @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) { route(); }
                    @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) { route(); }
                };
                am.registerAudioDeviceCallback(devCb, null);
            } catch (Throwable ignored) {}
            route();
        }
        int min = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(min, FRAME * 2 * 6);
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, SR,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
        } catch (Exception e) {
            rec = null;
            return;
        }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec = null; return; }
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(rec.getAudioSessionId());
                if (aec != null) aec.setEnabled(true);
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(rec.getAudioSessionId());
                if (ns != null) ns.setEnabled(true);
            }
        } catch (Exception ignored) {}
        running = true;
        rec.startRecording();
        capThread = new Thread(this::captureLoop, "q-cap");
        capThread.setDaemon(true);
        capThread.start();
    }

    public void stop() {
        running = false;
        try { if (rec != null) { rec.stop(); rec.release(); } } catch (Exception ignored) {}
        rec = null;
        try { if (aec != null) aec.release(); } catch (Exception ignored) {}
        try { if (ns != null) ns.release(); } catch (Exception ignored) {}
        for (Track t : tracks.values()) t.close();
        tracks.clear();
        if (am != null) {
            try { if (devCb != null) am.unregisterAudioDeviceCallback(devCb); } catch (Throwable ignored) {}
            devCb = null;
            am.setMode(AudioManager.MODE_NORMAL);
        }
    }

    public void setOpenMic(boolean b) { openMic = b; }
    public void setMuted(boolean b) { muted = b; }
    public void setTalking(boolean b) { talking = b; }

    public void setSpeaker(boolean on) {
        speaker = on;
        route();
    }

    /**
     * Sends playback to the built-in speaker or the built-in earpiece, whatever
     * else is connected. setSpeakerphoneOn() alone does nothing while a Bluetooth
     * headset holds the communication route, so on Android 12+ the device is
     * picked explicitly with setCommunicationDevice().
     */
    private void route() {
        if (am == null) return;
        try {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
        } catch (Throwable ignored) {}

        if (Build.VERSION.SDK_INT >= 31) {
            try {
                AudioDeviceInfo bt = null, earpiece = null, speakerOut = null;
                for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                    int t = d.getType();
                    if (t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                        if (bt == null) bt = d;
                    } else if (t == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) {
                        earpiece = d;
                    } else if (t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                        speakerOut = d;
                    }
                }
                // "earpiece" mode is smart: a connected headset wins, otherwise the phone earpiece
                AudioDeviceInfo target = speaker ? speakerOut : (bt != null ? bt : earpiece);
                if (target != null) {
                    am.setCommunicationDevice(target);
                    return;
                }
                am.clearCommunicationDevice();
            } catch (Throwable ignored) {}
            return;
        }

        // Android 11 and older
        try {
            if (!speaker && am.isBluetoothScoAvailableOffCall()) {
                am.startBluetoothSco();
                am.setBluetoothScoOn(true);
                return;
            }
        } catch (Throwable ignored) {}
        try {
            am.stopBluetoothSco();
            am.setBluetoothScoOn(false);
        } catch (Throwable ignored) {}
        try {
            am.setSpeakerphoneOn(speaker);
        } catch (Throwable ignored) {}
    }

    public boolean isSpeaker() { return speaker; }
    public boolean isOpenMic() { return openMic; }
    public boolean isMuted() { return muted; }
    public boolean isTalking() { return talking; }

    /** 0..1 microphone level of the frame just captured (0 while not transmitting). */
    public float getLevel() { return level; }

    private void captureLoop() {
        short[] buf = new short[FRAME];
        while (running) {
            int n;
            try {
                n = rec.read(buf, 0, FRAME);
            } catch (Exception e) {
                return;
            }
            if (n <= 0) continue;
            if (muted || !(openMic || talking)) { level = 0f; continue; }
            // rough RMS of this frame, scaled so normal speech fills most of the meter
            double acc = 0;
            for (int i = 0; i < n; i++) {
                double v = buf[i] / 32768.0;
                acc += v * v;
            }
            float rms = (float) Math.sqrt(acc / n);
            level = Math.min(1f, rms * 7f);
            byte[] b = new byte[n * 2];
            for (int i = 0; i < n; i++) {
                b[i * 2] = (byte) (buf[i] & 0xff);
                b[i * 2 + 1] = (byte) ((buf[i] >> 8) & 0xff);
            }
            Sink s = sink;
            if (s != null) s.onFrame(b, b.length);
        }
    }

    public void setOutputMuted(boolean b) { outputMuted = b; }

    public boolean isOutputMuted() { return outputMuted; }

    public void play(String senderId, byte[] pcm, int len) {
        if (outputMuted) return;
        Track t = tracks.get(senderId);
        if (t == null) {
            t = new Track();
            if (!t.open()) return;
            tracks.put(senderId, t);
        }
        t.push(pcm, len);
    }

    private static class Track {
        AudioTrack at;
        Thread th;
        volatile boolean alive = true;
        final ArrayBlockingQueue<byte[]> q = new ArrayBlockingQueue<>(8);

        boolean open() {
            try {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build();
                AudioFormat fmt = new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SR)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build();
                at = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(fmt)
                        .setBufferSizeInBytes(FRAME * 2 * 6)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                at.play();
            } catch (Exception e) {
                at = null;
                return false;
            }
            th = new Thread(() -> {
                while (alive) {
                    byte[] b;
                    try { b = q.take(); } catch (InterruptedException e) { return; }
                    if (b == null) continue;
                    try { at.write(b, 0, b.length); } catch (Exception ignored) {}
                }
            }, "q-play");
            th.setDaemon(true);
            th.start();
            return true;
        }

        void push(byte[] pcm, int len) {
            byte[] copy = new byte[len];
            System.arraycopy(pcm, 0, copy, 0, len);
            if (!q.offer(copy)) { q.poll(); q.offer(copy); }
        }

        void close() {
            alive = false;
            try { at.stop(); at.release(); } catch (Exception ignored) {}
            q.clear();
            q.offer(new byte[0]);
        }
    }
}
