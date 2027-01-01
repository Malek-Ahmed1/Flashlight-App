package com.kaboasnova.flashlight;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;

public class PdfToolsActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LanguageManager.wrap(base));
    }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private static final int PICK_PDFS=5101;
    private static final int SAVE_PDF=5102;
    private final ArrayList<Uri> selected=new ArrayList<>();
    private TextView selectionLabel;
    private TextView status;
    private EditText pageRange;
    private EditText pageOrder;
    private String pendingOperation="merge";

    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(LanguageManager.wrap(base));}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
        getWindow().setStatusBarColor(Color.rgb(10,16,29));
        getWindow().setNavigationBarColor(Color.rgb(10,16,29));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(18),dp(18),dp(18));
        root.setBackgroundColor(Color.rgb(10,16,29));
        TextView title=new TextView(this);
        title.setText(LanguageManager.t(this, "PDF ORGANIZER"));
        title.setTextColor(Color.WHITE);title.setTextSize(22);title.setGravity(Gravity.CENTER);
        root.addView(title,new LinearLayout.LayoutParams(-1,dp(56)));
        TextView intro=new TextView(this);
        intro.setText(LanguageManager.t(this, "Merge several PDFs or extract a page range into a new PDF. Original files are not changed."));
        intro.setLineSpacing(dp(2), 1f);
        intro.setTextColor(Color.LTGRAY);intro.setGravity(Gravity.CENTER);
        root.addView(intro,new LinearLayout.LayoutParams(-1,dp(82)));
        Button choose=button("Select PDF files");
        root.addView(choose,new LinearLayout.LayoutParams(-1,dp(54)));
        choose.setOnClickListener(v->pickPdfs());
        selectionLabel=new TextView(this);selectionLabel.setTextColor(Color.WHITE);
        selectionLabel.setText("No PDF selected.");
        root.addView(selectionLabel,new LinearLayout.LayoutParams(-1,dp(56)));
        Button merge=button("Merge selected PDFs");
        root.addView(merge,new LinearLayout.LayoutParams(-1,dp(54)));
        merge.setOnClickListener(v->beginSave("merge"));
        TextView splitTitle=new TextView(this);splitTitle.setText(LanguageManager.t(this, "Split / extract pages from the first selected PDF"));
        splitTitle.setTextColor(Color.rgb(115,177,255));splitTitle.setPadding(0,dp(18),0,dp(6));
        root.addView(splitTitle,new LinearLayout.LayoutParams(-1,-2));
        pageRange=new EditText(this);
        pageRange.setSingleLine(true);pageRange.setTextColor(Color.WHITE);
        pageRange.setHintTextColor(Color.GRAY);pageRange.setHint(LanguageManager.t(this, "Page range, e.g. 2-5"));
        pageRange.setTextSize(16);
        root.addView(pageRange,new LinearLayout.LayoutParams(-1,dp(54)));
        Button split=button("Extract page range");
        root.addView(split,new LinearLayout.LayoutParams(-1,dp(54)));
        split.setOnClickListener(v->beginSave("split"));
        TextView reorderTitle=new TextView(this);
        reorderTitle.setText(LanguageManager.t(this, "Reorder all pages (example: 3,1,2,4)"));
        reorderTitle.setTextColor(Color.rgb(115,177,255));reorderTitle.setPadding(0,dp(14),0,dp(6));
        root.addView(reorderTitle,new LinearLayout.LayoutParams(-1,-2));
        pageOrder=new EditText(this);pageOrder.setSingleLine(true);pageOrder.setTextColor(Color.WHITE);
        pageOrder.setHintTextColor(Color.GRAY);pageOrder.setHint(LanguageManager.t(this, "3,1,2,4"));
        root.addView(pageOrder,new LinearLayout.LayoutParams(-1,dp(54)));
        Button reorder=button("Reorder pages and export");
        root.addView(reorder,new LinearLayout.LayoutParams(-1,dp(54)));
        reorder.setOnClickListener(v->beginSave("reorder"));
        Button rotate=button("Rotate selected PDF pages 90°");
        root.addView(rotate,new LinearLayout.LayoutParams(-1,dp(54)));
        rotate.setOnClickListener(v->beginSave("rotate"));
        status=new TextView(this);status.setTextColor(Color.LTGRAY);status.setGravity(Gravity.CENTER);
        root.addView(status,new LinearLayout.LayoutParams(-1,dp(64)));
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        refreshSelection();
    }

    private Button button(String label){Button b=new Button(this);b.setText(LanguageManager.t(this,label));b.setAllCaps(false);return b;}

    private void pickPdfs(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);pick.setType("application/pdf");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        startActivityForResult(pick,PICK_PDFS);
    }

    private void refreshSelection(){
        selectionLabel.setText(selected.size()+" PDF file(s) selected.");
    }

    private void beginSave(String operation){
        if(selected.isEmpty()){toast("Select a PDF first.");return;}
        if("merge".equals(operation)&&selected.size()<2){toast("Select at least two PDFs to merge.");return;}
        if("split".equals(operation)){
            String range=pageRange.getText().toString().trim();
            if(!range.matches("\\d+\\s*-\\s*\\d+")){toast("Enter a page range such as 2-5.");return;}
        }
        if("reorder".equals(operation)){
            if(selected.size()!=1){toast("Select exactly one PDF to reorder.");return;}
            String order=pageOrder.getText().toString().trim();
            if(order.isEmpty()||!order.matches("[0-9,\\s]+")){toast("Enter page order such as 3,1,2,4.");return;}
        }
        if("rotate".equals(operation)&&selected.size()!=1){toast("Select exactly one PDF to rotate.");return;}
        pendingOperation=operation;
        Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        save.addCategory(Intent.CATEGORY_OPENABLE);save.setType("application/pdf");
        String outputName="merge".equals(operation)?"KaboasNova-Merged.pdf":"reorder".equals(operation)?"KaboasNova-Reordered.pdf":"rotate".equals(operation)?"KaboasNova-Rotated.pdf":"KaboasNova-Extracted.pdf";
        save.putExtra(Intent.EXTRA_TITLE,outputName);
        ExportAdGate.showThen(this, () -> startActivityForResult(save,SAVE_PDF));
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(resultCode!=RESULT_OK||data==null)return;
        if(requestCode==PICK_PDFS){
            selected.clear();
            if(data.getClipData()!=null){
                for(int i=0;i<data.getClipData().getItemCount();i++) addUri(data.getClipData().getItemAt(i).getUri());
            }else if(data.getData()!=null)addUri(data.getData());
            refreshSelection();
        }else if(requestCode==SAVE_PDF&&data.getData()!=null){
            Uri destination=data.getData();
            String operation=pendingOperation;
            String range=pageRange.getText().toString().trim();
            String order=pageOrder.getText().toString().trim();
            ArrayList<Uri> inputs=new ArrayList<>(selected);
            status.setText(LanguageManager.t(this, "Processing PDF files..."));
            new Thread(()->process(destination,operation,range,order,inputs),"pdf-organizer").start();
        }
    }

    private void addUri(Uri uri){
        if(uri==null||selected.contains(uri))return;
        selected.add(uri);
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
    }

    private File copyToCache(Uri uri,int index)throws Exception{
        File file=new File(getCacheDir(),"pdf-tool-"+System.currentTimeMillis()+"-"+index+".pdf");
        try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(file)){
            if(in==null)throw new Exception("Cannot read selected PDF");
            byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }
        return file;
    }

    private void process(Uri destination,String operation,String rangeText,String orderText,ArrayList<Uri> inputs){
        ArrayList<File> tempFiles=new ArrayList<>();
        try(OutputStream out=getContentResolver().openOutputStream(destination)){
            if(out==null)throw new Exception("Cannot open destination");
            for(int i=0;i<inputs.size();i++)tempFiles.add(copyToCache(inputs.get(i),i));
            if("merge".equals(operation)){
                PDFMergerUtility merger=new PDFMergerUtility();
                for(File file:tempFiles)merger.addSource(file);
                merger.setDestinationStream(out);
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly());
            }else if("split".equals(operation)){
                String[] parts=rangeText.split("-");
                int first=Integer.parseInt(parts[0].trim());
                int last=Integer.parseInt(parts[1].trim());
                try(PDDocument source=PDDocument.load(tempFiles.get(0));PDDocument extracted=new PDDocument()){
                    if(first<1||last<first||last>source.getNumberOfPages())throw new Exception("Page range is outside this PDF.");
                    for(int i=first-1;i<last;i++)extracted.importPage(source.getPage(i));
                    extracted.save(out);
                }
            }else if("rotate".equals(operation)){
                try(PDDocument document=PDDocument.load(tempFiles.get(0))){
                    for(int i=0;i<document.getNumberOfPages();i++){
                        com.tom_roush.pdfbox.pdmodel.PDPage page=document.getPage(i);
                        page.setRotation((page.getRotation()+90)%360);
                    }
                    document.save(out);
                }
            }else{
                try(PDDocument source=PDDocument.load(tempFiles.get(0));PDDocument reordered=new PDDocument()){
                    String[] numbers=orderText.split(",");
                    if(numbers.length!=source.getNumberOfPages())throw new Exception("Enter every page number exactly once.");
                    java.util.HashSet<Integer> used=new java.util.HashSet<>();
                    for(String raw:numbers){
                        int number=Integer.parseInt(raw.trim());
                        if(number<1||number>source.getNumberOfPages()||!used.add(number))throw new Exception("Page order must contain each page once.");
                        reordered.importPage(source.getPage(number-1));
                    }
                    reordered.save(out);
                }
            }
            runOnUiThread(()->{status.setText("PDF saved successfully.");toast("PDF operation completed.");});
        }catch(Exception e){
            runOnUiThread(()->{status.setText("PDF operation failed.");toast("Could not process PDF: "+e.getMessage());});
        }finally{
            for(File file:tempFiles)if(file.exists())file.delete();
        }
    }

    private void toast(String message){Toast.makeText(this,LanguageManager.t(this,message),Toast.LENGTH_LONG).show();}
}