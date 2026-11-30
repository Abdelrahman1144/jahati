package com.jahati.phone;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** Image view with pinch zoom, pan and double-tap zoom. */
public class ZoomableImageView extends ImageView {

    private final Matrix matrix = new Matrix();
    private final float[] vals = new float[9];
    private float minScale = 1f, maxScale = 6f, currentScale = 1f;
    private float lastX, lastY;
    private int activePointers = 0;
    private ScaleGestureDetector scaleDetector;
    private GestureDetector tapDetector;

    public ZoomableImageView(Context c) { super(c); init(c); }
    public ZoomableImageView(Context c, AttributeSet a) { super(c, a); init(c); }

    private void init(Context c) {
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float f = d.getScaleFactor();
                float target = currentScale * f;
                if (target < minScale) f = minScale / currentScale;
                if (target > maxScale) f = maxScale / currentScale;
                if (f == 0 || Float.isNaN(f)) return true;
                currentScale *= f;
                matrix.postScale(f, f, d.getFocusX(), d.getFocusY());
                clamp();
                setImageMatrix(matrix);
                return true;
            }
        });
        tapDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (currentScale > minScale * 1.2f) {
                    fitCenter();
                } else {
                    float f = 2.5f;
                    currentScale = Math.min(maxScale, currentScale * f);
                    matrix.postScale(f, f, e.getX(), e.getY());
                    clamp();
                    setImageMatrix(matrix);
                }
                return true;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        fitCenter();
    }

    public void fitCenter() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || getHeight() == 0) return;
        float dw = d.getIntrinsicWidth();
        float dh = d.getIntrinsicHeight();
        if (dw <= 0 || dh <= 0) return;
        float s = Math.min(getWidth() / dw, getHeight() / dh);
        matrix.reset();
        matrix.postScale(s, s);
        matrix.postTranslate((getWidth() - dw * s) / 2f, (getHeight() - dh * s) / 2f);
        currentScale = 1f;
        minScale = 1f;
        setImageMatrix(matrix);
    }

    private void clamp() {
        matrix.getValues(vals);
        float tx = vals[Matrix.MTRANS_X];
        float ty = vals[Matrix.MTRANS_Y];
        float scale = vals[Matrix.MSCALE_X];
        Drawable d = getDrawable();
        if (d == null) return;
        float dw = d.getIntrinsicWidth() * scale;
        float dh = d.getIntrinsicHeight() * scale;
        float dx = 0, dy = 0;
        if (dw <= getWidth()) dx = (getWidth() - dw) / 2f - tx;
        else {
            if (tx > 0) dx = -tx;
            if (tx + dw < getWidth()) dx = getWidth() - (tx + dw);
        }
        if (dh <= getHeight()) dy = (getHeight() - dh) / 2f - ty;
        else {
            if (ty > 0) dy = -ty;
            if (ty + dh < getHeight()) dy = getHeight() - (ty + dh);
        }
        matrix.postTranslate(dx, dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        scaleDetector.onTouchEvent(ev);
        tapDetector.onTouchEvent(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = ev.getX();
                lastY = ev.getY();
                activePointers = 1;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                activePointers = ev.getPointerCount();
                break;
            case MotionEvent.ACTION_MOVE:
                if (ev.getPointerCount() == 1 && !scaleDetector.isInProgress()) {
                    float dx = ev.getX() - lastX;
                    float dy = ev.getY() - lastY;
                    lastX = ev.getX();
                    lastY = ev.getY();
                    matrix.postTranslate(dx, dy);
                    clamp();
                    setImageMatrix(matrix);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointers = 0;
                break;
        }
        return true;
    }
}
