package com.jahati.phone;

import android.app.Application;

/** Installs the crash reporter before anything else can fail. */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Crash.install(this);
    }
}
