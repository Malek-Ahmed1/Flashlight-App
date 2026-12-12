package com.kaboasnova.flashlight;

// Rebuild trigger: regenerate the APK with the current production configuration.

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.unity3d.ads.InitializationConfiguration;
import com.unity3d.ads.InitializationListener;
import com.unity3d.ads.UnityAds;
import com.unity3d.services.banners.BannerErrorInfo;
import com.unity3d.services.banners.BannerView;
import com.unity3d.services.banners.UnityBannerSize;

public class MainActivity extends Activity {
    private static final int CAMERA_PERMISSION_REQUEST = 100;
    private static final String UNITY_GAME_ID = "800526400";
    private static final String BANNER_PLACEMENT_ID = "BP_Banner_Android";
    private static final boolean UNITY_TEST_MODE = false;

    private CameraManager cameraManager;
    private String cameraId;
    private boolean isTorchOn = false;
    private Button torchButton;
    private TextView statusText;
    private FrameLayout bannerContainer;
    private TextView bannerStatusText;
    private BannerView bannerView;

    private final BannerView.IListener bannerListener = new BannerView.IListener() {
        @Override
        public void onBannerLoaded(BannerView bannerAdView) {
            Log.d("UnityAds", "Banner loaded.");
            runOnUiThread(() -> bannerStatusText.setVisibility(View.GONE));
        }

        @Override
        public void onBannerFailedToLoad(BannerView bannerAdView, BannerErrorInfo errorInfo) {
            String message = errorInfo == null ? "Unknown error" : errorInfo.errorMessage;
            Log.e("UnityAds", "Banner failed: " + message);
            runOnUiThread(() -> {
                bannerStatusText.setText("Ad unavailable: " + message);
                bannerStatusText.setVisibility(View.VISIBLE);
            });
        }

        @Override
        public void onBannerClick(BannerView bannerAdView) {
            Log.d("UnityAds", "Banner clicked.");
        }

        @Override
        public void onBannerShown(BannerView bannerAdView) {
            Log.d("UnityAds", "Banner shown.");
        }

        @Override
        public void onBannerLeftApplication(BannerView bannerAdView) {
            Log.d("UnityAds", "Banner opened external application.");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        buildScreen();
        findFlashCamera();
        if (cameraId == null) {
            statusText.setText("This device has no available flashlight.");
            torchButton.setEnabled(false);
        }
        initializeUnityAds();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(13, 18, 30));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));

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

        bannerContainer = new FrameLayout(this);
        bannerContainer.setBackgroundColor(Color.rgb(35, 45, 65));
        bannerStatusText = new TextView(this);
        bannerStatusText.setText("Loading ad...");
        bannerStatusText.setTextColor(Color.WHITE);
        bannerStatusText.setTextSize(12);
        bannerStatusText.setGravity(Gravity.CENTER);
        bannerContainer.addView(bannerStatusText,
                new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.addView(bannerContainer, new LinearLayout.LayoutParams(-1, dp(60)));

        setContentView(root);
    }

    private void initializeUnityAds() {
        bannerStatusText.setText("Connecting to ads...");
        InitializationConfiguration configuration =
                new InitializationConfiguration.Builder(UNITY_GAME_ID)
                        .withContext(getApplicationContext())
                        .withTestMode(UNITY_TEST_MODE)
                        .build();

        InitializationListener listener = error -> {
            if (error == null) {
                Log.d("UnityAds", "Unity Ads initialized.");
                runOnUiThread(() -> {
                    bannerStatusText.setText("Loading ad...");
                    loadBannerAd();
                });
            } else {
                String message = error.getMessage();
                Log.e("UnityAds", "Initialization failed: " + message);
                runOnUiThread(() -> bannerStatusText.setText("Ads init failed: " + message));
            }
        };
        UnityAds.initialize(configuration, listener);
    }

    @SuppressWarnings("deprecation")
    private void loadBannerAd() {
        if (bannerView != null) {
            bannerContainer.removeView(bannerView);
            bannerView.destroy();
        }
        bannerView = new BannerView(this, BANNER_PLACEMENT_ID, new UnityBannerSize(320, 50));
        bannerView.setListener(bannerListener);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(320), dp(50), Gravity.CENTER);
        bannerContainer.addView(bannerView, params);
        bannerView.load();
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
        setTorch(!isTorchOn);
    }

    private void setTorch(boolean enabled) {
        try {
            cameraManager.setTorchMode(cameraId, enabled);
            isTorchOn = enabled;
            statusText.setText(enabled ? "FLASHLIGHT IS ON" : "FLASHLIGHT IS OFF");
            torchButton.setText(enabled ? "TURN OFF" : "TURN ON");
            torchButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    enabled ? Color.rgb(220, 75, 65) : Color.rgb(70, 125, 230)));
            torchButton.setTextColor(Color.WHITE);
        } catch (CameraAccessException | IllegalArgumentException e) {
            Toast.makeText(this, "Could not change flashlight state.", Toast.LENGTH_SHORT).show();
        } catch (SecurityException e) {
            Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            setTorch(!isTorchOn);
        } else if (requestCode == CAMERA_PERMISSION_REQUEST) {
            Toast.makeText(this, "Camera permission was denied.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onStop() {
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
        if (bannerView != null) {
            bannerView.destroy();
            bannerView = null;
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}