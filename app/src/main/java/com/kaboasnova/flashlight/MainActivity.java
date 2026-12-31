package com.kaboasnova.flashlight;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaRecorder;
import android.media.MediaPlayer;
import android.app.AlertDialog;
import android.os.Environment;
import android.provider.Settings;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.Locale;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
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

    private final Handler handler = new Handler(Looper.getMainLooper());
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
    private Button sosButton;
    private Button strobeButton;
    private Button timerButton;
    private TextView statusText;
    private TextView speedText;
    private FrameLayout screenRoot;
    private FrameLayout pageContainer;
    private View rgbOverlay;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private Sensor accelerometerSensor;
    private Sensor magneticSensor;
    private final float[] gravityValues = new float[3];
    private final float[] magneticValues = new float[3];
    private boolean haveGravity = false;
    private boolean haveMagnetic = false;
    private TextView compassText;
    private TextView qiblaText;
    private float azimuthDegrees = 0f;
    private float qiblaBearing = Float.NaN;
    private float magneticDeclination = 0f;
    private LocationManager locationManager;
    private Button screenRecordButton;
    private Button audioRecordButton;
    private MediaRecorder audioRecorder;
    private File audioFile;
    private File changedAudioFile;
    private MediaPlayer audioPlayer;
    private boolean audioRecording = false;
    private boolean screenRecording = false;
    private static final int REQ_SCREEN_CAPTURE = 410;
    private static final int REQ_AUDIO_PERMISSION = 411;
    private static final int REQ_LOCATION_PERMISSION = 412;
    private static final int REQ_EXPORT_FILE = 413;
    private static final int REQ_IMPORT_VIDEO = 414;
    private File pendingExportFile;
    private File selectedRecordingFile;

    private boolean sosActive = false;
    private boolean strobeActive = false;
    private int strobeIntervalMs = 400;
    private int timerMinutes = 0;
    private Runnable modeRunnable;
    private Runnable timerRunnable;

    private final int[] sosDurations = {
            180, 180, 180, 180, 180, 550,
            550, 180, 550, 180, 550, 550,
            180, 180, 180, 180, 180, 1400
    };
    private final boolean[] sosStates = {
            true, false, true, false, true, false,
            true, false, true, false, true, false,
            true, false, true, false, true, false
    };
    private int sosStep = 0;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LanguageManager.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magneticSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        buildScreen();
        findFlashCamera();
        initializeStartIo();

        if (cameraId == null) {
            statusText.setText(LanguageManager.t(this, "This device has no available flashlight."));
            setControlsEnabled(false);
        }
    }

    private int currentPage = 0;
    private Button[] navigationButtons;

    private void buildScreen() {
        screenRoot = new FrameLayout(this);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(Color.rgb(10,16,29));
        pageContainer = new FrameLayout(this);
        shell.addView(pageContainer, new LinearLayout.LayoutParams(-1,0,1f));
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(Color.rgb(22,32,51));
        String[] names={"Home","Record","Library","More","Tools"};
        navigationButtons = new Button[names.length];
        for(int i=0;i<names.length;i++){
            final int p=i;
            Button n=makeButton(names[i],10);
            n.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(22,30,46)));
            navigationButtons[i] = n;
            nav.addView(n,new LinearLayout.LayoutParams(0,dp(56),1f));
            n.setOnClickListener(v->showPage(p));
        }
        shell.addView(nav,new LinearLayout.LayoutParams(-1,dp(56)));
        screenRoot.addView(shell,new FrameLayout.LayoutParams(-1,-1));
        setContentView(screenRoot);
        showPage(0);
        int requestedPage = getIntent().getIntExtra("open_page", 0);
        if (requestedPage >= 1 && requestedPage <= 3) showPage(requestedPage);
    }

    private LinearLayout page(String title){
        ScrollView sc=new ScrollView(this);
        sc.setFillViewport(true);
        sc.setBackgroundColor(Color.rgb(13,18,30));
        LinearLayout c=new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(22),dp(18),dp(22),dp(24));
        sc.addView(c,new ScrollView.LayoutParams(-1,-2));
        TextView brand=new TextView(this);
        brand.setText(LanguageManager.t(this, "KABOAS NOVA"));
        brand.setTextColor(Color.WHITE); brand.setTextSize(21);
        brand.setGravity(Gravity.CENTER);
        c.addView(brand,matchHeight(dp(44)));
        TextView h=new TextView(this);
        h.setText(LanguageManager.t(this, title)); h.setTextColor(Color.rgb(115,177,255));
        h.setTextSize(15); h.setGravity(Gravity.CENTER);
        c.addView(h,matchHeight(dp(42)));
        pageContainer.removeAllViews();
        pageContainer.addView(sc,new FrameLayout.LayoutParams(-1,-1));
        return c;
    }

    private void gap(LinearLayout c,int h){ c.addView(new View(this),matchHeight(dp(h))); }

    private void updateNavigationSelection(int selected) {
        if (navigationButtons == null) return;
        for (int i = 0; i < navigationButtons.length; i++) {
            Button item = navigationButtons[i];
            if (item == null) continue;
            boolean active = i == selected;
            item.setTextColor(active ? Color.WHITE : Color.rgb(164, 180, 201));
            item.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    active ? Color.rgb(39, 91, 128) : Color.rgb(22, 30, 46)));
            item.setElevation(active ? dp(3) : 0);
        }
    }

    private void showPage(int p){
        currentPage=p;
        updateNavigationSelection(p);
        if(p==4){
            startActivity(new Intent(this, ToolsActivity.class));
            return;
        }
        if(pageContainer==null)return;
        if(p==0){
            LinearLayout c=page("FLASHLIGHT");
            statusText=new TextView(this); statusText.setText(isTorchOn?"FLASHLIGHT IS ON":"FLASHLIGHT IS OFF");
            statusText.setTextColor(Color.LTGRAY); statusText.setGravity(Gravity.CENTER);
            c.addView(statusText,matchHeight(dp(48)));
            torchButton=makeButton(isTorchOn?"TURN OFF":"TURN ON",19);
            gap(c,8); c.addView(torchButton,matchHeight(dp(62))); torchButton.setOnClickListener(v->toggleTorch());
            sosButton=makeButton(sosActive?"STOP SOS MODE":"SOS EMERGENCY MODE: OFF",14);
            gap(c,18); c.addView(sosButton,matchHeight(dp(50))); sosButton.setOnClickListener(v->toggleSos());
            strobeButton=makeButton(strobeActive?"STOP STROBE MODE":"STROBE MODE: OFF",14);
            gap(c,10); c.addView(strobeButton,matchHeight(dp(50))); strobeButton.setOnClickListener(v->toggleStrobe());
            speedText=new TextView(this); speedText.setText("Strobe speed: "+strobeIntervalMs+" ms");
            speedText.setTextColor(Color.LTGRAY); speedText.setGravity(Gravity.CENTER);
            c.addView(speedText,matchHeight(dp(34)));
            SeekBar bar=new SeekBar(this); bar.setMax(18); bar.setProgress(Math.max(0,Math.min(18,(strobeIntervalMs-100)/50)));
            c.addView(bar,matchHeight(dp(42)));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int v,boolean u){strobeIntervalMs=100+v*50;speedText.setText("Strobe speed: "+strobeIntervalMs+" ms");}
                public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
            });
            timerButton=makeButton(timerMinutes==0?"AUTO OFF TIMER: OFF":"AUTO OFF: "+timerMinutes+" MIN",14);
            gap(c,12); c.addView(timerButton,matchHeight(dp(50))); timerButton.setOnClickListener(v->cycleAutoOffTimer());
            if(cameraId==null){statusText.setText(LanguageManager.t(this, "No flashlight available on this device."));setControlsEnabled(false);}
        }else if(p==1){
            LinearLayout c=page("RECORD & IMPORT");
            TextView hint=new TextView(this); hint.setText(LanguageManager.t(this, "Record audio or screen, or import a video from your phone."));
            hint.setTextColor(Color.LTGRAY); hint.setGravity(Gravity.CENTER); c.addView(hint,matchHeight(dp(64)));
            screenRecordButton=makeButton(screenRecording?"STOP SCREEN RECORDING":"START SCREEN RECORDING",14);
            gap(c,10); c.addView(screenRecordButton,matchHeight(dp(54))); screenRecordButton.setOnClickListener(v->toggleScreenRecording());
            audioRecordButton=makeButton(audioRecording?"STOP VOICE RECORDING":"START VOICE RECORDING",14);
            gap(c,10); c.addView(audioRecordButton,matchHeight(dp(54))); audioRecordButton.setOnClickListener(v->toggleAudioRecording());
            Button imp=makeButton("IMPORT VIDEO FROM PHONE",14); gap(c,10);
            c.addView(imp,matchHeight(dp(54))); imp.setOnClickListener(v->importVideo());
            TextView note=new TextView(this); note.setText(LanguageManager.t(this, "Screen capture on this Android version may not include audio."));
            note.setTextColor(Color.GRAY); note.setGravity(Gravity.CENTER); c.addView(note,matchHeight(dp(58)));
        }else if(p==2){
            LinearLayout c=page("MY LIBRARY");
            TextView hint=new TextView(this); hint.setText(LanguageManager.t(this, "Saved recordings and edited files"));
            hint.setTextColor(Color.LTGRAY); hint.setGravity(Gravity.CENTER); c.addView(hint,matchHeight(dp(54)));
            Button lib=makeButton("OPEN RECORDINGS LIBRARY",14); gap(c,12);
            c.addView(lib,matchHeight(dp(54))); lib.setOnClickListener(v->showRecordingsLibrary());
            Button edit=makeButton("CHANGE VOICE OF SELECTED FILE",14); gap(c,10);
            c.addView(edit,matchHeight(dp(54))); edit.setOnClickListener(v->showVoiceEffects());
            Button play=makeButton("PLAY LAST CHANGED AUDIO",14); gap(c,10);
            c.addView(play,matchHeight(dp(54))); play.setOnClickListener(v->playAudio(changedAudioFile));
        }else{
            LinearLayout c=page("COMPASS & QIBLA");
            compassText=new TextView(this); compassText.setText(LanguageManager.t(this, "Compass: sensor unavailable"));
            compassText.setTextColor(Color.WHITE); compassText.setTextSize(18); compassText.setGravity(Gravity.CENTER);
            c.addView(compassText,matchHeight(dp(62)));
            qiblaText=new TextView(this); qiblaText.setText(LanguageManager.t(this, "Qibla direction: tap below to calculate"));
            qiblaText.setTextColor(Color.LTGRAY); qiblaText.setGravity(Gravity.CENTER);
            c.addView(qiblaText,matchHeight(dp(58)));
            Button q=makeButton("CALCULATE QIBLA",14); gap(c,10);
            c.addView(q,matchHeight(dp(52))); q.setOnClickListener(v->requestQiblaLocation());
        }
    }

    private void toggleScreenRecording() {
        if (screenRecording) {
            Intent stop = new Intent(this, ScreenRecordService.class);
            stop.setAction(ScreenRecordService.ACTION_STOP);
            startService(stop);
            screenRecording = false;
            screenRecordButton.setText(LanguageManager.t(this, "START SCREEN RECORDING"));
            Toast.makeText(this, "Screen recording stopped and saved.", Toast.LENGTH_LONG).show();
            return;
        }
        android.media.projection.MediaProjectionManager manager =
                (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(), REQ_SCREEN_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT_FILE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) copyExport(data.getData());
            else pendingExportFile = null;
            return;
        }
        if (requestCode == REQ_IMPORT_VIDEO) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) copyImportedVideo(data.getData());
            return;
        }
        if (requestCode == REQ_SCREEN_CAPTURE && resultCode == RESULT_OK && data != null) {
            Intent start = new Intent(this, ScreenRecordService.class);
            start.setAction(ScreenRecordService.ACTION_START);
            start.putExtra(ScreenRecordService.EXTRA_RESULT_CODE, resultCode);
            start.putExtra(ScreenRecordService.EXTRA_RESULT_DATA, data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(start);
            else startService(start);
            screenRecording = true;
            screenRecordButton.setText(LanguageManager.t(this, "STOP SCREEN RECORDING"));
            Toast.makeText(this, "Screen recording starting...", Toast.LENGTH_SHORT).show();
            handler.postDelayed(() -> {
                if (!ScreenRecordService.isRecording) {
                    screenRecording = false;
                    if (screenRecordButton != null) screenRecordButton.setText(
                            LanguageManager.t(this, "START SCREEN RECORDING"));
                }
            }, 2200);
        } else if (requestCode == REQ_SCREEN_CAPTURE) {
            Toast.makeText(this, "Screen recording permission was cancelled.", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleAudioRecording() {
        if (audioRecording) {
            try {
                audioRecorder.stop();
            } catch (RuntimeException ignored) { }
            audioRecorder.release();
            audioRecorder = null;
            audioRecording = false;
            audioRecordButton.setText(LanguageManager.t(this, "START VOICE RECORDING"));
            Toast.makeText(this, "Audio saved. Choose CHANGE RECORDED VOICE to apply an effect.", Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO_PERMISSION);
            return;
        }
        try {
            File dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
            if (dir == null) throw new IOException("Storage unavailable");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create audio folder");
            audioFile = new File(dir, "Voice_" + timestamp() + ".m4a");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audioRecorder = new MediaRecorder(this);
            else audioRecorder = new MediaRecorder();
            audioRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            audioRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            audioRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            audioRecorder.setAudioEncodingBitRate(64000);
            audioRecorder.setAudioSamplingRate(22050);
            audioRecorder.setOutputFile(audioFile.getAbsolutePath());
            audioRecorder.prepare();
            audioRecorder.start();
            audioRecording = true;
            audioRecordButton.setText(LanguageManager.t(this, "STOP VOICE RECORDING"));
            Toast.makeText(this, "Voice recording started.", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            if (audioRecorder != null) {
                try { audioRecorder.release(); } catch (Exception ignored) { }
                audioRecorder = null;
            }
            Toast.makeText(this, "Could not start audio recording: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showVoiceEffects() {
        if (audioRecording) {
            Toast.makeText(this, "Stop recording before changing the voice.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedRecordingFile != null && selectedRecordingFile.exists()
                && isVideoFile(selectedRecordingFile)) {
            showVideoVoiceEffects(selectedRecordingFile);
            return;
        }
        if (selectedRecordingFile != null && selectedRecordingFile.exists()
                && isAudioFile(selectedRecordingFile)) {
            audioFile = selectedRecordingFile;
        }
        if (audioFile == null || !audioFile.exists()) {
            Toast.makeText(this, "Choose an audio recording from the library first.", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] effects = {
                "Deep Voice", "Helium", "Robot", "Echo", "Chipmunk",
                "Slow Voice", "Demon", "Hacker", "Male Voice", "Female Voice"
        };
        new AlertDialog.Builder(this)
                .setTitle("Choose an offline voice effect")
                .setItems(effects, (dialog, which) -> applyVoiceEffect(which, effects[which]))
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void importVideo() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("video/*");
        startActivityForResult(pick, REQ_IMPORT_VIDEO);
    }

    private void copyImportedVideo(Uri uri) {
        Toast.makeText(this, "Importing video into app...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
                if (dir == null) throw new IOException("Video folder unavailable");
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create video folder");
                File dest = new File(dir, "Imported_" + timestamp() + ".mp4");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new java.io.FileOutputStream(dest)) {
                    if (in == null) throw new IOException("Cannot read selected video");
                    byte[] buf = new byte[16384]; int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                runOnUiThread(() -> {
                    selectedRecordingFile = dest;
                    Toast.makeText(this, "Video imported into the app.", Toast.LENGTH_LONG).show();
                    showRecordingActions(dest);
                });
            } catch (Exception e) {
                Log.e(TAG, "Video import failed", e);
                runOnUiThread(() -> Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void showVideoVoiceEffects(File video) {
        if (video == null || !video.exists()) return;
        final String[] effects = {
                "Deep Voice", "Helium", "Robot", "Echo", "Chipmunk",
                "Slow Voice", "Demon", "Hacker", "Male Voice", "Female Voice"
        };
        new AlertDialog.Builder(this).setTitle("Change video audio offline")
                .setMessage("The original video picture is kept. Only its audio track is replaced. The video must contain audio.")
                .setItems(effects, (d, which) -> applyVideoVoiceEffect(video, which, effects[which]))
                .setNegativeButton("Cancel", null).show();
    }

    private void applyVideoVoiceEffect(File video, int effect, String name) {
        Toast.makeText(this, "Processing video audio offline...", Toast.LENGTH_LONG).show();
        new Thread(() -> {
            File wav = null;
            try {
                File music = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                File movies = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
                if (music == null || movies == null) throw new IOException("App storage unavailable");
                if (!music.exists()) music.mkdirs();
                if (!movies.exists()) movies.mkdirs();
                String stamp = timestamp();
                wav = new File(music, "temp_audio_" + stamp + ".wav");
                File output = new File(movies, "Video_" + stamp + "_" + effect + ".mp4");
                OfflineVoiceChanger.createEffect(video, wav, effect);
                VideoVoiceChanger.replaceAudio(video, wav, output);
                runOnUiThread(() -> {
                    Toast.makeText(this, name + " effect saved as a new video. Original unchanged.", Toast.LENGTH_LONG).show();
                    showRecordingActions(output);
                });
            } catch (Exception e) {
                Log.e(TAG, "Video voice processing failed", e);
                runOnUiThread(() -> Toast.makeText(this, "Video audio change failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                if (wav != null && wav.exists()) wav.delete();
            }
        }).start();
    }

    private void applyVoiceEffect(int effect, String name) {
        Toast.makeText(this, "Processing " + name + " offline...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                if (dir == null) throw new IOException("Music folder unavailable");
                File output = new File(dir, "Voice_" + timestamp() + "_" + effect + ".wav");
                OfflineVoiceChanger.createEffect(audioFile, output, effect);
                runOnUiThread(() -> {
                    changedAudioFile = output;
                    Toast.makeText(this, name + " voice saved: " + output.getName(),
                            Toast.LENGTH_LONG).show();
                    playAudio(changedAudioFile);
                });
            } catch (Exception e) {
                Log.e(TAG, "Offline voice processing failed.", e);
                runOnUiThread(() -> Toast.makeText(this,
                        "Voice effect failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void playAudio(File file) {
        if (file == null || !file.exists()) {
            Toast.makeText(this, "No processed recording is available.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (audioPlayer != null) {
                audioPlayer.release();
                audioPlayer = null;
            }
            audioPlayer = new MediaPlayer();
            audioPlayer.setDataSource(file.getAbsolutePath());
            audioPlayer.setOnCompletionListener(mp -> {
                mp.release();
                if (audioPlayer == mp) audioPlayer = null;
            });
            audioPlayer.setOnErrorListener((mp, what, extra) -> {
                mp.release();
                if (audioPlayer == mp) audioPlayer = null;
                Toast.makeText(this, "Could not play this recording.", Toast.LENGTH_SHORT).show();
                return true;
            });
            audioPlayer.prepare();
            audioPlayer.start();
        } catch (Exception e) {
            Log.e(TAG, "Audio playback failed.", e);
            Toast.makeText(this, "Could not play audio: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean isAudioFile(File file) {
        String n = file.getName().toLowerCase(Locale.US);
        return n.endsWith(".m4a") || n.endsWith(".wav") || n.endsWith(".mp3")
                || n.endsWith(".aac") || n.endsWith(".3gp");
    }

    private boolean isVideoFile(File file) {
        return file.getName().toLowerCase(Locale.US).endsWith(".mp4");
    }

    private void showRecordingsLibrary() {
        ArrayList<File> files = new ArrayList<>();
        File music = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        File movies = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        collectFiles(music, files);
        collectFiles(movies, files);
        if (files.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Recordings")
                    .setMessage("No recordings found yet. Record audio or your screen first.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        String[] names = new String[files.size()];
        for (int i = 0; i < files.size(); i++) {
            File f = files.get(i);
            names[i] = f.getName() + (isVideoFile(f) ? "  •  VIDEO" : "  •  AUDIO");
        }
        new AlertDialog.Builder(this).setTitle("Your recordings")
                .setItems(names, (dialog, which) -> showRecordingActions(files.get(which)))
                .setNegativeButton("Close", null).show();
    }

    private void collectFiles(File dir, ArrayList<File> out) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] entries = dir.listFiles();
        if (entries == null) return;
        for (File f : entries) {
            if (f.isFile() && (isAudioFile(f) || isVideoFile(f))) out.add(f);
        }
        java.util.Collections.sort(out, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
    }

    private void showRecordingActions(File file) {
        selectedRecordingFile = file;
        ArrayList<String> actions = new ArrayList<>();
        actions.add("Export to phone");
        if (isAudioFile(file)) actions.add("Play");
        if (isAudioFile(file) || isVideoFile(file)) actions.add("Change voice (offline)");
        actions.add("Delete");
        String[] items = actions.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(file.getName()).setItems(items, (d, which) -> {
            String action = items[which];
            if ("Export to phone".equals(action)) beginExport(file);
            else if ("Play".equals(action)) playAudio(file);
            else if ("Change voice (offline)".equals(action)) {
                if (isVideoFile(file)) showVideoVoiceEffects(file);
                else showVoiceEffects();
            }
            else if ("Delete".equals(action)) {
                new AlertDialog.Builder(this).setMessage("Delete this recording from the app?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (x, y) -> {
                            if (file.delete()) Toast.makeText(this, "Recording deleted.", Toast.LENGTH_SHORT).show();
                            else Toast.makeText(this, "Could not delete recording.", Toast.LENGTH_SHORT).show();
                        }).show();
            }
        }).setNegativeButton("Back", null).show();
    }

    private void beginExport(File file) {
        if (file == null || !file.exists()) {
            Toast.makeText(this, "Recording is no longer available.", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingExportFile = file;
        showExportAdThenChooseLocation();
    }

    private void showExportAdThenChooseLocation() {
        if (!sdkInitialized || interstitialAd == null) {
            launchExportPicker();
            if (sdkInitialized && !interstitialLoading) loadInterstitialAd();
            return;
        }
        final StartAppAd ad = interstitialAd;
        interstitialAd = null;
        final java.util.concurrent.atomic.AtomicBoolean continued =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        Runnable continueExport = () -> {
            if (continued.compareAndSet(false, true)) runOnUiThread(() -> {
                launchExportPicker();
                loadInterstitialAd();
            });
        };
        try {
            ad.showAd(new AdDisplayListener() {
                @Override public void adHidden(Ad ignored) { continueExport.run(); }
                @Override public void adDisplayed(Ad ignored) { }
                @Override public void adClicked(Ad ignored) { }
                @Override public void adNotDisplayed(Ad ignored) { continueExport.run(); }
            });
        } catch (RuntimeException e) {
            Log.e(TAG, "Export ad could not be displayed; continuing export.", e);
            continueExport.run();
        }
    }

    private void launchExportPicker() {
        if (pendingExportFile == null || !pendingExportFile.exists()) {
            Toast.makeText(this, "Recording is no longer available.", Toast.LENGTH_SHORT).show();
            return;
        }
        String mime = isVideoFile(pendingExportFile) ? "video/mp4"
                : (pendingExportFile.getName().toLowerCase(Locale.US).endsWith(".wav")
                ? "audio/wav" : "audio/mp4");
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType(mime);
        create.putExtra(Intent.EXTRA_TITLE, pendingExportFile.getName());
        startActivityForResult(create, REQ_EXPORT_FILE);
    }

    private void copyExport(Uri destination) {
        File source = pendingExportFile;
        pendingExportFile = null;
        if (source == null || !source.exists()) {
            Toast.makeText(this, "Source recording is missing.", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                if (out == null) throw new IOException("Could not open destination");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
                runOnUiThread(() -> Toast.makeText(this, "Export completed: " + source.getName(),
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                Log.e(TAG, "Recording export failed.", e);
                runOnUiThread(() -> Toast.makeText(this, "Export failed: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void requestQiblaLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION_PERMISSION);
            return;
        }
        calculateQiblaFromLastLocation();
    }

    private void calculateQiblaFromLastLocation() {
        try {
            Location best = null;
            for (String provider : locationManager.getProviders(true)) {
                Location candidate = locationManager.getLastKnownLocation(provider);
                if (candidate != null && (best == null || candidate.getTime() > best.getTime())) best = candidate;
            }
            if (best == null) {
                qiblaText.setText(LanguageManager.t(this, "No location yet. Turn on Location and try again outdoors."));
                return;
            }
            double lat1 = Math.toRadians(best.getLatitude());
            double lon1 = Math.toRadians(best.getLongitude());
            double lat2 = Math.toRadians(21.4225);
            double lon2 = Math.toRadians(39.8262);
            double dLon = lon2 - lon1;
            double y = Math.sin(dLon);
            double x = Math.cos(lat1) * Math.tan(lat2) - Math.sin(lat1) * Math.cos(dLon);
            qiblaBearing = (float) ((Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0);
            GeomagneticField field = new GeomagneticField((float) best.getLatitude(),
                    (float) best.getLongitude(), (float) best.getAltitude(), best.getTime());
            magneticDeclination = field.getDeclination();
            updateQiblaText();
        } catch (SecurityException e) {
            qiblaText.setText(LanguageManager.t(this, "Location permission is required for Qibla."));
        }
    }

    private void updateQiblaText() {
        if (Float.isNaN(qiblaBearing)) return;
        float trueHeading = (azimuthDegrees + magneticDeclination + 360f) % 360f;
        float relative = (qiblaBearing - trueHeading + 360f) % 360f;
        qiblaText.setText(String.format(Locale.US,
                "Qibla: %.0f° from North  |  Turn %.0f° clockwise from current heading",
                qiblaBearing, relative));
    }

    private final SensorEventListener compassListener = new SensorEventListener() {
        private final float[] rotation = new float[9];
        private final float[] orientation = new float[3];
        @Override public void onSensorChanged(SensorEvent event) {
            if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values);
            } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                System.arraycopy(event.values, 0, gravityValues, 0, 3);
                haveGravity = true;
                if (!haveMagnetic || !SensorManager.getRotationMatrix(rotation, null, gravityValues, magneticValues)) return;
            } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
                System.arraycopy(event.values, 0, magneticValues, 0, 3);
                haveMagnetic = true;
                if (!haveGravity || !SensorManager.getRotationMatrix(rotation, null, gravityValues, magneticValues)) return;
            } else return;
            SensorManager.getOrientation(rotation, orientation);
            azimuthDegrees = (float) ((Math.toDegrees(orientation[0]) + 360.0) % 360.0);
            if (compassText != null) compassText.setText(String.format(Locale.US, "Compass: %.0f°", azimuthDegrees));
            updateQiblaText();
        }
        @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
    };

    private String timestamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }

    private Button makeButton(String label, int textSize) {
        Button button = new Button(this);
        button.setText(LanguageManager.t(this, label));
        button.setTextSize(textSize);
        button.setAllCaps(false);
        button.setTextColor(Color.rgb(242, 247, 255));
        GradientDrawable surface = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(39, 75, 108), Color.rgb(25, 43, 67)});
        surface.setCornerRadius(dp(16));
        surface.setStroke(dp(1), Color.rgb(57, 91, 122));
        button.setBackground(surface);
        button.setElevation(dp(2));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        return button;
    }

    private LinearLayout.LayoutParams matchHeight(int height) {
        return new LinearLayout.LayoutParams(-1, height);
    }

    private void setControlsEnabled(boolean enabled) {
        torchButton.setEnabled(enabled);
        sosButton.setEnabled(enabled);
        strobeButton.setEnabled(enabled);
        timerButton.setEnabled(enabled);
    }

    private void updateTorchUi() {
        statusText.setText(isTorchOn ? "FLASHLIGHT IS ON" : "FLASHLIGHT IS OFF");
        torchButton.setText(isTorchOn ? "TURN OFF" : "TURN ON");
        torchButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                isTorchOn ? Color.rgb(190, 65, 60) : Color.rgb(55, 112, 205)));
    }

    private void initializeStartIo() {
        if (sdkInitialized || sdkInitializing || isFinishing()) return;
        sdkInitializing = true;
        try {
            StartAppSDK.setTestAdsEnabled(false);
            StartAppSDK.initParams(this, STARTIO_APP_ID)
                    .setReturnAdsEnabled(false)
                    .setCallback(() -> runOnUiThread(() -> {
                        sdkInitializing = false;
                        if (isFinishing() || isDestroyed()) return;
                        sdkInitialized = true;
                        Log.i(TAG, "Start.io SDK initialized. SDK=" + StartAppSDK.getVersion());
                        loadInterstitialAd();
                    }))
                    .init();
        } catch (RuntimeException e) {
            sdkInitializing = false;
            Log.e(TAG, "Start.io initialization failed.", e);
        }
    }

    private void loadInterstitialAd() {
        if (!sdkInitialized || interstitialLoading || interstitialAd != null
                || isFinishing() || isDestroyed()) return;
        interstitialLoading = true;
        try {
            StartAppAd newAd = new StartAppAd(this);
            newAd.loadAd(new AdEventListener() {
                @Override public void onReceiveAd(Ad ad) {
                    runOnUiThread(() -> {
                        interstitialLoading = false;
                        if (isFinishing() || isDestroyed()) return;
                        interstitialAd = newAd;
                        Log.i(TAG, "Start.io interstitial loaded.");
                    });
                }
                @Override public void onFailedToReceiveAd(Ad ad) {
                    String error = ad == null ? "No error details" : ad.getErrorMessage();
                    runOnUiThread(() -> {
                        interstitialLoading = false;
                        interstitialAd = null;
                        Log.e(TAG, "Start.io interstitial load failed: " + error);
                    });
                }
            });
        } catch (RuntimeException e) {
            interstitialLoading = false;
            interstitialAd = null;
            Log.e(TAG, "Could not request Start.io interstitial.", e);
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
            if (!interstitialLoading) loadInterstitialAd();
            return;
        }
        StartAppAd adToShow = interstitialAd;
        interstitialAd = null;
        lastAdShownAt = now;
        try {
            adToShow.showAd(new AdDisplayListener() {
                @Override public void adHidden(Ad ad) {
                    runOnUiThread(() -> loadInterstitialAd());
                }
                @Override public void adDisplayed(Ad ad) { }
                @Override public void adClicked(Ad ad) { Log.i(TAG, "Start.io ad clicked."); }
                @Override public void adNotDisplayed(Ad ad) {
                    runOnUiThread(() -> loadInterstitialAd());
                }
            });
        } catch (RuntimeException e) {
            Log.e(TAG, "Start.io interstitial display failed.", e);
            loadInterstitialAd();
        }
    }

    private void registerNetworkCallback() {
        if (connectivityManager == null || networkCallbackRegistered) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()
                            && sdkInitialized && interstitialAd == null && !interstitialLoading) {
                        loadInterstitialAd();
                    }
                });
            }
        };
        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
        try {
            connectivityManager.registerNetworkCallback(request, networkCallback);
            networkCallbackRegistered = true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not register network callback.", e);
        }
    }

    private void unregisterNetworkCallback() {
        if (connectivityManager == null || networkCallback == null || !networkCallbackRegistered) return;
        try { connectivityManager.unregisterNetworkCallback(networkCallback); }
        catch (RuntimeException e) { Log.w(TAG, "Could not unregister network callback.", e); }
        networkCallbackRegistered = false;
        networkCallback = null;
    }

    @Override protected void onStart() {
        super.onStart();
        registerNetworkCallback();
        if (rotationSensor != null) {
            sensorManager.registerListener(compassListener, rotationSensor, SensorManager.SENSOR_DELAY_UI);
        } else if (accelerometerSensor != null && magneticSensor != null) {
            sensorManager.registerListener(compassListener, accelerometerSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(compassListener, magneticSensor, SensorManager.SENSOR_DELAY_UI);
        } else if (compassText != null) {
            compassText.setText(LanguageManager.t(this, "Compass sensor not supported on this device."));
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
            statusText.setText(LanguageManager.t(this, "Unable to access the camera flash."));
        }
    }

    private void toggleTorch() {
        if (cameraId == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            return;
        }
        boolean desiredState = !isTorchOn;
        stopSpecialModes();
        if (setTorch(desiredState)) showInterstitialAfterTorchAction();
    }

    private boolean setTorch(boolean enabled) {
        try {
            cameraManager.setTorchMode(cameraId, enabled);
            isTorchOn = enabled;
            updateTorchUi();
            return true;
        } catch (CameraAccessException | IllegalArgumentException e) {
            Toast.makeText(this, "Could not change flashlight state.", Toast.LENGTH_SHORT).show();
            return false;
        } catch (SecurityException e) {
            Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private boolean ensureCameraPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            return false;
        }
        return true;
    }

    private void toggleSos() {
        if (!ensureCameraPermission() || cameraId == null) return;
        if (sosActive) {
            stopSpecialModes();
            return;
        }
        stopSpecialModes();
        sosActive = true;
        sosStep = 0;
        sosButton.setText(LanguageManager.t(this, "STOP SOS MODE"));
        strobeButton.setText(LanguageManager.t(this, "STROBE MODE: OFF"));
        runSosStep();
    }

    private void runSosStep() {
        if (!sosActive || isFinishing()) return;
        setTorch(sosStates[sosStep]);
        int delay = sosDurations[sosStep];
        sosStep = (sosStep + 1) % sosDurations.length;
        modeRunnable = this::runSosStep;
        handler.postDelayed(modeRunnable, delay);
    }

    private void toggleStrobe() {
        if (!ensureCameraPermission() || cameraId == null) return;
        if (strobeActive) {
            stopSpecialModes();
            return;
        }
        stopSpecialModes();
        strobeActive = true;
        strobeButton.setText(LanguageManager.t(this, "STOP STROBE MODE"));
        sosButton.setText(LanguageManager.t(this, "SOS EMERGENCY MODE: OFF"));
        runStrobeStep();
    }

    private void runStrobeStep() {
        if (!strobeActive || isFinishing()) return;
        setTorch(!isTorchOn);
        modeRunnable = this::runStrobeStep;
        handler.postDelayed(modeRunnable, strobeIntervalMs);
    }

    private void stopSpecialModes() {
        sosActive = false;
        strobeActive = false;
        if (modeRunnable != null) handler.removeCallbacks(modeRunnable);
        modeRunnable = null;
        sosButton.setText(LanguageManager.t(this, "SOS EMERGENCY MODE: OFF"));
        strobeButton.setText(LanguageManager.t(this, "STROBE MODE: OFF"));
        if (isTorchOn) setTorch(false);
    }

    private void cycleAutoOffTimer() {
        if (timerMinutes == 0) timerMinutes = 1;
        else if (timerMinutes == 1) timerMinutes = 5;
        else if (timerMinutes == 5) timerMinutes = 10;
        else timerMinutes = 0;

        if (timerRunnable != null) handler.removeCallbacks(timerRunnable);
        timerRunnable = null;
        if (timerMinutes == 0) {
            timerButton.setText(LanguageManager.t(this, "AUTO OFF TIMER: OFF"));
            return;
        }

        final int selectedMinutes = timerMinutes;
        timerButton.setText("AUTO OFF: " + selectedMinutes + " MIN");
        timerRunnable = () -> {
            stopSpecialModes();
            if (isTorchOn) setTorch(false);
            timerMinutes = 0;
            timerRunnable = null;
            timerButton.setText(LanguageManager.t(this, "AUTO OFF TIMER: OFF"));
            Toast.makeText(this, "Flashlight timer finished.", Toast.LENGTH_SHORT).show();
        };
        handler.postDelayed(timerRunnable, selectedMinutes * 60_000L);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Camera permission granted. Tap the feature again to start.", Toast.LENGTH_SHORT).show();
        } else if (requestCode == CAMERA_PERMISSION_REQUEST) {
            Toast.makeText(this, "Camera permission was denied.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (screenRecording && !ScreenRecordService.isRecording) {
            screenRecording = false;
            if (screenRecordButton != null) screenRecordButton.setText(
                    LanguageManager.t(this, "START SCREEN RECORDING"));
        }
    }

    @Override protected void onStop() {
        unregisterNetworkCallback();
        if (sensorManager != null) sensorManager.unregisterListener(compassListener);
        stopSpecialModes();
        if (timerRunnable != null) handler.removeCallbacks(timerRunnable);
        timerRunnable = null;
        timerMinutes = 0;
        if (timerButton != null) timerButton.setText(LanguageManager.t(this, "AUTO OFF TIMER: OFF"));
        if (isTorchOn && cameraManager != null && cameraId != null) {
            try {
                cameraManager.setTorchMode(cameraId, false);
                isTorchOn = false;
                updateTorchUi();
            } catch (CameraAccessException | RuntimeException ignored) { }
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (audioRecording && audioRecorder != null) {
            try { audioRecorder.stop(); } catch (RuntimeException ignored) { }
            audioRecorder.release();
            audioRecorder = null;
            audioRecording = false;
        }
        interstitialAd = null;
        if (audioPlayer != null) {
            try { audioPlayer.release(); } catch (Exception ignored) { }
            audioPlayer = null;
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
