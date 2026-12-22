package com.kaboasnova.flashlight;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.graphics.Color;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.startapp.sdk.adsbase.Ad;
import com.startapp.sdk.adsbase.StartAppAd;
import com.startapp.sdk.adsbase.StartAppSDK;
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener;
import com.startapp.sdk.adsbase.adlisteners.AdEventListener;

public class MainActivity extends Activity {
    private static final String TAG = "FlashlightAds";
    private static final int CAMERA_PERMISSION_REQUEST = 100;
    private static final String STARTIO_APP_ID = "211205423";
    private static final long AD_COOLDOWN_MS = 60_000L;

    private CameraManager cameraManager;
    private String cameraId;
    private boolean isTorchOn = false;

    private boolean sdkInitialized = false;
    private boolean sdkInitializing = false;
    private boolean interstitialLoading = false;
    private StartAppAd interstitialAd;
    private long lastAdShownAt = 0L;

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkCallbackRegistered = false;

    private Button torchButton;
    private TextView statusText;
    private TextView adStatusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        buildScreen();
        findFlashCamera();
        initializeStartIo();

        if (cameraId == null) {
            statusText.setText("This device has no available flashlight.");
            torchButton.setEnabled(false);
        }
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(13, 18, 30));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.addView(content, new LinearLayout.LayoutParams(-1, -1));

        TextView title = new TextView(this);
        title.setText("KABOAS NOVA");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.12f);
        content.addView(title, new LinearLayout.LayoutParams(-1, dp(60)));

        statusText = new TextView(this);
        statusText.setText("FLASHLIGHT IS OFF");
        statusText.setTextColor(Color.LTGRAY);
        statusText.setTextSize(14);
        statusText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, dp(64));
        statusParams.topMargin = dp(24);
        content.addView(statusText, statusParams);

        adStatusText = new TextView(this);
        adStatusText.setText("AD: START.IO INITIALIZING...");
        adStatusText.setTextColor(Color.GRAY);
        adStatusText.setTextSize(10);
        adStatusText.setGravity(Gravity.CENTER);
        adStatusText.setPadding(dp(8), dp(8), dp(8), dp(8));
        adStatusText.setMaxLines(6);
        adStatusText.setHorizontallyScrolling(false);
        adStatusText.setTextIsSelectable(true);
        content.addView(adStatusText, new LinearLayout.LayoutParams(-1, dp(104)));

        torchButton = new Button(this);
        torchButton.setText("TURN ON");
        torchButton.setTextSize(18);
        torchButton.setAllCaps(false);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(64));
        buttonParams.setMargins(dp(12), dp(24), dp(12), dp(12));
        content.addView(torchButton, buttonParams);
        torchButton.setOnClickListener(v -> toggleTorch());

        TextView footer = new TextView(this);
        footer.setText("Simple • Fast • Reliable");
        footer.setTextColor(Color.GRAY);
        footer.setTextSize(12);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, dp(48));
        footerParams.topMargin = dp(24);
        content.addView(footer, footerParams);

        setContentView(root);
    }

    private void initializeStartIo() {
        if (sdkInitialized || sdkInitializing || isFinishing()) return;

        sdkInitializing = true;
        updateAdStatus("AD: INITIALIZING START.IO...", Color.GRAY);

        try {
            // Keep test ads enabled until the publisher integration is verified.
            StartAppSDK.setTestAdsEnabled(true);
            StartAppSDK.initParams(this, STARTIO_APP_ID)
                    .setReturnAdsEnabled(false)
                    .setCallback(() -> runOnUiThread(() -> {
                        sdkInitializing = false;
                        if (isFinishing() || isDestroyed()) return;
                        sdkInitialized = true;
                        Log.i(TAG, "Start.io SDK initialized. SDK=" + StartAppSDK.getVersion());
                        updateAdStatus("AD: START.IO READY - LOADING TEST AD", Color.rgb(70, 150, 220));
                        loadInterstitialAd();
                    }))
                    .init();
        } catch (RuntimeException e) {
            sdkInitializing = false;
            Log.e(TAG, "Start.io initialization failed.", e);
            updateAdStatus("AD: START.IO INIT ERROR - " + e.getMessage(),
                    Color.rgb(220, 120, 80));
        }
    }

    private void updateAdStatus(String message, int color) {
        if (adStatusText != null) {
            adStatusText.setText(message);
            adStatusText.setTextColor(color);
        }
    }

    private void loadInterstitialAd() {
        if (!sdkInitialized || interstitialLoading || interstitialAd != null
                || isFinishing() || isDestroyed()) return;

        interstitialLoading = true;
        updateAdStatus("AD: REQUESTING START.IO INTERSTITIAL...", Color.GRAY);

        try {
            StartAppAd newAd = new StartAppAd(this);
            newAd.loadAd(new AdEventListener() {
                @Override
                public void onReceiveAd(Ad ad) {
                    runOnUiThread(() -> {
                        interstitialLoading = false;
                        if (isFinishing() || isDestroyed()) return;
                        interstitialAd = newAd;
                        Log.i(TAG, "Start.io interstitial loaded.");
                        updateAdStatus("AD: TEST INTERSTITIAL LOADED", Color.rgb(70, 180, 110));
                    });
                }

                @Override
                public void onFailedToReceiveAd(Ad ad) {
                    String error = ad == null ? "No error details" : ad.getErrorMessage();
                    runOnUiThread(() -> {
                        interstitialLoading = false;
                        interstitialAd = null;
                        Log.e(TAG, "Start.io interstitial load failed: " + error);
                        updateAdStatus("AD: NO FILL / LOAD FAILED - " + error,
                                Color.rgb(220, 120, 80));
                    });
                }
            });
        } catch (RuntimeException e) {
            interstitialLoading = false;
            interstitialAd = null;
            Log.e(TAG, "Could not request Start.io interstitial.", e);
            updateAdStatus("AD: REQUEST ERROR - " + e.getMessage(),
                    Color.rgb(220, 120, 80));
        }
    }

    private void showInterstitialAfterTorchAction() {
        if (!sdkInitialized) return;

        long now = System.currentTimeMillis();
        if (lastAdShownAt != 0L && now - lastAdShownAt < AD_COOLDOWN_MS) {
            if (interstitialAd == null && !interstitialLoading) loadInterstitialAd();
            return;
        }

        if (interstitialAd == null) {
            Log.i(TAG, "Start.io interstitial not ready; flashlight action continues without an ad.");
            if (!interstitialLoading) loadInterstitialAd();
            return;
        }

        StartAppAd adToShow = interstitialAd;
        interstitialAd = null;
        lastAdShownAt = now;

        try {
            adToShow.showAd(new AdDisplayListener() {
                @Override
                public void adHidden(Ad ad) {
                    runOnUiThread(() -> {
                        updateAdStatus("AD: CLOSED - LOADING NEXT TEST AD", Color.GRAY);
                        loadInterstitialAd();
                    });
                }

                @Override
                public void adDisplayed(Ad ad) {
                    runOnUiThread(() -> updateAdStatus("AD: TEST AD DISPLAYED",
                            Color.rgb(70, 180, 110)));
                }

                @Override
                public void adClicked(Ad ad) {
                    Log.i(TAG, "Start.io ad clicked.");
                }

                @Override
                public void adNotDisplayed(Ad ad) {
                    runOnUiThread(() -> {
                        updateAdStatus("AD: DISPLAY FAILED - RELOADING",
                                Color.rgb(220, 120, 80));
                        loadInterstitialAd();
                    });
                }
            });
        } catch (RuntimeException e) {
            Log.e(TAG, "Start.io interstitial display failed.", e);
            updateAdStatus("AD: DISPLAY ERROR - " + e.getMessage(),
                    Color.rgb(220, 120, 80));
            loadInterstitialAd();
        }
    }

    private void registerNetworkCallback() {
        if (connectivityManager == null || networkCallbackRegistered) return;

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (sdkInitialized && interstitialAd == null && !interstitialLoading) {
                        updateAdStatus("AD: INTERNET RESTORED - RETRYING...",
                                Color.rgb(70, 150, 220));
                        loadInterstitialAd();
                    }
                });
            }

            @Override
            public void onLost(Network network) {
                runOnUiThread(() -> {
                    if (interstitialAd == null && !isFinishing() && !isDestroyed()) {
                        updateAdStatus("AD: WAITING FOR INTERNET...", Color.GRAY);
                    }
                });
            }
        };

        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();

        try {
            connectivityManager.registerNetworkCallback(request, networkCallback);
            networkCallbackRegistered = true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not register network callback.", e);
        }
    }

    private void unregisterNetworkCallback() {
        if (connectivityManager == null || networkCallback == null || !networkCallbackRegistered) return;
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback);
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not unregister network callback.", e);
        }
        networkCallbackRegistered = false;
        networkCallback = null;
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerNetworkCallback();
    }

    private void findFlashCamera() {
        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash)
                        && (lensFacing == null || lensFacing == CameraCharacteristics.LENS_FACING_BACK)) {
                    cameraId = id;
                    return;
                }
            }
        } catch (CameraAccessException e) {
            statusText.setText("Unable to access the camera flash.");
        }
    }

    private void toggleTorch() {
        if (cameraId == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            return;
        }

        toggleTorchAndThenShowAd();
    }

    private void toggleTorchAndThenShowAd() {
        if (setTorch(!isTorchOn)) {
            showInterstitialAfterTorchAction();
        }
    }

    private boolean setTorch(boolean enabled) {
        try {
            cameraManager.setTorchMode(cameraId, enabled);
            isTorchOn = enabled;
            statusText.setText(enabled ? "FLASHLIGHT IS ON" : "FLASHLIGHT IS OFF");
            torchButton.setText(enabled ? "TURN OFF" : "TURN ON");
            torchButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    enabled ? Color.rgb(220, 75, 65) : Color.rgb(70, 125, 230)));
            torchButton.setTextColor(Color.WHITE);
            return true;
        } catch (CameraAccessException | IllegalArgumentException e) {
            Toast.makeText(this, "Could not change flashlight state.", Toast.LENGTH_SHORT).show();
            return false;
        } catch (SecurityException e) {
            Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            toggleTorchAndThenShowAd();
        } else if (requestCode == CAMERA_PERMISSION_REQUEST) {
            Toast.makeText(this, "Camera permission was denied.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onStop() {
        unregisterNetworkCallback();
        if (isTorchOn && cameraManager != null && cameraId != null) {
            try {
                cameraManager.setTorchMode(cameraId, false);
                isTorchOn = false;
            } catch (CameraAccessException | RuntimeException ignored) { }
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        interstitialAd = null;
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}