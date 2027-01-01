package com.kaboasnova.flashlight;

import android.app.Application;

/** Keeps application startup independent from optional advertising SDK initialization. */
public class KaboasApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        // Start.io is initialized lazily by ExportAdGate only when the user exports a file.
    }
}
