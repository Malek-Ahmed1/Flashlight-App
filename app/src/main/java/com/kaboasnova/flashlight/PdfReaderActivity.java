package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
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
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import com.tom_roush.pdfbox.text.PDFTextStripper;

public class PdfReaderActivity extends Activity {
    private static final int CREATE_ANNOTATED_PDF = 7412;
    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private File sourcePdfFile;
    private int pageIndex = 0;
    private ImageView pageImage;
    private FrameLayout pageFrame;
    private android.widget.HorizontalScrollView horizontalPageScroll;
    private ScrollView pageScroll;
    private TextView pageLabel;
    private PdfRenderer.Page openedPage;
    private Bitmap currentBitmap;
    private float zoom = 1.0f;
    private AnnotationView annotationView;
    private String drawMode = "scroll";
    private final Map<Integer, ArrayList<AnnotationView.Stroke>> pageAnnotations = new HashMap<>();
    private final Map<Integer, ArrayList<PdfComment>> pageComments = new HashMap<>();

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
        Button findText=button("Find text in PDF");
        root.addView(findText,new LinearLayout.LayoutParams(-1,42));
        findText.setOnClickListener(v->searchPdfText());
        LinearLayout editBar=new LinearLayout(this); editBar.setGravity(Gravity.CENTER);
        Button scrollMode=button("Scroll"), pen=button("Pen"), highlight=button("Highlight"), undo=button("Undo"), clear=button("Clear"), export=button("Export PDF");
        editBar.addView(scrollMode,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(pen,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(highlight,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(undo,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(clear,new LinearLayout.LayoutParams(0,46,1));
        editBar.addView(export,new LinearLayout.LayoutParams(0,46,1.25f));
        root.addView(editBar);
        Button comment=button("Comment on page");
        root.addView(comment,new LinearLayout.LayoutParams(-1,44));
        comment.setOnClickListener(v->{drawMode="comment";annotationView.setMode(drawMode);toast("Tap the page where the comment should appear.");});
        pageImage = new ImageView(this);
        pageImage.setAdjustViewBounds(false);
        pageImage.setScaleType(ImageView.ScaleType.FIT_XY);
        annotationView = new AnnotationView();
        annotationView.setMode(drawMode);
        annotationView.setClickable(true);
        pageFrame = new FrameLayout(this);
        pageFrame.addView(pageImage,new FrameLayout.LayoutParams(-2,-2));
        pageFrame.addView(annotationView,new FrameLayout.LayoutParams(-2,-2));
        horizontalPageScroll=new VerticalFriendlyHorizontalScrollView(this);
        horizontalPageScroll.setFillViewport(false);
        horizontalPageScroll.addView(pageFrame,new android.widget.HorizontalScrollView.LayoutParams(-2,-2));
        pageScroll = new ScrollView(this);
        pageScroll.addView(horizontalPageScroll,new ScrollView.LayoutParams(-1,-2));
        root.addView(pageScroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        prev.setOnClickListener(v -> renderPage(pageIndex-1));
        next.setOnClickListener(v -> renderPage(pageIndex+1));
        zoomOut.setOnClickListener(v -> { zoom=Math.max(0.65f,zoom-0.2f); renderPage(pageIndex); });
        zoomIn.setOnClickListener(v -> { zoom=Math.min(2.2f,zoom+0.2f); renderPage(pageIndex); });
        jump.setOnClickListener(v -> askPageNumber());
        pageLabel.setOnClickListener(v -> askPageNumber());
        scrollMode.setOnClickListener(v -> { drawMode="scroll"; annotationView.setMode(drawMode); toast("Scroll mode: swipe the page."); });
        pen.setOnClickListener(v -> { drawMode="pen"; annotationView.setMode(drawMode); toast("Pen mode"); });
        highlight.setOnClickListener(v -> { drawMode="highlight"; annotationView.setMode(drawMode); toast("Highlight mode"); });
        undo.setOnClickListener(v -> annotationView.undoLastStroke());
        clear.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Clear annotations on this page?")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->annotationView.clear()).show());
        export.setOnClickListener(v -> chooseExportLocation());
        Uri uri=getIntent().getData();
        if(uri==null){ finish(); return; }
        try {
            sourcePdfFile=new File(getCacheDir(),"pdf-source-"+System.currentTimeMillis()+".pdf");
            try(InputStream in=getContentResolver().openInputStream(uri); FileOutputStream copy=new FileOutputStream(sourcePdfFile)){
                if(in==null) throw new Exception("Cannot open PDF");
                byte[] buffer=new byte[8192]; int count;
                while((count=in.read(buffer))!=-1) copy.write(buffer,0,count);
                copy.flush();
            }
            descriptor=ParcelFileDescriptor.open(sourcePdfFile,ParcelFileDescriptor.MODE_READ_ONLY);
            PDFBoxResourceLoader.init(getApplicationContext());
            renderer=new PdfRenderer(descriptor);
            renderPage(0);
        } catch(Exception e) {
            Toast.makeText(this,LanguageManager.t(this, "Unable to read this PDF."),Toast.LENGTH_LONG).show();
            finish();
        }
    }
    private Button button(String text){
        Button b=new Button(this);
        b.setText(LanguageManager.t(this,text));
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.rgb(242,247,255));
        b.setMinHeight(0);
        b.setPadding(8,4,8,4);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(Color.rgb(29,43,66));
        bg.setCornerRadius(18);
        bg.setStroke(1,Color.rgb(55,83,115));
        b.setBackground(bg);
        return b;
    }

    private class VerticalFriendlyHorizontalScrollView extends android.widget.HorizontalScrollView {
        private float downX, downY;
        VerticalFriendlyHorizontalScrollView(android.content.Context context){ super(context); }
        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){ downX=event.getX(); downY=event.getY(); }
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
                float dx=Math.abs(event.getX()-downX), dy=Math.abs(event.getY()-downY);
                if(dy>dx) return false;
                if(dx>dy && getParent()!=null) getParent().requestDisallowInterceptTouchEvent(true);
            }
            return super.onInterceptTouchEvent(event);
        }
    }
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
            pageImage.setLayoutParams(new FrameLayout.LayoutParams(width,height));
            annotationView.setLayoutParams(new FrameLayout.LayoutParams(width,height));
            pageFrame.setLayoutParams(new android.widget.HorizontalScrollView.LayoutParams(width,height));
            pageIndex=index;
            annotationView.loadPage(index);
            pageScroll.post(()->pageScroll.scrollTo(0,0));
            horizontalPageScroll.post(()->horizontalPageScroll.scrollTo(0,0));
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

