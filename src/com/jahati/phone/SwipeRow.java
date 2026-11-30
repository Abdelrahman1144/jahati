package com.jahati.phone;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Row that reveals a green "call" action when you drag to the right
 * and a blue "message" action when you drag to the left.
 */
public class SwipeRow extends FrameLayout {

    public interface Listener {
        void onSwipeCall();
        void onSwipeMessage();
    }

    private View content;
    private View callPanel;
    private View msgPanel;
    private Listener listener;

    private float downX, downY;
    private float lastDx;
    private boolean dragging;
    private int slop;
    private int touchSlopY;

    public SwipeRow(Context c) { super(c); init(c); }
    public SwipeRow(Context c, AttributeSet a) { super(c, a); init(c); }
    public SwipeRow(Context c, AttributeSet a, int d) { super(c, a, d); init(c); }

    private void init(Context c) {
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        touchSlopY = slop;
    }

    public void setListener(Listener l) { this.listener = l; }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        content = findViewById(R.id.content);
        callPanel = findViewById(R.id.callPanel);
        msgPanel = findViewById(R.id.msgPanel);
        if (callPanel != null) callPanel.setAlpha(0f);
        if (msgPanel != null) msgPanel.setAlpha(0f);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                dragging = false;
                lastDx = 0;
                if (content != null) content.setAlpha(0.82f);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - downX;
                if (!dragging) {
                    if (Math.abs(dx) > slop) {
                        dragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    } else {
                        return true;
                    }
                }
                lastDx = dx;
                if (content != null) content.setTranslationX(dx);
                float p = Math.min(1f, Math.abs(dx) / (getWidth() * 0.45f));
                if (dx > 0) {
                    if (callPanel != null) callPanel.setAlpha(p);
                    if (msgPanel != null) msgPanel.setAlpha(0f);
                } else {
                    if (msgPanel != null) msgPanel.setAlpha(p);
                    if (callPanel != null) callPanel.setAlpha(0f);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                float dx = ev.getX() - downX;
                boolean wasDragging = dragging;
                if (wasDragging && Math.abs(dx) > getWidth() * 0.30f) {
                    fire(dx > 0);
                } else if (!wasDragging) {
                    performClick();
                }
                reset();
                dragging = false;
                if (content != null) content.animate().alpha(1f).setDuration(120).start();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                reset();
                dragging = false;
                if (content != null) content.animate().alpha(1f).setDuration(120).start();
                return true;
            }
        }
        return super.onTouchEvent(ev);
    }

    private void fire(boolean call) {
        if (listener != null) {
            if (call) listener.onSwipeCall();
            else listener.onSwipeMessage();
        }
    }

    public void reset() {
        if (content != null) content.animate().translationX(0f).setDuration(160).start();
        if (callPanel != null) callPanel.animate().alpha(0f).setDuration(160).start();
        if (msgPanel != null) msgPanel.animate().alpha(0f).setDuration(160).start();
    }
}
