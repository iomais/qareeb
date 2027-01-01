package com.islam.qareeb;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

/**
 * Two big circles over the lock screen: talk and ring. No card, no frame, no text —
 * the wallpaper stays visible behind them. Tap a circle to toggle, tap anywhere else
 * to dismiss.
 */
public class LockActivity extends Activity {

    static final int C_GREEN = 0xFF0D8563, C_RED = 0xFFC33F2B, C_LIGHT = 0xFFEAF7F1,
            C_LINE = 0xFFC9ECDF;

    FrameLayout root;
    FrameLayout micCircle, ringCircle;
    /** talking starts 500 ms after the touch, exactly like the mic inside the app */
    static final long HOLD_MS = 500;

    final Runnable startTalk = new Runnable() {
        @Override public void run() {
            MainActivity.setTalkingFromLock(LockActivity.this, true);
            paint();
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));

        root = new FrameLayout(this);
        root.setBackgroundColor(0x00000000);
        root.setOnClickListener(v -> finish());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        // talk on the right, ring on the left, whatever the device locale is
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        micCircle = circle(Icons.icon(this, "ic_mic_ptt.png", C_GREEN), false);
        ringCircle = circle(bell(), false);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(dp(140), dp(140));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(dp(140), dp(140));
        lp1.setMarginEnd(dp(40));
        row.addView(micCircle, lp1);
        row.addView(ringCircle, lp2);

        // talk works like the mic in the app: hold to talk, release to stop. A cancelled
        // gesture (a stray swipe, the screen turning off) stops it too.
        micCircle.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    micCircle.setPressed(true);
                    // nothing on touch: talking only opens after HOLD_MS, like the in-app mic
                    micCircle.removeCallbacks(startTalk);
                    micCircle.postDelayed(startTalk, HOLD_MS);
                    return true;
                }
                if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    micCircle.setPressed(false);
                    micCircle.removeCallbacks(startTalk);      // a short touch: no talk, no buzz
                    MainActivity.setTalkingFromLock(LockActivity.this, false);
                    paint();
                    return true;
                }
                return true;
            }
        });
        // the bell behaves the same way: hold to ring the room, release to stop
        ringCircle.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    ringCircle.setPressed(true);
                    // one buzz here too; the stepped pulses come from the shared ring buzz
                    MainActivity.setRingingFromLock(LockActivity.this, true);
                    paint();
                    return true;
                }
                if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    ringCircle.setPressed(false);
                    MainActivity.setRingingFromLock(LockActivity.this, false);
                    paint();
                    return true;
                }
                return true;
            }
        });

        final FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, -2);
        rlp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        root.addView(row, rlp);
        setContentView(root);
        // the middle of the lower half of the screen, not the middle of the screen
        root.post(new Runnable() {
            @Override public void run() {
                int h = root.getHeight();
                rlp.topMargin = (int) (h * 0.75f) - dp(70);
                row.setLayoutParams(rlp);
            }
        });
        paint();
    }

    @Override protected void onResume() {
        super.onResume();
        paint();
    }

    @Override protected void onPause() {
        // leaving the overlay (or the screen going off) always releases the mic and the bell
        if (micCircle != null) micCircle.removeCallbacks(startTalk);
        MainActivity.setTalkingFromLock(this, false);
        MainActivity.setRingingFromLock(this, false);
        super.onPause();
    }

    /** The circles carry the state: mic turns red while talking, the bell fills while ringing. */
    void paint() {
        boolean talking = MainActivity.isTalkingNow();
        boolean ringing = MainActivity.isRingingNow();
        micCircle.setBackground(round(talking ? C_RED : C_LIGHT, talking ? C_RED : C_LINE));
        micCircle.removeAllViews();
        micCircle.addView(Icons.icon(this, "ic_mic_ptt.png", talking ? 0xFFFFFFFF : C_GREEN), iconLp());
        ringCircle.setBackground(round(ringing ? C_GREEN : C_LIGHT, ringing ? C_GREEN : C_LINE));
        ringCircle.removeAllViews();
        ringCircle.addView(bell(ringing ? 0xFFFFFFFF : C_GREEN), iconLp());
    }

    FrameLayout.LayoutParams iconLp() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(58), dp(58));
        lp.gravity = Gravity.CENTER;
        return lp;
    }

    FrameLayout circle(View icon, boolean filled) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(round(C_LIGHT, C_LINE));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(58), dp(58));
        lp.gravity = Gravity.CENTER;
        f.addView(icon, lp);
        return f;
    }

    /** The bell, drawn to match the vector used in the notification. */
    View bell() { return bell(C_GREEN); }

    View bell(final int color) {
        return new View(this) {
            @Override protected void onDraw(android.graphics.Canvas cv) {
                float w = getWidth(), h = getHeight();
                android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                android.graphics.Path path = new android.graphics.Path();
                float s = Math.min(w, h) / 24f;
                cv.save();
                cv.translate((w - 24 * s) / 2f, (h - 24 * s) / 2f);
                cv.scale(s, s);
                path.moveTo(12, 2.6f);
                path.cubicTo(12.94f, 2.6f, 13.7f, 3.36f, 13.7f, 4.3f);
                path.lineTo(13.7f, 4.7f);
                path.cubicTo(16.3f, 5.5f, 17.8f, 7.9f, 17.8f, 10.3f);
                path.lineTo(17.8f, 13.7f);
                path.lineTo(19.4f, 15.9f);
                path.cubicTo(19.9f, 16.6f, 19.4f, 17.3f, 18.7f, 17.3f);
                path.lineTo(5.3f, 17.3f);
                path.cubicTo(4.6f, 17.3f, 4.1f, 16.6f, 4.6f, 15.9f);
                path.lineTo(6.2f, 13.7f);
                path.lineTo(6.2f, 10.3f);
                path.cubicTo(6.2f, 7.9f, 7.7f, 5.5f, 10.3f, 4.7f);
                path.lineTo(10.3f, 4.3f);
                path.cubicTo(10.3f, 3.36f, 11.06f, 2.6f, 12f, 2.6f);
                path.close();
                path.moveTo(9.8f, 18.4f);
                path.lineTo(14.2f, 18.4f);
                path.cubicTo(14.2f, 19.6f, 13.2f, 20.6f, 12f, 20.6f);
                path.cubicTo(10.8f, 20.6f, 9.8f, 19.6f, 9.8f, 18.4f);
                path.close();
                cv.drawPath(path, p);
                cv.restore();
            }
        };
    }

    GradientDrawable round(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        g.setStroke(dp(2), stroke);
        return g;
    }

    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
}
