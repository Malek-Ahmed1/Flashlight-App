package com.kaboasnova.flashlight;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.Handler;
import android.widget.Toast;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ScreenRecordService extends Service {
    public static final String ACTION_START = "com.kaboasnova.flashlight.START_SCREEN_RECORD";
    public static final String ACTION_STOP = "com.kaboasnova.flashlight.STOP_SCREEN_RECORD";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    private static final String CHANNEL_ID = "screen_recording";
    private MediaProjection projection;
    private MediaRecorder recorder;
    private VirtualDisplay virtualDisplay;
    private File outputFile;
    public static volatile boolean isRecording = false;
    public static volatile String lastError = null;
    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override public void onStop() {
            stopRecording();
            stopSelf();
        }
    };

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        if (ACTION_STOP.equals(intent.getAction())) {
            stopRecording();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(intent.getAction())) {
            try {
                createNotificationChannel();
                Notification notification = buildNotification();
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(42, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
                } else {
                    startForeground(42, notification);
                }
                int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
                Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
                MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
                projection = manager.getMediaProjection(resultCode, resultData);
                projection.registerCallback(projectionCallback, new android.os.Handler(getMainLooper()));
                startRecording();
                lastError = null;
            } catch (Exception e) {
                lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                stopRecording();
                if (outputFile != null && outputFile.exists() && outputFile.length() < 1024) outputFile.delete();
                new Handler(getMainLooper()).post(() -> Toast.makeText(this,
                        "Screen recording failed: " + lastError, Toast.LENGTH_LONG).show());
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    private void startRecording() throws Exception {
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) throw new IllegalStateException("Video storage unavailable");
        if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Cannot create video folder");
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        outputFile = new File(dir, "Screen_" + stamp + ".mp4");

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(metrics);
        int width = metrics.widthPixels & ~1;
        int height = metrics.heightPixels & ~1;
        int density = metrics.densityDpi;

        if (Build.VERSION.SDK_INT >= 31) recorder = new MediaRecorder(this);
        else recorder = new MediaRecorder();
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setVideoSize(width, height);
        recorder.setVideoFrameRate(24);
        recorder.setVideoEncodingBitRate(4_000_000);
        recorder.setOutputFile(outputFile.getAbsolutePath());
        recorder.prepare();
        virtualDisplay = projection.createVirtualDisplay("KaboasScreenCapture",
                width, height, density, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.getSurface(), null, null);
        recorder.start();
        isRecording = true;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Screen recording", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        return builder.setContentTitle("Kaboas Nova")
                .setContentText("Screen recording is active")
                .setSmallIcon(android.R.drawable.presence_video_online)
                .setOngoing(true).build();
    }

    private void stopRecording() {
        isRecording = false;
        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        if (recorder != null) {
            try { recorder.stop(); } catch (RuntimeException ignored) { }
            recorder.reset();
            recorder.release();
            recorder = null;
        }
        MediaProjection activeProjection = projection;
        projection = null;
        if (activeProjection != null) {
            try { activeProjection.unregisterCallback(projectionCallback); } catch (RuntimeException ignored) { }
            activeProjection.stop();
        }
        stopForeground(true);
    }

    @Override public void onDestroy() { stopRecording(); super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
