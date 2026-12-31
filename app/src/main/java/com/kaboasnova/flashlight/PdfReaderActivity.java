package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;

public class PdfReaderActivity extends Activity {
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private int pageIndex = 0;
    private ImageView pageImage;
    private TextView pageLabel;
    private PdfRenderer.Page openedPage;
    private Bitmap currentBitmap;
    private float zoom = 1.0f;

    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(LanguageManager.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,16,29));
        getWindow().setNavigationBarColor(Color.rgb(10,16,29));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12,12,12,12);
        root.setBackgroundColor(Color.rgb(10,16,29));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        Button prev = new Button(this); prev.setText(LanguageManager.t(this, "Previous"));
        Button next = new Button(this); next.setText(LanguageManager.t(this, "Next"));
        pageLabel = new TextView(this); pageLabel.setTextColor(Color.WHITE);
        pageLabel.setGravity(Gravity.CENTER);
        bar.addView(prev,new LinearLayout.LayoutParams(0,52,1));
        bar.addView(pageLabel,new LinearLayout.LayoutParams(0,52,1));
        bar.addView(next,new LinearLayout.LayoutParams(0,52,1));
        root.addView(bar);
        LinearLayout zoomBar=new LinearLayout(this);
        zoomBar.setGravity(Gravity.CENTER);
        Button zoomOut=new Button(this); zoomOut.setText(LanguageManager.t(this, "−"));
        Button zoomIn=new Button(this); zoomIn.setText(LanguageManager.t(this, "+"));
        Button jump=new Button(this); jump.setText(LanguageManager.t(this, "Go to page"));
        zoomBar.addView(zoomOut,new LinearLayout.LayoutParams(0,48,1));
        zoomBar.addView(jump,new LinearLayout.LayoutParams(0,48,2));
        zoomBar.addView(zoomIn,new LinearLayout.LayoutParams(0,48,1));
        root.addView(zoomBar);
        pageImage = new ImageView(this);
        pageImage.setAdjustViewBounds(true);
        pageImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(pageImage,new android.widget.ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        prev.setOnClickListener(v -> renderPage(pageIndex-1));
        next.setOnClickListener(v -> renderPage(pageIndex+1));
        zoomOut.setOnClickListener(v -> { zoom=Math.max(0.65f,zoom-0.2f); renderPage(pageIndex); });
        zoomIn.setOnClickListener(v -> { zoom=Math.min(2.2f,zoom+0.2f); renderPage(pageIndex); });
        jump.setOnClickListener(v -> askPageNumber());
        pageLabel.setOnClickListener(v -> askPageNumber());
        Uri uri=getIntent().getData();
        if(uri==null){ finish(); return; }
        try {
            descriptor=getContentResolver().openFileDescriptor(uri,"r");
            if(descriptor==null) throw new Exception("Cannot open PDF");
            renderer=new PdfRenderer(descriptor);
            renderPage(0);
        } catch(Exception e) {
            Toast.makeText(this,LanguageManager.t(this, "Unable to read this PDF."),Toast.LENGTH_LONG).show();
            finish();
        }
    }
    private void renderPage(int index) {
        if(renderer==null || index<0 || index>=renderer.getPageCount()) return;
        try {
            if(openedPage!=null){openedPage.close();openedPage=null;}
            openedPage=renderer.openPage(index);
            int maxWidth=Math.min(getResources().getDisplayMetrics().widthPixels-32,1400);
            float scale=((float)maxWidth/(float)openedPage.getWidth())*zoom;
            int width=Math.max(1,(int)(openedPage.getWidth()*scale));
            int height=Math.max(1,(int)(openedPage.getHeight()*scale));
            while ((long)width * (long)height > 4000000L) { width=Math.max(1,width*3/4); height=Math.max(1,height*3/4); }
            if(currentBitmap!=null && !currentBitmap.isRecycled()) currentBitmap.recycle();
            currentBitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            currentBitmap.eraseColor(Color.WHITE);
            openedPage.render(currentBitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            pageImage.setImageBitmap(currentBitmap);
            pageIndex=index;
            pageLabel.setText((index+1)+" / "+renderer.getPageCount());
        } catch(Exception e) {
            Toast.makeText(this,LanguageManager.t(this, "Page could not be rendered."),Toast.LENGTH_SHORT).show();
        }
    }
    private void askPageNumber() {
        if(renderer==null) return;
        EditText input=new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 - "+renderer.getPageCount());
        new AlertDialog.Builder(this).setTitle(LanguageManager.t(this, "Go to page")).setView(input)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Open",(dialog,which)->{
                    try { int page=Integer.parseInt(input.getText().toString().trim())-1; renderPage(page); }
                    catch(Exception e) { Toast.makeText(this,LanguageManager.t(this, "Enter a valid page number."),Toast.LENGTH_SHORT).show(); }
                }).show();
    }

    @Override protected void onDestroy(){
        if(openedPage!=null) openedPage.close();
        if(currentBitmap!=null && !currentBitmap.isRecycled()) currentBitmap.recycle();
        if(renderer!=null) renderer.close();
        if(descriptor!=null) try{descriptor.close();}catch(Exception ignored){}
        super.onDestroy();
    }
}