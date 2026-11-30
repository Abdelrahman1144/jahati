package com.jahati.phone;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.EditText;

/** The keypad's number field: a real editable field with a blinking cursor, but no system keyboard. */
public class DialField extends EditText {
    public interface OnCursor {
        void moved(int start, int end);
    }

    public interface OnMenu {
        boolean handle(int id);
    }

    private OnMenu menu;

    public void setOnMenu(OnMenu m) {
        menu = m;
    }

    @Override
    public boolean onTextContextMenuItem(int id) {
        if (menu != null && menu.handle(id)) return true;
        return super.onTextContextMenuItem(id);
    }

    public boolean internal = false;
    private OnCursor listener;

    public DialField(Context c) {
        super(c);
        init();
    }

    public DialField(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    public DialField(Context c, AttributeSet a, int s) {
        super(c, a, s);
        init();
    }

    private void init() {
        try {
            setShowSoftInputOnFocus(false);
            setCursorVisible(true);
            setFocusableInTouchMode(true);
            setBackground(null);
        } catch (Throwable ignored) {
        }
    }

    public void setOnCursor(OnCursor l) {
        listener = l;
    }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (!internal && listener != null) listener.moved(selStart, selEnd);
    }
}
