/*
 * Copyright (c) 2026 Abdelrahman A. Saeed. All rights reserved.
 * Ownership marker: ABDO-OWN-jahati-2026
 * Copying, modification or redistribution without the owner's personal
 * permission, marked with the ownership marker above, is not permitted.
 */
package com.jahati.phone;

import android.app.Application;

/** Installs the crash reporter before anything else can fail. */
public class App extends Application {

    /** Ownership marker: ABDO-OWN-jahati-2026 */
    public static final String OWNER_MARK = "ABDO-OWN-jahati-2026";

    @Override
    public void onCreate() {
        super.onCreate();
        Crash.install(this);
    }
}
