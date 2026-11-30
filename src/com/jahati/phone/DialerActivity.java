package com.jahati.phone;

/** Launcher entry "الهاتف": same app, opens straight on the keypad. */
public class DialerActivity extends MainActivity {
    @Override
    protected boolean startOnDialer() {
        return true;
    }
}
