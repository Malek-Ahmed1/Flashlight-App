package com.kaboasnova.flashlight;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.inmobi.cmp.ChoiceCmp;
import com.inmobi.cmp.ChoiceCmpCallback;
import com.inmobi.cmp.core.model.ACData;
import com.inmobi.cmp.core.model.GDPRData;
import com.inmobi.cmp.core.model.gbc.GoogleBasicConsents;
import com.inmobi.cmp.core.model.mspa.USRegulationData;
import com.inmobi.cmp.core.cmpapi.status.DisplayStatus;
import com.inmobi.cmp.data.model.ChoiceStyle;
import com.inmobi.cmp.model.ActionButton;
import com.inmobi.cmp.model.ChoiceError;
import com.inmobi.cmp.model.DisplayInfo;
import com.inmobi.cmp.model.NonIABData;
import com.inmobi.cmp.model.PingReturn;

public class KaboasApplication extends Application implements ChoiceCmpCallback {
    private static final String TAG = "KaboasCMP";
    private static final String PACKAGE_ID = "com.kaboasnova.flashlight";
    private static final String CMP_P_CODE = "JMQDYpM9ZGG_e";

    private static volatile boolean consentFlowComplete = false;
    private static volatile Runnable consentReadyListener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private void showDiagnostic(String message) {
        Log.i(TAG, message);
        mainHandler.post(() -> Toast.makeText(getApplicationContext(),
                message, Toast.LENGTH_LONG).show());
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            ChoiceStyle choiceStyle = new ChoiceStyle.Builder().build();
            ChoiceCmp.startChoice(this, PACKAGE_ID, CMP_P_CODE, this, choiceStyle);
            showDiagnostic("CMP: startChoice called");
        } catch (RuntimeException e) {
            Log.e(TAG, "CMP startup failed; ads remain disabled.", e);
            showDiagnostic("CMP START ERROR: " + e.getMessage());
        } catch (LinkageError e) {
            Log.e(TAG, "CMP SDK compatibility error; ads remain disabled.", e);
            showDiagnostic("CMP SDK ERROR: " + e.getClass().getSimpleName());
        }
    }

    public static void setConsentReadyListener(Runnable listener) {
        consentReadyListener = listener;
        if (consentFlowComplete && listener != null) listener.run();
    }

    public static void clearConsentReadyListener() {
        consentReadyListener = null;
    }

    private void markConsentFlowComplete() {
        if (consentFlowComplete) return;
        consentFlowComplete = true;
        showDiagnostic("CMP: consent flow ready");
        Runnable listener = consentReadyListener;
        if (listener != null) listener.run();
    }

    private boolean isConsentUiClosed(DisplayStatus status) {
        return status == DisplayStatus.HIDDEN || status == DisplayStatus.DISABLED;
    }

    @Override
    public void onCmpLoaded(PingReturn info) {
        DisplayStatus status = info == null ? null : info.getDisplayStatus();
        showDiagnostic("CMP LOADED; status=" + status);
        if (status != null && isConsentUiClosed(status)) markConsentFlowComplete();
    }

    @Override
    public void onCMPUIStatusChanged(DisplayInfo displayInfo) {
        if (displayInfo != null) {
            DisplayStatus status = displayInfo.getDisplayStatus();
            showDiagnostic("CMP UI STATUS=" + status);
            if (isConsentUiClosed(status)) markConsentFlowComplete();
        } else {
            showDiagnostic("CMP UI STATUS: null");
        }
    }

    @Override
    public void onIABVendorConsentGiven(GDPRData data) {
        showDiagnostic("CMP: IAB consent callback");
    }

    @Override
    public void onNonIABVendorConsentGiven(NonIABData data) {
        showDiagnostic("CMP: Non-IAB consent callback");
    }

    @Override
    public void onGoogleVendorConsentGiven(ACData data) {
        showDiagnostic("CMP: Google vendor callback");
    }

    @Override
    public void onGoogleBasicConsentChange(GoogleBasicConsents data) {
        showDiagnostic("CMP: Google Basic Consent callback");
    }

    @Override
    public void onReceiveUSRegulationsConsent(USRegulationData data) {
        showDiagnostic("CMP: US regulation consent callback");
    }

    @Override
    public void onCCPAConsentGiven(String consentString) {
        showDiagnostic("CMP: CCPA consent callback");
    }

    @Override
    public void onUserMovedToOtherState() {
        showDiagnostic("CMP: location state changed");
    }

    @Override
    public void onCmpError(ChoiceError error) {
        String message = error == null ? "unknown error" : error.getMessage();
        Log.e(TAG, "CMP error: " + message);
        showDiagnostic("CMP ERROR: " + message);
    }

    @Override
    public void onActionButtonClicked(ActionButton actionButton) {
        showDiagnostic("CMP action: " + actionButton);
    }
}
