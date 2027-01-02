package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.media.MediaMetadataRetriever;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.MediaController;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

@UnstableApi
public class ToolsActivity extends Activity {
    private static final int BG = Color.rgb(10, 16, 29);
    private static final int PANEL = Color.rgb(22, 32, 51);
    private static final int PANEL2 = Color.rgb(29, 43, 66);
    private static final int ACCENT = Color.rgb(83, 184, 255);
    private static final int MINT = Color.rgb(64, 211, 180);
    private static final int WHITE = Color.rgb(242, 247, 255);
    private static final int MUTED = Color.rgb(164, 180, 201);

    private LinearLayout page;
    private LinearLayout body;
    private String currentTool = "home";
    private final String prefsName = "kaboas_nova_tools";
    private Bitmap editedBitmap;
    private Bitmap photoPreviewBitmap;
    private static class PhotoLayer {
        String fileName;
        String name;
        float opacity = 0.75f;
        float scale = 0.70f;
        float offsetX = 0f;
        float offsetY = 0f;
        float rotation = 0f;
    }
    private final java.util.ArrayList<PhotoLayer> photoLayers = new java.util.ArrayList<>();
    private int selectedPhotoToolCategory = 0;
    private final java.util.ArrayDeque<Bitmap> photoUndo = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<Bitmap> photoRedo = new java.util.ArrayDeque<>();
    private Uri imageUri;
    private Uri videoUri;
    private File videoOutput;
    private Transformer transformer;
    private boolean exporting = false;
    private EditText calculatorDisplay;
    private String expression = "";
    private TextView weatherResult;
    private EditText weatherCity;
    private EditText videoStart;
    private EditText videoEnd;
    private TextView videoStatus;
    private File pendingStudioExport;
    private VideoView videoPreview;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LanguageManager.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        loadPhotoLayers();
        showHome();
    }

    private int dp(float n) {
        return (int) (n * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h));
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(LanguageManager.t(this, value));
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private Button button(String value, boolean primary) {
        Button b = new Button(this);
        b.setText(LanguageManager.t(this, value));
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setTextColor(WHITE);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setMinHeight(dp(48));
        b.setBackground(shape(primary ? Color.rgb(26, 111, 153) : PANEL2, 16));
        return b;
    }

    private EditText field(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(LanguageManager.t(this, hint));
        e.setHintTextColor(MUTED);
        e.setTextColor(WHITE);
        e.setTextSize(16);
        e.setSingleLine(!multiline);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setBackground(shape(PANEL2, 14));
        if (multiline) {
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setMinLines(7);
        }
        return e;
    }

    private void gap(int height) {
        View v = new View(this);
        body.addView(v, lp(1, height));
    }

    private void addLabel(String value) {
        TextView t = text(value, 14, MUTED, false);
        body.addView(t, lp(-1, -2));
        gap(6);
    }

    private void addButton(String value, boolean primary, Runnable action) {
        Button b = button(value, primary);
        boolean longLabel = value.length() > 30;
        b.setTextSize(longLabel ? 12 : 14);
        b.setMaxLines(2);
        body.addView(b, lp(-1, longLabel ? 66 : 54));
        b.setOnClickListener(v -> action.run());
        gap(10);
    }

    private void startPage(String title) {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(10), dp(18), dp(12));
        page.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        Button back = button("‹", false);
        back.setTextSize(25);
        header.addView(back, lp(52, 48));
        back.setOnClickListener(v -> showHome());

        TextView heading = text(title, 20, WHITE, true);
        heading.setPadding(dp(12), 0, 0, 0);
        header.addView(heading, new LinearLayout.LayoutParams(0, dp(48), 1));
        page.addView(header, lp(-1, 54));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(12), 0, dp(24));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    private void addToolRow(String title1, String desc1, Runnable action1,
                            String title2, String desc2, Runnable action2) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(row, lp(-1, 122));

        Button one = toolCard(title1, desc1);
        Button two = toolCard(title2, desc2);
        row.addView(one, new LinearLayout.LayoutParams(0, -1, 1));
        View spacer = new View(this);
        row.addView(spacer, lp(10, 1));
        row.addView(two, new LinearLayout.LayoutParams(0, -1, 1));
        one.setOnClickListener(v -> action1.run());
        two.setOnClickListener(v -> action2.run());
        gap(10);
    }

    private Button toolCard(String title, String desc) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setText(LanguageManager.t(this, title) + "\n" + LanguageManager.t(this, desc));
        b.setTextSize(14);
        b.setTextColor(WHITE);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setPadding(dp(6), dp(8), dp(6), dp(8));
        b.setBackground(shape(PANEL, 18));
        return b;
    }

    private void showHome() {
        currentTool = "home";
        startPage("Workspace");
        TextView intro = text("Create. Edit. Organize.", 24, WHITE, true);
        body.addView(intro, lp(-1, 48));
        TextView sub = text("A private workspace for your media, documents and everyday tools.", 13, MUTED, false);
        body.addView(sub, lp(-1, 42));
        gap(12);

        addLabel("CREATIVE STUDIOS");
        addToolRow("Photo Studio", "Edit images", () -> startActivity(new Intent(this, PhotoStudioActivity.class)),
                "Video Studio", "Multi-clip editing & export", () -> startActivity(new Intent(this, VideoStudioActivity.class)));

        addLabel("BOOKS & DOCUMENTS");
        addToolRow("PDF Reader", "Built-in offline reader", () -> openDocument("pdf"),
                "Word Reader", "Built-in DOCX editor", () -> openDocument("word"));
        addToolRow("PowerPoint", "Open PPTX presentation", () -> openOfficePicker("pptx"),
                "Excel", "Open XLSX spreadsheet", () -> openOfficePicker("xlsx"));
        addButton("PDF ORGANIZER  •  MERGE / EXTRACT PAGES", false,
                () -> startActivity(new Intent(this, PdfToolsActivity.class)));

        addLabel("PRODUCTIVITY");
        addToolRow("Calculator", "Expression & percentage", () -> showCalculator(),
                "Notes", "Multi-note auto-save", () -> showNotes());
        addToolRow("Calendar", "Local events", () -> showCalendar(),
                "Weather", "Live city forecast", () -> showWeather());
        addToolRow("Audio Recorder", "Record & replay privately", () -> {
            startActivity(new Intent(this, AudioRecorderActivity.class));
        }, "Studio Library", "Browse saved projects", () -> showStudioLibrary());
        addToolRow("Flashlight & SOS", "Torch, emergency and strobe modes", () -> openMainPage(0),
                "Screen & Voice", "Screen and voice capture", () -> openMainPage(1));
        addToolRow("Compass & Qibla", "Direction to the Kaaba", () -> openMainPage(3),
                "Voice Effects", "Change recorded voice", () -> openMainPage(2));

        addLabel("APP SETTINGS");
        addButton("Language  •  English / العربية", false, () -> showSettings());
        TextView foot = text("Your notes and events stay on this device. Weather requires internet.", 12, MUTED, false);
        foot.setPadding(0, dp(8), 0, 0);
        body.addView(foot, lp(-1, 46));
    }

    private void showStudioLibrary() {
        currentTool = "studio-library";
        startPage("Studio Library");
        addLabel("Saved edits stay inside Kaboas Nova until you export them.");
        java.util.ArrayList<File> files = new java.util.ArrayList<>();
        collectStudioFiles(new File(getFilesDir(), "studio-projects"), files);
        collectStudioFiles(new File(getFilesDir(), "audio-recordings"), files);
        collectStudioFiles(getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC), files);
        collectStudioFiles(getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES), files);
        java.util.Collections.sort(files, (a,b) -> Long.compare(b.lastModified(), a.lastModified()));
        if (files.isEmpty()) {
            addLabel("No saved projects yet. Edit a photo, export a video or record audio first.");
            return;
        }
        for (File file : files) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12),dp(10),dp(12),dp(10));
            row.setBackground(shape(PANEL,16));
            TextView name = text(file.getName(),15,WHITE,true);
            row.addView(name,lp(-1,30));
            String meta = android.text.format.Formatter.formatFileSize(this,file.length())
                    + "  •  " + new SimpleDateFormat("dd MMM yyyy, HH:mm",Locale.getDefault()).format(new Date(file.lastModified()));
            row.addView(text(meta,11,MUTED,false),lp(-1,24));
            Button export = button("Export to phone",true);
            row.addView(export,lp(-1,46));
            export.setOnClickListener(v -> exportStudioFile(file));
            body.addView(row,lp(-1,-2));
            gap(8);
        }
    }

    private void collectStudioFiles(File directory, java.util.ArrayList<File> output) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                collectStudioFiles(child, output);
            } else if (child.isFile() && child.length() > 0 && isUserMediaFile(child)) {
                output.add(child);
            }
        }
    }

    private boolean isUserMediaFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                || name.endsWith(".webp") || name.endsWith(".mp4") || name.endsWith(".m4a")
                || name.endsWith(".mp3") || name.endsWith(".wav") || name.endsWith(".pdf")
                || name.endsWith(".docx") || name.endsWith(".txt");
    }

    private String studioMimeType(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".mp4")) return "video/mp4";
        if (name.endsWith(".m4a")) return "audio/mp4";
        if (name.endsWith(".mp3")) return "audio/mpeg";
        if (name.endsWith(".wav")) return "audio/wav";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (name.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    private void exportStudioFile(File file) {
        if (file == null || !file.exists()) { toast("Project file is no longer available."); return; }
        pendingStudioExport = file;
        String mime = studioMimeType(file);
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime);
        intent.putExtra(Intent.EXTRA_TITLE,file.getName());
        ExportAdGate.showThen(this, () -> startActivityForResult(intent,1701));
    }

    private void copyStudioExport(Uri destination) {
        File source=pendingStudioExport;
        pendingStudioExport=null;
        if(source==null || !source.exists()) { toast("Project file is unavailable."); return; }
        new Thread(() -> {
            try (InputStream in=new FileInputStream(source);
                 OutputStream out=getContentResolver().openOutputStream(destination)) {
                if(out==null) throw new Exception("Cannot open destination");
                byte[] buffer=new byte[16384]; int count;
                while((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                runOnUiThread(() -> toast("Project exported to the selected folder."));
            } catch(Exception e) {
                runOnUiThread(() -> toast("Project export failed."));
            }
        }).start();
    }

    private void openOfficePicker(String kind) {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("pptx".equals(kind)
                ? "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, "pptx".equals(kind) ? 1403 : 1404);
    }

    private void openOfficeFile(Uri uri, String mimeType) {
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Exception ignored) {}
        Intent view = new Intent(Intent.ACTION_VIEW);
        view.setDataAndType(uri, mimeType);
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(view, "Open with an Office app")); }
        catch (Exception e) { toast("Install an app that can open this Office file type."); }
    }

    private void openMainPage(int page) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("open_page", page);
        startActivity(intent);
    }

    // ---------------- App settings ----------------

    private void showSettings() {
        currentTool = "settings";
        startPage("Settings");
        addLabel("Application language");
        addLabel("English is the default language. Choose Arabic to switch the app language.");
        addButton("English", "en".equals(LanguageManager.getLanguage(this)), () -> changeLanguage("en"));
        addButton("العربية", "ar".equals(LanguageManager.getLanguage(this)), () -> changeLanguage("ar"));
        addLabel("The language choice is saved on this device.");
    }

    private void changeLanguage(String language) {
        LanguageManager.setLanguage(this, language);
        recreate();
    }

    // ---------------- Calculator ----------------

    private void showCalculator() {
        currentTool = "calculator";
        expression = "";
        startPage("Calculator");
        calculatorDisplay = field("0", false);
        calculatorDisplay.setTextSize(26);
        calculatorDisplay.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        calculatorDisplay.setFocusable(false);
        body.addView(calculatorDisplay, lp(-1, 74));
        gap(14);

        String[][] keys = {
                {"7", "8", "9", "÷"},
                {"4", "5", "6", "×"},
                {"1", "2", "3", "−"},
                {"0", ".", "(", "+"},
                {"%", ")", "⌫", "C"},
                {"="}
        };
        for (String[] line : keys) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            body.addView(row, lp(-1, 58));
            for (String key : line) {
                Button b = button(key, key.equals("="));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1);
                p.setMargins(dp(3), dp(3), dp(3), dp(3));
                row.addView(b, p);
                b.setOnClickListener(v -> calculatorKey(key));
            }
        }
        gap(8);
        addLabel("Supports +, −, ×, ÷, percentage, decimals and parentheses.");
    }

    private void calculatorKey(String key) {
        if (key.equals("C")) {
            expression = "";
        } else if (key.equals("⌫")) {
            if (!expression.isEmpty()) expression = expression.substring(0, expression.length() - 1);
        } else if (key.equals("=")) {
            try {
                double value = new ExpressionParser(expression).parse();
                if (Double.isNaN(value) || Double.isInfinite(value)) throw new IllegalArgumentException();
                String out = String.format(Locale.US, "%.8f", value);
                out = out.replaceAll("0+$", "").replaceAll("\\.$", "");
                expression = out;
            } catch (Exception e) {
                calculatorDisplay.setText("Invalid expression");
                expression = "";
                return;
            }
        } else {
            if (expression.length() < 70) expression += key;
        }
        calculatorDisplay.setText(expression.isEmpty() ? "0" : expression);
    }

    private static class ExpressionParser {
        private final String s;
        private int pos = 0;

        ExpressionParser(String source) {
            s = source.replace("×", "*").replace("÷", "/").replace("−", "-").replace(" ", "");
        }

        double parse() {
            if (s.isEmpty()) throw new IllegalArgumentException();
            double v = expression();
            if (pos != s.length()) throw new IllegalArgumentException();
            return v;
        }

        double expression() {
            double v = term();
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '+') { pos++; v += term(); }
                else if (c == '-') { pos++; v -= term(); }
                else break;
            }
            return v;
        }

        double term() {
            double v = factor();
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '*') { pos++; v *= factor(); }
                else if (c == '/') {
                    pos++;
                    double d = factor();
                    if (d == 0) throw new ArithmeticException();
                    v /= d;
                } else if (c == '%') { pos++; v /= 100.0; }
                else break;
            }
            return v;
        }

        double factor() {
            if (pos >= s.length()) throw new IllegalArgumentException();
            char c = s.charAt(pos);
            if (c == '+') { pos++; return factor(); }
            if (c == '-') { pos++; return -factor(); }
            if (c == '(') {
                pos++;
                double v = expression();
                if (pos >= s.length() || s.charAt(pos++) != ')') throw new IllegalArgumentException();
                return v;
            }
            int start = pos;
            boolean dot = false;
            while (pos < s.length()) {
                char n = s.charAt(pos);
                if (n >= '0' && n <= '9') pos++;
                else if (n == '.' && !dot) { dot = true; pos++; }
                else break;
            }
            if (start == pos) throw new IllegalArgumentException();
            return Double.parseDouble(s.substring(start, pos));
        }
    }

    // ---------------- Notes ----------------

    private JSONArray loadNotes() {
        try {
            return new JSONArray(getSharedPreferences(prefsName, MODE_PRIVATE).getString("notes_v2", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void storeNotes(JSONArray notes) {
        getSharedPreferences(prefsName, MODE_PRIVATE).edit().putString("notes_v2", notes.toString()).apply();
    }

    private void showNotes() {
        currentTool = "notes";
        startPage("My Notes");
        EditText search = field("Search notes...", false);
        body.addView(search, lp(-1, 52));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list, lp(-1, -2));
        Runnable refresh = () -> {
            list.removeAllViews();
            JSONArray notes = loadNotes();
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (int i = notes.length() - 1; i >= 0; i--) {
                JSONObject note = notes.optJSONObject(i);
                if (note == null) continue;
                String title = note.optString("title", "Untitled");
                String content = note.optString("body", "");
                if (!query.isEmpty() && !(title + " " + content).toLowerCase(Locale.ROOT).contains(query)) continue;
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(14), dp(10), dp(14), dp(10));
                card.setBackground(shape(PANEL, 16));
                TextView heading = text(title.isEmpty() ? "Untitled" : title, 16, WHITE, true);
                TextView preview = text(content.replace('\n', ' ').trim(), 12, MUTED, false);
                preview.setMaxLines(2);
                card.addView(heading, lp(-1, 28));
                card.addView(preview, lp(-1, 38));
                list.addView(card, lp(-1, -2));
                gap(8);
                String id = note.optString("id", "");
                card.setOnClickListener(v -> editNote(id));
            }
            if (list.getChildCount() == 0) {
                TextView empty = text(query.isEmpty() ? "No notes yet. Create your first note." : "No matching notes.", 14, MUTED, false);
                list.addView(empty, lp(-1, 70));
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int count, int after) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { refresh.run(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        addButton("＋ New note", true, () -> {
            String id = String.valueOf(System.currentTimeMillis());
            JSONObject note = new JSONObject();
            try {
                note.put("id", id);
                note.put("title", "");
                note.put("body", "");
                note.put("updated", System.currentTimeMillis());
                JSONArray notes = loadNotes();
                notes.put(note);
                storeNotes(notes);
            } catch (Exception ignored) {}
            editNote(id);
        });
        refresh.run();
    }

    private JSONObject findNote(String id) {
        JSONArray notes = loadNotes();
        for (int i = 0; i < notes.length(); i++) {
            JSONObject note = notes.optJSONObject(i);
            if (note != null && id.equals(note.optString("id"))) return note;
        }
        return null;
    }

    private void editNote(String id) {
        currentTool = "note-editor";
        JSONObject saved = findNote(id);
        if (saved == null) { showNotes(); return; }
        startPage("Edit Note");
        EditText title = field("Title", false);
        title.setText(saved.optString("title", ""));
        body.addView(title, lp(-1, 54));
        gap(8);
        EditText content = field("Write anything...", true);
        content.setGravity(Gravity.TOP | Gravity.START);
        content.setText(saved.optString("body", ""));
        body.addView(content, lp(-1, 360));
        TextView status = text("Saved automatically on this phone", 12, MINT, false);
        body.addView(status, lp(-1, 34));
        Runnable save = () -> {
            JSONArray notes = loadNotes();
            for (int i = 0; i < notes.length(); i++) {
                JSONObject n = notes.optJSONObject(i);
                if (n != null && id.equals(n.optString("id"))) {
                    try {
                        n.put("title", title.getText().toString().trim());
                        n.put("body", content.getText().toString());
                        n.put("updated", System.currentTimeMillis());
                        storeNotes(notes);
                        status.setText("All changes saved • " + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
                    } catch (Exception ignored) {}
                    break;
                }
            }
        };
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int count, int after) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { save.run(); }
            public void afterTextChanged(android.text.Editable e) {}
        };
        title.addTextChangedListener(watcher);
        content.addTextChangedListener(watcher);
        addButton("Delete note", false, () -> new android.app.AlertDialog.Builder(this)
                .setTitle("Delete this note?")
                .setMessage("This note will be deleted from Kaboas Nova.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    JSONArray notes = loadNotes();
                    JSONArray kept = new JSONArray();
                    for (int i = 0; i < notes.length(); i++) {
                        JSONObject n = notes.optJSONObject(i);
                        if (n != null && !id.equals(n.optString("id"))) kept.put(n);
                    }
                    storeNotes(kept);
                    showNotes();
                }).show());
        addButton("Back to all notes", true, () -> { save.run(); showNotes(); });
    }

    private JSONArray loadEvents() {
        try { return new JSONArray(getSharedPreferences(prefsName, MODE_PRIVATE).getString("events_v2", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private void storeEvents(JSONArray events) {
        getSharedPreferences(prefsName, MODE_PRIVATE).edit().putString("events_v2", events.toString()).apply();
    }

    private void showCalendar() {
        currentTool = "calendar";
        startPage("Kaboas Calendar");
        final Calendar selected = Calendar.getInstance();
        TextView dateText = text("", 18, WHITE, true);
        updateDateLabel(dateText, selected);
        body.addView(dateText, lp(-1, 54));
        addButton("Choose date", true, () -> {
            DatePickerDialog picker = new DatePickerDialog(this,
                    (view, year, month, day) -> {
                        selected.set(year, month, day, 9, 0, 0);
                        selected.set(Calendar.MILLISECOND, 0);
                        updateDateLabel(dateText, selected);
                    }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH));
            picker.show();
        });
        addLabel("Event title");
        EditText title = field("e.g. Study session", false);
        body.addView(title, lp(-1, 54));
        addLabel("Time (24-hour format)");
        EditText time = field("09:00", false);
        time.setText("09:00");
        body.addView(time, lp(-1, 54));
        addButton("＋ Save event", true, () -> {
            String eventTitle = title.getText().toString().trim();
            String[] parts = time.getText().toString().trim().split(":");
            if (eventTitle.isEmpty()) { toast("Enter an event title."); return; }
            try {
                int hour = Integer.parseInt(parts[0]), minute = Integer.parseInt(parts[1]);
                if (hour < 0 || hour > 23 || minute < 0 || minute > 59) throw new Exception();
                Calendar eventDate = (Calendar) selected.clone();
                eventDate.set(Calendar.HOUR_OF_DAY, hour);
                eventDate.set(Calendar.MINUTE, minute);
                JSONArray events = loadEvents();
                JSONObject event = new JSONObject();
                event.put("id", String.valueOf(System.currentTimeMillis()));
                event.put("title", eventTitle);
                event.put("when", eventDate.getTimeInMillis());
                events.put(event);
                storeEvents(events);
                toast("Saved in Kaboas Calendar.");
                showCalendar();
            } catch (Exception e) { toast("Enter time like 09:30."); }
        });
        gap(14);
        addLabel("Your events");
        JSONArray events = loadEvents();
        java.util.ArrayList<JSONObject> sorted = new java.util.ArrayList<>();
        for (int i = 0; i < events.length(); i++) {
            JSONObject item = events.optJSONObject(i);
            if (item != null) sorted.add(item);
        }
        java.util.Collections.sort(sorted, (a, b) -> Long.compare(a.optLong("when"), b.optLong("when")));
        if (sorted.isEmpty()) addLabel("No events yet.");
        for (JSONObject event : sorted) {
            String id = event.optString("id");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(9), dp(12), dp(9));
            row.setBackground(shape(PANEL, 14));
            row.addView(text(event.optString("title"), 15, WHITE, true), lp(-1, 28));
            row.addView(text(new SimpleDateFormat("EEE, d MMM yyyy • HH:mm", Locale.getDefault()).format(new Date(event.optLong("when"))), 12, MUTED, false), lp(-1, 24));
            row.setOnLongClickListener(v -> {
                new android.app.AlertDialog.Builder(this).setTitle("Delete event?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (dialog, which) -> {
                            JSONArray all = loadEvents(), keep = new JSONArray();
                            for (int i = 0; i < all.length(); i++) {
                                JSONObject item = all.optJSONObject(i);
                                if (item != null && !id.equals(item.optString("id"))) keep.put(item);
                            }
                            storeEvents(keep);
                            showCalendar();
                        }).show();
                return true;
            });
            body.addView(row, lp(-1, -2));
            gap(7);
        }
        addLabel("Events stay inside Kaboas Nova. Long-press an event to delete it.");
    }

    private void updateDateLabel(TextView view, Calendar c) {
        view.setText(new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(c.getTime()));
    }

    // ---------------- Weather ----------------

    private void showWeather() {
        currentTool = "weather";
        startPage("Weather");
        addLabel("Enter a city to get its current weather. Internet is required.");
        weatherCity = field("City name", false);
        weatherCity.setText("Alexandria");
        body.addView(weatherCity, lp(-1, 54));
        gap(10);
        addButton("Get weather", true, () -> fetchWeather());
        weatherResult = text("Weather details will appear here.", 16, WHITE, false);
        weatherResult.setGravity(Gravity.CENTER);
        weatherResult.setPadding(dp(8), dp(18), dp(8), dp(18));
        weatherResult.setBackground(shape(PANEL, 18));
        body.addView(weatherResult, lp(-1, 180));
        gap(8);
        addLabel("Weather data by Open-Meteo. No account or API key required.");
    }

    private void fetchWeather() {
        final String city = weatherCity.getText().toString().trim();
        if (city.isEmpty()) { toast("Enter a city name."); return; }
        weatherResult.setText("Loading weather...");
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String q = URLEncoder.encode(city, "UTF-8");
                JSONObject geo = requestJson("https://geocoding-api.open-meteo.com/v1/search?name=" + q + "&count=1&language=en&format=json");
                JSONArray results = geo.optJSONArray("results");
                if (results == null || results.length() == 0) throw new Exception("City not found.");
                JSONObject place = results.getJSONObject(0);
                double lat = place.getDouble("latitude");
                double lon = place.getDouble("longitude");
                String name = place.optString("name", city);
                String country = place.optString("country", "");
                JSONObject forecast = requestJson("https://api.open-meteo.com/v1/forecast?latitude=" + lat
                        + "&longitude=" + lon
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
                        + "&timezone=auto");
                JSONObject current = forecast.getJSONObject("current");
                String report = name + (country.isEmpty() ? "" : ", " + country)
                        + "\n\n" + weatherDescription(current.optInt("weather_code"))
                        + "\nTemperature: " + current.optDouble("temperature_2m") + " °C"
                        + "\nFeels like: " + current.optDouble("apparent_temperature") + " °C"
                        + "\nHumidity: " + current.optInt("relative_humidity_2m") + "%"
                        + "\nWind: " + current.optDouble("wind_speed_10m") + " km/h";
                runOnUiThread(() -> { if (weatherResult != null) weatherResult.setText(report); });
            } catch (Exception e) {
                String message = e.getMessage() == null ? "Could not load weather." : e.getMessage();
                runOnUiThread(() -> { if (weatherResult != null) weatherResult.setText(message); });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private JSONObject requestJson(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(9000);
        c.setReadTimeout(9000);
        c.setRequestProperty("User-Agent", "KaboasNova/1.3");
        try (InputStream in = c.getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            StringBuilder out = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) out.append(line);
            return new JSONObject(out.toString());
        } finally {
            c.disconnect();
        }
    }

    private String weatherDescription(int code) {
        if (code == 0) return "Clear sky";
        if (code <= 3) return code == 1 ? "Mainly clear" : (code == 2 ? "Partly cloudy" : "Cloudy");
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Rain showers";
        if (code >= 95) return "Thunderstorm";
        return "Weather conditions";
    }

    // ---------------- PDF / Word ----------------

    private void openDocument(String kind) {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType(kind.equals("pdf") ? "application/pdf"
                : "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(pick, kind.equals("pdf") ? 1401 : 1402);
        } catch (Exception e) {
            toast("No file picker is available.");
        }
    }

    private void openSelectedDocument(Uri uri, String type) {
        if (type != null && type.toLowerCase(Locale.ROOT).contains("pdf")) {
            Intent reader = new Intent(this, PdfReaderActivity.class);
            reader.setData(uri);
            reader.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivity(reader); }
            catch (Exception e) { toast("This PDF could not be opened inside Kaboas Nova."); }
            return;
        }
        if (type != null && (type.contains("wordprocessingml") || type.contains("msword"))) {
            Intent reader = new Intent(this, DocxReaderActivity.class);
            reader.setData(uri);
            reader.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivity(reader); }
            catch (Exception e) { toast("This Word document could not be opened inside Kaboas Nova."); }
            return;
        }
        toast("Unsupported document format. Choose a PDF or DOCX file.");
    }

    private void addPhotoActionRow(LinearLayout host, String first, Runnable firstAction,
                                   String second, Runnable secondAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        Button left = button(first, false);
        Button right = button(second, false);
        left.setTextSize(12);
        right.setTextSize(12);
        left.setMaxLines(2);
        right.setMaxLines(2);

        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        leftParams.setMargins(0, 0, dp(5), 0);
        row.addView(left, leftParams);
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        rightParams.setMargins(dp(5), 0, 0, 0);
        row.addView(right, rightParams);

        host.addView(row, lp(-1, 50));
        left.setOnClickListener(v -> firstAction.run());
        right.setOnClickListener(v -> secondAction.run());
        addPhotoGap(host, 6);
    }

    private void addPhotoActionButton(LinearLayout host, String title, Runnable action) {
        Button item = button(title, false);
        item.setTextSize(title.length() > 28 ? 12 : 13);
        item.setMaxLines(2);
        host.addView(item, lp(-1, 50));
        item.setOnClickListener(v -> action.run());
        addPhotoGap(host, 6);
    }

    private void addPhotoSectionLabel(LinearLayout host, String title) {
        TextView label = text(title, 13, MUTED, true);
        host.addView(label, lp(-1, 30));
        addPhotoGap(host, 4);
    }

    private void addPhotoGap(LinearLayout host, int height) {
        View spacer = new View(this);
        host.addView(spacer, lp(1, height));
    }

    private void selectPhotoToolCategory(int selected, LinearLayout[] groups, Button[] tabs) {
        selectedPhotoToolCategory = selected;
        for (int i = 0; i < groups.length; i++) {
            groups[i].setVisibility(i == selected ? View.VISIBLE : View.GONE);
            tabs[i].setBackground(shape(i == selected ? Color.rgb(26, 111, 153) : PANEL2, 14));
            tabs[i].setElevation(i == selected ? dp(2) : 0);
        }
    }

    // ---------------- Image editor ----------------

    private void setPhotoPreview(ImageView preview, Bitmap bitmap, boolean ownsBitmap) {
        if (photoPreviewBitmap != null && photoPreviewBitmap != bitmap && !photoPreviewBitmap.isRecycled()) {
            photoPreviewBitmap.recycle();
        }
        photoPreviewBitmap = ownsBitmap ? bitmap : null;
        preview.setImageBitmap(bitmap);
    }

    private void showImageEditor() {
        currentTool = "image";
        startPage("Image Editor");

        ImageView preview = new ImageView(this);
        preview.setBackground(shape(PANEL, 18));
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        body.addView(preview, lp(-1, 185));

        if (editedBitmap == null) {
            File savedProject = new File(new File(getFilesDir(), "studio-projects"), "current-photo.jpg");
            if (savedProject.exists()) {
                Bitmap restored = BitmapFactory.decodeFile(savedProject.getAbsolutePath());
                if (restored != null) {
                    editedBitmap = restored;
                    setPhotoPreview(preview, restored, false);
                }
            }
        } else {
            setPhotoPreview(preview, editedBitmap, false);
        }

        Bitmap initialComposite = composePhotoLayers();
        if (initialComposite != null) setPhotoPreview(preview, initialComposite, true);

        gap(8);
        addButton("Choose image", true, () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, 1501);
        });

        final String[] categories = {"Basic", "Crop", "Color", "Layers", "Export"};
        final LinearLayout[] groups = new LinearLayout[categories.length];
        final Button[] tabs = new Button[categories.length];

        LinearLayout tabStrip = new LinearLayout(this);
        tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.HorizontalScrollView tabScroll = new android.widget.HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setFillViewport(false);
        for (int i = 0; i < categories.length; i++) {
            final int categoryIndex = i;
            Button tab = button(categories[i], i == selectedPhotoToolCategory);
            tab.setTextSize(12);
            tab.setSingleLine(true);
            tab.setPadding(dp(10), 0, dp(10), 0);
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(dp(88), dp(44));
            tabParams.setMargins(0, 0, dp(6), 0);
            tabStrip.addView(tab, tabParams);
            tabs[i] = tab;
            tab.setOnClickListener(v -> selectPhotoToolCategory(categoryIndex, groups, tabs));

            groups[i] = new LinearLayout(this);
            groups[i].setOrientation(LinearLayout.VERTICAL);
            groups[i].setPadding(0, dp(10), 0, dp(12));
            groups[i].setVisibility(i == selectedPhotoToolCategory ? View.VISIBLE : View.GONE);
        }
        tabScroll.addView(tabStrip, new android.widget.HorizontalScrollView.LayoutParams(-2, dp(46)));
        body.addView(tabScroll, lp(-1, 48));

        // BASIC: rotate, grayscale and mirror.
        addPhotoSectionLabel(groups[0], "BASIC EDITS");
        addPhotoActionRow(groups[0], "Rotate 90°", () -> {
            if (editedBitmap == null) { toast("Choose an image first."); return; }
            Matrix matrix = new Matrix();
            matrix.postRotate(90);
            Bitmap next = Bitmap.createBitmap(editedBitmap, 0, 0,
                    editedBitmap.getWidth(), editedBitmap.getHeight(), matrix, true);
            pushPhotoUndo();
            if (!editedBitmap.isRecycled()) editedBitmap.recycle();
            editedBitmap = next;
            saveImageProject();
            showImageEditorWithPreview(next);
        }, "Black & white", () -> {
            if (editedBitmap == null) { toast("Choose an image first."); return; }
            Bitmap next = Bitmap.createBitmap(editedBitmap.getWidth(), editedBitmap.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(next);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(0f);
            paint.setColorFilter(new ColorMatrixColorFilter(matrix));
            canvas.drawBitmap(editedBitmap, 0, 0, paint);
            pushPhotoUndo();
            if (!editedBitmap.isRecycled()) editedBitmap.recycle();
            editedBitmap = next;
            saveImageProject();
            showImageEditorWithPreview(next);
        });
        addPhotoActionRow(groups[0], "Mirror horizontally", () -> transformImage(-1, 1, 0),
                "Flip vertically", () -> transformImage(1, -1, 0));

        // CROP: keep original proportions by default when resizing.
        addPhotoSectionLabel(groups[1], "CROP & SIZE");
        addPhotoActionRow(groups[1], "Resize image", this::resizeImage, "Crop to square", this::cropSquare);
        addPhotoActionRow(groups[1], "Crop 16:9 landscape", () -> cropToAspect(16f / 9f),
                "Crop 4:3 landscape", () -> cropToAspect(4f / 3f));
        addPhotoActionButton(groups[1], "Crop 9:16 portrait", () -> cropToAspect(9f / 16f));

        // COLOR: tone and light adjustments.
        addPhotoSectionLabel(groups[2], "LIGHT & COLOR");
        addPhotoActionRow(groups[2], "Increase contrast", () -> adjustContrast(1.18f),
                "Decrease contrast", () -> adjustContrast(0.84f));
        addPhotoActionRow(groups[2], "Increase brightness", () -> adjustBrightness(24),
                "Decrease brightness", () -> adjustBrightness(-24));
        addPhotoActionRow(groups[2], "Sepia photo filter", () -> applyPhotoMatrix(new float[]{
                0.393f,0.769f,0.189f,0,0, 0.349f,0.686f,0.168f,0,0,
                0.272f,0.534f,0.131f,0,0, 0,0,0,1,0
        }), "Boost color", () -> {
            if (editedBitmap == null) { toast("Choose an image first."); return; }
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(1.35f);
            applyPhotoMatrix(matrix.getArray());
        });

        // LAYERS: text, freehand drawing and image overlays.
        addPhotoSectionLabel(groups[3], "TEXT, DRAW & LAYERS");
        addPhotoActionRow(groups[3], "Add text overlay", this::addTextOverlay,
                "Draw / add signature", this::drawOnImage);
        addPhotoActionRow(groups[3], "Add editable image layer", this::choosePhotoLayer,
                "Manage image layers", this::managePhotoLayers);

        // EXPORT: history and output formats.
        addPhotoSectionLabel(groups[4], "HISTORY & EXPORT");
        addPhotoActionRow(groups[4], "Undo last edit", this::undoPhotoEdit,
                "Redo edit", this::redoPhotoEdit);
        addPhotoActionRow(groups[4], "Export as JPEG", () -> startImageExport(false),
                "Export as PNG", () -> startImageExport(true));

        for (LinearLayout group : groups) {
            body.addView(group, lp(-1, -2));
        }
        selectPhotoToolCategory(
                Math.max(0, Math.min(categories.length - 1, selectedPhotoToolCategory)), groups, tabs);
    }

    private void startImageExport(boolean png) {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.addCategory(Intent.CATEGORY_OPENABLE);
        save.setType(png ? "image/png" : "image/jpeg");
        save.putExtra(Intent.EXTRA_TITLE, png ? "KaboasNova-Edited.png" : "KaboasNova-Edited.jpg");
        ExportAdGate.showThen(this, () -> startActivityForResult(save, 1502));
    }

    private void pushPhotoUndo() {
        if (editedBitmap == null || editedBitmap.isRecycled()) return;
        Bitmap snapshot = editedBitmap.copy(editedBitmap.getConfig() == null
                ? Bitmap.Config.ARGB_8888 : editedBitmap.getConfig(), false);
        if (snapshot == null) return;
        photoUndo.addLast(snapshot);
        while (photoUndo.size() > 5) {
            Bitmap oldest = photoUndo.removeFirst();
            if (!oldest.isRecycled()) oldest.recycle();
        }
        clearPhotoStack(photoRedo);
    }

    private void clearPhotoStack(java.util.ArrayDeque<Bitmap> stack) {
        while (!stack.isEmpty()) {
            Bitmap bitmap = stack.removeFirst();
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private void undoPhotoEdit() {
        if (photoUndo.isEmpty() || editedBitmap == null) {
            toast("No earlier photo edit to undo.");
            return;
        }
        Bitmap previous = photoUndo.removeLast();
        Bitmap current = editedBitmap;
        photoRedo.addLast(current.copy(current.getConfig() == null
                ? Bitmap.Config.ARGB_8888 : current.getConfig(), false));
        if (!current.isRecycled()) current.recycle();
        editedBitmap = previous;
        saveImageProject();
        showImageEditorWithPreview(editedBitmap);
    }

    private void redoPhotoEdit() {
        if (photoRedo.isEmpty() || editedBitmap == null) {
            toast("No photo edit to redo.");
            return;
        }
        Bitmap next = photoRedo.removeLast();
        Bitmap current = editedBitmap;
        photoUndo.addLast(current.copy(current.getConfig() == null
                ? Bitmap.Config.ARGB_8888 : current.getConfig(), false));
        if (!current.isRecycled()) current.recycle();
        editedBitmap = next;
        saveImageProject();
        showImageEditorWithPreview(editedBitmap);
    }

    private void applyPhotoMatrix(float[] values) {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        Bitmap next=Bitmap.createBitmap(editedBitmap.getWidth(),editedBitmap.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(next);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(values)));
        canvas.drawBitmap(editedBitmap,0,0,paint);
        pushPhotoUndo();
        editedBitmap.recycle(); editedBitmap=next;
        saveImageProject();
        showImageEditorWithPreview(next);
    }

    private void choosePhotoLayer() {
        if(editedBitmap==null){toast("Choose a base image first.");return;}
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);pick.setType("image/*");
        startActivityForResult(pick,1503);
    }

    private File photoLayersDirectory() {
        File dir = new File(new File(getFilesDir(), "studio-projects"), "photo-layers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private void loadPhotoLayers() {
        photoLayers.clear();
        File manifest = new File(photoLayersDirectory(), "layers.json");
        if (!manifest.exists()) return;
        try (FileInputStream in = new FileInputStream(manifest);
             java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
            JSONArray array = new JSONArray(new String(bytes.toByteArray(), "UTF-8"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                PhotoLayer layer = new PhotoLayer();
                layer.fileName = item.optString("file");
                if (layer.fileName == null || layer.fileName.trim().isEmpty()
                        || !layer.fileName.equals(new File(layer.fileName).getName())) continue;
                layer.name = item.optString("name", "Image layer");
                layer.opacity = (float) item.optDouble("opacity", 0.75);
                layer.scale = (float) item.optDouble("scale", 0.70);
                layer.offsetX = (float) item.optDouble("offsetX", 0.0);
                layer.offsetY = (float) item.optDouble("offsetY", 0.0);
                layer.rotation = (float) item.optDouble("rotation", 0.0);
                if (new File(photoLayersDirectory(), layer.fileName).exists()) photoLayers.add(layer);
            }
        } catch (Exception ignored) { photoLayers.clear(); }
    }

    private void savePhotoLayers() {
        try {
            JSONArray array = new JSONArray();
            for (PhotoLayer layer : photoLayers) {
                JSONObject item = new JSONObject();
                item.put("file", layer.fileName);
                item.put("name", layer.name);
                item.put("opacity", layer.opacity);
                item.put("scale", layer.scale);
                item.put("offsetX", layer.offsetX);
                item.put("offsetY", layer.offsetY);
                item.put("rotation", layer.rotation);
                array.put(item);
            }
            File target = new File(photoLayersDirectory(), "layers.json");
            File temp = new File(photoLayersDirectory(), "layers.tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(array.toString().getBytes("UTF-8"));
                out.flush();
            }
            File backup = new File(photoLayersDirectory(), "layers.bak");
            if (backup.exists() && !backup.delete()) throw new Exception("Could not clear old layer backup");
            boolean hadPrevious = target.exists();
            if (hadPrevious && !target.renameTo(backup)) throw new Exception("Could not protect previous layer project");
            if (!temp.renameTo(target)) {
                if (hadPrevious) backup.renameTo(target);
                throw new Exception("Could not replace layer project");
            }
            if (backup.exists()) backup.delete();
        } catch (Exception e) { toast("Could not save image layers."); }
    }

    private Bitmap composePhotoLayers() {
        if (editedBitmap == null || editedBitmap.isRecycled()) return null;
        Bitmap result = editedBitmap.copy(Bitmap.Config.ARGB_8888, true);
        if (result == null) return null;
        Canvas canvas = new Canvas(result);
        for (PhotoLayer layer : photoLayers) {
            Bitmap bitmap = BitmapFactory.decodeFile(new File(photoLayersDirectory(), layer.fileName).getAbsolutePath());
            if (bitmap == null) continue;
            float maxW = result.getWidth() * Math.max(0.10f, Math.min(1.5f, layer.scale));
            float maxH = result.getHeight() * Math.max(0.10f, Math.min(1.5f, layer.scale));
            float ratio = Math.min(maxW / bitmap.getWidth(), maxH / bitmap.getHeight());
            float w = bitmap.getWidth() * ratio, h = bitmap.getHeight() * ratio;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setAlpha((int) (255 * Math.max(0f, Math.min(1f, layer.opacity))));
            float centerX = result.getWidth() * (0.5f + Math.max(-0.45f, Math.min(0.45f, layer.offsetX)));
            float centerY = result.getHeight() * (0.5f + Math.max(-0.45f, Math.min(0.45f, layer.offsetY)));
            android.graphics.RectF destination = new android.graphics.RectF(
                    centerX - w / 2f, centerY - h / 2f, centerX + w / 2f, centerY + h / 2f);
            canvas.save();
            canvas.rotate(layer.rotation, centerX, centerY);
            canvas.drawBitmap(bitmap, null, destination, paint);
            canvas.restore();
            bitmap.recycle();
        }
        return result;
    }

    private void managePhotoLayers() {
        if (photoLayers.isEmpty()) { toast("No editable image layers yet."); return; }
        String[] names = new String[photoLayers.size()];
        for (int i = 0; i < photoLayers.size(); i++) names[i] = photoLayers.get(i).name
                + " • " + Math.round(photoLayers.get(i).opacity * 100) + "% opacity";
        new AlertDialog.Builder(this).setTitle("Editable image layers")
                .setItems(names, (dialog, which) -> editPhotoLayer(photoLayers.get(which), which))
                .setNegativeButton("Close", null).show();
    }

    private void movePhotoLayer(int index, int direction) {
        int target = index + direction;
        if (index < 0 || index >= photoLayers.size() || target < 0 || target >= photoLayers.size()) {
            toast("This layer is already at that end of the stack.");
            return;
        }
        java.util.Collections.swap(photoLayers, index, target);
        savePhotoLayers();
        showImageEditorWithPreview(editedBitmap);
        toast("Layer order updated.");
    }

    private void duplicatePhotoLayer(int index) {
        if (index < 0 || index >= photoLayers.size()) return;
        if (photoLayers.size() >= 12) { toast("A photo project can contain up to 12 editable image layers."); return; }
        PhotoLayer source = photoLayers.get(index);
        File original = new File(photoLayersDirectory(), source.fileName);
        File copy = new File(photoLayersDirectory(), "layer-" + System.currentTimeMillis() + "-copy.png");
        try (FileInputStream in = new FileInputStream(original); FileOutputStream out = new FileOutputStream(copy)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            PhotoLayer duplicate = new PhotoLayer();
            duplicate.fileName = copy.getName();
            duplicate.name = source.name + " (copy)";
            duplicate.opacity = source.opacity;
            duplicate.scale = source.scale;
            duplicate.offsetX = source.offsetX;
            duplicate.offsetY = source.offsetY;
            duplicate.rotation = source.rotation;
            photoLayers.add(index + 1, duplicate);
            savePhotoLayers();
            showImageEditorWithPreview(editedBitmap);
            toast("Image layer duplicated.");
        } catch (Exception e) {
            if (copy.exists()) copy.delete();
            toast("Could not duplicate this image layer.");
        }
    }

    private void editPhotoLayer(PhotoLayer layer, int index) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroll.addView(controls);
        TextView opacityLabel = text("Opacity: " + Math.round(layer.opacity * 100) + "%", 13, WHITE, false);
        SeekBar opacity = new SeekBar(this); opacity.setMax(100); opacity.setProgress(Math.round(layer.opacity * 100));
        TextView sizeLabel = text("Size: " + Math.round(layer.scale * 100) + "%", 13, WHITE, false);
        SeekBar size = new SeekBar(this); size.setMax(140); size.setProgress(Math.round(layer.scale * 100) - 10);
        TextView xLabel = text("Horizontal position: " + Math.round(layer.offsetX * 100) + "%", 13, WHITE, false);
        SeekBar xPosition = new SeekBar(this); xPosition.setMax(200); xPosition.setProgress(Math.round(layer.offsetX * 100) + 100);
        TextView yLabel = text("Vertical position: " + Math.round(layer.offsetY * 100) + "%", 13, WHITE, false);
        SeekBar yPosition = new SeekBar(this); yPosition.setMax(200); yPosition.setProgress(Math.round(layer.offsetY * 100) + 100);
        TextView rotationLabel = text("Rotation: " + Math.round(layer.rotation) + " degrees", 13, WHITE, false);
        SeekBar rotation = new SeekBar(this); rotation.setMax(360); rotation.setProgress(Math.round(layer.rotation) + 180);
        controls.addView(opacityLabel, lp(-1, 30)); controls.addView(opacity, lp(-1, 44));
        controls.addView(sizeLabel, lp(-1, 30)); controls.addView(size, lp(-1, 44));
        controls.addView(xLabel, lp(-1, 30)); controls.addView(xPosition, lp(-1, 44));
        controls.addView(yLabel, lp(-1, 30)); controls.addView(yPosition, lp(-1, 44));
        controls.addView(rotationLabel, lp(-1, 30)); controls.addView(rotation, lp(-1, 44));
        Button rename = button("Rename layer", false);
        controls.addView(rename, lp(-1, 46));
        rename.setOnClickListener(v -> {
            EditText nameInput = field("Layer name", false);
            nameInput.setText(layer.name);
            new AlertDialog.Builder(this).setTitle("Rename image layer").setView(nameInput)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Save", (dialog, which) -> {
                        String value = nameInput.getText().toString().trim();
                        if (value.isEmpty()) { toast("Enter a layer name."); return; }
                        layer.name = value;
                        savePhotoLayers();
                        showImageEditorWithPreview(editedBitmap);
                    }).show();
        });
        Button duplicate = button("Duplicate layer", false);
        controls.addView(duplicate, lp(-1, 46));
        duplicate.setOnClickListener(v -> duplicatePhotoLayer(index));
        Button moveUp = button("Move layer up", false);
        controls.addView(moveUp, lp(-1, 46));
        moveUp.setOnClickListener(v -> movePhotoLayer(index, -1));
        Button moveDown = button("Move layer down", false);
        controls.addView(moveDown, lp(-1, 46));
        moveDown.setOnClickListener(v -> movePhotoLayer(index, 1));
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { opacityLabel.setText("Opacity: " + v + "%"); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { sizeLabel.setText("Size: " + (v + 10) + "%"); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        xPosition.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { xLabel.setText("Horizontal position: " + (v - 100) + "%"); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        yPosition.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { yLabel.setText("Vertical position: " + (v - 100) + "%"); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        rotation.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean user) { rotationLabel.setText("Rotation: " + (v - 180) + " degrees"); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        new AlertDialog.Builder(this).setTitle(layer.name).setView(scroll)
                .setNeutralButton("Delete layer", (d, w) -> {
                    photoLayers.remove(index);
                    File file = new File(photoLayersDirectory(), layer.fileName);
                    if (file.exists()) file.delete();
                    savePhotoLayers();
                    showImageEditorWithPreview(editedBitmap);
                })
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (d, w) -> {
                    layer.opacity = opacity.getProgress() / 100f;
                    layer.scale = (size.getProgress() + 10) / 100f;
                    layer.offsetX = (xPosition.getProgress() - 100) / 100f;
                    layer.offsetY = (yPosition.getProgress() - 100) / 100f;
                    layer.rotation = rotation.getProgress() - 180;
                    savePhotoLayers();
                    showImageEditorWithPreview(editedBitmap);
                }).show();
    }

    private void showPhotoLayerOptions(Bitmap layer) {
        if (layer == null || layer.isRecycled()) return;
        if (photoLayers.size() >= 12) {
            layer.recycle();
            toast("A photo project can contain up to 12 editable image layers.");
            return;
        }
        try {
            PhotoLayer item = new PhotoLayer();
            item.fileName = "layer-" + System.currentTimeMillis() + ".png";
            item.name = "Image layer " + (photoLayers.size() + 1);
            File target = new File(photoLayersDirectory(), item.fileName);
            try (FileOutputStream out = new FileOutputStream(target)) {
                if (!layer.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new Exception("Image encoding failed");
            }
            photoLayers.add(item);
            savePhotoLayers();
            toast("Editable image layer added. You can change its size and opacity later.");
            showImageEditorWithPreview(editedBitmap);
        } catch (Exception e) {
            toast("Could not add this image layer.");
        } finally {
            if (!layer.isRecycled()) layer.recycle();
        }
    }

    private static class PhotoStroke {
        final java.util.ArrayList<float[]> points = new java.util.ArrayList<>();
        final int color;
        final float widthFraction;
        PhotoStroke(int color, float widthFraction) {
            this.color = color;
            this.widthFraction = widthFraction;
        }
    }

    private void drawOnImage() {
        if (editedBitmap == null) { toast("Choose an image first."); return; }

        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        Button pen = button("Pen", true);
        Button marker = button("Highlight", false);
        Button eraser = button("Eraser", false);
        Button clear = button("Clear", false);
        pen.setTextSize(10); marker.setTextSize(10); eraser.setTextSize(10); clear.setTextSize(10);
        tools.addView(pen, new LinearLayout.LayoutParams(0, dp(44), 1f));
        tools.addView(marker, new LinearLayout.LayoutParams(0, dp(44), 1f));
        tools.addView(eraser, new LinearLayout.LayoutParams(0, dp(44), 1f));
        tools.addView(clear, new LinearLayout.LayoutParams(0, dp(44), 1f));
        holder.addView(tools, lp(-1, 46));

        int maxWidth = getResources().getDisplayMetrics().widthPixels - dp(48);
        int maxHeight = dp(340);
        float fit = Math.min(maxWidth / (float) editedBitmap.getWidth(),
                maxHeight / (float) editedBitmap.getHeight());
        int previewWidth = Math.max(1, Math.round(editedBitmap.getWidth() * fit));
        int previewHeight = Math.max(1, Math.round(editedBitmap.getHeight() * fit));

        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(shape(Color.BLACK, 12));
        ImageView base = new ImageView(this);
        base.setImageBitmap(editedBitmap);
        base.setScaleType(ImageView.ScaleType.FIT_XY);
        frame.addView(base, new FrameLayout.LayoutParams(previewWidth, previewHeight));
        PhotoDrawView drawing = new PhotoDrawView(this);
        frame.addView(drawing, new FrameLayout.LayoutParams(previewWidth, previewHeight));
        holder.addView(frame, new LinearLayout.LayoutParams(previewWidth, previewHeight));

        pen.setOnClickListener(v -> drawing.setBrush(Color.rgb(239, 68, 68), 0.006f));
        marker.setOnClickListener(v -> drawing.setBrush(0x88FFEB3B, 0.030f));
        eraser.setOnClickListener(v -> drawing.setEraser(true));
        clear.setOnClickListener(v -> drawing.clearStrokes());

        new AlertDialog.Builder(this).setTitle("Draw / add signature").setView(holder)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    try {
                        Bitmap next = editedBitmap.copy(Bitmap.Config.ARGB_8888, true);
                        if (next == null) throw new IllegalStateException("Could not create drawing bitmap");
                        drawing.drawOn(new Canvas(next), next.getWidth(), next.getHeight());
                        pushPhotoUndo();
                        if (!editedBitmap.isRecycled()) editedBitmap.recycle();
                        editedBitmap = next;
                        saveImageProject();
                        showImageEditorWithPreview(next);
                    } catch (Exception e) {
                        toast("Could not apply drawing.");
                    }
                }).show();
    }

    private class PhotoDrawView extends View {
        private final java.util.ArrayList<PhotoStroke> strokes = new java.util.ArrayList<>();
        private PhotoStroke activeStroke;
        private int brushColor = Color.rgb(239, 68, 68);
        private float brushWidth = 0.006f;
        private boolean eraseMode = false;

        PhotoDrawView(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }

        void setBrush(int color, float widthFraction) {
            brushColor = color;
            brushWidth = widthFraction;
            eraseMode = false;
        }

        void setEraser(boolean enabled) { eraseMode = enabled; activeStroke = null; }

        private void eraseNear(float x, float y) {
            float radius = 0.045f;
            for (int i = strokes.size() - 1; i >= 0; i--) {
                PhotoStroke stroke = strokes.get(i);
                boolean hit = false;
                for (float[] point : stroke.points) {
                    float dx = point[0] - x, dy = point[1] - y;
                    if (dx * dx + dy * dy <= radius * radius) { hit = true; break; }
                }
                if (hit) strokes.remove(i);
            }
            invalidate();
        }

        void clearStrokes() {
            strokes.clear();
            activeStroke = null;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            for (PhotoStroke stroke : strokes) drawStroke(canvas, stroke, getWidth(), getHeight());
            if (activeStroke != null) drawStroke(canvas, activeStroke, getWidth(), getHeight());
        }

        private void drawStroke(Canvas canvas, PhotoStroke stroke, int width, int height) {
            if (stroke.points.isEmpty()) return;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(stroke.color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(2f, stroke.widthFraction * width));
            if (stroke.points.size() == 1) {
                float[] point = stroke.points.get(0);
                canvas.drawCircle(point[0] * width, point[1] * height, paint.getStrokeWidth() / 2f, paint);
                return;
            }
            Path path = new Path();
            float[] first = stroke.points.get(0);
            path.moveTo(first[0] * width, first[1] * height);
            for (int i = 1; i < stroke.points.size(); i++) {
                float[] point = stroke.points.get(i);
                path.lineTo(point[0] * width, point[1] * height);
            }
            canvas.drawPath(path, paint);
        }

        void drawOn(Canvas canvas, int width, int height) {
            for (PhotoStroke stroke : strokes) drawStroke(canvas, stroke, width, height);
            if (activeStroke != null) drawStroke(canvas, activeStroke, width, height);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            float x = Math.max(0f, Math.min(1f, event.getX() / Math.max(1f, getWidth())));
            float y = Math.max(0f, Math.min(1f, event.getY() / Math.max(1f, getHeight())));
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                if (eraseMode) { eraseNear(x, y); return true; }
                activeStroke = new PhotoStroke(brushColor, brushWidth);
                activeStroke.points.add(new float[]{x, y});
                invalidate();
                return true;
            }
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) {
                if (eraseMode) { eraseNear(x, y); return true; }
                if (activeStroke != null) {
                    activeStroke.points.add(new float[]{x, y});
                    invalidate();
                }
                return true;
            }
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                if (eraseMode) { eraseNear(x, y); return true; }
                if (activeStroke != null) {
                    activeStroke.points.add(new float[]{x, y});
                    strokes.add(activeStroke);
                    activeStroke = null;
                    invalidate();
                }
                return true;
            }
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                activeStroke = null;
                invalidate();
                return true;
            }
            return true;
        }
    }

    private void addTextOverlay() {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(8));
        EditText input = field("Enter text to place on image", false);
        EditText xInput = field("Horizontal position 0–100 (%)", false);
        EditText yInput = field("Vertical position 0–100 (%)", false);
        xInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        yInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        xInput.setText("6");
        yInput.setText("88");
        form.addView(text("Text",13,WHITE,false),lp(-1,28));
        form.addView(input,lp(-1,50));
        form.addView(text("Position from top-left corner",13,MUTED,false),lp(-1,28));
        form.addView(xInput,lp(-1,48));
        form.addView(yInput,lp(-1,48));
        new AlertDialog.Builder(this).setTitle("Add text overlay").setView(form)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Add",(dialog,which)->{
                    String value=input.getText().toString().trim();
                    if(value.isEmpty()) { toast("Enter some text."); return; }
                    try {
                        float xp=Float.parseFloat(xInput.getText().toString().trim());
                        float yp=Float.parseFloat(yInput.getText().toString().trim());
                        if(xp<0||xp>100||yp<0||yp>100) throw new IllegalArgumentException();
                        Bitmap next=editedBitmap.copy(Bitmap.Config.ARGB_8888,true);
                        Canvas canvas=new Canvas(next);
                        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                        paint.setColor(Color.WHITE);
                        paint.setTextSize(Math.max(28f,next.getWidth()/18f));
                        paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
                        paint.setShadowLayer(5f,2f,2f,Color.BLACK);
                        float x=next.getWidth()*xp/100f;
                        float y=next.getHeight()*yp/100f;
                        float maxWidth=next.getWidth()*0.88f;
                        String[] words=value.split("\\s+");
                        StringBuilder line=new StringBuilder();
                        float lineHeight=paint.getTextSize()*1.25f;
                        for(String word:words) {
                            String test=line.length()==0?word:line+" "+word;
                            if(paint.measureText(test)>maxWidth && line.length()>0) {
                                canvas.drawText(line.toString(),x,y,paint); y+=lineHeight; line=new StringBuilder(word);
                            } else line=new StringBuilder(test);
                        }
                        if(line.length()>0) canvas.drawText(line.toString(),x,y,paint);
                        pushPhotoUndo();
                        editedBitmap.recycle(); editedBitmap=next;
                        saveImageProject();
                        showImageEditorWithPreview(next);
                    } catch(Exception e) {
                        toast("Enter valid text positions between 0 and 100.");
                    }
                }).show();
    }

    private void transformImage(float sx, float sy, float rotation) {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        Matrix matrix = new Matrix();
        matrix.postScale(sx, sy, editedBitmap.getWidth() / 2f, editedBitmap.getHeight() / 2f);
        if (rotation != 0) matrix.postRotate(rotation);
        Bitmap next = Bitmap.createBitmap(editedBitmap, 0, 0, editedBitmap.getWidth(), editedBitmap.getHeight(), matrix, true);
        pushPhotoUndo();
        editedBitmap.recycle();
        editedBitmap = next;
        saveImageProject();
        showImageEditorWithPreview(next);
    }

    private void cropToAspect(float targetRatio) {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        if (targetRatio <= 0f) return;
        int sourceWidth = editedBitmap.getWidth();
        int sourceHeight = editedBitmap.getHeight();
        float sourceRatio = sourceWidth / (float) sourceHeight;
        int cropWidth = sourceWidth;
        int cropHeight = sourceHeight;
        if (sourceRatio > targetRatio) {
            cropWidth = Math.max(1, Math.round(sourceHeight * targetRatio));
        } else {
            cropHeight = Math.max(1, Math.round(sourceWidth / targetRatio));
        }
        int left = (sourceWidth - cropWidth) / 2;
        int top = (sourceHeight - cropHeight) / 2;
        Bitmap next = Bitmap.createBitmap(editedBitmap, left, top, cropWidth, cropHeight);
        pushPhotoUndo();
        editedBitmap.recycle();
        editedBitmap = next;
        saveImageProject();
        showImageEditorWithPreview(next);
    }

    private void adjustContrast(float contrast) {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        float offset = 128f * (1f - contrast);
        ColorMatrix matrix = new ColorMatrix(new float[]{
                contrast, 0, 0, 0, offset,
                0, contrast, 0, 0, offset,
                0, 0, contrast, 0, offset,
                0, 0, 0, 1, 0
        });
        Bitmap next = Bitmap.createBitmap(editedBitmap.getWidth(), editedBitmap.getHeight(),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(next);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(matrix));
        canvas.drawBitmap(editedBitmap, 0, 0, paint);
        pushPhotoUndo();
        editedBitmap.recycle();
        editedBitmap = next;
        saveImageProject();
        showImageEditorWithPreview(next);
    }

    private void resizeImage() {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        final int originalWidth = editedBitmap.getWidth();
        final int originalHeight = editedBitmap.getHeight();
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(18), dp(8), dp(18), dp(8));

        EditText width = field("Width (pixels)", false);
        width.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        width.setText(String.valueOf(originalWidth));
        EditText height = field("Height (pixels)", false);
        height.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        height.setText(String.valueOf(originalHeight));

        fields.addView(text("Width (pixels)", 13, WHITE, false), lp(-1, 28));
        fields.addView(width, lp(-1, 50));
        fields.addView(text("Height (pixels)", 13, WHITE, false), lp(-1, 28));
        fields.addView(height, lp(-1, 50));

        android.widget.CheckBox lockRatio = new android.widget.CheckBox(this);
        lockRatio.setText(LanguageManager.t(this, "Lock aspect ratio"));
        lockRatio.setTextColor(WHITE);
        lockRatio.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        lockRatio.setChecked(true);
        fields.addView(lockRatio, lp(-1, 48));

        final boolean[] updatingDimensions = {false};
        width.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                if(updatingDimensions[0] || !lockRatio.isChecked() || s.length()==0) return;
                try {
                    int w=Integer.parseInt(s.toString());
                    int h=Math.max(1,Math.round(w*(originalHeight/(float)originalWidth)));
                    updatingDimensions[0]=true; height.setText(String.valueOf(h)); updatingDimensions[0]=false;
                } catch(NumberFormatException ignored) {}
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        height.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                if(updatingDimensions[0] || !lockRatio.isChecked() || s.length()==0) return;
                try {
                    int h=Integer.parseInt(s.toString());
                    int w=Math.max(1,Math.round(h*(originalWidth/(float)originalHeight)));
                    updatingDimensions[0]=true; width.setText(String.valueOf(w)); updatingDimensions[0]=false;
                } catch(NumberFormatException ignored) {}
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        new AlertDialog.Builder(this).setTitle("Resize image")
                .setView(fields)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (dialog, which) -> {
                    try {
                        int w = Integer.parseInt(width.getText().toString().trim());
                        int h = Integer.parseInt(height.getText().toString().trim());
                        if (lockRatio.isChecked()) {
                            h = Math.max(1, Math.round(w * (originalHeight / (float) originalWidth)));
                        }
                        if (w < 1 || h < 1 || w > 3000 || h > 3000 || (long) w * h > 6000000L) {
                            throw new IllegalArgumentException();
                        }
                        Bitmap next = Bitmap.createScaledBitmap(editedBitmap, w, h, true);
                        if (next == null) throw new IllegalStateException("Resize failed");
                        pushPhotoUndo();
                        if (next != editedBitmap && !editedBitmap.isRecycled()) editedBitmap.recycle();
                        editedBitmap = next;
                        saveImageProject();
                        showImageEditorWithPreview(next);
                    } catch (Exception e) {
                        toast("Use dimensions up to 3000 pixels and 6 megapixels total.");
                    }
                }).show();
    }

    private void cropSquare() {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        int side = Math.min(editedBitmap.getWidth(), editedBitmap.getHeight());
        int left = (editedBitmap.getWidth() - side) / 2;
        int top = (editedBitmap.getHeight() - side) / 2;
        Bitmap next = Bitmap.createBitmap(editedBitmap, left, top, side, side);
        pushPhotoUndo();
        editedBitmap.recycle();
        editedBitmap = next;
        saveImageProject();
        showImageEditorWithPreview(next);
    }

    private void adjustBrightness(int amount) {
        if (editedBitmap == null) { toast("Choose an image first."); return; }
        Bitmap next = Bitmap.createBitmap(editedBitmap.getWidth(), editedBitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(next);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ColorMatrix matrix = new ColorMatrix(new float[]{
                1,0,0,0,amount, 0,1,0,0,amount, 0,0,1,0,amount, 0,0,0,1,0
        });
        paint.setColorFilter(new ColorMatrixColorFilter(matrix));
        canvas.drawBitmap(editedBitmap, 0, 0, paint);
        pushPhotoUndo();
        editedBitmap.recycle();
        editedBitmap = next;
        saveImageProject();
        showImageEditorWithPreview(next);
    }

    private void saveImageProject() {
        if (editedBitmap == null || editedBitmap.isRecycled()) return;
        File dir = new File(getFilesDir(), "studio-projects");
        if (!dir.exists() && !dir.mkdirs()) return;
        File target = new File(dir, "current-photo.jpg");
        File temp = new File(dir, "current-photo.tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            editedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
            out.flush();
            if (target.exists() && !target.delete()) throw new Exception("Cannot replace project");
            if (!temp.renameTo(target)) throw new Exception("Cannot save project");
        } catch (Exception e) {
            toast("Project auto-save failed.");
        }
    }

    private Bitmap loadSmallBitmap(Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        while (bounds.outWidth / sample > 1500 || bounds.outHeight / sample > 1500) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, opts);
        }
    }

    private void saveEditedImage(Uri destination, boolean png) {
        if (editedBitmap == null || editedBitmap.isRecycled()) { toast("Choose an image first."); return; }
        final Bitmap snapshot = composePhotoLayers();
        if (snapshot == null) { toast("Could not prepare image export."); return; }
        new Thread(() -> {
            File verified = null;
            try {
                verified = File.createTempFile("kaboas-photo-verified-", png ? ".png" : ".jpg", getCacheDir());
                try (OutputStream tempOut = new FileOutputStream(verified)) {
                    if (!snapshot.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG,
                            png ? 100 : 92, tempOut)) throw new Exception("Image encoder failed.");
                    tempOut.flush();
                }
                BitmapFactory.Options check = new BitmapFactory.Options();
                check.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(verified.getAbsolutePath(), check);
                if (check.outWidth != snapshot.getWidth() || check.outHeight != snapshot.getHeight()
                        || check.outWidth <= 0 || check.outHeight <= 0) {
                    throw new Exception("Exported image verification failed.");
                }
                try (InputStream in = new FileInputStream(verified);
                     OutputStream out = getContentResolver().openOutputStream(destination)) {
                    if (out == null) throw new Exception("Cannot save image.");
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.flush();
                }
                runOnUiThread(() -> toast(png ? "PNG image saved and verified." : "JPEG image saved and verified."));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Could not save image: " + e.getMessage()));
            } finally {
                if (verified != null && verified.exists()) verified.delete();
                if (!snapshot.isRecycled()) snapshot.recycle();
            }
        }, "photo-image-verified-export").start();
    }

    // ---------------- Video editor ----------------

    private void showVideoEditor() {
        currentTool = "video";
        startPage("Video Editor");
        addLabel("Import a video, preview it here, choose a trim range and export an MP4 copy.");
        videoPreview = new VideoView(this);
        videoPreview.setBackground(shape(PANEL, 16));
        MediaController controls = new MediaController(this);
        controls.setAnchorView(videoPreview);
        videoPreview.setMediaController(controls);
        body.addView(videoPreview, lp(-1, 220));
        gap(8);
        addButton("Choose video", true, () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("video/*");
            startActivityForResult(pick, 1601);
        });
        addLabel("Start time (seconds)");
        videoStart = field("0", false);
        videoStart.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        body.addView(videoStart, lp(-1, 54));
        gap(8);
        addLabel("End time (seconds)");
        videoEnd = field("10", false);
        videoEnd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        body.addView(videoEnd, lp(-1, 54));
        gap(12);
        addButton("Trim video and export MP4", true, () -> trimVideo());
        videoStatus = text("No video selected.", 13, MUTED, false);
        body.addView(videoStatus, lp(-1, 54));
    }

    private void trimVideo() {
        if (videoUri == null) { toast("Choose a video first."); return; }
        if (exporting) { toast("An export is already running."); return; }
        try {
            double start = Double.parseDouble(videoStart.getText().toString().trim());
            double end = Double.parseDouble(videoEnd.getText().toString().trim());
            if (start < 0 || end <= start) throw new IllegalArgumentException();
            long startMs = (long) (start * 1000);
            long endMs = (long) (end * 1000);
            MediaItem item = new MediaItem.Builder()
                    .setUri(videoUri)
                    .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs).setEndPositionMs(endMs).build())
                    .build();
            File dir = new File(new File(getFilesDir(), "studio-projects"), "video-edits");
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create export folder.");
            videoOutput = new File(dir, "KaboasNova-Trimmed-" + System.currentTimeMillis() + ".mp4");
            videoStatus.setText("Exporting... keep the app open.");
            exporting = true;

            transformer = new Transformer.Builder(this)
                    .experimentalSetTrimOptimizationEnabled(true)
                    .addListener(new Transformer.Listener() {
                        @Override
                        public void onCompleted(Composition composition, ExportResult result) {
                            exporting = false;
                            if (videoStatus != null) videoStatus.setText("Video trimmed. Tap Save to phone.");
                            toast("Video export completed.");
                            showSaveVideoButton();
                        }

                        @Override
                        public void onError(Composition composition, ExportResult result, ExportException exception) {
                            exporting = false;
                            if (videoStatus != null) videoStatus.setText("Export failed: " + exception.getErrorCodeName());
                            toast("Video export failed. Try a shorter or compatible video.");
                        }
                    }).build();
            transformer.start(item, videoOutput.getAbsolutePath());
        } catch (Exception e) {
            toast("Enter a valid start and end time.");
        }
    }

    private void showSaveVideoButton() {
        if (body == null || videoOutput == null) return;
        Button save = button("Save trimmed video to phone", true);
        body.addView(save, lp(-1, 52));
        save.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/mp4");
            intent.putExtra(Intent.EXTRA_TITLE, "KaboasNova-Trimmed.mp4");
            ExportAdGate.showThen(this, () -> startActivityForResult(intent, 1602));
        });
    }

    private void copyVideoTo(Uri destination) {
        new Thread(() -> {
            try (InputStream in = new FileInputStream(videoOutput);
                 OutputStream out = getContentResolver().openOutputStream(destination)) {
                if (out == null) throw new Exception("Cannot open destination.");
                byte[] buffer = new byte[32 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                runOnUiThread(() -> toast("Video saved to the selected folder."));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Could not save the exported video."));
            }
        }).start();
    }

    // ---------------- Activity results ----------------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1701) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) copyStudioExport(data.getData());
            else pendingStudioExport = null;
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == 1401) openSelectedDocument(uri, "application/pdf");
        else if (requestCode == 1402) {
            String type = getContentResolver().getType(uri);
            if (type == null) type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            openSelectedDocument(uri, type);
        } else if (requestCode == 1501) {
            imageUri = uri;
            toast("Loading image...");
            new Thread(() -> {
                try {
                    Bitmap loaded = loadSmallBitmap(uri);
                    runOnUiThread(() -> {
                        clearPhotoStack(photoUndo);
                        clearPhotoStack(photoRedo);
                        if (editedBitmap != null && !editedBitmap.isRecycled()) editedBitmap.recycle();
                        editedBitmap = loaded;
                        saveImageProject();
                        if (currentTool.equals("image")) showImageEditorWithPreview(loaded);
                        else toast("Image loaded.");
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("Could not load this image."));
                }
            }).start();
        } else if (requestCode == 1403) {
            openOfficeFile(uri, "application/vnd.openxmlformats-officedocument.presentationml.presentation");
        } else if (requestCode == 1404) {
            openOfficeFile(uri, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        } else if (requestCode == 1502) saveEditedImage(uri, "image/png".equals(getContentResolver().getType(uri))); else if (requestCode == 1503) {
            toast("Loading image layer...");
            new Thread(() -> {
                try {
                    Bitmap loaded=loadSmallBitmap(uri);
                    runOnUiThread(() -> showPhotoLayerOptions(loaded));
                } catch(Exception e) {
                    runOnUiThread(() -> toast("Could not load this image layer."));
                }
            },"photo-layer-load").start();
        }
        else if (requestCode == 1601) {
            videoUri = uri;
            if (videoPreview != null) {
                videoPreview.setVideoURI(uri);
                videoPreview.setOnPreparedListener(mp -> {
                    mp.setOnVideoSizeChangedListener((player, width, height) -> videoPreview.setBackgroundColor(Color.BLACK));
                    videoPreview.seekTo(1);
                });
            }
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            try {
                MediaMetadataRetriever metadata = new MediaMetadataRetriever();
                metadata.setDataSource(this, uri);
                String durationValue = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                metadata.release();
                long durationMs = durationValue == null ? 0L : Long.parseLong(durationValue);
                if (durationMs > 0 && videoEnd != null) {
                    videoEnd.setText(String.format(Locale.US, "%.1f", durationMs / 1000.0));
                }
            } catch (Exception ignored) {}
            if (videoStatus != null) videoStatus.setText("Video selected. End time was filled from its duration when available.");
            toast("Video selected.");
        } else if (requestCode == 1602) copyVideoTo(uri);
    }

    private void showImageEditorWithPreview(Bitmap bitmap) {
        showImageEditor();
        Bitmap composite = composePhotoLayers();
        Bitmap display = composite == null ? bitmap : composite;
        for (int i = 0; i < body.getChildCount(); i++) {
            View v = body.getChildAt(i);
            if (v instanceof ImageView) {
                setPhotoPreview((ImageView) v, display, composite != null);
                break;
            }
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (!"home".equals(currentTool)) showHome();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (photoPreviewBitmap != null && !photoPreviewBitmap.isRecycled()) {
            photoPreviewBitmap.recycle();
            photoPreviewBitmap = null;
        }
        if (editedBitmap != null && !editedBitmap.isRecycled()) {
            editedBitmap.recycle();
            editedBitmap = null;
        }
        clearPhotoStack(photoUndo);
        clearPhotoStack(photoRedo);
        super.onDestroy();
    }
}
