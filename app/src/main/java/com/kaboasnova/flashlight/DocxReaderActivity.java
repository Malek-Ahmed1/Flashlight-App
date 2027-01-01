package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;
import java.io.InputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class DocxReaderActivity extends Activity {
    private EditText content;
    private static final int SAVE_DOCX=91;
    private File sourceDocxFile;
    private volatile boolean saving;

    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(LanguageManager.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,16,29));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(18,18,18,18);
        root.setBackgroundColor(Color.rgb(10,16,29));
        TextView title=new TextView(this); title.setText(LanguageManager.t(this, "DOCX Text Editor")); title.setTextSize(21);
        title.setTextColor(Color.WHITE); title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title,new LinearLayout.LayoutParams(-1,48));
        TextView warning=new TextView(this);
        warning.setText(LanguageManager.t(this, "Text edits keep the original document package, tables and images. Inline formatting may change within edited paragraphs."));
        warning.setTextColor(Color.rgb(255,190,120)); warning.setTextSize(12);
        root.addView(warning,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);
        content=new EditText(this); content.setTextColor(Color.rgb(242,247,255));
        content.setHint(LanguageManager.t(this, "Document text")); content.setTextSize(16);
        content.setGravity(Gravity.TOP|Gravity.START); content.setPadding(8,12,8,30);
        content.setMinLines(10);
        scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button find=new Button(this); find.setText(LanguageManager.t(this, "Find text"));
        styleActionButton(find);
        root.addView(find,new LinearLayout.LayoutParams(-1,48));
        find.setOnClickListener(v -> findDocumentText());
        Button replace=new Button(this); replace.setText(LanguageManager.t(this, "Replace all"));
        styleActionButton(replace);
        root.addView(replace,new LinearLayout.LayoutParams(-1,48));
        replace.setOnClickListener(v -> replaceDocumentTextFromEditor());
        Button save=new Button(this); save.setText(LanguageManager.t(this, "Save edited DOCX copy"));
        styleActionButton(save);
        root.addView(save,new LinearLayout.LayoutParams(-1,56));
        save.setOnClickListener(v -> {
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            intent.putExtra(Intent.EXTRA_TITLE,"KaboasNova-Edited.docx");
            ExportAdGate.showThen(this, () -> startActivityForResult(intent,SAVE_DOCX));
        });
        setContentView(root);
        try {
            sourceDocxFile=new File(getCacheDir(),"docx-source-"+System.currentTimeMillis()+".docx");
            try(InputStream in=getContentResolver().openInputStream(getIntent().getData()); FileOutputStream out=new FileOutputStream(sourceDocxFile)){
                if(in==null) throw new Exception("Cannot open DOCX");
                byte[] buffer=new byte[8192]; int n; while((n=in.read(buffer))!=-1) out.write(buffer,0,n);
            }
            content.setText(readDocx(sourceDocxFile));
        } catch(Exception e) { Toast.makeText(this,LanguageManager.t(this, "Could not read this DOCX file."),Toast.LENGTH_LONG).show(); finish(); }
    }

    private void styleActionButton(Button button) {
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(13);
        button.setMinHeight(0);
        button.setPadding(12,6,12,6);
        GradientDrawable background=new GradientDrawable();
        background.setColor(Color.rgb(29,43,66));
        background.setCornerRadius(16);
        background.setStroke(1,Color.rgb(55,83,115));
        button.setBackground(background);
    }

    private void findDocumentText() {
        EditText query = new EditText(this);
        query.setSingleLine(true);
        query.setHint("Text to find");
        new AlertDialog.Builder(this).setTitle("Find in document").setView(query)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Find", (dialog, which) -> {
                    String value = query.getText().toString();
                    if (value.isEmpty()) { Toast.makeText(this, "Enter text to find.", Toast.LENGTH_SHORT).show(); return; }
                    String source = content.getText().toString();
                    int start = source.toLowerCase(java.util.Locale.ROOT).indexOf(value.toLowerCase(java.util.Locale.ROOT));
                    if (start < 0) {
                        Toast.makeText(this, "No matching text found.", Toast.LENGTH_SHORT).show();
                    } else {
                        content.requestFocus();
                        content.setSelection(start, start + value.length());
                        Toast.makeText(this, "Match selected.", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void replaceDocumentTextFromEditor() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(20, 8, 20, 4);
        EditText find = new EditText(this);
        find.setSingleLine(true);
        find.setHint("Text to find");
        EditText replacement = new EditText(this);
        replacement.setSingleLine(true);
        replacement.setHint("Replace with");
        form.addView(find, new LinearLayout.LayoutParams(-1, 52));
        form.addView(replacement, new LinearLayout.LayoutParams(-1, 52));
        new AlertDialog.Builder(this).setTitle("Replace all occurrences").setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Replace", (dialog, which) -> {
                    String target = find.getText().toString();
                    if (target.isEmpty()) { Toast.makeText(this, "Enter text to replace.", Toast.LENGTH_SHORT).show(); return; }
                    String original = content.getText().toString();
                    int count = (original.length() - original.replace(target, "").length()) / target.length();
                    if (count == 0) { Toast.makeText(this, "No matching text found.", Toast.LENGTH_SHORT).show(); return; }
                    content.setText(original.replace(target, replacement.getText().toString()));
                    Toast.makeText(this, count + " replacement(s) made.", Toast.LENGTH_SHORT).show();
                }).show();
    }

    private String readDocx(File file) throws Exception {
        StringBuilder result=new StringBuilder();
        try(InputStream raw=new FileInputStream(file);
            ZipInputStream zip=new ZipInputStream(raw)) {
            ZipEntry entry; boolean found=false;
            while((entry=zip.getNextEntry())!=null) {
                if("word/document.xml".equals(entry.getName())) {
                    found=true;
                    XmlPullParser parser=Xml.newPullParser();
                    parser.setInput(zip,"UTF-8");
                    int event=parser.getEventType(); boolean inText=false;
                    while(event!=XmlPullParser.END_DOCUMENT) {
                        if(event==XmlPullParser.START_TAG) {
                            String name=parser.getName();
                            if("t".equals(name)) inText=true;
                            if("p".equals(name) && result.length()>0) result.append("\n");
                            if("tab".equals(name)) result.append("    ");
                            if("br".equals(name)) result.append("\n");
                        } else if(event==XmlPullParser.TEXT && inText) result.append(parser.getText());
                        else if(event==XmlPullParser.END_TAG && "t".equals(parser.getName())) inText=false;
                        event=parser.next();
                    }
                    break;
                }
            }
            if(!found) throw new Exception("Missing document.xml");
        }
        return result.toString();
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=SAVE_DOCX || resultCode!=RESULT_OK || data==null || data.getData()==null) return;
        final Uri target=data.getData();
        final String editedText=content.getText().toString();
        saving=true;
        new Thread(() -> {
            try(OutputStream raw=getContentResolver().openOutputStream(target)) {
                if(raw==null) throw new Exception("Cannot create output file");
                try(ZipOutputStream zip=new ZipOutputStream(raw);
                    ZipInputStream input=new ZipInputStream(new FileInputStream(sourceDocxFile))) {
                    ZipEntry entry;
                    byte[] buffer=new byte[8192];
                    boolean replaced=false;
                    while((entry=input.getNextEntry())!=null) {
                        String name=entry.getName();
                        ZipEntry copy=new ZipEntry(name);
                        if(entry.getTime()>=0) copy.setTime(entry.getTime());
                        zip.putNextEntry(copy);
                        if("word/document.xml".equals(name)) {
                            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                            int n;
                            while((n=input.read(buffer))!=-1) bytes.write(buffer,0,n);
                            String xml=new String(bytes.toByteArray(),"UTF-8");
                            zip.write(replaceDocumentText(xml,editedText).getBytes("UTF-8"));
                            replaced=true;
                        } else {
                            int n;
                            while((n=input.read(buffer))!=-1) zip.write(buffer,0,n);
                        }
                        zip.closeEntry();
                        input.closeEntry();
                    }
                    if(!replaced) throw new Exception("Missing document.xml");
                    zip.finish();
                }
                runOnUiThread(() -> Toast.makeText(this,LanguageManager.t(this,"Edited DOCX saved with original assets."),Toast.LENGTH_LONG).show());
            } catch(Exception e) {
                runOnUiThread(() -> Toast.makeText(this,"Could not save DOCX: "+e.getMessage(),Toast.LENGTH_LONG).show());
            } finally {
                saving=false;
                if(isFinishing() && sourceDocxFile!=null && sourceDocxFile.exists()) sourceDocxFile.delete();
            }
        },"docx-preserving-save").start();
    }

    private String replaceDocumentText(String xml,String editedText) {
        String[] lines=editedText.split("\\n",-1);
        Pattern paragraphPattern=Pattern.compile("(?s)<w:p(?:\\s[^>]*)?>.*?</w:p>");
        Pattern textPattern=Pattern.compile("(?s)(<w:t(?:\\s[^>]*)?>)(.*?)(</w:t>)");
        Matcher paragraphs=paragraphPattern.matcher(xml);
        StringBuffer output=new StringBuffer();
        int index=0;
        while(paragraphs.find()) {
            String paragraph=paragraphs.group();
            String line=index<lines.length?lines[index]:"";
            Matcher texts=textPattern.matcher(paragraph);
            java.util.ArrayList<String[]> runs=new java.util.ArrayList<>();
            java.util.ArrayList<Integer> weights=new java.util.ArrayList<>();
            while(texts.find()) {
                String original=unescapeXml(texts.group(2));
                runs.add(new String[]{texts.group(1),texts.group(3),original});
                weights.add(original.length());
            }
            String updated=paragraph;
            if(!runs.isEmpty()) {
                int total=0;
                for(Integer weight:weights) total+=weight;
                int cursor=0;
                StringBuffer rebuilt=new StringBuffer();
                Matcher originalRuns=textPattern.matcher(paragraph);
                int runIndex=0;
                while(originalRuns.find()) {
                    int end;
                    if(runIndex==runs.size()-1) end=line.length();
                    else if(total==0) end=runIndex==0?line.length():cursor;
                    else end=Math.min(line.length(),cursor+(int)Math.round((double)line.length()*weights.get(runIndex)/total));
                    if(end<cursor) end=cursor;
                    String value=line.substring(cursor,end);
                    cursor=end;
                    String opening=runs.get(runIndex)[0];
                    if((value.startsWith(" ") || value.endsWith(" ")) && !opening.contains("xml:space=")) {
                        opening=opening.substring(0,opening.length()-1)+" xml:space=\"preserve\">";
                    }
                    String replacement=opening+escapeXml(value)+runs.get(runIndex)[1];
                    originalRuns.appendReplacement(rebuilt,Matcher.quoteReplacement(replacement));
                    runIndex++;
                }
                originalRuns.appendTail(rebuilt);
                updated=rebuilt.toString();
            } else if(!line.isEmpty()) {
                updated=updated.replace("</w:p>","<w:r><w:t xml:space=\"preserve\">"+escapeXml(line)+"</w:t></w:r></w:p>");
            }
            paragraphs.appendReplacement(output,Matcher.quoteReplacement(updated));
            index++;
        }
        paragraphs.appendTail(output);
        String result=output.toString();
        if(lines.length>index) {
            StringBuilder extra=new StringBuilder();
            for(int i=index;i<lines.length;i++) {
                extra.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(escapeXml(lines[i]))
                        .append("</w:t></w:r></w:p>");
            }
            result=result.replace("</w:body>",extra+"</w:body>");
        }
        return result;
    }

    private String unescapeXml(String value) {
        return value.replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"")
                .replace("&apos;","'").replace("&amp;","&");
    }

    @Override protected void onDestroy() {
        if(!saving && sourceDocxFile!=null && sourceDocxFile.exists()) sourceDocxFile.delete();
        super.onDestroy();
    }

    private void addEntry(ZipOutputStream zip,String name,String value) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes("UTF-8"));
        zip.closeEntry();
    }

    private String escapeXml(String value) {
        return value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
                .replace("\"","&quot;").replace("'","&apos;");
    }
}