package com.kaboasnova.flashlight;

import android.app.Application;

/** Initializes Start.io once; interstitials are requested only for explicit file exports. */
public class KaboasApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        ExportAdGate.initialize(this);
    }
}
