package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.Toast;

import androidx.media3.common.Effect;
import androidx.media3.common.OverlaySettings;
import androidx.media3.common.MediaItem;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.TextureOverlay;
import androidx.media3.effect.ScaleAndRotateTransformation;
import androidx.media3.effect.StaticOverlaySettings;
import androidx.media3.effect.TextOverlay;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.Transformer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

@UnstableApi
public class VideoStudioActivity extends Activity {
    private static final int PICK_VIDEO = 2101;
    private static final int PICK_AUDIO = 2102;
    private static final int SAVE_VIDEO = 2103;
    private static final int PICK_IMAGE = 2104;
    private static final int MAX_IMAGE_LAYERS = 8;
    private static final int MAX_TEXT_LAYERS = 20;
    private static final int MAX_OVERLAY_BITMAP_SIDE = 512;
    private static final int BG = Color.rgb(9, 15, 28);
    private static final int CARD = Color.rgb(20, 31, 50);
    private static final int CARD_LIGHT = Color.rgb(31, 47, 71);
    private static final int BLUE = Color.rgb(76, 174, 255);
    private static final int TEAL = Color.rgb(56, 207, 178);
    private static final int WHITE = Color.rgb(241, 247, 255);
    private static final int MUTED = Color.rgb(159, 178, 202);

    private final ArrayList<VideoClip> clips = new ArrayList<>();
    private final ArrayList<ImageLayer> imageLayers = new ArrayList<>();
    private final ArrayList<TextLayer> textLayers = new ArrayList<>();
    private final ArrayList<Bitmap> activeExportBitmaps = new ArrayList<>();
    private LinearLayout content;
    private LinearLayout clipRows;
    private LinearLayout trackBlocks;
    private LinearLayout imageRows;
    private LinearLayout imageTrackBlocks;
    private LinearLayout textRows;
    private LinearLayout textTrackBlocks;
    private EditText textLayerInput;
    private VideoView preview;
    private EditText projectName;
    private EditText overlayText;
    private TextView timelineSummary;
    private TextView audioLabel;
    private TextView exportStatus;
    private Uri backgroundAudioUri;
    private String backgroundAudioName = "";
    private File exportedVideo;
    private Transformer transformer;
    private boolean exporting;
    private boolean exportCancelRequested;
    private Button cancelExportButton;

    private static class ImageLayer {
        String uri;
        String name;
        long startMs;
        long endMs;
        float scale = 0.42f;
        float opacity = 1f;
        int rotationDegrees = 0;
        float anchorX = 0f;
        float anchorY = -0.72f;

        JSONObject toJson() throws Exception {
            JSONObject item = new JSONObject();
            item.put("uri", uri);
            item.put("name", name);
            item.put("start", startMs);
            item.put("end", endMs);
            item.put("scale", scale);
            item.put("opacity", opacity);
            item.put("rotation", rotationDegrees);
            item.put("anchorX", anchorX);
            item.put("anchorY", anchorY);
            return item;
        }
    }

    private static class TextLayer {
        String text;
        long startMs;
        long endMs;
        float scale = 0.34f;
        int color = Color.WHITE;
        float anchorX = 0f;
        float anchorY = -0.72f;

        JSONObject toJson() throws Exception {
            JSONObject item = new JSONObject();
            item.put("text", text);
            item.put("start", startMs);
            item.put("end", endMs);
            item.put("scale", scale);
            item.put("color", color);
            item.put("anchorX", anchorX);
            item.put("anchorY", anchorY);
            return item;
        }
    }

    private static class PreparedOverlay {
        final ImageLayer layer;
        final Bitmap bitmap;
        final Bitmap transparent;
        PreparedOverlay(ImageLayer layer, Bitmap bitmap, Bitmap transparent) {
            this.layer = layer;
            this.bitmap = bitmap;
            this.transparent = transparent;
        }
    }

    private static class TimedBitmapOverlay extends BitmapOverlay {
        private final Bitmap visibleBitmap;
        private final Bitmap hiddenBitmap;
        private final long startUs;
        private final long endUs;
        private final OverlaySettings settings;

        TimedBitmapOverlay(Bitmap visibleBitmap, Bitmap hiddenBitmap, long startUs,
                           long endUs, OverlaySettings settings) {
            this.visibleBitmap = visibleBitmap;
            this.hiddenBitmap = hiddenBitmap;
            this.startUs = startUs;
            this.endUs = endUs;
            this.settings = settings;
        }

        @Override
        public Bitmap getBitmap(long presentationTimeUs) {
            return presentationTimeUs >= startUs && presentationTimeUs < endUs
                    ? visibleBitmap : hiddenBitmap;
        }

        @Override
        public OverlaySettings getOverlaySettings(long presentationTimeUs) {
            return settings;
        }
    }

    private static class TimedTextOverlay extends TextOverlay {
        private final SpannableString visibleText;
        private final SpannableString hiddenText = new SpannableString("");
        private final long startUs;
        private final long endUs;
        private final OverlaySettings settings;

