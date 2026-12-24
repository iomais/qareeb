package com.islam.qareeb;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Chat bubble with an optional tail on a top corner. */
public class Bubble extends Drawable {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fill;
    private final int stroke;
    private final float strokeW;
    private final float radius;
    private final int tail; // 0 none, 1 incoming (left-top in RTL), 2 mine (right-top in RTL)
    private final float tailW;

    public Bubble(int fill, int stroke, float strokeW, float radius, int tail, float tailW) {
        this.fill = fill;
        this.stroke = stroke;
        this.strokeW = strokeW;
        this.radius = radius;
        this.tail = tail;
        this.tailW = tailW;
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        float tw = tail == 0 ? 0 : tailW;
        RectF body = new RectF(b.left + (tail == 1 ? tw : 0), b.top,
                b.right - (tail == 2 ? tw : 0), b.bottom);
        float[] radii = new float[]{radius, radius, radius, radius, radius, radius, radius, radius};
        if (tail == 1) { radii[0] = 0; radii[1] = 0; }
        if (tail == 2) { radii[2] = 0; radii[3] = 0; }
        Path path = new Path();
        path.addRoundRect(body, radii, Path.Direction.CW);
        if (tail == 1) {
            path.moveTo(body.left, body.top);
            path.lineTo(b.left, body.top);
            path.lineTo(body.left, body.top + tw);
            path.close();
        } else if (tail == 2) {
            path.moveTo(body.right, body.top);
            path.lineTo(b.right, body.top);
            path.lineTo(body.right, body.top + tw);
            path.close();
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawPath(path, p);
        if (stroke != 0 && strokeW > 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(strokeW);
            p.setColor(stroke);
            c.drawPath(path, p);
        }
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
