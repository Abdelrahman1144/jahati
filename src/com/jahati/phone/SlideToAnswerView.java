package com.jahati.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * The pill you drag to answer: a dark track with a round white knob carrying the
 * green handset. Drag the knob most of the way across and the call is answered.
 */
public class SlideToAnswerView extends View {

    public interface OnAnswered {
        void onAnswered();
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private Drawable icon;
    private OnAnswered listener;
    private float knobX = 0f;
    private float maxX = 0f;
    private float knobSize = 0f;
    private boolean dragging = false;
    private float downX = 0f;
    private float startX = 0f;
    private boolean answered = false;

    public SlideToAnswerView(Context c) {
        this(c, null);
    }

    public SlideToAnswerView(Context c, AttributeSet a) {
        super(c, a);
        track.setColor(0x4DFFFFFF);
        fill.setColor(0x33FFFFFF);
        knobPaint.setColor(0xFFFFFFFF);
        label.setColor(0xE6FFFFFF);
        label.setTextSize(Ui.dp(c, 15));
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        try {
            icon = c.getDrawable(R.drawable.ic_call);
            if (icon != null) {
                icon.setTint(0xFF2ECC71);
            }
        } catch (Throwable ignored) {
        }
        setClickable(true);
    }

    public void setOnAnswered(OnAnswered l) {
        listener = l;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        knobSize = h;
        maxX = Math.max(0, w - h);
        knobX = 0f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float h = getHeight();
        float r = h / 2f;
        rect.set(0, 0, getWidth(), h);
        canvas.drawRoundRect(rect, r, r, track);
        if (knobX > 0) {
            rect.set(0, 0, knobX + r * 2, h);
            canvas.drawRoundRect(rect, r, r, fill);
        }
        canvas.drawCircle(knobX + r, r, r - Ui.dp(getContext(), 3), knobPaint);
        if (icon != null) {
            int s = (int) (h * 0.42f);
            int cx = (int) (knobX + r - s / 2f);
            int cy = (int) (r - s / 2f);
            icon.setBounds(cx, cy, cx + s, cy + s);
            icon.draw(canvas);
        }
        if (knobX < maxX * 0.25f) {
            float ty = r - (label.descent() + label.ascent()) / 2f;
            canvas.drawText(T.of("اسحب للرد"), getWidth() / 2f + r / 2f, ty, label);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (answered) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                downX = e.getX();
                startX = knobX;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) break;
                knobX = Math.min(maxX, Math.max(0f, startX + (e.getX() - downX)));
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (knobX >= maxX * 0.72f) {
                    answered = true;
                    knobX = maxX;
                    invalidate();
                    if (listener != null) listener.onAnswered();
                } else {
                    knobX = 0f;
                    invalidate();
                }
                break;
        }
        return true;
    }
}
