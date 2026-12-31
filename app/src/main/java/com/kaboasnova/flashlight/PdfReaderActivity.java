package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Matrix;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.net.Uri;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

public class PdfReaderActivity extends Activity {
    private static final int CREATE_ANNOTATED_PDF = 7412;
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private int pageIndex = 0;
    private ImageView pageImage;
    private TextView pageLabel;
    private PdfRenderer.Page openedPage;
    private Bitmap currentBitmap;
    private float zoom = 1.0f;
    private AnnotationView annotationView;
    private String drawMode = "pen";
    private final Map<Integer, ArrayList<AnnotationView.Stroke>> pageAnnotations = new HashMap<>();

    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(LanguageManager.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,16,29));
        getWindow().setNavigationBarColor(Color.rgb(10,16,29));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(8,8,8,8);
        root.setBackgroundColor(Color.rgb(10,16,29));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        Button prev = button("Previous"), next = button("Next");
        pageLabel = new TextView(this); pageLabel.setTextColor(Color.WHITE); pageLabel.setGravity(Gravity.CENTER);
        bar.addView(prev,new LinearLayout.LayoutParams(0,48,1));
        bar.addView(pageLabel,new LinearLayout.LayoutParams(0,48,1));
        bar.addView(next,new LinearLayout.LayoutParams(0,48,1));
        root.addView(bar);
        LinearLayout zoomBar=new LinearLayout(this); zoomBar.setGravity(Gravity.CENTER);
        Button zoomOut=button("−"), zoomIn=button("+"), jump=button("Go to page");
        zoomBar.addView(zoomOut,new LinearLayout.LayoutParams(0,46,1));
        zoomBar.addView(jump,new LinearLayout.LayoutParams(0,46,2));
        zoomBar.addView(zoomIn,new LinearLayout.LayoutParams(0,46,1));
        root.addView(zoomBar);
        LinearLayout editBar=new LinearLayout(this); editBar.setGravity(Gravity.CENTER);
        Button pen=button("Pen"), highlight=button("Highlight"), clear=button("Clear"), export=button("Export PDF");
        editBar.addView(pen,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(highlight,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(clear,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(export,new LinearLayout.LayoutParams(0,46,1.35f));
        root.addView(editBar);
        pageImage = new ImageView(this);
        pageImage.setAdjustViewBounds(true);
        pageImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        annotationView = new AnnotationView();
        FrameLayout pageFrame = new FrameLayout(this);
        pageFrame.addView(pageImage,new FrameLayout.LayoutParams(-1,-2));
        pageFrame.addView(annotationView,new FrameLayout.LayoutParams(-1,-1));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(pageFrame,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        prev.setOnClickListener(v -> renderPage(pageIndex-1));
        next.setOnClickListener(v -> renderPage(pageIndex+1));
        zoomOut.setOnClickListener(v -> { zoom=Math.max(0.65f,zoom-0.2f); renderPage(pageIndex); });
        zoomIn.setOnClickListener(v -> { zoom=Math.min(2.2f,zoom+0.2f); renderPage(pageIndex); });
        jump.setOnClickListener(v -> askPageNumber());
        pageLabel.setOnClickListener(v -> askPageNumber());
        pen.setOnClickListener(v -> { drawMode="pen"; annotationView.setMode(drawMode); toast("Pen mode"); });
        highlight.setOnClickListener(v -> { drawMode="highlight"; annotationView.setMode(drawMode); toast("Highlight mode"); });
        clear.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Clear annotations on this page?")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->annotationView.clear()).show());
        export.setOnClickListener(v -> chooseExportLocation());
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
    private Button button(String text){ Button b=new Button(this); b.setText(LanguageManager.t(this,text)); return b; }
    private void toast(String text){ Toast.makeText(this,LanguageManager.t(this,text),Toast.LENGTH_SHORT).show(); }

    private void renderPage(int index) {
        if(renderer==null || index<0 || index>=renderer.getPageCount()) return;
        try {
            if(openedPage!=null){ annotationView.savePage(pageIndex); openedPage.close(); openedPage=null; }
            openedPage=renderer.openPage(index);
            int maxWidth=Math.min(getResources().getDisplayMetrics().widthPixels-24,1200);
            float scale=((float)maxWidth/(float)openedPage.getWidth())*zoom;
            int width=Math.max(1,(int)(openedPage.getWidth()*scale));
            int height=Math.max(1,(int)(openedPage.getHeight()*scale));
            while ((long)width * (long)height > 3000000L) { width=Math.max(1,width*3/4); height=Math.max(1,height*3/4); }
            if(currentBitmap!=null && !currentBitmap.isRecycled()) currentBitmap.recycle();
            currentBitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            currentBitmap.eraseColor(Color.WHITE);
            openedPage.render(currentBitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            pageImage.setImageBitmap(currentBitmap);
            pageIndex=index;
            annotationView.loadPage(index);
            pageLabel.setText((index+1)+" / "+renderer.getPageCount());
            annotationView.requestLayout();
            annotationView.invalidate();
        } catch(Exception e) {
            toast("Page could not be rendered.");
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
                    catch(Exception e) { toast("Enter a valid page number."); }
                }).show();
    }

    private void chooseExportLocation() {
        if(renderer==null) return;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE,"annotated-document.pdf");
        startActivityForResult(intent,CREATE_ANNOTATED_PDF);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=CREATE_ANNOTATED_PDF || resultCode!=RESULT_OK || data==null || data.getData()==null) return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData())) {
            if(out==null) throw new Exception("Cannot create output");
            writeAnnotatedPdf(out);
            toast("Annotated PDF saved.");
        } catch(Exception e) {
            toast("Could not save annotated PDF.");
        }
    }

    private void writeAnnotatedPdf(OutputStream output) throws Exception {
        PdfDocument document=new PdfDocument();
        try {
            for(int i=0;i<renderer.getPageCount();i++) {
                PdfRenderer.Page source=renderer.openPage(i);
                Bitmap bitmap=null;
                try {
                    int width=Math.min(source.getWidth(),1200);
                    int height=Math.max(1,(int)(source.getHeight()*(width/(float)source.getWidth())));
                    while((long)width*height>2500000L){width=width*3/4;height=height*3/4;}
                    bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    source.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                    PdfDocument.PageInfo info=new PdfDocument.PageInfo.Builder(width,height,i+1).create();
                    PdfDocument.Page page=document.startPage(info);
                    page.getCanvas().drawBitmap(bitmap,0,0,null);
                    ArrayList<AnnotationView.Stroke> pageStrokes=pageAnnotations.get(i);
                    if(pageStrokes!=null) annotationView.drawScaled(page.getCanvas(),width,height,pageStrokes);
                    document.finishPage(page);
                } finally {
                    if(bitmap!=null && !bitmap.isRecycled()) bitmap.recycle();
                    source.close();
                }
            }
            document.writeTo(output);
            output.flush();
        } finally { document.close(); }
    }

    private class AnnotationView extends View {
        private class Stroke { Path path; Paint paint; Stroke(Path p,Paint c){path=p;paint=c;} }
        private final List<Stroke> strokes=new ArrayList<>();
        void savePage(int index){ pageAnnotations.put(index,new ArrayList<>(strokes)); }
        void loadPage(int index){ strokes.clear(); ArrayList<Stroke> saved=pageAnnotations.get(index); if(saved!=null)strokes.addAll(saved); activePath=null; invalidate(); }
        private Path activePath;
        private Paint activePaint;
        private String mode="pen";
        private final Paint previewPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        AnnotationView(){ super(PdfReaderActivity.this); setLayerType(View.LAYER_TYPE_SOFTWARE,null); }
        void setMode(String value){mode=value;}
        void clear(){strokes.clear();pageAnnotations.remove(pageIndex);activePath=null;invalidate();}
        private Paint makePaint(){
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
            if("highlight".equals(mode)){p.setColor(0x66FFE45C);p.setStrokeWidth(24f);}
            else {p.setColor(Color.RED);p.setStrokeWidth(4.5f);}
            return p;
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            for(Stroke s:strokes) canvas.drawPath(s.path,s.paint);
            if(activePath!=null) canvas.drawPath(activePath,activePaint);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            float x=event.getX(),y=event.getY();
            if(event.getAction()==MotionEvent.ACTION_DOWN){activePath=new Path();activePath.moveTo(x,y);activePaint=makePaint();invalidate();return true;}
            if(event.getAction()==MotionEvent.ACTION_MOVE){if(activePath!=null){activePath.lineTo(x,y);invalidate();}return true;}
            if(event.getAction()==MotionEvent.ACTION_UP){if(activePath!=null){activePath.lineTo(x,y);strokes.add(new Stroke(activePath,activePaint));activePath=null;activePaint=null;invalidate();}return true;}
            return true;
        }
        void drawScaled(Canvas target,int targetWidth,int targetHeight,List<Stroke> pageStrokes){
            if(getWidth()<=0||getHeight()<=0)return;
            Matrix matrix=new Matrix();
            matrix.setScale(targetWidth/(float)getWidth(),targetHeight/(float)getHeight());
            for(Stroke s:pageStrokes){Path scaled=new Path();s.path.transform(matrix,scaled);Paint p=new Paint(s.paint);p.setStrokeWidth(s.paint.getStrokeWidth()*targetWidth/(float)getWidth());target.drawPath(scaled,p);}
        }
    }

    @Override protected void onDestroy(){
        if(openedPage!=null) openedPage.close();
        if(currentBitmap!=null && !currentBitmap.isRecycled()) currentBitmap.recycle();
        if(renderer!=null) renderer.close();
        if(descriptor!=null) try{descriptor.close();}catch(Exception ignored){}
        super.onDestroy();
    }
}
