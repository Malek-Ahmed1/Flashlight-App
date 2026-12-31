package com.kaboasnova.flashlight;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AudioRecorderActivity extends Activity {
    private MediaRecorder recorder;
    private MediaPlayer player;
    private File currentFile;
    private TextView status;
    private Button recordButton, stopButton, playButton, exportButton;
    private boolean recording=false;

    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(LanguageManager.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,16,29));
        getWindow().setNavigationBarColor(Color.rgb(10,16,29));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(22,22,22,22);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.rgb(10,16,29));
        TextView title=new TextView(this);
        title.setText(LanguageManager.t(this, "Audio Recorder")); title.setTextSize(24);
        title.setTextColor(Color.WHITE); title.setGravity(Gravity.CENTER);
        root.addView(title,new LinearLayout.LayoutParams(-1,72));
        status=new TextView(this);
        status.setText(LanguageManager.t(this, "Ready to record")); status.setTextSize(16);
        status.setTextColor(Color.rgb(164,180,201)); status.setGravity(Gravity.CENTER);
        root.addView(status,new LinearLayout.LayoutParams(-1,100));
        recordButton=new Button(this); recordButton.setText(LanguageManager.t(this, "●  Start recording"));
        stopButton=new Button(this); stopButton.setText(LanguageManager.t(this, "■  Stop and save")); stopButton.setEnabled(false);
        playButton=new Button(this); playButton.setText(LanguageManager.t(this, "▶  Play latest recording")); playButton.setEnabled(false);
        exportButton=new Button(this); exportButton.setText(LanguageManager.t(this, "Export recording to phone")); exportButton.setEnabled(false);
        root.addView(recordButton,new LinearLayout.LayoutParams(-1,58));
        root.addView(stopButton,new LinearLayout.LayoutParams(-1,58));
        root.addView(playButton,new LinearLayout.LayoutParams(-1,58));
        root.addView(exportButton,new LinearLayout.LayoutParams(-1,58));
        TextView note=new TextView(this);
        note.setText(LanguageManager.t(this, "Recordings are saved privately inside Kaboas Nova. Android microphone permission is required."));
        note.setTextColor(Color.rgb(164,180,201)); note.setTextSize(13);
        note.setPadding(4,24,4,4);
        root.addView(note,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);
        recordButton.setOnClickListener(v -> beginRecording());
        stopButton.setOnClickListener(v -> finishRecording());
        playButton.setOnClickListener(v -> playLatest());
        exportButton.setOnClickListener(v -> exportLatest());
    }

    private void beginRecording() {
        if(recording) return;
        if(Build.VERSION.SDK_INT>=23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},71);
            return;
        }
        try {
            File dir=new File(getFilesDir(),"audio-recordings");
            if(!dir.exists() && !dir.mkdirs()) throw new Exception("Storage unavailable");
            String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());
            currentFile=new File(dir,"Audio_"+stamp+".m4a");
            recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(this):new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setAudioSamplingRate(44100);
            recorder.setOutputFile(currentFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            recording=true;
            recordButton.setEnabled(false); stopButton.setEnabled(true);
            playButton.setEnabled(false); status.setText(LanguageManager.t(this, "● Recording…"));
        } catch(Exception e) {
            releaseRecorder();
            status.setText(LanguageManager.t(this, "Could not start recording. Check microphone access."));
            Toast.makeText(this,LanguageManager.t(this, "Recording failed."),Toast.LENGTH_SHORT).show();
        }
    }

    private void finishRecording() {
        if(!recording) return;
        try {
            recorder.stop();
            status.setText("Saved: "+currentFile.getName());
            getPreferences(MODE_PRIVATE).edit().putString("latest_audio",currentFile.getAbsolutePath()).apply();
            playButton.setEnabled(true);
            exportButton.setEnabled(true);
        } catch(RuntimeException e) {
            if(currentFile!=null) currentFile.delete();
            status.setText(LanguageManager.t(this, "Recording was too short. Try again."));
        } finally {
            recording=false;
            releaseRecorder();
            recordButton.setEnabled(true); stopButton.setEnabled(false);
        }
    }

    private void playLatest() {
        String path=getPreferences(MODE_PRIVATE).getString("latest_audio","");
        if(path.isEmpty()) { status.setText(LanguageManager.t(this, "No saved recording yet.")); return; }
        try {
            if(player!=null) { player.release(); player=null; }
            player=new MediaPlayer();
            player.setDataSource(path);
            player.setOnCompletionListener(mp -> { mp.release(); player=null; status.setText(LanguageManager.t(this, "Playback finished.")); });
            player.setOnPreparedListener(mp -> { mp.start(); status.setText(LanguageManager.t(this, "Playing latest recording…")); });
            player.prepareAsync();
        } catch(Exception e) { status.setText(LanguageManager.t(this, "Could not play the saved recording.")); }
    }

    private void exportLatest() {
        String path=getPreferences(MODE_PRIVATE).getString("latest_audio","");
        if(path.isEmpty()) { status.setText(LanguageManager.t(this, "No saved recording yet.")); return; }
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/mp4");
        intent.putExtra(Intent.EXTRA_TITLE,currentFile!=null?currentFile.getName():"KaboasNova-Audio.m4a");
        ExportAdGate.showThen(this, () -> startActivityForResult(intent,72));
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=72 || resultCode!=RESULT_OK || data==null || data.getData()==null) return;
        String path=getPreferences(MODE_PRIVATE).getString("latest_audio","");
        try(InputStream in=new FileInputStream(path);
            OutputStream out=getContentResolver().openOutputStream(data.getData())) {
            if(out==null) throw new Exception("Cannot write destination");
            byte[] buffer=new byte[8192]; int n;
            while((n=in.read(buffer))!=-1) out.write(buffer,0,n);
            status.setText(LanguageManager.t(this, "Recording exported to your selected folder."));
        } catch(Exception e) {
            status.setText(LanguageManager.t(this, "Could not export this recording."));
        }
    }

    private void releaseRecorder() {
        if(recorder!=null) { try { recorder.reset(); } catch(Exception ignored){} recorder.release(); recorder=null; }
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==71 && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) beginRecording();
        else if(requestCode==71) status.setText(LanguageManager.t(this, "Microphone permission was not granted."));
    }

    @Override protected void onDestroy() {
        if(recording) { try { recorder.stop(); } catch(Exception ignored){} recording=false; }
        releaseRecorder();
        if(player!=null) { player.release(); player=null; }
        super.onDestroy();
    }
}