    private void searchPdfText() {
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setHint("Search words or phrase");
        new AlertDialog.Builder(this).setTitle("Find in PDF").setView(input)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Search",(dialog,which)->{
                    String query=input.getText().toString().trim();
                    if(query.isEmpty()){toast("Enter a word to search.");return;}
                    statusSearch(query);
                }).show();
    }

    private void statusSearch(String query) {
        toast("Searching document...");
        new Thread(()->{
            ArrayList<Integer> matches=new ArrayList<>();
            try(PDDocument document=PDDocument.load(sourcePdfFile)){
                PDFTextStripper stripper=new PDFTextStripper();
                for(int i=1;i<=document.getNumberOfPages();i++){
                    stripper.setStartPage(i);stripper.setEndPage(i);
                    String text=stripper.getText(document);
                    if(text!=null&&text.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))matches.add(i);
                }
                runOnUiThread(()->{
                    if(matches.isEmpty()){toast("No matching text found.");return;}
                    renderPage(matches.get(0)-1);
                    StringBuilder pages=new StringBuilder();
                    for(int i=0;i<matches.size();i++){if(i>0)pages.append(", ");pages.append(matches.get(i));}
                    new AlertDialog.Builder(this).setTitle("Search results")
                            .setMessage("Found on page(s): "+pages)
                            .setPositiveButton("Open first result",null).show();
                });
            }catch(Exception e){runOnUiThread(()->toast("Could not search this PDF."));}
        },"pdf-text-search").start();
    }

    private void chooseExportLocation() {
        if(renderer==null) return;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE,"annotated-document.pdf");
        ExportAdGate.showThen(this, () -> startActivityForResult(intent,CREATE_ANNOTATED_PDF));
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=CREATE_ANNOTATED_PDF || resultCode!=RESULT_OK || data==null || data.getData()==null) return;
        final Uri target=data.getData();
        annotationView.savePage(pageIndex);
        new Thread(() -> {
            File verifiedFile=null;
            try {
                verifiedFile=File.createTempFile("kaboas-pdf-verified-",".pdf",getCacheDir());
                try(OutputStream tempOut=new FileOutputStream(verifiedFile)) {
                    writeAnnotatedPdf(tempOut);
                }
                int expectedPages;
                try(PDDocument check=PDDocument.load(verifiedFile)) {
                    expectedPages=check.getNumberOfPages();
                    if(expectedPages<1) throw new Exception("The exported PDF has no pages.");
                }
                try(InputStream in=new java.io.FileInputStream(verifiedFile);
                    OutputStream out=getContentResolver().openOutputStream(target)) {
                    if(out==null) throw new Exception("Cannot create output");
                    byte[] buffer=new byte[16384];
                    int count;
                    while((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                    out.flush();
                }
                final int pageCount=expectedPages;
                runOnUiThread(() -> toast("PDF exported and verified ("+pageCount+" pages)."));
            } catch(Exception e) {
                runOnUiThread(() -> toast("PDF export or verification failed: "+e.getMessage()));
            } finally {
                if(verifiedFile!=null && verifiedFile.exists()) verifiedFile.delete();
            }
        },"pdf-verified-export").start();
    }

    private void writeAnnotatedPdf(OutputStream output) throws Exception {
        annotationView.savePage(pageIndex);
        try(PDDocument document=PDDocument.load(sourcePdfFile)){
            PDExtendedGraphicsState highlightState=new PDExtendedGraphicsState();
            highlightState.setStrokingAlphaConstant(0.42f);
            PDExtendedGraphicsState normalState=new PDExtendedGraphicsState();
            normalState.setStrokingAlphaConstant(1f);
            for(int i=0;i<document.getNumberOfPages();i++){
                PDPage page=document.getPage(i);
                ArrayList<AnnotationView.Stroke> pageStrokes=pageAnnotations.get(i);
                ArrayList<PdfComment> comments=pageComments.get(i);
                if((pageStrokes==null || pageStrokes.isEmpty()) && (comments==null || comments.isEmpty())) continue;
                PDRectangle crop=page.getCropBox();
                float pageWidth=crop.getWidth();
                float pageHeight=crop.getHeight();
                float pageLeft=crop.getLowerLeftX();
                float pageBottom=crop.getLowerLeftY();
                int rotation=((page.getRotation()%360)+360)%360;
                float displayWidth=(rotation==90||rotation==270)?pageHeight:pageWidth;
                try(PDPageContentStream stream=new PDPageContentStream(document,page,PDPageContentStream.AppendMode.APPEND,true,true)){
                    if(pageStrokes!=null) for(AnnotationView.Stroke stroke:pageStrokes){
                        if(stroke.points.size()<2) continue;
                        if(stroke.highlight){
                            stream.setGraphicsStateParameters(highlightState);
                            stream.setStrokingColor(255,218,45);
                            stream.setLineWidth(Math.max(5f,stroke.widthFraction*displayWidth));
                        }else{
                            stream.setGraphicsStateParameters(normalState);
                            stream.setStrokingColor(225,35,45);
                            stream.setLineWidth(Math.max(1.2f,stroke.widthFraction*displayWidth));
                        }
                        stream.setLineCapStyle(1);
                        stream.setLineJoinStyle(1);
                        PointF first=stroke.points.get(0);
                        PointF mapped=mapToPdf(first.x,first.y,rotation,pageLeft,pageBottom,pageWidth,pageHeight);
                        stream.moveTo(mapped.x,mapped.y);
                        for(int p=1;p<stroke.points.size();p++){
                            PointF point=stroke.points.get(p);
                            mapped=mapToPdf(point.x,point.y,rotation,pageLeft,pageBottom,pageWidth,pageHeight);
                            stream.lineTo(mapped.x,mapped.y);
                        }
                        stream.stroke();
                    }
                }
                if(comments!=null) for(PdfComment comment:comments) {
                    PointF anchor=mapToPdf(comment.x,comment.y,rotation,pageLeft,pageBottom,pageWidth,pageHeight);
                    PDAnnotationText note=new PDAnnotationText();
                    note.setContents(comment.text);
                    note.setOpen(false);
                    note.setRectangle(new PDRectangle(anchor.x,anchor.y,24f,24f));
                    page.getAnnotations().add(note);
                }
            }
            document.save(output);
            output.flush();
        }
    }

    private static class PdfComment {
        final float x,y;
        final String text;
        PdfComment(float x,float y,String text){this.x=x;this.y=y;this.text=text;}
    }

    private void promptComment() {
        EditText input=new EditText(this);
        input.setHint("Write a comment");
        new AlertDialog.Builder(this).setTitle("Add PDF comment").setView(input)
                .setNegativeButton("Cancel",(d,w)->{drawMode="pen";annotationView.setMode(drawMode);})
                .setPositiveButton("Add",(d,w)->{
                    String value=input.getText().toString().trim();
                    if(!value.isEmpty()){
                        ArrayList<PdfComment> list=pageComments.get(pageIndex);
                        if(list==null){list=new ArrayList<>();pageComments.put(pageIndex,list);}
                        list.add(new PdfComment(annotationView.lastX,annotationView.lastY,value));
                        annotationView.invalidate();
                    }
                    drawMode="pen";annotationView.setMode(drawMode);
                }).show();
    }

    private PointF mapToPdf(float x,float y,int rotation,float left,float bottom,float width,float height) {
        switch(rotation) {
            case 90: return new PointF(left+y*width,bottom+x*height);
            case 180: return new PointF(left+(1f-x)*width,bottom+y*height);
            case 270: return new PointF(left+(1f-y)*width,bottom+(1f-x)*height);
            default: return new PointF(left+x*width,bottom+(1f-y)*height);
        }
    }

    private class AnnotationView extends View {
        class Stroke {
            final ArrayList<PointF> points=new ArrayList<>();
            final boolean highlight;
            final float widthFraction;
            Stroke(boolean isHighlight,float width){highlight=isHighlight;widthFraction=width;}
        }
        private final ArrayList<Stroke> strokes=new ArrayList<>();
        private Stroke activeStroke;
        private String mode="pen";
        float lastX=0.08f,lastY=0.08f;
        AnnotationView(){super(PdfReaderActivity.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void savePage(int index){pageAnnotations.put(index,new ArrayList<>(strokes));}
        void loadPage(int index){strokes.clear();ArrayList<Stroke> saved=pageAnnotations.get(index);if(saved!=null)strokes.addAll(saved);activeStroke=null;invalidate();}
        void setMode(String value){mode=value;invalidate();}
        private void disallowParentIntercept(boolean disallow) {
            android.view.ViewParent parent = getParent();
            while (parent != null) {
                parent.requestDisallowInterceptTouchEvent(disallow);
                parent = parent.getParent();
            }
        }
        void undoLastStroke(){
            if(activeStroke!=null){activeStroke=null;invalidate();return;}
            if(!strokes.isEmpty()){
                strokes.remove(strokes.size()-1);
                savePage(pageIndex);
                invalidate();
                toast("Last annotation stroke undone.");
                return;
            }
            ArrayList<PdfComment> comments=pageComments.get(pageIndex);
            if(comments!=null&&!comments.isEmpty()){
                comments.remove(comments.size()-1);
                if(comments.isEmpty())pageComments.remove(pageIndex);
                invalidate();
                toast("Last PDF comment undone.");
                return;
            }
            toast("There is no annotation to undo.");
        }
        void clear(){strokes.clear();pageAnnotations.remove(pageIndex);pageComments.remove(pageIndex);activeStroke=null;invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            for(Stroke stroke:strokes) drawStroke(canvas,stroke);
            if(activeStroke!=null) drawStroke(canvas,activeStroke);
            ArrayList<PdfComment> comments=pageComments.get(pageIndex);
            if(comments!=null) {
                Paint marker=new Paint(Paint.ANTI_ALIAS_FLAG);marker.setColor(0xFFFFD54F);marker.setStyle(Paint.Style.FILL);
                Paint letter=new Paint(Paint.ANTI_ALIAS_FLAG);letter.setColor(Color.BLACK);letter.setTextSize(18f);letter.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                for(PdfComment note:comments){float x=note.x*getWidth(),y=note.y*getHeight();canvas.drawCircle(x,y,13f,marker);canvas.drawText("C",x-5f,y+6f,letter);}
            }
        }
        private void drawStroke(Canvas canvas,Stroke stroke){
            if(stroke.points.size()<2)return;
            Path path=new Path();
            PointF first=stroke.points.get(0);
            path.moveTo(first.x*getWidth(),first.y*getHeight());
            for(int i=1;i<stroke.points.size();i++){PointF point=stroke.points.get(i);path.lineTo(point.x*getWidth(),point.y*getHeight());}
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(stroke.highlight?0x70FFE45C:Color.RED);
            paint.setStrokeWidth(Math.max(2f,stroke.widthFraction*getWidth()));
            canvas.drawPath(path,paint);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            if ("scroll".equals(mode)) return false;
            int action = event.getActionMasked();
            float x=Math.max(0f,Math.min(1f,event.getX()/Math.max(1f,getWidth())));
            float y=Math.max(0f,Math.min(1f,event.getY()/Math.max(1f,getHeight())));
            if (action == MotionEvent.ACTION_DOWN) disallowParentIntercept(true);
            if("comment".equals(mode)){
                if(action==MotionEvent.ACTION_UP){lastX=x;lastY=y;post(()->promptComment());disallowParentIntercept(false);}
                else if(action==MotionEvent.ACTION_CANCEL) disallowParentIntercept(false);
                return true;
            }
            if(action==MotionEvent.ACTION_DOWN){
                activeStroke=new Stroke("highlight".equals(mode),("highlight".equals(mode)?24f:6f)/Math.max(1f,getWidth()));
                activeStroke.points.add(new PointF(x,y));invalidate();return true;
            }
            if(action==MotionEvent.ACTION_MOVE){
                if(activeStroke!=null){activeStroke.points.add(new PointF(x,y));invalidate();}return true;
            }
            if(action==MotionEvent.ACTION_UP){
                if(activeStroke!=null){activeStroke.points.add(new PointF(x,y));strokes.add(activeStroke);activeStroke=null;savePage(pageIndex);invalidate();}
                disallowParentIntercept(false);
                return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){
                activeStroke=null;
                invalidate();
                disallowParentIntercept(false);
                return true;
            }
            return true;
        }
    }

    @Override protected void onDestroy(){
        if(openedPage!=null) openedPage.close();
        if(currentBitmap!=null && !currentBitmap.isRecycled()) currentBitmap.recycle();
        if(renderer!=null) renderer.close();
        if(descriptor!=null) try{descriptor.close();}catch(Exception ignored){}
        if(sourcePdfFile!=null && sourcePdfFile.exists()) sourcePdfFile.delete();
        super.onDestroy();
    }
}