        TimedTextOverlay(TextLayer layer, long startUs, long endUs, OverlaySettings settings) {
            visibleText = new SpannableString(layer.text);
            if (visibleText.length() > 0) {
                visibleText.setSpan(new ForegroundColorSpan(layer.color), 0, visibleText.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            this.startUs = startUs;
            this.endUs = endUs;
            this.settings = settings;
        }

        @Override
        public SpannableString getText(long presentationTimeUs) {
            return presentationTimeUs >= startUs && presentationTimeUs < endUs
                    ? visibleText : hiddenText;
        }

        @Override
        public OverlaySettings getOverlaySettings(long presentationTimeUs) {
            return settings;
        }
    }

    private static class VideoClip {
        String uri;
        String name;
        long durationMs;
        long startMs;
        long endMs;
        int rotationDegrees;
        boolean muteAudio;

        JSONObject toJson() throws Exception {
            JSONObject item = new JSONObject();
            item.put("uri", uri);
            item.put("name", name);
            item.put("duration", durationMs);
            item.put("start", startMs);
            item.put("end", endMs);
            item.put("rotation", rotationDegrees);
            item.put("muteAudio", muteAudio);
            return item;
        }
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LanguageManager.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildInterface();
        restoreLastSession();
    }

    private void buildInterface() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        setContentView(scroll);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView back = label("‹", 34, WHITE, true);
        back.setGravity(Gravity.CENTER);
        top.addView(back, new LinearLayout.LayoutParams(dp(44), dp(48)));
        back.setOnClickListener(v -> finish());
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.addView(label("VIDEO STUDIO", 19, WHITE, true));
        titleBox.addView(label("Edit • Arrange • Mix • Export", 12, MUTED, false));
        top.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(top, full(52));
        gap(10);

        section("PROJECT");
        projectName = new EditText(this);
        projectName.setSingleLine(true);
        projectName.setText("Untitled Project");
        projectName.setTextColor(WHITE);
        projectName.setHintTextColor(MUTED);
        projectName.setHint("Project name");
        projectName.setTextSize(15);
        projectName.setPadding(dp(14), 0, dp(14), 0);
        projectName.setBackground(round(CARD_LIGHT, 12));
        content.addView(projectName, full(52));
        gap(8);
        LinearLayout projectActions = horizontal();
        projectActions.addView(action("Save Project", true, this::saveNamedProject), weight(1, 48));
        projectActions.addView(action("Open Project", false, this::showSavedProjects), weight(1, 48));
        projectActions.addView(action("New", false, this::newProject), weight(1, 48));
        content.addView(projectActions, full(48));
        gap(16);

        section("PREVIEW");
        preview = new VideoView(this);
        preview.setBackground(round(Color.BLACK, 16));
        MediaController controller = new MediaController(this);
        controller.setAnchorView(preview);
        preview.setMediaController(controller);
        content.addView(preview, full(220));
        gap(8);
        TextView previewHint = label("Tap a clip in the timeline to preview it here.", 12, MUTED, false);
        content.addView(previewHint, full(-2));
        gap(6);
        content.addView(action("Preview Composite Frame", false, this::showCompositeFramePreview), full(46));
        gap(14);

        section("TEXT & LOOK");
        overlayText = new EditText(this);
        overlayText.setSingleLine(true);
        overlayText.setTextColor(WHITE);
        overlayText.setHintTextColor(MUTED);
        overlayText.setTextSize(14);
        overlayText.setHint("Optional title text on the exported video");
        overlayText.setPadding(dp(12), 0, dp(12), 0);
        overlayText.setBackground(round(CARD_LIGHT, 10));
        content.addView(overlayText, full(50));
        content.addView(label("Preview shows a source frame with active image and text overlays. Audio is included in the exported video.", 11, MUTED, false), full(-2));
        gap(16);

        section("TIMELINE");
        TextView trackTitle = label("VIDEO TRACK", 12, TEAL, true);
        content.addView(trackTitle, full(26));
        HorizontalScrollView trackScroll = new HorizontalScrollView(this);
        trackScroll.setHorizontalScrollBarEnabled(false);
        trackBlocks = new LinearLayout(this);
        trackBlocks.setOrientation(LinearLayout.HORIZONTAL);
        trackBlocks.setPadding(0, dp(4), 0, dp(8));
        trackScroll.addView(trackBlocks, new HorizontalScrollView.LayoutParams(-2, dp(76)));
        content.addView(trackScroll, full(82));
        gap(4);
        content.addView(action("+ Add Video Clips", true, this::pickVideos), full(48));
        gap(14);

        TextView imageTrackTitle = label("IMAGE / OVERLAY TRACK", 12, TEAL, true);
        content.addView(imageTrackTitle, full(26));
        HorizontalScrollView imageTrackScroll = new HorizontalScrollView(this);
        imageTrackScroll.setHorizontalScrollBarEnabled(false);
        imageTrackBlocks = new LinearLayout(this);
        imageTrackBlocks.setOrientation(LinearLayout.HORIZONTAL);
        imageTrackBlocks.setPadding(0, dp(4), 0, dp(8));
        imageTrackScroll.addView(imageTrackBlocks, new HorizontalScrollView.LayoutParams(-2, dp(76)));
        content.addView(imageTrackScroll, full(82));
        imageRows = new LinearLayout(this);
        imageRows.setOrientation(LinearLayout.VERTICAL);
        content.addView(imageRows, full(-2));
        content.addView(label("Each image is an independent layer with its own start/end time, position and size.", 11, MUTED, false), full(-2));
        gap(6);
        content.addView(action("+ Add Image Overlays", false, this::pickImages), full(48));
        gap(14);
        TextView textTrackTitle = label("TEXT / CAPTIONS TRACK", 12, TEAL, true);
        content.addView(textTrackTitle, full(26));
        HorizontalScrollView textTrackScroll = new HorizontalScrollView(this);
        textTrackScroll.setHorizontalScrollBarEnabled(false);
        textTrackBlocks = new LinearLayout(this);
        textTrackBlocks.setOrientation(LinearLayout.HORIZONTAL);
        textTrackBlocks.setPadding(0, dp(4), 0, dp(8));
        textTrackScroll.addView(textTrackBlocks, new HorizontalScrollView.LayoutParams(-2, dp(76)));
        content.addView(textTrackScroll, full(82));
        textRows = new LinearLayout(this);
        textRows.setOrientation(LinearLayout.VERTICAL);
        content.addView(textRows, full(-2));
        textLayerInput = new EditText(this);
        textLayerInput.setSingleLine(true);
        textLayerInput.setTextColor(WHITE);
        textLayerInput.setHintTextColor(MUTED);
        textLayerInput.setTextSize(14);
        textLayerInput.setHint("Type a caption or text overlay");
        textLayerInput.setPadding(dp(12), 0, dp(12), 0);
        textLayerInput.setBackground(round(CARD_LIGHT, 10));
        content.addView(textLayerInput, full(48));
        gap(6);
        content.addView(action("+ Add Text Layer", false, this::addTextLayer), full(48));
        timelineSummary = label("0 clips • 0 image layers • 0 text layers • 00:00 total", 12, MUTED, false);
        content.addView(timelineSummary, full(28));
        clipRows = new LinearLayout(this);
        clipRows.setOrientation(LinearLayout.VERTICAL);
        content.addView(clipRows, full(-2));
        gap(16);

        section("AUDIO TRACK");
        audioLabel = label("No background music added.", 13, MUTED, false);
        content.addView(audioLabel, full(30));
        LinearLayout audioActions = horizontal();
        audioActions.addView(action("＋ Add Music", false, this::pickAudio), weight(1, 48));
        audioActions.addView(action("Remove Music", false, this::removeAudio), weight(1, 48));
        content.addView(audioActions, full(48));
        gap(18);

        section("EXPORT");
        TextView exportHint = label("Combine the clips in timeline order. Background music is mixed as a separate audio track.", 12, MUTED, false);
        content.addView(exportHint, full(-2));
        gap(8);
        content.addView(action("Export Timeline to MP4", true, this::exportTimeline), full(54));
        exportStatus = label("Ready. Add at least one video clip.", 13, MUTED, false);
        exportStatus.setPadding(0, dp(8), 0, dp(8));
        content.addView(exportStatus, full(-2));
        renderTimeline();
    }

    private void pickVideos() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("video/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_VIDEO);
    }

    private void pickAudio() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("audio/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_AUDIO);
    }

