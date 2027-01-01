package com.islam.qareeb;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.io.InputStream;
import java.util.HashMap;

/** Small canvas icons so the app needs no image assets. */
public class Icons {

    static float dp(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }

    private static final HashMap<String, Bitmap> ASSETS = new HashMap<>();

    static Bitmap asset(Context c, String name) {
        if (ASSETS.containsKey(name)) return ASSETS.get(name);
        Bitmap b = null;
        try (InputStream in = c.getAssets().open(name)) {
            b = BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            b = null;
        }
        ASSETS.put(name, b);
        return b;
    }

    /** One of the user's chosen icons, a transparent PNG in assets/, tinted to `color`. */
    public static View icon(final Context c, final String name, final int color) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                Bitmap b = asset(getContext(), name);
                if (b == null) return;
                float w = getWidth(), h = getHeight();
                float s = Math.min(w, h);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                float x = (w - s) / 2f, y = (h - s) / 2f;
                cv.drawBitmap(b, null, new RectF(x, y, x + s, y + s), p);
            }
        };
    }

    public static View wifi(final Context c, final int color) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 1.8f));
                p.setStrokeCap(Paint.Cap.ROUND);
                float cx = w / 2f, cy = h * 0.74f;
                float r1 = w * 0.44f, r2 = w * 0.25f;
                cv.drawArc(new RectF(cx - r1, cy - r1, cx + r1, cy + r1), 225, 90, false, p);
                cv.drawArc(new RectF(cx - r2, cy - r2, cx + r2, cy + r2), 225, 90, false, p);
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx, cy - h * 0.04f, w * 0.075f, p);
            }
        };
    }

    public static View mic(final Context c, final int color, final boolean crossed) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 2f));
                p.setStrokeCap(Paint.Cap.ROUND);
                float cx = w / 2f;
                RectF cap = new RectF(cx - w * 0.13f, h * 0.10f, cx + w * 0.13f, h * 0.56f);
                cv.drawRoundRect(cap, w * 0.13f, w * 0.13f, p);
                RectF bowl = new RectF(cx - w * 0.25f, h * 0.28f, cx + w * 0.25f, h * 0.70f);
                cv.drawArc(bowl, 0, 180, false, p);
                cv.drawLine(cx, h * 0.70f, cx, h * 0.86f, p);
                if (crossed) {
                    Paint q = new Paint(p);
                    q.setStrokeWidth(dp(getContext(), 2.4f));
                    cv.drawLine(w * 0.22f, h * 0.20f, w * 0.78f, h * 0.82f, q);
                }
            }
        };
    }


    public static View earpiece(final Context c, final int color) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 1.9f));
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                Path path = new Path();
                path.moveTo(w * 0.26f, h * 0.20f);
                path.lineTo(w * 0.40f, h * 0.34f);
                path.lineTo(w * 0.33f, h * 0.48f);
                path.cubicTo(w * 0.48f, h * 0.68f, w * 0.62f, h * 0.74f, w * 0.70f, h * 0.66f);
                path.lineTo(w * 0.84f, h * 0.80f);
                path.lineTo(w * 0.74f, h * 0.92f);
                path.cubicTo(w * 0.44f, h * 0.92f, w * 0.08f, h * 0.56f, w * 0.08f, h * 0.30f);
                path.close();
                cv.drawPath(path, p);
            }
        };
    }

    public static View speaker(final Context c, final int color, final boolean crossed) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.FILL);
                Path body = new Path();
                body.moveTo(w * 0.14f, h * 0.38f);
                body.lineTo(w * 0.30f, h * 0.38f);
                body.lineTo(w * 0.50f, h * 0.20f);
                body.lineTo(w * 0.50f, h * 0.80f);
                body.lineTo(w * 0.30f, h * 0.62f);
                body.lineTo(w * 0.14f, h * 0.62f);
                body.close();
                cv.drawPath(body, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 1.8f));
                p.setStrokeCap(Paint.Cap.ROUND);
                cv.drawArc(new RectF(w * 0.52f, h * 0.30f, w * 0.86f, h * 0.70f), -55, 110, false, p);
                if (crossed) {
                    Paint q = new Paint(p);
                    q.setStrokeWidth(dp(getContext(), 2.2f));
                    cv.drawLine(w * 0.18f, h * 0.18f, w * 0.86f, h * 0.86f, q);
                }
            }
        };
    }


    public static View bell(final Context c, final int color) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 1.9f));
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                Path body = new Path();
                body.moveTo(w * 0.20f, h * 0.72f);
                body.lineTo(w * 0.30f, h * 0.59f);
                body.lineTo(w * 0.30f, h * 0.42f);
                body.cubicTo(w * 0.30f, h * 0.24f, w * 0.42f, h * 0.17f, w * 0.50f, h * 0.17f);
                body.cubicTo(w * 0.58f, h * 0.17f, w * 0.70f, h * 0.24f, w * 0.70f, h * 0.42f);
                body.lineTo(w * 0.70f, h * 0.59f);
                body.lineTo(w * 0.80f, h * 0.72f);
                body.close();
                cv.drawPath(body, p);
                cv.drawArc(new RectF(w * 0.40f, h * 0.72f, w * 0.60f, h * 0.86f), 0, 180, false, p);
                cv.drawLine(w * 0.50f, h * 0.17f, w * 0.50f, h * 0.10f, p);
            }
        };
    }

    public static View power(final Context c, final int color) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 2f));
                p.setStrokeCap(Paint.Cap.ROUND);
                float cx = w / 2f, cy = h / 2f, r = w * 0.30f;
                RectF box = new RectF(cx - r, cy - r * 0.9f, cx + r, cy + r * 1.1f);
                cv.drawArc(box, -60, 300, false, p);
                cv.drawLine(cx, h * 0.14f, cx, h * 0.50f, p);
            }
        };
    }

    public static View send(final Context c, final int color) {
        return new View(c) {
            @Override protected void onDraw(Canvas cv) {
                float w = getWidth(), h = getHeight();
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.FILL);
                Path path = new Path();
                path.moveTo(w * 0.16f, h * 0.50f);
                path.lineTo(w * 0.86f, h * 0.14f);
                path.lineTo(w * 0.62f, h * 0.50f);
                path.lineTo(w * 0.86f, h * 0.86f);
                path.close();
                cv.drawPath(path, p);
            }
        };
    }
}
