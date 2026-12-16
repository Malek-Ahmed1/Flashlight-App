package com.kaboasnova.flashlight;

import android.app.Application;
import android.util.Log;

import com.inmobi.cmp.ChoiceCmp;
import com.inmobi.cmp.ChoiceCmpCallback;
import com.inmobi.cmp.core.model.ACData;
import com.inmobi.cmp.core.model.GDPRData;
import com.inmobi.cmp.core.model.gbc.GoogleBasicConsents;
import com.inmobi.cmp.core.model.mspa.USRegulationData;
import com.inmobi.cmp.core.cmpapi.status.DisplayStatus;
import com.inmobi.cmp.model.ActionButton;
import com.inmobi.cmp.model.ChoiceError;
import com.inmobi.cmp.model.DisplayInfo;
import com.inmobi.cmp.model.NonIABData;
import com.inmobi.cmp.model.PingReturn;

public class KaboasApplication extends Application implements ChoiceCmpCallback {
    private static final String TAG = "KaboasCMP";
    private static final String PACKAGE_ID = "com.kaboasnova.flashlight";
    // InMobi Choice P-Code without the "p-" prefix.
    private static final String CMP_P_CODE = "JMQDYpM9ZGG_e";

    private static volatile boolean consentFlowComplete = false;
    private static volatile Runnable consentReadyListener;

    @Override
    public void onCreate() {
        super.onCreate();

        // Initialize CMP before the InMobi Ads SDK or any ad request.
        // A CMP startup failure must never crash the flashlight application.
        try {
            ChoiceCmp.startChoice(this, PACKAGE_ID, CMP_P_CODE, this, null);
            Log.i(TAG, "InMobi Choice CMP startup requested.");
        } catch (RuntimeException e) {
            Log.e(TAG, "InMobi Choice CMP failed to start; keeping ads disabled.", e);
        } catch (LinkageError e) {
            Log.e(TAG, "InMobi Choice CMP has an SDK compatibility/linkage problem; keeping ads disabled.", e);
        }
    }

    public static void setConsentReadyListener(Runnable listener) {
        consentReadyListener = listener;
        if (consentFlowComplete && listener != null) {
            listener.run();
        }
    }

    public static void clearConsentReadyListener() {
        consentReadyListener = null;
    }

    private void markConsentFlowComplete() {
        if (consentFlowComplete) return;
        consentFlowComplete = true;
        Log.i(TAG, "CMP consent flow is ready; ads SDK may initialize.");
        Runnable listener = consentReadyListener;
        if (listener != null) {
            listener.run();
        }
    }

    private boolean isConsentUiClosed(DisplayStatus status) {
        return status == DisplayStatus.HIDDEN || status == DisplayStatus.DISABLED;
    }

    @Override
    public void onCmpLoaded(PingReturn info) {
        Log.i(TAG, "CMP loaded. Status=" + (info == null ? "unknown" : info.getDisplayStatus()));
        if (info != null && isConsentUiClosed(info.getDisplayStatus())) {
            markConsentFlowComplete();
        }
    }

    @Override
    public void onCMPUIStatusChanged(DisplayInfo displayInfo) {
        if (displayInfo != null) {
            DisplayStatus status = displayInfo.getDisplayStatus();
            Log.i(TAG, "CMP UI status changed: " + status);
            if (isConsentUiClosed(status)) {
                markConsentFlowComplete();
            }
        }
    }

    @Override
    public void onIABVendorConsentGiven(GDPRData gdprData) {
        Log.i(TAG, "IAB vendor consent callback received.");
    }

    @Override
    public void onNonIABVendorConsentGiven(NonIABData nonIABData) {
        Log.i(TAG, "Non-IAB vendor consent callback received.");
    }

    @Override
    public void onGoogleVendorConsentGiven(ACData acData) {
        Log.i(TAG, "Google vendor consent callback received.");
    }

    @Override
    public void onGoogleBasicConsentChange(GoogleBasicConsents consents) {
        Log.i(TAG, "Google Basic Consent callback received.");
    }

    @Override
    public void onReceiveUSRegulationsConsent(USRegulationData data) {
        Log.i(TAG, "US regulation consent callback received.");
    }

    @Override
    public void onCCPAConsentGiven(String consentString) {
        Log.i(TAG, "CCPA consent callback received.");
    }

    @Override
    public void onUserMovedToOtherState() {
        Log.i(TAG, "User location state changed; CMP will handle applicable regulation.");
    }

    @Override
    public void onCmpError(ChoiceError error) {
        Log.e(TAG, "CMP error: " + (error == null ? "unknown" : error.getMessage()));
        // Do not initialize ads without a completed CMP flow. The flashlight remains usable.
    }

    @Override
    public void onActionButtonClicked(ActionButton actionButton) {
        Log.i(TAG, "CMP action button clicked: " + actionButton);
    }
}
