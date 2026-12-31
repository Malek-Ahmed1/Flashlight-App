package com.kaboasnova.flashlight;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class DocxReaderActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,16,29));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(18,18,18,18);
        root.setBackgroundColor(Color.rgb(10,16,29));
        TextView title=new TextView(this); title.setText("Document Reader"); title.setTextSize(21);
        title.setTextColor(Color.WHITE); title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title,new LinearLayout.LayoutParams(-1,54));
        ScrollView scroll=new ScrollView(this);
        TextView content=new TextView(this); content.setTextColor(Color.rgb(242,247,255));
        content.setTextSize(16); content.setLineSpacing(5,1.0f); content.setPadding(8,12,8,30);
        scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        try { content.setText(readDocx(getIntent().getData())); }
        catch(Exception e) { Toast.makeText(this,"Could not read this DOCX file.",Toast.LENGTH_LONG).show(); finish(); }
    }
    private String readDocx(Uri uri) throws Exception {
        StringBuilder result=new StringBuilder();
        try(InputStream raw=getContentResolver().openInputStream(uri);
            ZipInputStream zip=new ZipInputStream(raw)) {
            ZipEntry entry;
            boolean found=false;
            while((entry=zip.getNextEntry())!=null) {
                if("word/document.xml".equals(entry.getName())) {
                    found=true;
                    XmlPullParser parser=Xml.newPullParser();
                    parser.setInput(zip,"UTF-8");
                    int event=parser.getEventType();
                    boolean inText=false;
                    while(event!=XmlPullParser.END_DOCUMENT) {
                        if(event==XmlPullParser.START_TAG) {
                            String name=parser.getName();
                            if("t".equals(name)) inText=true;
                            if("p".equals(name) && result.length()>0) result.append("\n\n");
                            if("tab".equals(name)) result.append("    ");
                            if("br".equals(name)) result.append("\n");
                        } else if(event==XmlPullParser.TEXT && inText) {
                            result.append(parser.getText());
                        } else if(event==XmlPullParser.END_TAG && "t".equals(parser.getName())) {
                            inText=false;
                        }
                        event=parser.next();
                    }
                    break;
                }
            }
            if(!found) throw new Exception("Missing document.xml");
        }
        if(result.length()==0) return "This document contains no readable text.";
        return result.toString();
    }
}