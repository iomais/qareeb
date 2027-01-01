package com.islam.qareeb;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends Activity implements Net.Listener {

    static final int C_GREEN = 0xFF0D8563, C_TEXT = 0xFF123A31, C_MUTED = 0xFF6F8D84,
            C_LIGHT = 0xFFEAF7F1, C_BG = 0xFFF7FBF9, C_WHITE = 0xFFFFFFFF,
            C_BLUE = 0xFF3B63C9, C_ORANGE = 0xFFC9821A, C_RED = 0xFFC33F2B,
            C_SEND_OFF = 0xFFA9B5B1;

    LinearLayout container, startScreen, roomScreen, avatarsRow, msgsBox, speakingBanner;
    TextView countChip, speakingText;
    ScrollView msgsScroll;
    FrameLayout micBtn, audioBtn, sendBtn;
    View ringBtn;
    Vibrator holdVib;
    boolean ringPressed;
    /** the bell is on because the lock-screen button was tapped, not because it is held */
    boolean ringingOn;
    /** one short pulse every BUZZ_EVERY_MS while the bell is held */
    static final long BUZZ_MS = 80;
    static final long BUZZ_EVERY_MS = 600;
    EditText input;
    LinearLayout recBox;
    TextView recTime;
    /** the send arrow, kept as a field so the recording timer can fade in over it */
    View sendArrow;
    Waveform wave;
    boolean recTicking;
    long recStartAt;
    /** hold this long on the talk button before anything starts */
    static final long HOLD_MS = 500;
    /** sender id -> the bubble name view, so a renamed device updates everywhere at once */
    final java.util.HashMap<String, TextView> whoViews = new java.util.HashMap<>();
    /** message id -> the strip under that bubble that shows its reactions */
    final java.util.HashMap<String, LinearLayout> msgStrips = new java.util.HashMap<>();
    /** message id -> (sender id -> emoji): one reaction per person per message */
    final java.util.HashMap<String, java.util.LinkedHashMap<String, String>> reacts = new java.util.HashMap<>();
    /** the six quick reactions offered on a long press */
    static final String[] EMOJIS = {"\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDC4D", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE4F"};
    boolean micPressed = false;
    Net net;
    AudioEngine audio;
    WifiManager.MulticastLock mcLock;
    WifiManager.WifiLock fastWifiLock;
    TextView fastBtn;
    boolean fastAudio = true;
    final Handler ui = new Handler(Looper.getMainLooper());
    Typeface regular, bold;

    /** The screen that is currently on, so the service can close it on exit. */
    static MainActivity current;

    /** Called from the lock-screen circles: toggle talking, on the UI thread. */
    static void toggleTalkFromLock(android.content.Context c) {
        MainActivity a = current;
        if (a == null) { openFromLock(c); return; }
        a.ui.post(new Runnable() { @Override public void run() { a.toggleTalkFromNotification(); } });
    }

    /** Called from the lock-screen circles: toggle the ring, on the UI thread. */
    static void toggleRingFromLock(android.content.Context c) {
        MainActivity a = current;
        if (a == null) { openFromLock(c); return; }
        a.ui.post(new Runnable() { @Override public void run() { a.toggleRingFromNotification(); } });
    }

    /** Press-and-hold on the lock-screen circle: down starts talking, up or cancel stops it. */
    static void setTalkingFromLock(android.content.Context c, boolean on) {
        MainActivity a = current;
        if (a == null) { if (on) openFromLock(c); return; }
        a.ui.post(new Runnable() {
            @Override public void run() {
                // one buzz at the touch only (setTalkingExternal fires it); no stepped pulses
                a.setTalkingExternal(on);
            }
        });
    }

    void setTalkingExternal(boolean on) {
        if (audio == null || audio.isOpenMic()) return;
        if (audio.isTalking() == on) return;
        audio.setTalking(on);
        if (micBtn != null) micBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        updateMicUi();
        updateSpeaking();
    }

    /** Press-and-hold on the lock-screen bell: down rings the room, up or cancel stops it. */
    static void setRingingFromLock(android.content.Context c, boolean on) {
        MainActivity a = current;
        if (a == null) { if (on) openFromLock(c); return; }
        a.ui.post(new Runnable() {
            @Override public void run() {
                a.setRingingExternal(on);
                // the same stepped buzz the in-app bell gives while it is held
                if (on) a.startHoldBuzz();
                else a.stopHoldBuzz();
            }
        });
    }

    void setRingingExternal(boolean on) {
        if (net == null) return;
        if (on) { if (!ringingOn) startRinging(); }
        else { if (ringingOn) stopRinging(); }
    }

    static boolean isTalkingNow() {
        MainActivity a = current;
        return a != null && a.audio != null && a.audio.isTalking();
    }

    static boolean isRingingNow() {
        MainActivity a = current;
        return a != null && a.ringingOn;
    }

    static void openFromLock(android.content.Context c) {
        try {
            android.content.Intent i = new android.content.Intent(c, MainActivity.class);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable ignored) {}
    }

    static void closeIfOpen() {
        final MainActivity a = current;
        if (a == null) return;
        a.runOnUiThread(() -> {
            try { a.finishAndRemoveTask(); } catch (Throwable ignored) {}
        });
    }
    String myName = "";
    String deviceName = "";
    int audioState = 1; // 0 earpiece, 1 speaker, 2 mute
    String lastGroup = "";
    long lastMsgAt = 0;
    boolean inRoom = false;
    boolean finishReceiverOn = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        current = this;
        ui.postDelayed(new Runnable() { @Override public void run() { maybeAskFullScreen(); } }, 1800);
        try {
            init();
        } catch (Throwable e) {
            android.util.Log.e("Qareeb", "init failed", e);
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                ScrollView sc = new ScrollView(this);
                TextView t = new TextView(this);
                t.setText("البرنامج وقع وهو بيفتح. ابعتلي الصورة دي:\n\n" + sw.toString());
                t.setTextSize(11);
                t.setPadding(24, 48, 24, 24);
                sc.addView(t);
                setContentView(sc);
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Loads a font from assets. A missing or broken font file must never take the
     * app down: fall back to the system face and carry on.
     */
    Typeface loadFont(String name, int style) {
        try {
            return Typeface.createFromAsset(getAssets(), name);
        } catch (Throwable e) {
            android.util.Log.w("Qareeb", "font missing: " + name + " - using system font");
            return Typeface.create(Typeface.SANS_SERIF, style);
        }
    }

    void init() {
        regular = loadFont("NotoSansArabic-Regular.ttf", Typeface.NORMAL);
        bold = loadFont("NotoSansArabic-Bold.ttf", Typeface.BOLD);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        deviceName = deviceName();
        container = new LinearLayout(this);
        container.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        container.setBackgroundColor(C_BG);
        startScreen = buildStartScreen();
        roomScreen = buildRoomScreen();
        roomScreen.setVisibility(View.GONE);
        container.addView(startScreen, new LinearLayout.LayoutParams(-1, -1));
        container.addView(roomScreen, new LinearLayout.LayoutParams(-1, -1));
        setContentView(container);
        try {
            fastAudio = getSharedPreferences(RoomService.PREFS, MODE_PRIVATE)
                    .getBoolean("fast_audio", true);
        } catch (Throwable ignored) {}
        updateFastBtn();
        showLastCrash();

        if (RoomService.net != null) {
            net = RoomService.net;
            audio = RoomService.audio;
            myName = RoomService.myName;
            net.setListener(this);
            startScreen.setVisibility(View.GONE);
            roomScreen.setVisibility(View.VISIBLE);
            inRoom = true;
            updateMicUi();
            applyAudioState();
            ui.post(tick);
        } else if (RoomService.exited(this)) {
            // the user closed the app on purpose: wait for a tap on "ابدأ"
            startScreen.setVisibility(View.VISIBLE);
            roomScreen.setVisibility(View.GONE);
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            myName = deviceName;
            ui.post(this::beginRoom);
        }
    }

    // ---------- helpers ----------
    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    GradientDrawable roundStroke(int color, float r, int strokeColor, float sw) {
        GradientDrawable g = round(color, r);
        g.setStroke(Math.max(1, dp(sw)), strokeColor);
        return g;
    }

    TextView tv(String text, float sp, int color, boolean isBold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(isBold ? bold : regular);
        return t;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    FrameLayout circle(int bg, View icon, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(round(bg, sizeDp / 2f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(sizeDp * 0.57f), dp(sizeDp * 0.57f));
        lp.gravity = Gravity.CENTER;
        f.addView(icon, lp);
        return f;
    }

    FrameLayout lightCircle(View icon, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(roundStroke(C_LIGHT, sizeDp / 2f, 0xFFC9ECDF, 1.2f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(sizeDp * 0.57f), dp(sizeDp * 0.57f));
        lp.gravity = Gravity.CENTER;
        f.addView(icon, lp);
        return f;
    }

    // ---------- start / permission screen ----------
    LinearLayout buildStartScreen() {
        LinearLayout root = col();
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1FB98A, 0xFF0F8F6B, 0xFF0A6B52}));
        root.setPadding(dp(24), dp(40), dp(24), dp(24));

        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(roundStroke(0x33FFFFFF, 24, 0x66FFFFFF, 1));
        View w = Icons.wifi(this, C_WHITE);
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(dp(42), dp(42));
        wlp.gravity = Gravity.CENTER;
        logo.addView(w, wlp);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(78), dp(78));
        llp.gravity = Gravity.CENTER_HORIZONTAL;
        llp.topMargin = dp(18);
        root.addView(logo, llp);

        TextView title = tv("قريب", 28, C_WHITE, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(14);
        root.addView(title, tlp);

        TextView sub = tv("غرفة واحدة مع اللي حواليك\nعلى نفس الشبكة، بدون إنترنت", 14, 0xFFD8FFF2, false);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(6);
        root.addView(sub, slp);

        LinearLayout card = col();
        card.setBackground(round(C_WHITE, 22));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(24);
        root.addView(card, clp);

        TextView note = tv("هتدخل باسم الجهاز: " + deviceName, 13, 0xFF4C6F66, true);
        note.setGravity(Gravity.CENTER);
        card.addView(note);

        TextView btn = tv("ابدأ", 17, C_WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(round(C_GREEN, 16));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(52));
        blp.topMargin = dp(14);
        card.addView(btn, blp);
        btn.setOnClickListener(v -> tryStart());
        return root;
    }

    String deviceName() {
        String n = android.os.Build.MODEL;
        if (n == null || n.trim().isEmpty()) n = "تليفون";
        return n.trim();
    }

    void tryStart() {
        myName = deviceName;
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            need.add("android.permission.POST_NOTIFICATIONS");
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), 7);
            return;
        }
        beginRoom();
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] res) {
        super.onRequestPermissionsResult(req, p, res);
        if (req != 7) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "من غير إذن المايك الغرفة مش هتشتغل", Toast.LENGTH_LONG).show();
            return;
        }
        beginRoom();
    }

    // ---------- room ----------
    LinearLayout buildRoomScreen() {
        LinearLayout root = col();
        root.setBackgroundColor(C_BG);

        LinearLayout head = col();
        head.setBackgroundColor(C_WHITE);
        head.setPadding(dp(14), dp(10), dp(14), dp(10));

        LinearLayout top = row();
        TextView h = tv("الغرفة", 19, 0xFF0F3A30, true);
        top.addView(h);

        countChip = tv("0 على الشبكة", 11.5f, C_GREEN, true);
        countChip.setMaxLines(1);
        countChip.setBackground(roundStroke(C_LIGHT, 12, 0xFFD3ECE2, 1));
        countChip.setPadding(dp(10), dp(4), dp(10), dp(4));
        countChip.setOnClickListener(v -> showDiagnostics());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMarginStart(dp(8));
        top.addView(countChip, clp);
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, dp(1), 1f));

        fastBtn = tv("سريع", 11.5f, C_GREEN, true);
        fastBtn.setMaxLines(1);
        fastBtn.setGravity(Gravity.CENTER);
        fastBtn.setPadding(dp(11), dp(6), dp(11), dp(6));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-2, -2);
        flp.setMarginEnd(dp(8));
        top.addView(fastBtn, flp);
        fastBtn.setOnClickListener(v -> toggleFastAudio());

        FrameLayout exitBtn = circle(C_WHITE, Icons.power(this, 0xFFB33A2B), 36);
        exitBtn.setBackground(roundStroke(0xFFFDEDEA, 18, 0xFFF3D3CC, 1));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(36), dp(36));
        top.addView(exitBtn, elp);
        exitBtn.setOnClickListener(v -> confirmExit());
        head.addView(top);

        LinearLayout nl = row();
        View wi = Icons.wifi(this, C_GREEN);
        nl.addView(wi, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView nlText = tv("متصل على الشبكة المحلية — الصوت بيوصل في نفس اللحظة", 11.5f, 0xFF5C8079, false);
        LinearLayout.LayoutParams ntlp = new LinearLayout.LayoutParams(-2, -2);
        ntlp.setMarginStart(dp(6));
        nl.addView(nlText, ntlp);
        LinearLayout.LayoutParams nllp = new LinearLayout.LayoutParams(-1, -2);
        nllp.topMargin = dp(6);
        head.addView(nl, nllp);

        avatarsRow = row();
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(8);
        head.addView(avatarsRow, alp);
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        speakingBanner = row();
        speakingBanner.setBackground(roundStroke(C_LIGHT, 14, 0xFFC9ECDF, 1));
        speakingBanner.setPadding(dp(12), dp(8), dp(12), dp(8));
        speakingText = tv("", 12.5f, 0xFF0D6B52, true);
        speakingBanner.addView(speakingText);
        speakingBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-1, -2);
        sbp.setMargins(dp(14), dp(8), dp(14), 0);
        root.addView(speakingBanner, sbp);

        msgsScroll = new ScrollView(this);
        msgsBox = col();
        msgsBox.setPadding(dp(12), dp(8), dp(12), dp(6));
        msgsScroll.addView(msgsBox);
        root.addView(msgsScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ---- the single rounded bar ----
        LinearLayout barWrap = col();
        barWrap.setBackgroundColor(C_WHITE);
        barWrap.setPadding(dp(12), dp(8), dp(12), dp(18));

        LinearLayout bar = row();
        bar.setBackground(roundStroke(0xFFF2F8F5, 26, 0xFFE2EFE9, 1.4f));
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));

        micBtn = lightCircle(Icons.icon(this, "ic_mic_ptt.png", C_GREEN), 44);
        bar.addView(micBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));
        micBtn.setOnTouchListener(new View.OnTouchListener() {
            long downAt = 0;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (audio == null) return false;
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downAt = System.currentTimeMillis();
                    micPressed = true;
                    v.setAlpha(0.75f);
                    // nothing happens on touch: the room only opens after HOLD_MS
                    if (!audio.isOpenMic()) ui.postDelayed(startTalk, HOLD_MS);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    v.setAlpha(1f);
                    micPressed = false;
                    ui.removeCallbacks(startTalk);
                    long held = System.currentTimeMillis() - downAt;
                    if (e.getAction() == MotionEvent.ACTION_UP && held < HOLD_MS) {
                        // a quick tap: short buzz and flip the mic mode (no recording)
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        boolean open = !audio.isOpenMic();
                        audio.setTalking(false);
                        audio.setOpenMic(open);
                    } else {
                        audio.setTalking(false);
                    }
                    // always redraw the mic icon: a quick tap changes the mode, and that
                    // change is only visible through the icon (green head <-> red bars)
                    updateMicUi();
                    updateSpeaking();
                    return true;
                }
                return false;
            }
        });

        audioBtn = lightCircle(Icons.icon(this, "ic_speaker.png", C_GREEN), 44);
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(dp(44), dp(44));
        ablp.rightMargin = dp(6);
        bar.addView(audioBtn, ablp);
        audioBtn.setOnClickListener(v -> {
            audioState = (audioState + 1) % 3;
            applyAudioState();
        });

        input = new EditText(this);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        input.setTypeface(regular);
        input.setTextColor(C_TEXT);
        input.setHint("رسالة…");
        input.setHintTextColor(0xFF8FA8A1);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setTextDirection(View.TEXT_DIRECTION_RTL);
        input.setBackground(null);
        input.setPadding(dp(6), 0, dp(6), 0);
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { updateSendState(); }
        });

        // recording state: the field turns into a live level meter + a timer
        recBox = row();
        recBox.setGravity(Gravity.CENTER_VERTICAL);
        recBox.setVisibility(View.GONE);
        recBox.setPadding(dp(8), 0, dp(8), 0);
        wave = new Waveform(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, dp(26), 1f);
        wlp.setMarginStart(dp(2));
        recBox.addView(wave, wlp);
        bar.addView(recBox, new LinearLayout.LayoutParams(0, -2, 1f));

        // the send circle has two faces: the arrow, and the recording timer that fades in
        // over it while the talk button is held
        sendBtn = new FrameLayout(this);
        sendBtn.setBackground(roundStroke(C_LIGHT, 22, 0xFFC9ECDF, 1.2f));
        sendArrow = Icons.send(this, C_SEND_OFF);
        FrameLayout.LayoutParams salp = new FrameLayout.LayoutParams(dp(44 * 0.57f), dp(44 * 0.57f));
        salp.gravity = Gravity.CENTER;
        sendBtn.addView(sendArrow, salp);

        recTime = new TextView(this);
        recTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        recTime.setTypeface(bold);
        recTime.setTextColor(C_GREEN);
        recTime.setText("00:00");
        recTime.setGravity(Gravity.CENTER);
        recTime.setAlpha(0f);
        recTime.setScaleX(0.72f);
        recTime.setScaleY(0.72f);
        recTime.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2);
        tlp.gravity = Gravity.CENTER;
        sendBtn.addView(recTime, tlp);

        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(dp(44), dp(44));
        // same gap from the bar's left edge as the rightmost button has from its right edge
        slp2.leftMargin = 0;
        bar.addView(sendBtn, slp2);
        sendBtn.setOnClickListener(v -> sendText());
        updateSendState();

        barWrap.addView(bar, new LinearLayout.LayoutParams(-1, dp(56)));

        root.addView(barWrap, new LinearLayout.LayoutParams(-1, -2));

        return root;
    }

    /** The send arrow is grey and disabled until there is text to send, then green again. */
    void updateSendState() {
        if (sendBtn == null || input == null || sendArrow == null) return;
        boolean has = input.getText().toString().trim().length() > 0;
        sendBtn.setEnabled(has);
        sendBtn.removeView(sendArrow);
        sendArrow = Icons.send(this, has ? C_GREEN : C_SEND_OFF);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(44 * 0.57f), dp(44 * 0.57f));
        lp.gravity = Gravity.CENTER;
        sendBtn.addView(sendArrow, 0, lp);
        // while the timer is showing the arrow stays hidden underneath it
        boolean recording = recBox != null && recBox.getVisibility() == View.VISIBLE;
        sendArrow.setAlpha(recording ? 0f : 1f);
        sendArrow.setScaleX(recording ? 0.6f : 1f);
        sendArrow.setScaleY(recording ? 0.6f : 1f);
        if (recTime != null) recTime.bringToFront();
    }

    /** The timer takes the send circle's face while recording: fade + a light scale, both ways. */
    void showSendTimer(boolean on) {
        if (sendBtn == null || recTime == null || sendArrow == null) return;
        if (on) {
            recTime.setText("00:00");
            recTime.setVisibility(View.VISIBLE);
            recTime.bringToFront();
            recTime.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).start();
            sendArrow.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(130).start();
        } else {
            recTime.animate().alpha(0f).scaleX(0.72f).scaleY(0.72f).setDuration(130)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (recTime != null && recTime.getAlpha() < 0.05f) recTime.setVisibility(View.INVISIBLE);
                    }
                }).start();
            sendArrow.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).start();
        }
    }

    /** Hold the bell: other devices ring while it is held, and stop the moment it is released. */
    void startRinging() {
        if (net == null) return;
        if (ringBtn != null) ringBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        net.sendRingStart();
        ringingOn = true;
        RoomService.setRinging(this, true);
    }

    void stopRinging() {
        if (net == null) return;
        net.sendRingStop();
        ringingOn = false;
        RoomService.setRinging(this, false);
    }

    /** The notification's «رنين» button: tap starts the ring everywhere, tap again stops it. */
    void toggleRingFromNotification() {
        if (ringingOn) stopRinging();
        else startRinging();
    }

    /**
     * The notification's «تحدث» button. Notification buttons cannot be held, so this
     * is a tap to start and a tap to stop instead of the press-and-hold on the mic.
     */
    void toggleTalkFromNotification() {
        if (audio == null) return;
        if (audio.isOpenMic()) return;          // the open mic is already live
        boolean on = audio.isTalking();
        audio.setTalking(!on);
        if (micBtn != null) micBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        updateMicUi();
        updateSpeaking();
    }

    /**
     * A light, clearly stepped buzz on this phone while the bell is held: one 80 ms
     * pulse, then 520 ms of silence, driven by the UI handler rather than a repeating
     * waveform (motors smooth short waveform gaps into a continuous hum).
     */
    final Runnable buzzTick = new Runnable() {
        @Override public void run() {
            if (!ringPressed) return;
            buzzOnce();
            ui.postDelayed(this, BUZZ_EVERY_MS);
        }
    };

    void buzzOnce() {
        try {
            if (holdVib == null) holdVib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (holdVib == null || !holdVib.hasVibrator()) return;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                holdVib.vibrate(VibrationEffect.createOneShot(BUZZ_MS, 90));
            } else {
                holdVib.vibrate(BUZZ_MS);
            }
        } catch (Throwable ignored) {}
    }

    void startHoldBuzz() {
        ringPressed = true;
        ui.removeCallbacks(buzzTick);
        buzzOnce();
        ui.postDelayed(buzzTick, BUZZ_EVERY_MS);
    }

    void stopHoldBuzz() {
        ringPressed = false;
        ui.removeCallbacks(buzzTick);
        try { if (holdVib != null) holdVib.cancel(); } catch (Throwable ignored) {}
    }

    void sendText() {
        if (net == null) return;
        String t = input.getText().toString().trim();
        if (TextUtils.isEmpty(t)) return;
        input.setText("");
        updateSendState();
        net.sendText(t);
    }

    /** Fast audio: minimum buffers, low-latency output and a high-performance Wi-Fi lock. */
    void toggleFastAudio() {
        fastAudio = !fastAudio;
        try {
            getSharedPreferences(RoomService.PREFS, MODE_PRIVATE).edit()
                    .putBoolean("fast_audio", fastAudio).apply();
        } catch (Throwable ignored) {}
        if (audio != null) audio.setLowLatency(fastAudio);
        applyFastWifi();
        updateFastBtn();
    }

    void applyFastWifi() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            if (fastAudio) {
                if (fastWifiLock == null) {
                    int mode = android.os.Build.VERSION.SDK_INT >= 29
                            ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                            : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                    fastWifiLock = wm.createWifiLock(mode, "qareeb-fast");
                    fastWifiLock.setReferenceCounted(false);
                }
                if (!fastWifiLock.isHeld()) fastWifiLock.acquire();
            } else if (fastWifiLock != null && fastWifiLock.isHeld()) {
                fastWifiLock.release();
            }
        } catch (Throwable ignored) {}
    }

    void releaseFastWifi() {
        try {
            if (fastWifiLock != null && fastWifiLock.isHeld()) fastWifiLock.release();
        } catch (Throwable ignored) {}
    }

    void updateFastBtn() {
        if (fastBtn == null) return;
        fastBtn.setText(fastAudio ? "سريع" : "عادي");
        fastBtn.setTextColor(fastAudio ? C_GREEN : C_MUTED);
        fastBtn.setBackground(fastAudio
                ? roundStroke(C_LIGHT, 12, 0xFFC9ECDF, 1)
                : roundStroke(0xFFF2F5F4, 12, 0xFFE4ECE9, 1));
    }

    void applyAudioState() {
        if (audio != null) {
            audio.setSpeaker(audioState == 1);
            audio.setOutputMuted(audioState == 2);
        }
        if (audioBtn == null) return;
        audioBtn.removeAllViews();
        View icon;
        if (audioState == 0) {
            icon = Icons.icon(this, "ic_ear.png", C_GREEN);
        } else if (audioState == 1) {
            icon = Icons.icon(this, "ic_speaker.png", C_GREEN);
        } else {
            icon = Icons.icon(this, "ic_mute.png", C_MUTED);
        }
        audioBtn.setBackground(roundStroke(C_LIGHT, 22, 0xFFC9ECDF, 1.2f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(23), dp(23));
        lp.gravity = Gravity.CENTER;
        audioBtn.addView(icon, lp);
    }

    void updateMicUi() {
        if (micBtn == null || audio == null) return;
        boolean open = audio.isOpenMic();
        micBtn.removeAllViews();
        View icon = Icons.icon(this, open ? "ic_mic_open.png" : "ic_mic_ptt.png", open ? C_RED : C_GREEN);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(23), dp(23));
        lp.gravity = Gravity.CENTER;
        micBtn.addView(icon, lp);
        micBtn.setBackground(roundStroke(C_LIGHT, 22, 0xFFC9ECDF, 1.2f));
        updateRecordingUi();
    }

    /** Live meter only while the push-to-talk button is held; the open mic keeps the normal field. */
    void updateRecordingUi() {
        if (audio == null) return;
        setRecordingUi(audio.isTalking());
    }

    /** Fires only after the talk button has been held for HOLD_MS. */
    final Runnable startTalk = new Runnable() {
        @Override public void run() {
            if (audio == null || !micPressed || audio.isOpenMic()) return;
            if (audio.isTalking()) return;
            if (micBtn != null) micBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            audio.setTalking(true);
            updateMicUi(); // shows the meter and resets the timer to 00:00
            updateSpeaking();
        }
    };

    void setRecordingUi(boolean on) {
        if (recBox == null || input == null) return;
        if (on) {
            int c = C_GREEN;
            if (recBox.getVisibility() != View.VISIBLE) {
                recStartAt = System.currentTimeMillis();
                if (input.hasFocus()) {
                    try {
                        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
                    } catch (Throwable ignored) {}
                }
                recBox.setVisibility(View.VISIBLE);
                input.setVisibility(View.GONE);
                recTicking = true;
                ui.post(recTick);
                showSendTimer(true);
            }
            recTime.setTextColor(c);
            if (wave != null && wave.col != c) wave.reset(c);
            RoomService.setTalking(this, true);
        } else if (recBox.getVisibility() == View.VISIBLE) {
            recTicking = false;
            recBox.setVisibility(View.GONE);
            input.setVisibility(View.VISIBLE);
            showSendTimer(false);
            RoomService.setTalking(this, false);
        }
    }

    final Runnable recTick = new Runnable() {
        @Override public void run() {
            if (!recTicking || recTime == null) return;
            long s = Math.max(0, (System.currentTimeMillis() - recStartAt) / 1000);
            recTime.setText(String.format(Locale.US, "%02d:%02d", s / 60, s % 60));
            if (wave != null && audio != null) wave.push(audio.getLevel());
            ui.postDelayed(this, 80);
        }
    };

    /** Live input meter: the newest bar is on the right, older bars slide left. */
    class Waveform extends View {
        final float[] h = new float[26];
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int col = C_GREEN;

        Waveform(Context c) {
            super(c);
            java.util.Arrays.fill(h, 0.14f);
            p.setColor(col);
        }

        void reset(int color) {
            col = color;
            p.setColor(color);
            java.util.Arrays.fill(h, 0.14f);
            invalidate();
        }

        void push(float v) {
            System.arraycopy(h, 1, h, 0, h.length - 1);
            h[h.length - 1] = Math.max(0.12f, Math.min(1f, v));
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), ht = getHeight();
            int n = h.length;
            float gap = dp(2.4f);
            float bw = (w - gap * (n - 1)) / n;
            if (bw <= 0) return;
            float minB = ht * 0.18f;
            for (int i = 0; i < n; i++) {
                float bh = Math.max(minB, h[i] * ht);
                float x = i * (bw + gap);
                float y = (ht - bh) / 2f;
                cv.drawRoundRect(new RectF(x, y, x + bw, y + bh), bw / 2f, bw / 2f, p);
            }
        }
    }

    void confirmExit() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("تقفل البرنامج؟")
                .setMessage("هتخرج من الغرفة والكلام هيقف.")
                .setPositiveButton("خروج", (d, w) -> exitApp())
                .setNegativeButton("إلغاء", null)
                .show();
    }

    void exitApp() {
        releaseFastWifi();
        stopHoldBuzz();
        try { RoomService.exitEverything(getApplicationContext()); } catch (Throwable ignored) {}
        try {
            startService(new Intent(this, RoomService.class).setAction(RoomService.ACTION_STOP));
        } catch (Throwable ignored) {}
        net = null;
        audio = null;
        try { finishAndRemoveTask(); } catch (Throwable ignored) {}
    }

    final android.content.BroadcastReceiver finishReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            try { finishAndRemoveTask(); } catch (Throwable ignored) {}
        }
    };

    /** Back never closes the room: it only sends the screen to the background. */
    @Override public void onBackPressed() {
        try {
            moveTaskToBack(true);
        } catch (Throwable ignored) {}
    }

    @Override protected void onResume() {
        super.onResume();
        if (!finishReceiverOn) {
            android.content.IntentFilter f = new android.content.IntentFilter(RoomService.ACTION_FINISH);
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(finishReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(finishReceiver, f);
            finishReceiverOn = true;
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (finishReceiverOn) {
            try { unregisterReceiver(finishReceiver); } catch (Throwable ignored) {}
            finishReceiverOn = false;
        }
    }

    // ---------- start ----------
    void beginRoom() {
        if (inRoom && net != null) return;
        RoomService.clearExited(this);
        String id = "q" + Long.toHexString(new Random().nextLong() & 0x7fffffffffffL);
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                mcLock = wm.createMulticastLock("qareeb");
                mcLock.setReferenceCounted(true);
                mcLock.acquire();
            }
        } catch (Throwable ignored) {}
        bindToWifi();
        String gw = null;
        try {
            WifiManager wm2 = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            android.net.DhcpInfo di = wm2 == null ? null : wm2.getDhcpInfo();
            if (di != null && di.gateway != 0) gw = ipv4(di.gateway);
        } catch (Throwable ignored) {}
        net = new Net(id, myName, this, gw);
        RoomService.bindActions(new Runnable() {
            @Override public void run() { ui.post(new Runnable() { @Override public void run() { toggleTalkFromNotification(); } }); }
        }, new Runnable() {
            @Override public void run() { ui.post(new Runnable() { @Override public void run() { toggleRingFromNotification(); } }); }
        });
        net.start();
        audio = new AudioEngine();
        audio.setLowLatency(fastAudio);
        audio.start(this, (pcm, len) -> { if (net != null) net.sendAudio(pcm, len); });
        applyFastWifi();
        RoomService.net = net;
        RoomService.audio = audio;
        RoomService.myName = myName;
        try {
            RoomService.start(this, myName);
        } catch (Throwable e) {
            android.util.Log.e("Qareeb", "service start failed", e);
            Toast.makeText(this, "الخدمة في الخلفية مش شغالة — البرنامج شغال بس وهو مفتوح", Toast.LENGTH_LONG).show();
        }
        applyAudioState();
        updateMicUi();
        startScreen.setVisibility(View.GONE);
        roomScreen.setVisibility(View.VISIBLE);
        inRoom = true;
        addDateChip("اليوم");
        ui.post(tick);
    }

    void bindToWifi() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            android.net.Network wifi = null;
            for (android.net.Network n : cm.getAllNetworks()) {
                android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null && nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) {
                    wifi = n;
                    break;
                }
            }
            if (wifi != null) cm.bindProcessToNetwork(wifi);
        } catch (Throwable ignored) {}
    }

    static String ipv4(int v) {
        return (v & 0xff) + "." + ((v >> 8) & 0xff) + "." + ((v >> 16) & 0xff) + "." + ((v >> 24) & 0xff);
    }

    // ---------- net callbacks ----------
    @Override public void onMessage(String senderId, String senderName, String mid, String text, boolean mine) {
        ui.post(() -> addMessage(senderId, senderName, mid, text, mine));
    }

    @Override public void onReaction(String senderId, String mid, String emoji) {
        ui.post(() -> applyReaction(senderId, mid, emoji));
    }

    @Override public void onPeers() {
        ui.post(this::updatePeers);
    }

    @Override public void onAudio(String senderId, byte[] pcm, int len) {
        if (audio != null) audio.play(senderId, pcm, len);
    }

    // ---------- ui updates ----------
    final Runnable tick = new Runnable() {
        @Override public void run() {
            updatePeers();
            updateSpeaking();
            ui.postDelayed(this, 600);
        }
    };

    void updatePeers() {
        if (net == null || avatarsRow == null) return;
        List<Net.Peer> list = new ArrayList<>(net.peers());
        countChip.setText((list.size() + 1) + " على الشبكة");
        // rebuilding the row mid-press would cancel the bell gesture, so leave it alone
        if (ringPressed) return;
        avatarsRow.removeAllViews();
        avatarsRow.addView(avatar(net == null ? "" : net.id(), myName, C_GREEN));
        for (Net.Peer p : list) avatarsRow.addView(avatar(p.id, p.name, colorFor(p.id)));
        if (list.isEmpty()) {
            TextView t = tv("مستني حد يدخل الشبكة…", 10.5f, C_MUTED, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(6);
            avatarsRow.addView(t, lp);
        }
        // the ring button sits at the far end of the same row, opposite the avatars
        avatarsRow.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
        if (ringBtn == null) ringBtn = buildRingBtn();
        avatarsRow.addView(ringBtn);
    }

    /** A bell in a light circle, same family as the audio buttons. Hold it to ring the room. */
    View buildRingBtn() {
        // exactly the exit button's look: pale red circle, red border, red icon
        final FrameLayout f = new FrameLayout(this);
        f.setBackground(roundStroke(0xFFFDEDEA, 18, 0xFFF3D3CC, 1));
        View icon = Icons.bell(this, 0xFFB33A2B);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(19), dp(19));
        ilp.gravity = Gravity.CENTER;
        f.addView(icon, ilp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
        f.setLayoutParams(lp);
        f.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    v.setAlpha(0.7f);
                    startRinging();
                    startHoldBuzz();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    v.setAlpha(1f);
                    stopRinging();
                    stopHoldBuzz();
                    return true;
                }
                return false;
            }
        });
        return f;
    }

    int colorFor(String id) {
        int[] palette = {C_BLUE, C_ORANGE, 0xFF12896A, 0xFF8E44AD, 0xFF2C7A7B};
        return palette[Math.abs(id.hashCode()) % palette.length];
    }

    View avatar(final String id, final String original, int color) {
        TextView t = tv(firstLetter(localName(id, original)), 12.5f, C_WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(color, 15.5f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(31), dp(31));
        lp.leftMargin = dp(7);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> showRenameDialog(id, original));
        return t;
    }

    // ---------- local device names (this phone only) ----------

    String localName(String id, String fallback) {
        try {
            String v = getSharedPreferences(RoomService.PREFS, MODE_PRIVATE).getString("name_" + id, "");
            if (v != null && !v.trim().isEmpty()) return v.trim();
        } catch (Throwable ignored) {}
        return fallback;
    }

    void saveLocalName(String id, String name) {
        try {
            getSharedPreferences(RoomService.PREFS, MODE_PRIVATE).edit()
                    .putString("name_" + id, name == null ? "" : name.trim()).apply();
        } catch (Throwable ignored) {}
    }

    /** Repaints every place a device name is already on screen. */
    void refreshNames() {
        for (java.util.Map.Entry<String, TextView> e : whoViews.entrySet()) {
            TextView v = e.getValue();
            Object tag = v.getTag();
            v.setText(localName(e.getKey(), tag == null ? "" : tag.toString()));
        }
        updatePeers();
    }

    void showRenameDialog(final String id, final String original) {
        final android.app.Dialog dlg = new android.app.Dialog(this);
        LinearLayout card = col();
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setBackground(round(0xFFFFFFFF, 20));
        card.setPadding(dp(20), dp(18), dp(20), dp(14));

        card.addView(tv("اسم الجهاز", 17, C_TEXT, true));
        TextView hint = tv("الاسم اللي هيظهر لك للجهاز ده — على موبايلك إنت بس.", 12, C_MUTED, false);
        hint.setPadding(0, dp(6), 0, dp(12));
        card.addView(hint);

        final EditText f = new EditText(this);
        f.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        f.setTypeface(regular);
        f.setTextColor(C_TEXT);
        f.setHint(original);
        f.setHintTextColor(0xFF8FA8A1);
        f.setSingleLine(true);
        f.setTextDirection(View.TEXT_DIRECTION_RTL);
        f.setBackground(roundStroke(0xFFF2F8F5, 14, 0xFFE2EFE9, 1.4f));
        f.setPadding(dp(12), dp(10), dp(12), dp(10));
        String cur = localName(id, "");
        if (!cur.isEmpty()) f.setText(cur);
        card.addView(f);

        LinearLayout btns = row();
        btns.setPadding(0, dp(14), 0, 0);

        TextView ok = tv("حفظ", 14, C_WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(round(C_GREEN, 12));
        ok.setPadding(dp(20), dp(10), dp(20), dp(10));
        ok.setOnClickListener(v -> {
            saveLocalName(id, f.getText().toString());
            refreshNames();
            dlg.dismiss();
        });
        btns.addView(ok);

        TextView cancel = tv("إلغاء", 14, C_MUTED, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(round(0xFFF2F8F5, 12));
        cancel.setPadding(dp(20), dp(10), dp(20), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.leftMargin = dp(10);
        cancel.setOnClickListener(v -> dlg.dismiss());
        btns.addView(cancel, clp);

        card.addView(btns);
        dlg.setContentView(card);
        dlg.show();
        try {
            if (dlg.getWindow() != null) {
                dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
                int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
                dlg.getWindow().setLayout(w, -2);
            }
        } catch (Throwable ignored) {}
    }

    String firstLetter(String s) {
        if (s == null || s.isEmpty()) return "؟";
        return s.substring(0, 1);
    }

    void updateSpeaking() {
        if (audio == null || speakingBanner == null) return;
        long now = System.currentTimeMillis();
        String name = null;
        long best = 0;
        if (net != null) {
            for (Net.Peer p : net.peers()) {
                if (now - p.lastAudio < 700 && p.lastAudio > best) {
                    best = p.lastAudio;
                    name = localName(p.id, p.name);
                }
            }
        }
        if (audio.isTalking()) {
            showBanner("إنت بتتكلم — صوتك واصل للكل", C_ORANGE, 0xFFFDF3DD);
        } else if (name != null) {
            showBanner(name + " بيتكلم دلوقتي", C_GREEN, C_LIGHT);
        } else if (audio.isOpenMic()) {
            showBanner("المايك مفتوح — صوتك واصل للكل", C_ORANGE, 0xFFFDF3DD);
        } else {
            speakingBanner.setVisibility(View.GONE);
        }
    }

    void showBanner(String text, int color, int bg) {
        speakingText.setText(text);
        speakingText.setTextColor(color);
        speakingBanner.setBackground(roundStroke(bg, 14, 0xFFE2EFE9, 1));
        speakingBanner.setVisibility(View.VISIBLE);
    }

    void addDateChip(String text) {
        TextView t = tv(text, 10.5f, 0xFF7B968D, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(0xFFE9F2EE, 10));
        t.setPadding(dp(12), dp(3), dp(12), dp(3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(4);
        msgsBox.addView(t, lp);
        scrollDown();
    }

    void addSystemLine(String text) {
        TextView t = tv(text, 11, C_MUTED, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(roundStroke(0xFFEEF6F2, 12, 0xFFCFE4DC, 1));
        t.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(6);
        msgsBox.addView(t, lp);
        scrollDown();
    }

    void addMessage(String senderId, String senderName, String mid, String text, boolean mine) {
        long now = System.currentTimeMillis();
        String groupKey = mine ? "me" : senderId;
        boolean grouped = groupKey.equals(lastGroup) && (now - lastMsgAt) < 120000;
        lastGroup = groupKey;
        lastMsgAt = now;

        LinearLayout bubble = col();
        int tail = grouped ? 0 : (mine ? 2 : 1);
        bubble.setBackground(new Bubble(mine ? C_GREEN : C_WHITE,
                mine ? 0 : 0xFFE6F0EC, dp(1), dp(10), tail, dp(7)));
        int padSide = dp(10);
        bubble.setPadding(padSide + (tail == 1 ? dp(7) : 0), dp(6), padSide + (tail == 2 ? dp(7) : 0), dp(4));

        if (!mine && !grouped) {
            TextView who = tv(localName(senderId, senderName), 11.5f, colorFor(senderId), true);
            who.setTag(senderName);
            if (whoViews.size() > 300) whoViews.clear();
            whoViews.put(senderId, who);
            bubble.addView(who);
        }
        TextView body = tv(text, 13, mine ? C_WHITE : 0xFF173D34, false);
        body.setLineSpacing(dp(1), 1f);
        int maxW = (int) (getResources().getDisplayMetrics().widthPixels * 0.70f);
        body.setMaxWidth(maxW);
        bubble.addView(body);

        String time = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
        TextView t = tv((mine ? "✓✓  " : "") + time, 9.5f, mine ? 0x99FFFFFF : 0x99000000, false);
        t.setGravity(Gravity.LEFT);
        bubble.addView(t);

        bubble.setLongClickable(true);
        bubble.setOnLongClickListener(v -> {
            showReactionPicker(v, mid);
            return true;
        });

        LinearLayout wrap = col();
        wrap.setGravity(mine ? Gravity.START : Gravity.END);
        wrap.addView(bubble);
        LinearLayout strip = row();
        strip.setVisibility(View.GONE);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-2, -2);
        stlp.topMargin = dp(3);
        wrap.addView(strip, stlp);
        msgStrips.put(mid, strip);
        if (msgStrips.size() > 400) msgStrips.clear();

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = mine ? Gravity.START : Gravity.END;
        lp.topMargin = grouped ? dp(2) : dp(7);
        msgsBox.addView(wrap, lp);
        scrollDown();
    }

    /** Long press a bubble: the six quick reactions float above it. */
    void showReactionPicker(View anchor, String mid) {
        LinearLayout row = row();
        row.setBackground(roundStroke(C_WHITE, 22, 0xFFE2EFE9, 1.2f));
        row.setPadding(dp(5), dp(4), dp(5), dp(4));
        final android.widget.PopupWindow pw = new android.widget.PopupWindow(row, -2, -2, true);
        pw.setOutsideTouchable(true);
        pw.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
        pw.setElevation(dp(9));
        for (String e : EMOJIS) {
            TextView b = new TextView(this);
            b.setText(e);
            b.setTextSize(19);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(7), dp(2), dp(7), dp(2));
            b.setOnClickListener(v -> {
                pw.dismiss();
                if (net != null) net.sendReaction(mid, e);
                applyReaction(net == null ? "" : net.id(), mid, e);
            });
            row.addView(b);
        }
        // the + opens the full picker, in the same sheet
        TextView more = new TextView(this);
        more.setText("+");
        more.setTextSize(17);
        more.setTypeface(bold);
        more.setTextColor(C_GREEN);
        more.setGravity(Gravity.CENTER);
        more.setPadding(dp(9), dp(1), dp(9), dp(1));
        more.setOnClickListener(v -> {
            pw.dismiss();
            EmojiPicker.show(MainActivity.this, e -> {
                if (net != null) net.sendReaction(mid, e);
                applyReaction(net == null ? "" : net.id(), mid, e);
            });
        });
        row.addView(more);
        row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = row.getMeasuredWidth(), h = row.getMeasuredHeight();
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        int x = loc[0] + (anchor.getWidth() - w) / 2;
        int y = loc[1] - h - dp(8);
        pw.showAtLocation(anchor, Gravity.NO_GRAVITY,
                Math.max(dp(8), Math.min(x, getResources().getDisplayMetrics().widthPixels - w - dp(8))),
                Math.max(dp(8), y));
        if (anchor.getParent() != null) anchor.getParent().requestDisallowInterceptTouchEvent(false);
    }

    /** One reaction per person per message: the same emoji again takes it back. */
    void applyReaction(String userId, String mid, String emoji) {
        java.util.LinkedHashMap<String, String> m = reacts.get(mid);
        if (m == null) {
            m = new java.util.LinkedHashMap<>();
            reacts.put(mid, m);
        }
        String cur = m.get(userId);
        if (emoji.equals(cur)) m.remove(userId);
        else m.put(userId, emoji);
        renderReactions(mid);
    }

    /** Draws the little pills under the bubble: the emoji, and a count when more than one person picked it. */
    void renderReactions(String mid) {
        LinearLayout strip = msgStrips.get(mid);
        if (strip == null) return;
        java.util.LinkedHashMap<String, String> m = reacts.get(mid);
        strip.removeAllViews();
        if (m == null || m.isEmpty()) {
            strip.setVisibility(View.GONE);
            return;
        }
        java.util.LinkedHashMap<String, Integer> count = new java.util.LinkedHashMap<>();
        for (String e : m.values()) {
            Integer c = count.get(e);
            count.put(e, c == null ? 1 : c + 1);
        }
        for (java.util.Map.Entry<String, Integer> en : count.entrySet()) {
            TextView pill = tv(en.getValue() > 1 ? en.getKey() + " " + en.getValue() : en.getKey(),
                    11.5f, C_TEXT, false);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(7), dp(2), dp(7), dp(2));
            pill.setBackground(roundStroke(C_LIGHT, 11, 0xFFC9ECDF, 1f));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(4));
            strip.addView(pill, p);
        }
        strip.setVisibility(View.VISIBLE);
    }

    void scrollDown() {
        msgsScroll.post(() -> msgsScroll.fullScroll(View.FOCUS_DOWN));
    }

    /** Opens the system page where the lock-screen overlay permission lives. */
    void openFullScreenSettings() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)); }
            catch (Throwable ignored) {}
        }
    }

    boolean canUseFullScreen() {
        if (Build.VERSION.SDK_INT < 34) return true;
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.canUseFullScreenIntent();
        } catch (Throwable e) {
            return true;
        }
    }

    /** Once per install: tell the user how to let the circles open on the lock screen by themselves. */
    void maybeAskFullScreen() {
        if (canUseFullScreen()) return;
        try {
            android.content.SharedPreferences p = getSharedPreferences("qareeb", MODE_PRIVATE);
            if (p.getBoolean("asked_fsi", false)) return;
            p.edit().putBoolean("asked_fsi", true).commit();
        } catch (Throwable ignored) {}
        new android.app.AlertDialog.Builder(this)
                .setTitle("دايرتين شاشة القفل")
                .setMessage("عشان المايك والجرس يظهروا لوحدهم على شاشة القفل، فعّل «الإشعارات بملء الشاشة» لقريب من الإعدادات.")
                .setPositiveButton("افتح الإعدادات", (d, w) -> openFullScreenSettings())
                .setNegativeButton("بعدين", null)
                .show();
    }

    void showDiagnostics() {
        if (net == null) return;
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        sb.append("اسمك: ").append(myName).append("\n\n");
        if (net.peers().isEmpty()) {
            sb.append("مفيش أجهزة ظاهرة على الشبكة.");
        } else {
            for (Net.Peer p : net.peers()) {
                sb.append(p.name).append("\n");
                sb.append("IP: ").append(p.ip == null ? "—" : p.ip).append("\n");
                sb.append("إشارة: ").append((now - p.lastHello) / 1000).append(" ث");
                sb.append(" · رسايل: ").append(p.lastMsg == 0 ? "—" : ((now - p.lastMsg) / 1000) + " ث");
                sb.append(" · صوت: ").append(p.lastAudio == 0 ? "—" : ((now - p.lastAudio) / 1000) + " ث");
                sb.append("\n\n");
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("تشخيص الشبكة")
                .setMessage(sb.toString())
                .setPositiveButton("تمام", null)
                .setNeutralButton("إعدادات ملء الشاشة", (d, w) -> openFullScreenSettings())
                .show();
    }

    void showLastCrash() {
        try {
            java.io.File f = new java.io.File(getFilesDir(), QareebApp.CRASH_FILE);
            if (!f.exists()) return;
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            f.delete();
            String text = new String(bo.toByteArray(), "UTF-8");
            new android.app.AlertDialog.Builder(this)
                    .setTitle("آخر مرة البرنامج وقع — ابعتلي الصورة دي")
                    .setMessage(text.length() > 3000 ? text.substring(0, 3000) : text)
                    .setPositiveButton("تمام", null)
                    .show();
        } catch (Throwable ignored) {}
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (current == this) current = null;
        releaseFastWifi();
        if (RoomService.instance == null) {
            try { if (net != null) net.stop(); } catch (Throwable ignored) {}
            try { if (audio != null) audio.stop(); } catch (Throwable ignored) {}
        } else if (net != null) {
            net.setListener(null);
        }
        try { if (mcLock != null) mcLock.release(); } catch (Throwable ignored) {}
        ui.removeCallbacksAndMessages(null);
    }
}
