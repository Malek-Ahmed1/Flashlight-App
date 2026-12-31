package com.kaboasnova.flashlight;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.startapp.sdk.adsbase.Ad;
import com.startapp.sdk.adsbase.StartAppAd;
import com.startapp.sdk.adsbase.StartAppSDK;
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener;
import com.startapp.sdk.adsbase.adlisteners.AdEventListener;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One shared export-only interstitial gate.
 * Failed, unavailable, or slow ads never block saving a user's file.
 */
public final class ExportAdGate {
    private static final String TAG = "KaboasExportAds";
    private static final String APP_ID = "211205423";
    private static final long COOLDOWN_MS = 60_000L;
    private static final long FAIL_OPEN_TIMEOUT_MS = 12_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean initialized;
    private static volatile boolean initializing;
    private static volatile long lastDisplayedAt;
    private static final AtomicBoolean adInProgress = new AtomicBoolean(false);

    private ExportAdGate() { }

    public static void initialize(Context context) {
        if (initialized || initializing) return;
        synchronized (ExportAdGate.class) {
            if (initialized || initializing) return;
            initializing = true;
        }
        try {
            StartAppSDK.setTestAdsEnabled(false);
            StartAppSDK.initParams(context.getApplicationContext(), APP_ID)
                    .setReturnAdsEnabled(false)
                    .setCallback(() -> {
                        initialized = true;
                        initializing = false;
                        Log.i(TAG, "Start.io initialized; export-only ad mode active.");
                    })
                    .init();
        } catch (RuntimeException error) {
            initializing = false;
            Log.e(TAG, "Start.io initialization failed; exports remain available.", error);
        }
    }

    public static void showThen(Activity activity, Runnable continueExport) {
        if (activity == null || continueExport == null) return;
        if (activity.isFinishing() || (android.os.Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
            return;
        }
        if (!initialized) {
            initialize(activity.getApplicationContext());
            final long deadline = android.os.SystemClock.uptimeMillis() + 8_000L;
            final Runnable[] waitForSdk = new Runnable[1];
            waitForSdk[0] = () -> {
                if (activity.isFinishing()
                        || (android.os.Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) return;
                if (initialized) {
                    showThen(activity, continueExport);
                } else if (android.os.SystemClock.uptimeMillis() >= deadline) {
                    continueExport.run();
                } else {
                    MAIN.postDelayed(waitForSdk[0], 200L);
                }
            };
            MAIN.post(waitForSdk[0]);
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (lastDisplayedAt != 0L && now - lastDisplayedAt < COOLDOWN_MS) {
            continueExport.run();
            return;
        }
        // A second export while an interstitial is loading/showing must not queue another ad.
        if (!adInProgress.compareAndSet(false, true)) {
            continueExport.run();
            return;
        }

        AtomicBoolean continued = new AtomicBoolean(false);
        Runnable proceed = () -> {
            if (!continued.compareAndSet(false, true)) return;
            MAIN.removeCallbacksAndMessages(continued);
            adInProgress.set(false);
            if (!activity.isFinishing()
                    && !(android.os.Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
                activity.runOnUiThread(continueExport);
            }
        };
        MAIN.postAtTime(() -> proceed.run(), continued, android.os.SystemClock.uptimeMillis() + FAIL_OPEN_TIMEOUT_MS);

        try {
            StartAppAd ad = new StartAppAd(activity);
            ad.loadAd(new AdEventListener() {
                @Override public void onReceiveAd(Ad received) {
                    activity.runOnUiThread(() -> {
                        if (continued.get() || activity.isFinishing()
                                || (android.os.Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
                            proceed.run();
                            return;
                        }
                        try {
                            ad.showAd(new AdDisplayListener() {
                                @Override public void adHidden(Ad hidden) { proceed.run(); }
                                @Override public void adDisplayed(Ad displayed) { lastDisplayedAt = android.os.SystemClock.elapsedRealtime(); }
                                @Override public void adClicked(Ad clicked) { }
                                @Override public void adNotDisplayed(Ad notDisplayed) { proceed.run(); }
                            });
                        } catch (RuntimeException error) {
                            Log.e(TAG, "Export interstitial could not be shown; continuing save.", error);
                            proceed.run();
                        }
                    });
                }

                @Override public void onFailedToReceiveAd(Ad failed) {
                    Log.w(TAG, "No export interstitial available; continuing save.");
                    proceed.run();
                }
            });
        } catch (RuntimeException error) {
            Log.e(TAG, "Export ad request failed; continuing save.", error);
            proceed.run();
        }
    }
}
