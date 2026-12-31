package com.kaboasnova.flashlight;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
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
        Button save=new Button(this); save.setText(LanguageManager.t(this, "Save edited DOCX copy"));
        root.addView(save,new LinearLayout.LayoutParams(-1,56));
        save.setOnClickListener(v -> {
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            intent.putExtra(Intent.EXTRA_TITLE,"KaboasNova-Edited.docx");
            startActivityForResult(intent,SAVE_DOCX);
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
        try(OutputStream raw=getContentResolver().openOutputStream(data.getData());
            ZipOutputStream zip=new ZipOutputStream(raw)) {
            if(raw==null) throw new Exception("Cannot create output file");
            addEntry(zip,"[Content_Types].xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"+
                    "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"+
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"+
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"+
                    "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"+
                    "</Types>");
            addEntry(zip,"_rels/.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"+
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"+
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"+
                    "</Relationships>");
            StringBuilder xml=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
            xml.append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>");
            String[] paragraphs=content.getText().toString().split("\\n",-1);
            for(String paragraph:paragraphs) {
                xml.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(escapeXml(paragraph))
                        .append("</w:t></w:r></w:p>");
            }
            xml.append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>");
            xml.append("</w:body></w:document>");
            addEntry(zip,"word/document.xml",xml.toString());
            zip.finish();
            Toast.makeText(this,LanguageManager.t(this, "Edited DOCX copy saved."),Toast.LENGTH_LONG).show();
        } catch(Exception e) {
            Toast.makeText(this,"Could not save DOCX: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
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