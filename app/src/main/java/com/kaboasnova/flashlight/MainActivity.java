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

import com.inmobi.ads.AdMetaInfo;
import com.inmobi.ads.InMobiAdRequestStatus;
import com.inmobi.ads.InMobiInterstitial;
import com.inmobi.ads.listeners.InterstitialAdEventListener;
import com.inmobi.sdk.InMobiSdk;
import com.inmobi.sdk.SdkInitializationListener;

import java.util.Map;

public class MainActivity extends Activity {
    private static final String TAG = "FlashlightAds";
    private static final int CAMERA_PERMISSION_REQUEST = 100;

    private static final String INMOBI_ACCOUNT_ID = "11c5f562c001405f8d56794ac17689b8";
    private static final long INTERSTITIAL_PLACEMENT_ID = 10000926492L;

    private CameraManager cameraManager;
    private String cameraId;
    private boolean isTorchOn = false;

    private boolean sdkInitialized = false;
    private boolean sdkInitializing = false;
    private boolean interstitialReady = false;
    private boolean interstitialLoading = false;
    private InMobiInterstitial interstitialAd;

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkCallbackRegistered = false;

    private Button torchButton;
    private TextView statusText;
    private TextView adStatusText;

    private final Runnable consentReadyCallback = () ->
            runOnUiThread(this::initializeInMobi);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        buildScreen();
        findFlashCamera();