    private void pickImages() {
        if (imageLayers.size() >= MAX_IMAGE_LAYERS) {
            toast("This project supports up to " + MAX_IMAGE_LAYERS + " image layers for stable export.");
            return;
        }
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_IMAGE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        if (requestCode == PICK_VIDEO) {
            int added = 0;
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    Uri uri = data.getClipData().getItemAt(i).getUri();
                    if (addVideoClip(uri, data)) added++;
                }
            } else if (data.getData() != null && addVideoClip(data.getData(), data)) {
                added++;
            }
            if (added > 0) {
                renderTimeline();
                saveSession();
                setStatus(added + " clip(s) added to the timeline.");
            }
        } else if (requestCode == PICK_AUDIO && data.getData() != null) {
            backgroundAudioUri = data.getData();
            keepReadPermission(data, backgroundAudioUri);
            backgroundAudioName = displayName(backgroundAudioUri);
            audioLabel.setText("Background music: " + backgroundAudioName);
            saveSession();
            setStatus("Background music added.");
        } else if (requestCode == PICK_IMAGE) {
            int added = 0;
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    Uri uri = data.getClipData().getItemAt(i).getUri();
                    if (addImageLayer(uri, data)) added++;
                }
            } else if (data.getData() != null && addImageLayer(data.getData(), data)) {
                added++;
            }
            if (added > 0) {
                renderTimeline();
                saveSession();
                setStatus(added + " image layer(s) added.");
            }
        } else if (requestCode == SAVE_VIDEO && data.getData() != null) {
            copyExportTo(data.getData());
        }
    }

    private boolean addVideoClip(Uri uri, Intent permissionIntent) {
        if (uri == null) return false;
        keepReadPermission(permissionIntent, uri);
        VideoClip clip = new VideoClip();
        clip.uri = uri.toString();
        clip.name = displayName(uri);
        clip.durationMs = readDuration(uri);
        clip.startMs = 0;
        clip.endMs = clip.durationMs;
        clips.add(clip);
        previewClip(clips.size() - 1);
        return true;
    }

    private boolean addImageLayer(Uri uri, Intent permissionIntent) {
        if (uri == null) return false;
        if (imageLayers.size() >= MAX_IMAGE_LAYERS) {
            toast("Layer limit reached (" + MAX_IMAGE_LAYERS + ").");
            return false;
        }
        keepReadPermission(permissionIntent, uri);
        ImageLayer layer = new ImageLayer();
        layer.uri = uri.toString();
        layer.name = displayName(uri);
        layer.startMs = 0;
        long timelineLength = totalTimelineDurationMs();
        layer.endMs = timelineLength > 0 ? timelineLength : 30000;
        imageLayers.add(layer);
        return true;
    }

    private void keepReadPermission(Intent data, Uri uri) {
        try {
            int flags = data == null ? Intent.FLAG_GRANT_READ_URI_PERMISSION : data.getFlags();
            getContentResolver().takePersistableUriPermission(uri, flags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
        } catch (Exception ignored) {
            // Some document providers do not expose persistable permissions.
        }
    }

    private long readDuration(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            String value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return value == null ? 0 : Long.parseLong(value);
        } catch (Exception ignored) {
            return 0;
        } finally {
            try { retriever.release(); } catch (Exception ignored) {}
        }
    }

    private String displayName(Uri uri) {
        String name = uri.getLastPathSegment();
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) name = cursor.getString(index);
            }
        } catch (Exception ignored) {}
        if (name == null || name.trim().isEmpty()) name = "Media clip";
        return name;
    }

    private void previewClip(int index) {
        if (index < 0 || index >= clips.size() || preview == null) return;
        VideoClip clip = clips.get(index);
        try {
            preview.stopPlayback();
            preview.setOnErrorListener((mp, what, extra) -> {
                setStatus("Preview failed for this video (error " + what + "/" + extra + "). Check that the source file is still accessible.");
                return true;
            });
            preview.setOnPreparedListener(mp -> {
                try {
                    mp.setOnVideoSizeChangedListener((player, width, height) -> {
                        preview.setBackgroundColor(Color.BLACK);
                        preview.requestLayout();
                    });
                    mp.setLooping(false);
                    preview.seekTo((int)Math.max(0, clip.startMs));
                    preview.start();
                    setStatus("Playing clip " + (index + 1) + " preview.");
                } catch (Exception playbackError) {
                    setStatus("The video loaded but could not start playback.");
                }
            });
            preview.setVideoURI(Uri.parse(clip.uri));
            setStatus("Loading clip " + (index + 1) + " preview…");
        } catch (Exception e) {
            setStatus("Could not open this video. Re-add the source clip and try again.");
        }
    }

    private void showCompositeFramePreview() {
        if (clips.isEmpty()) {
            toast("Add a video clip before previewing the composite frame.");
            return;
        }

        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setPadding(dp(14), dp(8), dp(14), dp(8));
        holder.addView(label("Timeline position (seconds)", 12, MUTED, true), full(24));
        EditText timeInput = numberField("0");
        holder.addView(timeInput, full(46));

        FrameLayout canvas = new FrameLayout(this);
        canvas.setBackgroundColor(Color.BLACK);
        canvas.setClipChildren(true);
        canvas.setClipToPadding(true);
        holder.addView(canvas, full(190));

        ArrayList<Bitmap> previewBitmaps = new ArrayList<>();
        Runnable renderFrame = () -> {
            for (Bitmap old : previewBitmaps) {
                if (old != null && !old.isRecycled()) old.recycle();
            }
            previewBitmaps.clear();
            canvas.removeAllViews();
            long timeMs;
            try {
                double seconds = Double.parseDouble(timeInput.getText().toString().trim());
                if (seconds < 0 || seconds > 86400) throw new IllegalArgumentException();
                timeMs = (long) (seconds * 1000);
            } catch (Exception invalid) {
                toast("Enter a valid timeline time in seconds.");
                return;
            }

            int visibleCount = 0;
            long remainingMs = timeMs;
            VideoClip activeClip = null;
            long sourceTimeMs = 0;
            for (VideoClip clip : clips) {
                long clipLength = Math.max(0, clip.endMs - clip.startMs);
                if (remainingMs < clipLength) {
                    activeClip = clip;
                    sourceTimeMs = clip.startMs + remainingMs;
                    break;
                }
                remainingMs -= clipLength;
            }
            if (activeClip != null) {
                android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
                try {
                    retriever.setDataSource(this, Uri.parse(activeClip.uri));
                    Bitmap frame = retriever.getFrameAtTime(sourceTimeMs * 1000L,
                            android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (frame != null) {
                        previewBitmaps.add(frame);
                        ImageView baseFrame = new ImageView(this);
                        baseFrame.setImageBitmap(frame);
                        baseFrame.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        canvas.addView(baseFrame, new FrameLayout.LayoutParams(-1, -1));
                        visibleCount++;
                    }
                } catch (Exception frameError) {
                    toast("Could not decode the source frame for this timeline position.");
                } finally {
                    try { retriever.release(); } catch (Exception ignored) {}
                }
            } else {
                TextView noClip = label("No video clip at " + shortTime(timeMs), 12, MUTED, false);
                noClip.setGravity(Gravity.CENTER);
                canvas.addView(noClip, new FrameLayout.LayoutParams(-1, -1));
            }
            for (ImageLayer layer : imageLayers) {
                if (timeMs < layer.startMs || timeMs >= layer.endMs) continue;
                try {
                    Bitmap bitmap = decodeImageForExport(layer);
                    previewBitmaps.add(bitmap);
                    ImageView image = new ImageView(this);
                    image.setImageBitmap(bitmap);
                    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    image.setAlpha(layer.opacity);
                    image.setRotation(layer.rotationDegrees);
                    float factor = Math.max(0.25f, Math.min(1.7f, layer.scale / 0.42f));
                    image.setScaleX(factor);
                    image.setScaleY(factor);
                    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                            dp(150), dp(110), Gravity.CENTER);
                    canvas.addView(image, params);
                    image.setTranslationX(layer.anchorX * dp(190) * 0.34f);
                    image.setTranslationY(-layer.anchorY * dp(190) * 0.34f);
                    visibleCount++;
                } catch (Exception ignored) {
                    toast("Could not load " + layer.name + " for preview.");
                }
            }

            for (TextLayer layer : textLayers) {
                if (timeMs < layer.startMs || timeMs >= layer.endMs) continue;
                TextView caption = label(layer.text, Math.max(10, Math.round(19f * layer.scale / 0.34f)),
                        layer.color, true);
                caption.setGravity(Gravity.CENTER);
                caption.setShadowLayer(dp(3), dp(1), dp(1), Color.BLACK);
                caption.setMaxWidth(dp(270));
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        -2, -2, Gravity.CENTER);
                canvas.addView(caption, params);
                caption.setTranslationX(layer.anchorX * dp(190) * 0.34f);
                caption.setTranslationY(-layer.anchorY * dp(190) * 0.34f);
                visibleCount++;
            }
            if (visibleCount == 0) {
                TextView empty = label("No overlay is active at " + shortTime(timeMs), 13, MUTED, false);
                empty.setGravity(Gravity.CENTER);
                canvas.addView(empty, new FrameLayout.LayoutParams(-1, -1));
            }
        };

        LinearLayout actions = horizontal();
        actions.addView(action("Render Frame", true, renderFrame), weight(1, 44));
        holder.addView(actions, full(46));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Composite Overlay Preview")
                .setView(holder)
                .setPositiveButton("Done", null)
                .create();
        dialog.setOnDismissListener(d -> {
            canvas.removeAllViews();
            for (Bitmap bitmap : previewBitmaps) {
                if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            }
            previewBitmaps.clear();
        });
        dialog.show();
        renderFrame.run();
    }

    private void renderTimeline() {
        if (trackBlocks == null || clipRows == null || imageTrackBlocks == null || imageRows == null || textTrackBlocks == null || textRows == null) return;
        trackBlocks.removeAllViews();
        clipRows.removeAllViews();

        long total = 0;
        for (int i = 0; i < clips.size(); i++) {
            final int position = i;
            VideoClip clip = clips.get(i);
            long length = clip.endMs > clip.startMs ? clip.endMs - clip.startMs : clip.durationMs;
            if (length > 0) total += length;

            TextView block = label((i + 1) + "\n" + shortTime(length), 12, WHITE, true);
            block.setGravity(Gravity.CENTER);
            block.setBackground(round(i % 2 == 0 ? CARD_LIGHT : Color.rgb(42, 67, 94), 10));
            LinearLayout.LayoutParams blockParams = new LinearLayout.LayoutParams(dp(112), dp(62));
            blockParams.setMargins(0, 0, dp(6), 0);
            trackBlocks.addView(block, blockParams);
            block.setOnClickListener(v -> previewClip(position));

            LinearLayout row = verticalCard();
            LinearLayout heading = horizontal();
            LinearLayout nameBox = new LinearLayout(this);
            nameBox.setOrientation(LinearLayout.VERTICAL);
            nameBox.addView(label("CLIP " + (i + 1), 10, TEAL, true));
            TextView name = label(clip.name, 13, WHITE, true);
            name.setMaxLines(1);
            name.setOnClickListener(v -> renameClip(position));
            nameBox.addView(name, full(24));
            String durationText = clip.durationMs > 0
                    ? shortTime(clip.startMs) + " → " + shortTime(clip.endMs) + "  •  " + shortTime(length)
                    : "Duration unavailable — full clip";
            nameBox.addView(label(durationText, 11, MUTED, false));
            heading.addView(nameBox, new LinearLayout.LayoutParams(0, -2, 1));
            heading.addView(action("Preview", false, () -> previewClip(position)), new LinearLayout.LayoutParams(dp(82), dp(40)));
            row.addView(heading, full(-2));

            android.widget.HorizontalScrollView actionsScroll = new android.widget.HorizontalScrollView(this);
            actionsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout controls = horizontal();
            Button[] actions = {
                    action("Trim", false, () -> trimClip(position)),
                    action("Split", false, () -> splitClip(position)),
                    action("Copy", false, () -> duplicateClip(position)),
                    action("Rotate", false, () -> rotateClip(position)),
                    action(clip.muteAudio ? "Unmute" : "Mute", false, () -> toggleClipAudio(position)),
                    action("↑", false, () -> moveClip(position, -1)),
                    action("↓", false, () -> moveClip(position, 1)),
                    action("Delete", false, () -> removeClip(position))
            };
            for (Button item : actions) {
                item.setSingleLine(true);
                item.setTextSize(11);
                item.setPadding(dp(4), 0, dp(4), 0);
                LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(dp(70), dp(40));
                itemParams.setMargins(0, 0, dp(4), 0);
                controls.addView(item, itemParams);
            }
            actionsScroll.addView(controls, new android.widget.HorizontalScrollView.LayoutParams(-2, dp(42)));
            row.addView(actionsScroll, full(44));
            LinearLayout.LayoutParams rowParams = full(-2);
            rowParams.bottomMargin = dp(8);
            clipRows.addView(row, rowParams);
        }

        timelineSummary.setText(clips.size() + " clips  •  " + imageLayers.size()
                + " image layers  •  " + textLayers.size() + " text layers  •  "
                + shortTime(total) + " total");
        if (clips.isEmpty()) {
            TextView empty = label("Your video track is empty. Add one or more video clips to begin.", 12, MUTED, false);
            empty.setPadding(dp(10), dp(8), dp(10), dp(8));
            clipRows.addView(empty, full(-2));
        }
        renderImageTrack();
        renderTextTrack();
    }

    private void renderImageTrack() {
        imageTrackBlocks.removeAllViews();
        imageRows.removeAllViews();
        for (int i = 0; i < imageLayers.size(); i++) {
            final int position = i;
            ImageLayer layer = imageLayers.get(i);
            TextView block = label(layer.name + "\n" + shortTime(layer.startMs)
                    + "–" + shortTime(layer.endMs), 11, WHITE, true);
            block.setGravity(Gravity.CENTER);
            block.setMaxLines(2);
            block.setBackground(round(i % 2 == 0 ? Color.rgb(75, 62, 112) : Color.rgb(93, 70, 122), 10));
            LinearLayout.LayoutParams blockParams = new LinearLayout.LayoutParams(dp(130), dp(62));
            blockParams.setMargins(0, 0, dp(6), 0);
            imageTrackBlocks.addView(block, blockParams);
            block.setOnClickListener(v -> previewImageLayer(position));

            LinearLayout row = verticalCard();
            LinearLayout heading = horizontal();
            LinearLayout nameBox = new LinearLayout(this);
            nameBox.setOrientation(LinearLayout.VERTICAL);
            nameBox.addView(label("IMAGE LAYER " + (i + 1), 10, TEAL, true));
            TextView name = label(layer.name, 13, WHITE, true);
            name.setMaxLines(1);
            nameBox.addView(name, full(24));
            nameBox.addView(label(shortTime(layer.startMs) + " → " + shortTime(layer.endMs)
                    + "  •  " + Math.round(layer.scale * 100) + "% size"
                    + "  •  " + Math.round(layer.opacity * 100) + "% opacity"
                    + "  •  " + layer.rotationDegrees + "°", 11, MUTED, false));
            heading.addView(nameBox, new LinearLayout.LayoutParams(0, -2, 1));
            heading.addView(action("Edit", false, () -> editImageLayer(position)),
                    new LinearLayout.LayoutParams(dp(72), dp(40)));
            row.addView(heading, full(-2));

            LinearLayout controls = horizontal();
            controls.addView(action("Preview", false, () -> previewImageLayer(position)), weight(1, 40));
            controls.addView(action("Position", false, () -> chooseImagePosition(position)), weight(1, 40));
            controls.addView(action("↑", false, () -> moveImageLayer(position, -1)), weight(1, 40));
            controls.addView(action("↓", false, () -> moveImageLayer(position, 1)), weight(1, 40));
            controls.addView(action("Delete", false, () -> removeImageLayer(position)), weight(1, 40));
            row.addView(controls, full(40));
            LinearLayout.LayoutParams rowParams = full(-2);
            rowParams.bottomMargin = dp(8);
            imageRows.addView(row, rowParams);
        }
        if (imageLayers.isEmpty()) {
            TextView empty = label("No image layers yet. Add PNG, JPG or WebP images to this track.", 12, MUTED, false);
            empty.setPadding(dp(10), dp(8), dp(10), dp(8));
            imageRows.addView(empty, full(-2));
        }
    }

    private void renderTextTrack() {
        textTrackBlocks.removeAllViews();
        textRows.removeAllViews();
        for (int i = 0; i < textLayers.size(); i++) {
            final int position = i;
            TextLayer layer = textLayers.get(i);
            String previewText = layer.text.length() > 14 ? layer.text.substring(0, 14) + "…" : layer.text;
            TextView block = label(previewText + "\n" + shortTime(layer.startMs)
                    + "–" + shortTime(layer.endMs), 11, WHITE, true);
            block.setMaxLines(2);
            block.setGravity(Gravity.CENTER);
            block.setBackground(round(i % 2 == 0 ? Color.rgb(40, 91, 105) : Color.rgb(43, 111, 119), 10));
            LinearLayout.LayoutParams blockParams = new LinearLayout.LayoutParams(dp(130), dp(62));
            blockParams.setMargins(0, 0, dp(6), 0);
            textTrackBlocks.addView(block, blockParams);
            block.setOnClickListener(v -> editTextLayer(position));

            LinearLayout row = verticalCard();
            LinearLayout heading = horizontal();
            TextView description = label(layer.text, 13, layer.color, true);
            description.setMaxLines(1);
            heading.addView(description, new LinearLayout.LayoutParams(0, -2, 1));
            heading.addView(action("Edit", false, () -> editTextLayer(position)),
                    new LinearLayout.LayoutParams(dp(72), dp(40)));
            row.addView(heading, full(-2));
            row.addView(label(shortTime(layer.startMs) + " → " + shortTime(layer.endMs)
                    + "  •  " + Math.round(layer.scale * 100) + "% size", 11, MUTED, false), full(22));

            LinearLayout controls = horizontal();
            controls.addView(action("Position", false, () -> chooseTextPosition(position)), weight(1, 40));
            controls.addView(action("Color", false, () -> chooseTextColor(position)), weight(1, 40));
            controls.addView(action("↑", false, () -> moveTextLayer(position, -1)), weight(1, 40));
            controls.addView(action("↓", false, () -> moveTextLayer(position, 1)), weight(1, 40));
            controls.addView(action("Delete", false, () -> removeTextLayer(position)), weight(1, 40));
            row.addView(controls, full(40));
            LinearLayout.LayoutParams rowParams = full(-2);
            rowParams.bottomMargin = dp(8);
            textRows.addView(row, rowParams);
        }
        if (textLayers.isEmpty()) {
            TextView empty = label("No caption layers yet. Add timed text independently from the global title.", 12, MUTED, false);
            empty.setPadding(dp(10), dp(8), dp(10), dp(8));
            textRows.addView(empty, full(-2));
        }
    }

    private void addTextLayer() {
        String value = textLayerInput.getText().toString().trim();
        if (value.isEmpty()) {
            toast("Type the text first.");
            return;
        }
        if (textLayers.size() >= MAX_TEXT_LAYERS) {
            toast("This project supports up to " + MAX_TEXT_LAYERS + " text layers.");
            return;
        }
        TextLayer layer = new TextLayer();
        layer.text = value;
        layer.startMs = 0;
        long duration = totalTimelineDurationMs();
        layer.endMs = duration > 0 ? duration : 30000;
        textLayers.add(layer);
        textLayerInput.setText("");
        renderTimeline();
        saveSession();
        setStatus("Timed text layer added.");
    }

    private void editTextLayer(int index) {
        if (index < 0 || index >= textLayers.size()) return;
        TextLayer layer = textLayers.get(index);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText text = new EditText(this);
        text.setText(layer.text);
        text.setTextColor(WHITE);
        text.setHintTextColor(MUTED);
        text.setMinLines(2);
        text.setMaxLines(4);
        text.setPadding(dp(12), dp(8), dp(12), dp(8));
        text.setBackground(round(CARD_LIGHT, 10));
        EditText start = numberField(String.format(Locale.US, "%.2f", layer.startMs / 1000.0));
        EditText end = numberField(String.format(Locale.US, "%.2f", layer.endMs / 1000.0));
        EditText scale = numberField(String.format(Locale.US, "%.2f", layer.scale));
        form.addView(label("Text / caption", 12, MUTED, true));
        form.addView(text, full(90));
        form.addView(label("Start time (seconds)", 12, MUTED, true));
        form.addView(start, full(46));
        form.addView(label("End time (seconds)", 12, MUTED, true));
        form.addView(end, full(46));
        form.addView(label("Text size scale (0.10–1.20)", 12, MUTED, true));
        form.addView(scale, full(46));
        new AlertDialog.Builder(this)
                .setTitle("Edit Text Layer")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    try {
                        String newText = text.getText().toString().trim();
                        double a = Double.parseDouble(start.getText().toString().trim());
                        double b = Double.parseDouble(end.getText().toString().trim());
                        double sc = Double.parseDouble(scale.getText().toString().trim());
                        if (newText.isEmpty() || a < 0 || b <= a || sc < 0.10 || sc > 1.20) {
                            throw new IllegalArgumentException();
                        }
                        layer.text = newText;
                        layer.startMs = (long) (a * 1000);
                        layer.endMs = (long) (b * 1000);
                        layer.scale = (float) sc;
                        renderTimeline();
                        saveSession();
                        setStatus("Text layer updated.");
                    } catch (Exception e) {
                        toast("Enter text, valid times and a scale between 0.10 and 1.20.");
                    }
                }).show();
    }

    private void chooseTextPosition(int index) {
        if (index < 0 || index >= textLayers.size()) return;
        final String[] names = {"Top left", "Top center", "Top right", "Center left",
                "Center", "Center right", "Bottom left", "Bottom center", "Bottom right"};
        final float[][] anchors = {
                {-0.78f, 0.78f}, {0f, 0.78f}, {0.78f, 0.78f},
                {-0.78f, 0f}, {0f, 0f}, {0.78f, 0f},
                {-0.78f, -0.78f}, {0f, -0.78f}, {0.78f, -0.78f}
        };
        new AlertDialog.Builder(this).setTitle("Text Position").setItems(names, (dialog, which) -> {
            TextLayer layer = textLayers.get(index);
            layer.anchorX = anchors[which][0];
            layer.anchorY = anchors[which][1];
            renderTimeline();
            saveSession();
        }).setNegativeButton("Cancel", null).show();
    }

    private void chooseTextColor(int index) {
        if (index < 0 || index >= textLayers.size()) return;
        final String[] names = {"White", "Yellow", "Cyan", "Red", "Green"};
        final int[] colors = {Color.WHITE, Color.YELLOW, Color.CYAN, Color.RED, Color.GREEN};
        new AlertDialog.Builder(this).setTitle("Text Color").setItems(names, (dialog, which) -> {
            textLayers.get(index).color = colors[which];
            renderTimeline();
            saveSession();
        }).setNegativeButton("Cancel", null).show();
    }

    private void moveTextLayer(int index, int direction) {
        int target = index + direction;
        if (index < 0 || target < 0 || target >= textLayers.size()) return;
        Collections.swap(textLayers, index, target);
        renderTimeline();
        saveSession();
    }

    private void removeTextLayer(int index) {
        if (index < 0 || index >= textLayers.size()) return;
        textLayers.remove(index);
        renderTimeline();
        saveSession();
    }

    private void editImageLayer(int index) {
        if (index < 0 || index >= imageLayers.size()) return;
        ImageLayer layer = imageLayers.get(index);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText start = numberField(String.format(Locale.US, "%.2f", layer.startMs / 1000.0));
        EditText end = numberField(String.format(Locale.US, "%.2f", layer.endMs / 1000.0));
        EditText scale = numberField(String.format(Locale.US, "%.2f", layer.scale));
        EditText opacity = numberField(String.format(Locale.US, "%.2f", layer.opacity));
        EditText rotation = numberField(String.valueOf(layer.rotationDegrees));
        form.addView(label("Start on timeline (seconds)", 12, MUTED, true));
        form.addView(start, full(48));
        form.addView(label("End on timeline (seconds)", 12, MUTED, true));
        form.addView(end, full(48));
        form.addView(label("Scale (0.10–1.50)", 12, MUTED, true));
        form.addView(scale, full(48));
        form.addView(label("Opacity (0.05–1.00)", 12, MUTED, true));
        form.addView(opacity, full(48));
        form.addView(label("Rotation (0–359 degrees)", 12, MUTED, true));
        form.addView(rotation, full(48));
        new AlertDialog.Builder(this)
                .setTitle("Edit Image Layer")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    try {
                        double a = Double.parseDouble(start.getText().toString().trim());
                        double b = Double.parseDouble(end.getText().toString().trim());
                        double sc = Double.parseDouble(scale.getText().toString().trim());
                        double op = Double.parseDouble(opacity.getText().toString().trim());
                        int rot = Integer.parseInt(rotation.getText().toString().trim());
                        if (a < 0 || b <= a || sc < 0.10 || sc > 1.50
                                || op < 0.05 || op > 1.0 || rot < 0 || rot > 359) {
                            throw new IllegalArgumentException();
                        }
                        layer.startMs = (long) (a * 1000);
                        layer.endMs = (long) (b * 1000);
                        layer.scale = (float) sc;
                        layer.opacity = (float) op;
                        layer.rotationDegrees = rot;
                        renderTimeline();
                        saveSession();
                        setStatus("Image layer timing and size updated.");
                    } catch (Exception e) {
                        toast("Check the time range, scale, opacity and rotation values.");
                    }
                }).show();
    }

    private void previewImageLayer(int index) {
        if (index < 0 || index >= imageLayers.size()) return;
        ImageLayer layer = imageLayers.get(index);
        try {
            Bitmap bitmap = decodeImageForExport(layer);
            FrameLayout canvas = new FrameLayout(this);
            canvas.setBackgroundColor(Color.BLACK);
            canvas.setClipChildren(true);
            canvas.setClipToPadding(true);

            ImageView image = new ImageView(this);
            image.setImageBitmap(bitmap);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setAdjustViewBounds(true);
            image.setAlpha(layer.opacity);
            image.setRotation(layer.rotationDegrees);
            float visualScale = Math.max(0.24f, Math.min(1.8f, layer.scale / 0.42f));
            image.setScaleX(visualScale);
            image.setScaleY(visualScale);

            FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(
                    dp(150), dp(100), Gravity.CENTER);
            canvas.addView(image, imageParams);
            canvas.post(() -> {
                image.setTranslationX(layer.anchorX * canvas.getWidth() * 0.34f);
                image.setTranslationY(-layer.anchorY * canvas.getHeight() * 0.34f);
            });

            LinearLayout holder = new LinearLayout(this);
            holder.setOrientation(LinearLayout.VERTICAL);
            holder.setPadding(dp(12), dp(8), dp(12), dp(8));
            holder.addView(canvas, full(190));
            holder.addView(label("Canvas preview • " + shortTime(layer.startMs) + "–"
                    + shortTime(layer.endMs) + "  •  Size: " + Math.round(layer.scale * 100)
                    + "%  •  Opacity: " + Math.round(layer.opacity * 100) + "%"
                    + "  •  Rotation: " + layer.rotationDegrees + "°", 12, MUTED, false), full(-2));
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(layer.name)
                    .setView(holder)
                    .setPositiveButton("Close", null)
                    .create();
            dialog.setOnDismissListener(d -> {
                image.setImageDrawable(null);
                if (!bitmap.isRecycled()) bitmap.recycle();
            });
            dialog.show();
        } catch (Exception e) {
            toast("Could not preview this image. Re-add it from the file picker.");
        }
    }

    private void chooseImagePosition(int index) {
        if (index < 0 || index >= imageLayers.size()) return;
        final String[] names = {"Top left", "Top center", "Top right", "Center left",
                "Center", "Center right", "Bottom left", "Bottom center", "Bottom right"};
        final float[][] anchors = {
                {-0.78f, 0.78f}, {0f, 0.78f}, {0.78f, 0.78f},
                {-0.78f, 0f}, {0f, 0f}, {0.78f, 0f},
                {-0.78f, -0.78f}, {0f, -0.78f}, {0.78f, -0.78f}
        };
        new AlertDialog.Builder(this)
                .setTitle("Overlay Position")
                .setItems(names, (dialog, which) -> {
                    ImageLayer layer = imageLayers.get(index);
                    layer.anchorX = anchors[which][0];
                    layer.anchorY = anchors[which][1];
                    renderTimeline();
                    saveSession();
                    setStatus("Image position changed to " + names[which] + ".");
                }).setNegativeButton("Cancel", null).show();
    }

    private void moveImageLayer(int index, int direction) {
        int target = index + direction;
        if (index < 0 || target < 0 || target >= imageLayers.size()) return;
        Collections.swap(imageLayers, index, target);
        renderTimeline();
        saveSession();
    }

    private void removeImageLayer(int index) {
        if (index < 0 || index >= imageLayers.size()) return;
        imageLayers.remove(index);
        renderTimeline();
        saveSession();
        setStatus("Image layer removed.");
    }

    private long totalTimelineDurationMs() {
        long total = 0;
        for (VideoClip clip : clips) {
            long length = clip.endMs > clip.startMs ? clip.endMs - clip.startMs : clip.durationMs;
            if (length > 0) total += length;
        }
        return total;
    }

    private void trimClip(int index) {
        if (index < 0 || index >= clips.size()) return;
        VideoClip clip = clips.get(index);
        if (clip.durationMs <= 0) {
            toast("The duration of this clip could not be read, so trim controls are unavailable.");
            return;
        }

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText start = numberField(String.format(Locale.US, "%.2f", clip.startMs / 1000.0));
        EditText end = numberField(String.format(Locale.US, "%.2f", clip.endMs / 1000.0));
        form.addView(label("Start time (seconds)", 12, MUTED, true));
        form.addView(start, full(50));
        form.addView(label("End time (seconds)", 12, MUTED, true));
        form.addView(end, full(50));

        new AlertDialog.Builder(this)
                .setTitle("Trim Clip " + (index + 1))
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    try {
                        double a = Double.parseDouble(start.getText().toString().trim());
                        double b = Double.parseDouble(end.getText().toString().trim());
                        long startMs = (long) (a * 1000);
                        long endMs = (long) (b * 1000);
                        if (a < 0 || endMs <= startMs || endMs > clip.durationMs) throw new IllegalArgumentException();
                        clip.startMs = startMs;
                        clip.endMs = endMs;
                        renderTimeline();
                        saveSession();
                        setStatus("Clip trim updated.");
                    } catch (Exception e) {
                        toast("Use a valid range within the clip duration.");
                    }
                }).show();
    }

    private void renameClip(int index) {
        if (index < 0 || index >= clips.size()) return;
        VideoClip clip = clips.get(index);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(clip.name);
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        input.setPadding(dp(12), 0, dp(12), 0);
        input.setBackground(round(CARD_LIGHT, 10));
        new AlertDialog.Builder(this).setTitle("Rename clip").setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty()) { toast("Enter a clip name."); return; }
                    clip.name = value;
                    renderTimeline();
                    saveSession();
                    setStatus("Clip renamed.");
                }).show();
    }

    private void duplicateClip(int index) {
        if (index < 0 || index >= clips.size()) return;
        VideoClip source = clips.get(index);
        VideoClip copy = new VideoClip();
        copy.uri = source.uri;
        copy.name = source.name + " (copy)";
        copy.durationMs = source.durationMs;
        copy.startMs = source.startMs;
        copy.endMs = source.endMs;
        copy.rotationDegrees = source.rotationDegrees;
        copy.muteAudio = source.muteAudio;
        clips.add(index + 1, copy);
        renderTimeline();
        saveSession();
        previewClip(index + 1);
        setStatus("Clip duplicated after the original.");
    }

    private void splitClip(int index) {
        if (index < 0 || index >= clips.size()) return;
        VideoClip original = clips.get(index);
        if (original.durationMs <= 0 || original.endMs - original.startMs < 2) {
            toast("This clip needs a readable duration before it can be split.");
            return;
        }

        EditText splitAt = numberField(String.format(Locale.US, "%.2f",
                (original.startMs + original.endMs) / 2000.0));
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        form.addView(label("Split point inside the source clip (seconds)", 12, MUTED, true));
        form.addView(splitAt, full(50));

        new AlertDialog.Builder(this)
                .setTitle("Split Clip " + (index + 1))
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Split", (dialog, which) -> {
                    try {
                        double seconds = Double.parseDouble(splitAt.getText().toString().trim());
                        long pointMs = (long) (seconds * 1000);
                        if (pointMs <= original.startMs || pointMs >= original.endMs) {
                            throw new IllegalArgumentException();
                        }
                        VideoClip second = new VideoClip();
                        second.uri = original.uri;
                        second.name = original.name + " (part 2)";
                        second.durationMs = original.durationMs;
                        second.startMs = pointMs;
                        second.endMs = original.endMs;
                        second.rotationDegrees = original.rotationDegrees;
                        second.muteAudio = original.muteAudio;

                        original.endMs = pointMs;
                        clips.add(index + 1, second);
                        renderTimeline();
                        saveSession();
                        previewClip(index);
                        setStatus("Clip split into two editable segments.");
                        toast("Clip split successfully.");
                    } catch (Exception e) {
                        toast("Choose a split point strictly between the clip's trim start and end.");
                    }
                }).show();
    }

    private EditText numberField(String value) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setText(value);
        edit.setTextColor(WHITE);
        edit.setHintTextColor(MUTED);
        edit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        edit.setPadding(dp(12), 0, dp(12), 0);
        edit.setBackground(round(CARD_LIGHT, 10));
        return edit;
    }

    private void moveClip(int index, int direction) {
        int target = index + direction;
        if (index < 0 || target < 0 || target >= clips.size()) return;
        Collections.swap(clips, index, target);
        renderTimeline();
        saveSession();
    }

    private void toggleClipAudio(int index) {
        if (index < 0 || index >= clips.size()) return;
        clips.get(index).muteAudio = !clips.get(index).muteAudio;
        renderTimeline();
        saveSession();
        setStatus(clips.get(index).muteAudio
                ? "Original audio muted for clip " + (index + 1) + "."
                : "Original audio restored for clip " + (index + 1) + ".");
    }

    private void rotateClip(int index) {
        if (index < 0 || index >= clips.size()) return;
        VideoClip clip = clips.get(index);
        clip.rotationDegrees = (clip.rotationDegrees + 90) % 360;
        renderTimeline();
        saveSession();
        setStatus("Clip " + (index + 1) + " rotation: " + clip.rotationDegrees + "°.");
    }

    private void removeClip(int index) {
        if (index < 0 || index >= clips.size()) return;
        clips.remove(index);
        renderTimeline();
        if (clips.isEmpty()) preview.setVideoURI(null);
        else previewClip(Math.min(index, clips.size() - 1));
        saveSession();
    }

    private void removeAudio() {
        backgroundAudioUri = null;
        backgroundAudioName = "";
        audioLabel.setText("No background music added.");
        saveSession();
    }

    private Bitmap decodeImageForExport(ImageLayer layer) throws Exception {
        Uri uri = Uri.parse(layer.uri);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new Exception("Cannot open image: " + layer.name);
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new Exception("Unsupported image: " + layer.name);
        }
        int sample = 1;
        while ((bounds.outWidth / sample > MAX_OVERLAY_BITMAP_SIDE
                || bounds.outHeight / sample > MAX_OVERLAY_BITMAP_SIDE) && sample < 128) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inScaled = false;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new Exception("Cannot reopen image: " + layer.name);
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null) throw new Exception("Could not decode image: " + layer.name);
            return bitmap;
        }
    }

    private void clearActiveExportBitmaps() {
        for (Bitmap bitmap : activeExportBitmaps) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
        activeExportBitmaps.clear();
    }

    private void exportTimeline() {
        if (exporting) {
            toast("An export is already running.");
            return;
        }
        if (clips.isEmpty()) {
            toast("Add at least one video clip first.");
            return;
        }
        try {
            clearActiveExportBitmaps();
            ArrayList<PreparedOverlay> preparedOverlays = new ArrayList<>();
            for (ImageLayer layer : imageLayers) {
                Bitmap bitmap = decodeImageForExport(layer);
                Bitmap transparent = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
                transparent.eraseColor(Color.TRANSPARENT);
                activeExportBitmaps.add(bitmap);
                activeExportBitmaps.add(transparent);
                preparedOverlays.add(new PreparedOverlay(layer, bitmap, transparent));
            }

            ArrayList<EditedMediaItem> videoItems = new ArrayList<>();
            long clipTimelineStartMs = 0;
            for (VideoClip clip : clips) {
                MediaItem.Builder mediaBuilder = new MediaItem.Builder().setUri(Uri.parse(clip.uri));
                if (clip.durationMs > 0 && clip.endMs > clip.startMs) {
                    mediaBuilder.setClippingConfiguration(
                            new MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(clip.startMs)
                                    .setEndPositionMs(clip.endMs)
                                    .build());
                }
                EditedMediaItem.Builder editedBuilder = new EditedMediaItem.Builder(mediaBuilder.build())
                        .setRemoveAudio(clip.muteAudio);
                ArrayList<Effect> clipEffects = new ArrayList<>();
                if (clip.rotationDegrees != 0) {
                    clipEffects.add(new ScaleAndRotateTransformation.Builder()
                            .setRotationDegrees((float) clip.rotationDegrees)
                            .build());
                }

                long clipLengthMs = clip.endMs > clip.startMs
                        ? clip.endMs - clip.startMs : clip.durationMs;
                if ((!preparedOverlays.isEmpty() || !textLayers.isEmpty()) && clipLengthMs <= 0) {
                    throw new Exception("Image overlays need a readable duration for every video clip.");
                }
                if (clipLengthMs > 0) {
                    long clipTimelineEndMs = clipTimelineStartMs + clipLengthMs;
                    ArrayList<TextureOverlay> frameOverlays = new ArrayList<>();
                    for (int overlayIndex = preparedOverlays.size() - 1; overlayIndex >= 0; overlayIndex--) {
                        PreparedOverlay prepared = preparedOverlays.get(overlayIndex);
                        ImageLayer layer = prepared.layer;
                        long visibleStartMs = Math.max(layer.startMs, clipTimelineStartMs);
                        long visibleEndMs = Math.min(layer.endMs, clipTimelineEndMs);
                        if (visibleEndMs <= visibleStartMs) continue;
                        StaticOverlaySettings imageSettings = new StaticOverlaySettings.Builder()
                                .setBackgroundFrameAnchor(layer.anchorX, layer.anchorY)
                                .setScale(layer.scale, layer.scale)
                                .setAlphaScale(layer.opacity)
                                .setRotationDegrees(layer.rotationDegrees)
                                .build();
                        frameOverlays.add(new TimedBitmapOverlay(
                                prepared.bitmap, prepared.transparent,
                                (visibleStartMs - clipTimelineStartMs) * 1000,
                                (visibleEndMs - clipTimelineStartMs) * 1000,
                                imageSettings));
                    }

                    for (int textIndex = textLayers.size() - 1; textIndex >= 0; textIndex--) {
                        TextLayer layer = textLayers.get(textIndex);
                        long visibleStartMs = Math.max(layer.startMs, clipTimelineStartMs);
                        long visibleEndMs = Math.min(layer.endMs, clipTimelineEndMs);
                        if (visibleEndMs <= visibleStartMs) continue;
                        StaticOverlaySettings textSettings = new StaticOverlaySettings.Builder()
                                .setBackgroundFrameAnchor(layer.anchorX, layer.anchorY)
                                .setScale(layer.scale, layer.scale)
                                .build();
                        frameOverlays.add(new TimedTextOverlay(layer,
                                (visibleStartMs - clipTimelineStartMs) * 1000,
                                (visibleEndMs - clipTimelineStartMs) * 1000,
                                textSettings));
                    }

                    String title = overlayText == null ? "" : overlayText.getText().toString().trim();
                    if (!title.isEmpty()) {
                        SpannableString overlay = new SpannableString(title);
                        overlay.setSpan(new ForegroundColorSpan(Color.WHITE), 0, overlay.length(),
                                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                        StaticOverlaySettings titleSettings = new StaticOverlaySettings.Builder()
                                .setOverlayFrameAnchor(0f, -0.82f)
                                .setBackgroundFrameAnchor(0f, -0.82f)
                                .build();
                        frameOverlays.add(TextOverlay.createStaticTextOverlay(overlay, titleSettings));
                    }
                    if (!frameOverlays.isEmpty()) {
                        clipEffects.add(new OverlayEffect(frameOverlays));
                    }
                    clipTimelineStartMs = clipTimelineEndMs;
                }

                if (!clipEffects.isEmpty()) {
                    editedBuilder.setEffects(new Effects(Collections.emptyList(), clipEffects));
                }
                videoItems.add(editedBuilder.build());
            }

            EditedMediaItemSequence videoSequence =
                    EditedMediaItemSequence.withAudioAndVideoFrom(videoItems);
            Composition composition;
            if (backgroundAudioUri != null) {
                EditedMediaItem music = new EditedMediaItem.Builder(
                        MediaItem.fromUri(backgroundAudioUri)).build();
                EditedMediaItemSequence musicSequence =
                        EditedMediaItemSequence.withAudioFrom(Collections.singletonList(music))
                                .buildUpon()
                                .setIsLooping(true)
                                .build();
                composition = new Composition.Builder(videoSequence, musicSequence).build();
            } else {
                composition = new Composition.Builder(videoSequence).build();
            }

            File folder = new File(new File(getFilesDir(), "studio-projects"), "video-edits");
            if (!folder.exists() && !folder.mkdirs()) throw new Exception("Cannot create export folder.");
            String safeName = safeFileName(projectName.getText().toString());
            exportedVideo = new File(folder, safeName + "-" + System.currentTimeMillis() + ".mp4");
            exporting = true;
            exportCancelRequested = false;
            setStatus("Exporting timeline to MP4… keep the app open.");
            cancelExportButton = action("Cancel Export", false, this::cancelExport);
            content.addView(cancelExportButton, full(48));
            transformer = new Transformer.Builder(this)
                    .addListener(new Transformer.Listener() {
                        @Override
                        public void onCompleted(Composition exportedComposition, ExportResult result) {
                            exporting = false;
                            transformer = null;
                            removeCancelExportButton();
                            clearActiveExportBitmaps();
                            setStatus("Export complete. Save the MP4 to your phone below.");
                            content.addView(action("Save MP4 to Phone", true, VideoStudioActivity.this::chooseExportDestination),
                                    full(52));
                            toast("Video export completed.");
                        }

                        @Override
                        public void onError(Composition failedComposition, ExportResult result, ExportException exception) {
                            exporting = false;
                            transformer = null;
                            removeCancelExportButton();
                            clearActiveExportBitmaps();
                            if (exportCancelRequested) {
                                setStatus("Export cancelled. Your project is still saved.");
                                if (exportedVideo != null && exportedVideo.exists()) exportedVideo.delete();
                                toast("Export cancelled.");
                            } else {
                                setStatus("Export failed: " + exception.getErrorCodeName());
                                if (exportedVideo != null && exportedVideo.exists()) exportedVideo.delete();
                                toast("Export failed. Try compatible source videos or shorter clips.");
                            }
                        }
                    })
                    .build();
            transformer.start(composition, exportedVideo.getAbsolutePath());
        } catch (Exception e) {
            exporting = false;
            transformer = null;
            removeCancelExportButton();
            clearActiveExportBitmaps();
            setStatus("Could not start export: " + e.getMessage());
            toast("Could not create the MP4 export.");
        }
    }

    private void cancelExport() {
        if (!exporting || transformer == null) {
            toast("There is no active export to cancel.");
            return;
        }
        exportCancelRequested = true;
        cancelExportButton.setEnabled(false);
        cancelExportButton.setText("Cancelling…");
        setStatus("Cancelling export safely…");
        try {
            transformer.cancel();
        } catch (Exception e) {
            exportCancelRequested = false;
            if (cancelExportButton != null) {
                cancelExportButton.setEnabled(true);
                cancelExportButton.setText("Cancel Export");
            }
            toast("Could not cancel the export.");
        }
    }

    private void removeCancelExportButton() {
        if (cancelExportButton != null) {
            if (cancelExportButton.getParent() instanceof ViewGroup) {
                ((ViewGroup) cancelExportButton.getParent()).removeView(cancelExportButton);
            }
            cancelExportButton = null;
        }
    }

    private void chooseExportDestination() {
        if (exportedVideo == null || !exportedVideo.exists()) {
            toast("There is no exported video to save.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4");
        intent.putExtra(Intent.EXTRA_TITLE, safeFileName(projectName.getText().toString()) + ".mp4");
        ExportAdGate.showThen(this, () -> startActivityForResult(intent, SAVE_VIDEO));
    }

    private void copyExportTo(Uri destination) {
        new Thread(() -> {
            try (InputStream input = new FileInputStream(exportedVideo);
                 OutputStream output = getContentResolver().openOutputStream(destination)) {
                if (output == null) throw new Exception("Destination unavailable.");
                byte[] buffer = new byte[32 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                runOnUiThread(() -> toast("MP4 saved to the selected folder."));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Could not save the MP4."));
            }
        }).start();
    }

    private void saveNamedProject() {
        try {
            JSONObject data = projectJson();
            File folder = projectsFolder();
            if (!folder.exists() && !folder.mkdirs()) throw new Exception("Cannot create project folder.");
            String filename = safeFileName(projectName.getText().toString()) + ".json";
            writeJson(new File(folder, filename), data);
            writeJson(new File(folder, "current-session.json"), data);
            toast("Project saved.");
        } catch (Exception e) {
            toast("Could not save the project.");
        }
    }

    private void saveSession() {
        try {
            File folder = projectsFolder();
            if (!folder.exists() && !folder.mkdirs()) return;
            writeJson(new File(folder, "current-session.json"), projectJson());
        } catch (Exception ignored) {}
    }

    private JSONObject projectJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("name", projectName == null ? "Untitled Project" : projectName.getText().toString());
        root.put("audioUri", backgroundAudioUri == null ? JSONObject.NULL : backgroundAudioUri.toString());
        root.put("audioName", backgroundAudioName);
        root.put("overlayText", overlayText == null ? "" : overlayText.getText().toString());
        JSONArray items = new JSONArray();
        for (VideoClip clip : clips) items.put(clip.toJson());
        root.put("clips", items);
        JSONArray overlays = new JSONArray();
        for (ImageLayer layer : imageLayers) overlays.put(layer.toJson());
        root.put("imageLayers", overlays);
        JSONArray captions = new JSONArray();
        for (TextLayer layer : textLayers) captions.put(layer.toJson());
        root.put("textLayers", captions);
        root.put("updated", System.currentTimeMillis());
        return root;
    }

    private void writeJson(File file, JSONObject json) throws Exception {
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(json.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }

    private void restoreLastSession() {
        File session = new File(projectsFolder(), "current-session.json");
        if (!session.exists()) return;
        try (FileInputStream input = new FileInputStream(session)) {
            byte[] bytes = new byte[(int) session.length()];
            int offset = 0;
            while (offset < bytes.length) {
                int count = input.read(bytes, offset, bytes.length - offset);
                if (count < 0) break;
                offset += count;
            }
            loadProjectJson(new JSONObject(new String(bytes, 0, offset, StandardCharsets.UTF_8)));
        } catch (Exception ignored) {}
    }

    private void showSavedProjects() {
        File[] files = projectsFolder().listFiles((dir, name) ->
                name.toLowerCase(Locale.ROOT).endsWith(".json") && !name.equals("current-session.json"));
        if (files == null || files.length == 0) {
            toast("No saved projects yet.");
            return;
        }
        String[] names = new String[files.length];
        for (int i = 0; i < files.length; i++) names[i] = files[i].getName().replace(".json", "");
        new AlertDialog.Builder(this)
                .setTitle("Open Project")
                .setItems(names, (dialog, which) -> loadProjectFile(files[which]))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadProjectFile(File file) {
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int offset = 0;
            while (offset < bytes.length) {
                int count = input.read(bytes, offset, bytes.length - offset);
                if (count < 0) break;
                offset += count;
            }
            loadProjectJson(new JSONObject(new String(bytes, 0, offset, StandardCharsets.UTF_8)));
            saveSession();
            toast("Project opened.");
        } catch (Exception e) {
            toast("Could not open this project.");
        }
    }

    private void loadProjectJson(JSONObject root) throws Exception {
        clips.clear();
        projectName.setText(root.optString("name", "Untitled Project"));
        String audio = root.optString("audioUri", "");
        backgroundAudioUri = audio.isEmpty() || "null".equals(audio) ? null : Uri.parse(audio);
        backgroundAudioName = root.optString("audioName", "");
        overlayText.setText(root.optString("overlayText", ""));
        JSONArray items = root.optJSONArray("clips");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                VideoClip clip = new VideoClip();
                clip.uri = item.getString("uri");
                clip.name = item.optString("name", "Video clip");
                clip.durationMs = item.optLong("duration", 0);
                clip.startMs = item.optLong("start", 0);
                clip.endMs = item.optLong("end", clip.durationMs);
                clip.rotationDegrees = item.optInt("rotation", 0);
                clip.muteAudio = item.optBoolean("muteAudio", false);
                clips.add(clip);
            }
        }
        imageLayers.clear();
        JSONArray savedLayers = root.optJSONArray("imageLayers");
        if (savedLayers != null) {
            for (int i = 0; i < savedLayers.length() && imageLayers.size() < MAX_IMAGE_LAYERS; i++) {
                JSONObject item = savedLayers.getJSONObject(i);
                ImageLayer layer = new ImageLayer();
                layer.uri = item.getString("uri");
                layer.name = item.optString("name", "Image overlay");
                layer.startMs = Math.max(0, item.optLong("start", 0));
                layer.endMs = Math.max(layer.startMs + 1, item.optLong("end", 30000));
                layer.scale = (float) Math.max(0.10, Math.min(1.50, item.optDouble("scale", 0.42)));
                layer.opacity = (float) Math.max(0.05, Math.min(1.0, item.optDouble("opacity", 1.0)));
                layer.rotationDegrees = ((item.optInt("rotation", 0) % 360) + 360) % 360;
                layer.anchorX = Math.max(-1f, Math.min(1f, (float) item.optDouble("anchorX", 0f)));
                layer.anchorY = Math.max(-1f, Math.min(1f, (float) item.optDouble("anchorY", -0.72f)));
                imageLayers.add(layer);
            }
        }
        textLayers.clear();
        JSONArray savedTextLayers = root.optJSONArray("textLayers");
        if (savedTextLayers != null) {
            for (int i = 0; i < savedTextLayers.length() && textLayers.size() < MAX_TEXT_LAYERS; i++) {
                JSONObject item = savedTextLayers.getJSONObject(i);
                String value = item.optString("text", "").trim();
                if (value.isEmpty()) continue;
                TextLayer layer = new TextLayer();
                layer.text = value;
                layer.startMs = Math.max(0, item.optLong("start", 0));
                layer.endMs = Math.max(layer.startMs + 1, item.optLong("end", 30000));
                layer.scale = (float) Math.max(0.10, Math.min(1.20, item.optDouble("scale", 0.34)));
                layer.color = item.optInt("color", Color.WHITE);
                layer.anchorX = Math.max(-1f, Math.min(1f, (float) item.optDouble("anchorX", 0f)));
                layer.anchorY = Math.max(-1f, Math.min(1f, (float) item.optDouble("anchorY", -0.72f)));
                textLayers.add(layer);
            }
        }
        audioLabel.setText(backgroundAudioUri == null
                ? "No background music added." : "Background music: " + backgroundAudioName);
        renderTimeline();
        if (!clips.isEmpty()) previewClip(0);
    }

    private void newProject() {
        if (exporting) {
            toast("Wait until the current export finishes.");
            return;
        }
        clips.clear();
        imageLayers.clear();
        textLayers.clear();
        if (textLayerInput != null) textLayerInput.setText("");
        backgroundAudioUri = null;
        backgroundAudioName = "";
        projectName.setText("Untitled Project");
        if (overlayText != null) overlayText.setText("");
        audioLabel.setText("No background music added.");
        if (preview != null) preview.setVideoURI(null);
        exportedVideo = null;
        renderTimeline();
        setStatus("New project. Add video clips to begin.");
        saveSession();
    }

    private File projectsFolder() {
        return new File(new File(getFilesDir(), "studio-projects"), "video-projects");
    }

    private String safeFileName(String input) {
        String value = input == null ? "Video-Project" : input.trim();
        value = value.replaceAll("[^a-zA-Z0-9_-]+", "-");
        value = value.replaceAll("-+", "-");
        if (value.isEmpty()) value = "Video-Project";
        return value.length() > 48 ? value.substring(0, 48) : value;
    }

    private String shortTime(long millis) {
        if (millis <= 0) return "00:00";
        long seconds = millis / 1000;
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private void setStatus(String value) {
        if (exportStatus != null) exportStatus.setText(value);
    }

    private void section(String value) {
        TextView view = label(value, 11, BLUE, true);
        view.setLetterSpacing(0.12f);
        content.addView(view, full(28));
    }

    private void gap(int height) {
        View view = new View(this);
        content.addView(view, full(height));
    }

    private LinearLayout horizontal() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout verticalCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(round(CARD, 14));
        return card;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private Button action(String title, boolean primary, Runnable callback) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTextColor(WHITE);
        button.setPadding(dp(6), 0, dp(6), 0);
        button.setBackground(round(primary ? Color.rgb(29, 106, 169) : CARD_LIGHT, 11));
        button.setOnClickListener(v -> callback.run());
        return button;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), Color.argb(35, 180, 210, 245));
        return drawable;
    }

    private LinearLayout.LayoutParams full(int height) {
        return new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
    }

    private LinearLayout.LayoutParams weight(int weight, int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(height), weight);
        params.setMargins(dp(2), 0, dp(2), 0);
        return params;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveSession();
    }

    private void toast(String value) {
        Toast.makeText(this, value, Toast.LENGTH_SHORT).show();
    }
}
