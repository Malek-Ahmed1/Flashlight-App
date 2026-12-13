package com.kaboasnova.flashlight;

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

import com.startapp.sdk.ads.banner.BannerFormat;
import com.startapp.sdk.ads.banner.BannerListener;
import com.startapp.sdk.ads.banner.BannerRequest;

public class MainActivity extends Activity {
    private static final String TAG = "FlashlightAds";
    private static final int CAMERA_PERMISSION_REQUEST = 100;

    private CameraManager cameraManager;
    private String cameraId;
    private boolean isTorchOn = false;
    private boolean bannerRequestStarted = false;
    private Button torchButton;
    private TextView statusText;
    private FrameLayout bannerContainer;
    private TextView bannerStatusText;
    private View bannerView;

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
        addBannerAd();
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

    private void addBannerAd() {
        if (bannerRequestStarted) return;
        bannerRequestStarted = true;

        Log.i(TAG, "Requesting Start.io BANNER using BannerRequest.");
        bannerStatusText.setText("Loading ad...");

        try {
            new BannerRequest(getApplicationContext())
                    .setAdFormat(BannerFormat.BANNER)
                    .load((creator, error) -> {
                        if (creator == null) {
                            String detail = (error == null || error.trim().isEmpty())
                                    ? "No error details returned by the SDK."
                                    : error;
                            Log.e(TAG, "Start.io BannerRequest failed before view creation: " + detail);
                            runOnUiThread(() -> showBannerUnavailable(detail));
                            return;
                        }

                        Log.i(TAG, "Start.io returned a BANNER creator.");
                        try {
                            View loadedBanner = creator.create(getApplicationContext(), new BannerListener() {
                                @Override
                                public void onReceiveAd(View view) {
                                    Log.i(TAG, "Start.io BANNER creative received.");
                                    runOnUiThread(() -> {
                                        if (!isFinishing() && !isDestroyed()) {
                                            bannerStatusText.setVisibility(View.GONE);
                                        }
                                    });
                                }

                                @Override
                                public void onFailedToReceiveAd(View view) {
                                    Log.e(TAG, "Start.io BANNER view reported onFailedToReceiveAd. "
                                            + "See Start.io SDK log entries for the detailed ERROR_MESSAGE.");
                                    runOnUiThread(() -> showBannerUnavailable());
                                }

                                @Override
                                public void onImpression(View view) {
                                    Log.i(TAG, "Start.io BANNER impression callback received.");
                                }

                                @Override
                                public void onClick(View view) {
                                    Log.i(TAG, "Start.io BANNER click callback received.");
                                }
                            });

                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                if (bannerView != null && bannerView.getParent() == bannerContainer) {
                                    bannerContainer.removeView(bannerView);
                                }
                                bannerView = loadedBanner;
                                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.WRAP_CONTENT,
                                        FrameLayout.LayoutParams.WRAP_CONTENT,
                                        Gravity.CENTER);
                                bannerContainer.addView(bannerView, params);
                            });
                        } catch (RuntimeException exception) {
                            Log.e(TAG, "Failed to create Start.io BANNER view.", exception);
                            runOnUiThread(() -> showBannerUnavailable());
                        }
                    });
        } catch (RuntimeException exception) {
            Log.e(TAG, "Could not start Start.io BannerRequest.", exception);
            showBannerUnavailable();
        }
    }

    private void showBannerUnavailable() {
        showBannerUnavailable(null);
    }

    private void showBannerUnavailable(String detail) {
        if (isFinishing() || isDestroyed() || bannerStatusText == null) return;
        String message = "Ad currently unavailable";
        if (detail != null && !detail.trim().isEmpty()) {
            String normalizedDetail = detail.replaceAll("\\s+", " ").trim();
            java.util.regex.Matcher statusMatcher = java.util.regex.Pattern
                    .compile("(?i)status\\s*[:=]?\\s*(\\d{3})")
                    .matcher(normalizedDetail);
            String compactDetail;
            if (statusMatcher.find()) {
                compactDetail = "Server response: HTTP " + statusMatcher.group(1);
            } else {
                compactDetail = normalizedDetail.replaceAll("https?://\\S+", "ad server");
                if (compactDetail.length() > 72) {
                    compactDetail = compactDetail.substring(0, 69) + "...";
                }
            }
            message += "\n" + compactDetail;
            bannerStatusText.setTextSize(10);
            bannerStatusText.setMaxLines(3);
        } else {
            bannerStatusText.setTextSize(12);
            bannerStatusText.setMaxLines(2);
        }
        bannerStatusText.setText(message);
        bannerStatusText.setVisibility(View.VISIBLE);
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
            if (bannerView.getParent() == bannerContainer) {
                bannerContainer.removeView(bannerView);
            }
            bannerView = null;
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}