        if (cameraId == null) {
            statusText.setText("This device has no available flashlight.");
            torchButton.setEnabled(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        KaboasApplication.setConsentReadyListener(consentReadyCallback);
    }

    @Override
    protected void onPause() {
        KaboasApplication.clearConsentReadyListener();
        super.onPause();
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
        adStatusText.setText("AD: WAITING FOR CONSENT...");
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

    private void initializeInMobi() {
        if (sdkInitialized || sdkInitializing || isFinishing() || isDestroyed()) return;

        sdkInitializing = true;
        updateAdStatus("AD: INITIALIZING INMOBI...", Color.GRAY);
        InMobiSdk.setLogLevel(InMobiSdk.LogLevel.DEBUG);

        InMobiSdk.init(this, INMOBI_ACCOUNT_ID, null, new SdkInitializationListener() {
            @Override
            public void onInitializationComplete(Error error) {
                runOnUiThread(() -> {
                    sdkInitializing = false;
                    if (isFinishing() || isDestroyed()) return;

                    if (error != null) {
                        sdkInitialized = false;
                        Log.e(TAG, "InMobi initialization failed: " + error.getMessage());
                        updateAdStatus("AD: INMOBI INIT FAILED - " + error.getMessage(),
                                Color.rgb(220, 120, 80));
                    } else {
                        sdkInitialized = true;
                        Log.i(TAG, "InMobi SDK initialization successful after CMP.");
                        updateAdStatus("AD: INMOBI INITIALIZED - LOADING...",
                                Color.rgb(70, 150, 220));
                        loadInterstitialAd();
                    }
                });
            }
        });
    }

    private void updateAdStatus(String message, int color) {
        if (adStatusText != null) {
            adStatusText.setText(message);
            adStatusText.setTextColor(color);
        }
    }

    private void loadInterstitialAd() {
        if (!sdkInitialized || interstitialLoading || interstitialReady
                || isFinishing() || isDestroyed()) return;

        interstitialLoading = true;
        updateAdStatus("AD: REQUESTING INMOBI INTERSTITIAL...", Color.GRAY);

        try {
            if (interstitialAd == null) {
                interstitialAd = new InMobiInterstitial(this, INTERSTITIAL_PLACEMENT_ID,
                        new InterstitialAdEventListener() {
                            @Override
                            public void onAdLoadSucceeded(InMobiInterstitial ad, AdMetaInfo info) {
                                runOnUiThread(() -> {
                                    interstitialLoading = false;
                                    interstitialReady = ad != null && ad.isReady();
                                    Log.i(TAG, "InMobi interstitial loaded. Ready=" + interstitialReady);
                                    updateAdStatus(interstitialReady
                                                    ? "AD: LOADED - INMOBI TEST MODE"
                                                    : "AD: LOAD CALLBACK - NOT READY",
                                            interstitialReady ? Color.rgb(70, 180, 110) : Color.GRAY);
                                });
                            }

                            @Override
                            public void onAdLoadFailed(InMobiInterstitial ad,
                                                       InMobiAdRequestStatus status) {
                                String message = status == null ? "Unknown error" : status.getMessage();
                                runOnUiThread(() -> {
                                    interstitialLoading = false;
                                    interstitialReady = false;
                                    Log.e(TAG, "InMobi interstitial load failed: " + message);
                                    updateAdStatus("AD: NOT AVAILABLE - " + message,
                                            Color.rgb(220, 120, 80));
                                });
                            }

                            @Override
                            public void onAdFetchSuccessful(InMobiInterstitial ad, AdMetaInfo info) {
                                Log.i(TAG, "InMobi interstitial fetched.");
                            }

                            @Override
                            public void onAdClicked(InMobiInterstitial ad, Map<Object, Object> map) {
                                Log.i(TAG, "InMobi interstitial click callback.");
                            }

                            @Override
                            public void onAdWillDisplay(InMobiInterstitial ad) {
                                Log.i(TAG, "InMobi interstitial will display.");
                            }

                            @Override
                            public void onAdDisplayed(InMobiInterstitial ad, AdMetaInfo info) {
                                runOnUiThread(() -> updateAdStatus("AD: DISPLAYED - INMOBI",
                                        Color.rgb(70, 180, 110)));
                            }

                            @Override
                            public void onAdDisplayFailed(InMobiInterstitial ad) {
                                runOnUiThread(() -> {
                                    interstitialReady = false;
                                    interstitialLoading = false;
                                    updateAdStatus("AD: DISPLAY FAILED - RETRYING",
                                            Color.rgb(220, 120, 80));
                                    loadInterstitialAd();
                                });
                            }

                            @Override
                            public void onAdDismissed(InMobiInterstitial ad) {
                                runOnUiThread(() -> {
                                    interstitialReady = false;
                                    interstitialLoading = false;
                                    updateAdStatus("AD: CLOSED - LOADING NEXT AD", Color.GRAY);
                                    loadInterstitialAd();
                                });
                            }

                            @Override
                            public void onUserLeftApplication(InMobiInterstitial ad) {
                                Log.i(TAG, "User left application from InMobi ad.");
                            }

                            @Override
                            public void onRewardsUnlocked(InMobiInterstitial ad,
                                                          Map<Object, Object> rewards) {
                                Log.i(TAG, "InMobi rewards callback.");
                            }

                            @Override
                            public void onAdImpression(InMobiInterstitial ad) {
                                Log.i(TAG, "InMobi impression callback.");
                            }
                        });
            }

            interstitialAd.load();
        } catch (RuntimeException e) {
            interstitialLoading = false;
            interstitialReady = false;
            Log.e(TAG, "Could not request InMobi interstitial.", e);
            updateAdStatus("AD: REQUEST ERROR - " + e.getMessage(),
                    Color.rgb(220, 120, 80));
        }
    }

    private void registerNetworkCallback() {
        if (connectivityManager == null || networkCallbackRegistered) return;

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (sdkInitialized && !interstitialReady && !interstitialLoading) {
                        updateAdStatus("AD: INTERNET RESTORED - RETRYING...",
                                Color.rgb(70, 150, 220));
                        loadInterstitialAd();
                    }
                });
            }

            @Override
            public void onLost(Network network) {
                runOnUiThread(() -> {
                    if (!interstitialReady && !isFinishing() && !isDestroyed()) {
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

    private void showInterstitialAfterTorchAction() {
        if (!interstitialReady || interstitialAd == null) {
            Log.i(TAG, "InMobi interstitial not ready; flashlight action continues without an ad.");
            if (sdkInitialized && !interstitialLoading) loadInterstitialAd();
            return;
        }

        interstitialReady = false;
        Log.i(TAG, "Showing InMobi interstitial after flashlight action.");
        try {
            interstitialAd.show();
        } catch (RuntimeException e) {
            Log.e(TAG, "InMobi interstitial show failed.", e);
            updateAdStatus("AD: DISPLAY ERROR - " + e.getMessage(),
                    Color.rgb(220, 120, 80));
            interstitialLoading = false;
            loadInterstitialAd();
        }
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
