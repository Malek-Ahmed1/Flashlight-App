package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

// Dedicated layered raster workspace for Kaboas Nova.
public class PhotoStudioActivity extends Activity {
    private static final int BG=Color.rgb(10,16,29), PANEL=Color.rgb(22,32,51), PANEL2=Color.rgb(29,43,66), ACCENT=Color.rgb(65,180,245), WHITE=Color.rgb(242,247,255), MUTED=Color.rgb(160,178,202);
    private static final int PICK_BASE=8101, PICK_LAYER=8102, SAVE_IMAGE=8103;
    private LinearLayout root, tools, layersPanel, layerRows;
    private FrameLayout canvasFrame;
    private EditorCanvas canvasView;
    private TextView status, dimensions;
    private final ArrayList<Layer> layers=new ArrayList<>();
    private int selected=-1, brushColor=Color.WHITE, blendMode=0;
    private float brushSize=18f;
    private boolean eraser=false, editMask=false;
    private Uri pendingSave;
    private final ArrayDeque<Snapshot> undo=new ArrayDeque<>(), redo=new ArrayDeque<>();
    private File projectDir;

    private static class Layer {
        String name;
        Bitmap bitmap;
        boolean visible=true, locked=false;
        Bitmap mask;
        float opacity=1f, x=0f, y=0f, scale=1f, rotation=0f;
        int blend=0;
        Layer(String n, Bitmap b){name=n;bitmap=b;}
    }
    private static class Snapshot {
        ArrayList<Layer> data=new ArrayList<>();
        int selected;
    }

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        projectDir=new File(getFilesDir(),"photo-studio-pro");
        if(!projectDir.exists()) projectDir.mkdirs();
        loadProject();
        buildUi();
    }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private Button btn(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setAllCaps(false);b.setTextColor(WHITE);b.setPadding(dp(8),dp(4),dp(8),dp(4));b.setMinHeight(dp(44));b.setBackground(bg(primary?Color.rgb(25,105,151):PANEL2,12));return b;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void addAction(LinearLayout parent,String title,Runnable r){Button b=btn(title,false);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));parent.addView(b,p);b.setOnClickListener(v->r.run());}
    private void buildUi(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(10),dp(6),dp(10),dp(8));root.setBackgroundColor(BG);
        LinearLayout head=row(); Button back=btn("‹",false);back.setTextSize(25);head.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));back.setOnClickListener(v->finish());
        TextView title=label("PHOTO STUDIO  /  PRO WORKSPACE",16,WHITE);title.setTypeface(null,1);head.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        Button save=btn("Export",true);head.addView(save,new LinearLayout.LayoutParams(dp(84),dp(44)));save.setOnClickListener(v->exportDialog());root.addView(head);
        dimensions=label("No document • Open an image to begin",11,MUTED);root.addView(dimensions,new LinearLayout.LayoutParams(-1,dp(28)));
        canvasFrame=new FrameLayout(this);canvasFrame.setBackground(bg(Color.rgb(34,43,58),8));canvasView=new EditorCanvas(this);canvasFrame.addView(canvasView,new FrameLayout.LayoutParams(-1,-1));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,0,1);cp.setMargins(0,dp(4),0,dp(8));root.addView(canvasFrame,cp);
        HorizontalScrollView hsv=new HorizontalScrollView(this);hsv.setHorizontalScrollBarEnabled(false);tools=row();
        addAction(tools,"Open image",this::pickBase);addAction(tools,"Image layer",this::pickLayer);addAction(tools,"Text",this::addText);addAction(tools,"New layer",this::newPaintLayer);addAction(tools,"Brush",()->setTool(false));addAction(tools,"Eraser",()->setTool(true));
        hsv.addView(tools);root.addView(hsv,new LinearLayout.LayoutParams(-1,dp(54)));
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);controls.setPadding(dp(8),dp(5),dp(8),dp(5));controls.setBackground(bg(PANEL,12));
        LinearLayout r1=row();addAction(r1,"Color",this::chooseColor);addAction(r1,"Brush size −",()->brushSize=Math.max(1,brushSize-4));addAction(r1,"Brush size +",()->brushSize=Math.min(240,brushSize+4));addAction(r1,"Undo",this::undo);addAction(r1,"Redo",this::redo);controls.addView(r1);
        LinearLayout r2=row();addAction(r2,"Move layer ←",()->moveLayer(-dp(10),0));addAction(r2,"→",()->moveLayer(dp(10),0));addAction(r2,"↑",()->moveLayer(0,-dp(10)));addAction(r2,"↓",()->moveLayer(0,dp(10)));addAction(r2,"Rotate",this::rotateLayer);addAction(r2,"Fit",this::fitLayer);controls.addView(r2);
        LinearLayout r3=row();addAction(r3,"Crop square",this::cropSquare);addAction(r3,"Grayscale",()->filter(0));addAction(r3,"Invert",()->filter(1));addAction(r3,"Blur",()->filter(2));addAction(r3,"Blend mode",this::chooseBlend);controls.addView(r3);
        LinearLayout r4=row();addAction(r4,"Add mask",this::addMask);addAction(r4,"Edit mask",this::toggleMaskEdit);addAction(r4,"Scale −",()->scaleLayer(.9f));addAction(r4,"Scale +",()->scaleLayer(1.1f));addAction(r4,"Duplicate",this::duplicateLayer);addAction(r4,"Merge down",this::mergeDown);controls.addView(r4);
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        TextView lh=label("LAYERS  •  select a layer to edit its properties",12,ACCENT);root.addView(lh,new LinearLayout.LayoutParams(-1,dp(30)));
        ScrollView layerScroll=new ScrollView(this);layerScroll.setFillViewport(false);layersPanel=new LinearLayout(this);layersPanel.setOrientation(LinearLayout.VERTICAL);layerScroll.addView(layersPanel);root.addView(layerScroll,new LinearLayout.LayoutParams(-1,dp(112)));
        status=label("Ready",11,MUTED);root.addView(status,new LinearLayout.LayoutParams(-1,dp(24)));
        setContentView(root);refresh();
    }
    private void setTool(boolean erase){eraser=erase;status.setText(erase?"Eraser active • draw on selected paint layer":"Brush active • draw on selected paint layer");}
    private void pickBase(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK_BASE);}
    private void pickLayer(){if(layers.isEmpty()){toast("Open a base image first.");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK_LAYER);}
    @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(res!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        if(req==PICK_BASE||req==PICK_LAYER){try(InputStream in=getContentResolver().openInputStream(u)){Bitmap src=BitmapFactory.decodeStream(in);if(src==null)throw new Exception("Unsupported image");if(req==PICK_BASE){clearLayers();layers.add(new Layer("Background",src.copy(Bitmap.Config.ARGB_8888,true)));}else{Bitmap base=layers.get(0).bitmap;Bitmap full=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(full);float s=Math.min((float)base.getWidth()/src.getWidth(),(float)base.getHeight()/src.getHeight());float w=src.getWidth()*s,h=src.getHeight()*s;c.drawBitmap(src,null,new RectF((base.getWidth()-w)/2,(base.getHeight()-h)/2,(base.getWidth()+w)/2,(base.getHeight()+h)/2),new Paint(3));layers.add(new Layer("Image layer "+layers.size(),full));src.recycle();}selected=layers.size()-1;checkpoint();saveProject();refresh();}catch(Exception e){toast("Could not open image: "+e.getMessage());}}
        else if(req==SAVE_IMAGE)writeExport(u);
    }
    private void clearLayers(){for(Layer l:layers){if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();}layers.clear();undo.clear();redo.clear();editMask=false;}
    private void newPaintLayer(){if(layers.isEmpty()){toast("Open an image first.");return;}Bitmap b=Bitmap.createBitmap(layers.get(0).bitmap.getWidth(),layers.get(0).bitmap.getHeight(),Bitmap.Config.ARGB_8888);checkpoint();layers.add(new Layer("Paint layer "+(layers.size()),b));selected=layers.size()-1;saveProject();refresh();}
    private void addText(){if(layers.isEmpty()){toast("Open an image first.");return;}EditText input=new EditText(this);input.setHint("Text layer content");new AlertDialog.Builder(this).setTitle("Create text layer").setView(input).setPositiveButton("Create",(d,w)->{String value=input.getText().toString();if(value.trim().isEmpty())return;Bitmap base=layers.get(0).bitmap;Bitmap b=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(3);p.setColor(brushColor);p.setTextSize(Math.max(28,base.getWidth()/18f));p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));c.drawText(value,base.getWidth()*.08f,base.getHeight()*.5f,p);checkpoint();layers.add(new Layer("Text • "+value.substring(0,Math.min(16,value.length())),b));selected=layers.size()-1;saveProject();refresh();}).setNegativeButton("Cancel",null).show();}
    private void chooseColor(){String[] names={"White","Black","Red","Orange","Yellow","Green","Cyan","Blue","Purple"};int[] colors={Color.WHITE,Color.BLACK,Color.RED,0xffff9800,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,0xffaa66ff};new AlertDialog.Builder(this).setTitle("Brush color").setItems(names,(d,w)->{brushColor=colors[w];status.setText("Brush color: "+names[w]);}).show();}
    private void chooseBlend(){if(!valid())return;String[] names={"Normal","Multiply","Screen","Add","Darken","Lighten"};new AlertDialog.Builder(this).setTitle("Layer blend mode").setItems(names,(d,w)->{checkpoint();layers.get(selected).blend=w;saveProject();refresh();}).show();}
    private void filter(int type){if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Layer is locked.");return;}checkpoint();Bitmap out=Bitmap.createBitmap(l.bitmap.getWidth(),l.bitmap.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);Paint p=new Paint(3);if(type==0){ColorMatrix m=new ColorMatrix();m.setSaturation(0);p.setColorFilter(new ColorMatrixColorFilter(m));}else if(type==1){ColorMatrix m=new ColorMatrix(new float[]{-1,0,0,0,255,0,-1,0,0,255,0,0,-1,0,255,0,0,0,1,0});p.setColorFilter(new ColorMatrixColorFilter(m));}else{p.setMaskFilter(new BlurMaskFilter(5,BlurMaskFilter.Blur.NORMAL));}c.drawBitmap(l.bitmap,0,0,p);l.bitmap.recycle();l.bitmap=out;saveProject();refresh();}
    private void cropSquare(){if(layers.isEmpty())return;Bitmap base=layers.get(0).bitmap;int size=Math.min(base.getWidth(),base.getHeight());int left=(base.getWidth()-size)/2,top=(base.getHeight()-size)/2;checkpoint();for(Layer l:layers){Bitmap n=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);new Canvas(n).drawBitmap(l.bitmap,new Rect(left,top,left+size,top+size),new Rect(0,0,size,size),new Paint(3));l.bitmap.recycle();l.bitmap=n;}saveProject();refresh();}
    private void moveLayer(float x,float y){if(!valid())return;checkpoint();layers.get(selected).x+=x/layers.get(selected).bitmap.getWidth();layers.get(selected).y+=y/layers.get(selected).bitmap.getHeight();saveProject();canvasView.invalidate();}
    private void rotateLayer(){if(!valid())return;checkpoint();layers.get(selected).rotation+=90;saveProject();canvasView.invalidate();}
    private void scaleLayer(float factor){if(!valid())return;checkpoint();Layer l=layers.get(selected);l.scale=Math.max(.05f,Math.min(8f,l.scale*factor));saveProject();canvasView.invalidate();}
    private void addMask(){if(!valid())return;Layer l=layers.get(selected);if(l.mask!=null){toast("This layer already has a mask.");return;}checkpoint();l.mask=Bitmap.createBitmap(l.bitmap.getWidth(),l.bitmap.getHeight(),Bitmap.Config.ARGB_8888);l.mask.eraseColor(Color.WHITE);editMask=true;saveProject();refresh();status.setText("Layer mask created • transparent strokes hide pixels.");}
    private void toggleMaskEdit(){if(!valid())return;if(layers.get(selected).mask==null){toast("Add a layer mask first.");return;}editMask=!editMask;status.setText(editMask?"Mask editing active • Eraser hides; Brush restores":"Layer pixel editing active");}
    private void duplicateLayer(){if(!valid())return;Layer src=layers.get(selected);checkpoint();Layer n=new Layer(src.name+" copy",src.bitmap.copy(Bitmap.Config.ARGB_8888,true));n.visible=src.visible;n.opacity=src.opacity;n.x=src.x;n.y=src.y;n.scale=src.scale;n.rotation=src.rotation;n.blend=src.blend;n.locked=false;if(src.mask!=null)n.mask=src.mask.copy(Bitmap.Config.ARGB_8888,true);layers.add(selected+1,n);selected++;saveProject();refresh();}
    private void mergeDown(){if(!valid())return;if(selected<=0){toast("There is no layer below this one.");return;}Layer top=layers.get(selected),bottom=layers.get(selected-1);if(bottom.locked){toast("Unlock the lower layer before merging.");return;}checkpoint();Bitmap merged=bottom.bitmap.copy(Bitmap.Config.ARGB_8888,true);Canvas mc=new Canvas(merged);if(top.visible)drawLayer(mc,top,merged.getWidth(),merged.getHeight());bottom.bitmap.recycle();bottom.bitmap=merged;if(top.mask!=null&&!top.mask.isRecycled())top.mask.recycle();if(!top.bitmap.isRecycled())top.bitmap.recycle();layers.remove(selected);selected--;saveProject();refresh();}
    private void fitLayer(){if(!valid())return;checkpoint();Layer l=layers.get(selected);l.x=0;l.y=0;l.scale=1;l.rotation=0;saveProject();canvasView.invalidate();}
    private void checkpoint(){Snapshot s=new Snapshot();s.selected=selected;for(Layer l:layers){Layer n=new Layer(l.name,l.bitmap.copy(Bitmap.Config.ARGB_8888,true));n.visible=l.visible;n.locked=l.locked;n.opacity=l.opacity;n.x=l.x;n.y=l.y;n.scale=l.scale;n.rotation=l.rotation;n.blend=l.blend;if(l.mask!=null)n.mask=l.mask.copy(Bitmap.Config.ARGB_8888,true);s.data.add(n);}undo.addLast(s);while(undo.size()>12)dispose(undo.removeFirst());while(!redo.isEmpty())dispose(redo.removeFirst());}
    private void dispose(Snapshot s){for(Layer l:s.data){if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();}}
    private void restore(Snapshot s){clearLayers();for(Layer l:s.data)layers.add(l);selected=Math.min(s.selected,layers.size()-1);saveProject();refresh();}
    private void undo(){if(undo.isEmpty()){toast("Nothing to undo.");return;}redo.addLast(snapshotNow());restore(undo.removeLast());}
    private void redo(){if(redo.isEmpty()){toast("Nothing to redo.");return;}undo.addLast(snapshotNow());restore(redo.removeLast());}
    private Snapshot snapshotNow(){Snapshot s=new Snapshot();s.selected=selected;for(Layer l:layers){Layer n=new Layer(l.name,l.bitmap.copy(Bitmap.Config.ARGB_8888,true));n.visible=l.visible;n.locked=l.locked;n.opacity=l.opacity;n.x=l.x;n.y=l.y;n.scale=l.scale;n.rotation=l.rotation;n.blend=l.blend;if(l.mask!=null)n.mask=l.mask.copy(Bitmap.Config.ARGB_8888,true);s.data.add(n);}return s;}
    private boolean valid(){if(selected<0||selected>=layers.size()){toast("Select a layer first.");return false;}return true;}
    private void refresh(){if(canvasView!=null)canvasView.invalidate();if(dimensions!=null&&!layers.isEmpty()){Bitmap b=layers.get(0).bitmap;dimensions.setText(b.getWidth()+" × "+b.getHeight()+" px   •   "+layers.size()+" layers");}if(layersPanel==null)return;layersPanel.removeAllViews();for(int i=layers.size()-1;i>=0;i--){final int index=i;Layer l=layers.get(i);LinearLayout line=row();line.setPadding(dp(6),dp(2),dp(6),dp(2));line.setBackground(bg(i==selected?Color.rgb(31,69,96):PANEL,8));TextView name=label((l.visible?"◉ ":"○ ")+l.name+(l.locked?" 🔒":""),12,i==selected?WHITE:MUTED);line.addView(name,new LinearLayout.LayoutParams(0,dp(38),1));name.setOnClickListener(v->{selected=index;refresh();});Button eye=btn(l.visible?"Hide":"Show",false);line.addView(eye,new LinearLayout.LayoutParams(dp(56),dp(36)));eye.setOnClickListener(v->{checkpoint();l.visible=!l.visible;saveProject();refresh();});Button up=btn("↑",false);line.addView(up,new LinearLayout.LayoutParams(dp(42),dp(36)));up.setOnClickListener(v->{if(index<layers.size()-1){checkpoint();Collections.swap(layers,index,index+1);selected=index+1;saveProject();refresh();}});Button del=btn("×",false);line.addView(del,new LinearLayout.LayoutParams(dp(42),dp(36)));del.setOnClickListener(v->{if(layers.size()==1){toast("A document must keep one layer.");return;}checkpoint();Layer gone=layers.remove(index);gone.bitmap.recycle();selected=Math.max(0,Math.min(layers.size()-1,selected));saveProject();refresh();});layersPanel.addView(line);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)line.getLayoutParams();p.height=dp(42);p.bottomMargin=dp(3);line.setLayoutParams(p);}
        if(validQuiet()){Layer l=layers.get(selected);LinearLayout props=row();TextView op=label("Opacity "+Math.round(l.opacity*100)+"%",11,WHITE);props.addView(op,new LinearLayout.LayoutParams(dp(90),dp(38)));SeekBar bar=new SeekBar(this);bar.setMax(100);bar.setProgress((int)(l.opacity*100));props.addView(bar,new LinearLayout.LayoutParams(0,dp(38),1));bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){boolean saved;public void onStartTrackingTouch(SeekBar s){if(!saved){checkpoint();saved=true;}}public void onStopTrackingTouch(SeekBar s){saveProject();}public void onProgressChanged(SeekBar s,int v,boolean user){l.opacity=v/100f;op.setText("Opacity "+v+"%");canvasView.invalidate();}});Button lock=btn(l.locked?"Unlock":"Lock",false);props.addView(lock,new LinearLayout.LayoutParams(dp(70),dp(38)));lock.setOnClickListener(v->{l.locked=!l.locked;saveProject();refresh();});layersPanel.addView(props);}}
    private boolean validQuiet(){return selected>=0&&selected<layers.size();}
    private void saveProject(){if(layers.isEmpty())return;try{JSONArray arr=new JSONArray();for(int i=0;i<layers.size();i++){Layer l=layers.get(i);String fn="layer-"+i+".png";File tmp=new File(projectDir,fn+".tmp"),dst=new File(projectDir,fn);try(FileOutputStream o=new FileOutputStream(tmp)){l.bitmap.compress(Bitmap.CompressFormat.PNG,100,o);}if(dst.exists())dst.delete();tmp.renameTo(dst);JSONObject j=new JSONObject();j.put("file",fn);j.put("name",l.name);j.put("visible",l.visible);j.put("locked",l.locked);j.put("opacity",l.opacity);j.put("x",l.x);j.put("y",l.y);j.put("scale",l.scale);j.put("rotation",l.rotation);j.put("blend",l.blend);if(l.mask!=null){String mf="mask-"+i+".png";try(FileOutputStream mo=new FileOutputStream(new File(projectDir,mf))){l.mask.compress(Bitmap.CompressFormat.PNG,100,mo);}j.put("mask",mf);}arr.put(j);}File f=new File(projectDir,"project.json.tmp");try(FileOutputStream o=new FileOutputStream(f)){o.write(arr.toString().getBytes("UTF-8"));}File target=new File(projectDir,"project.json");if(target.exists())target.delete();f.renameTo(target);status.setText("Project auto-saved • "+layers.size()+" editable layers");}catch(Exception e){status.setText("Project save failed: "+e.getMessage());}}
    private void loadProject(){File f=new File(projectDir,"project.json");if(!f.exists())return;try{JSONArray a=new JSONArray(new String(readAll(new FileInputStream(f)),"UTF-8"));for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);Bitmap b=BitmapFactory.decodeFile(new File(projectDir,j.getString("file")).getAbsolutePath());if(b==null)continue;Layer l=new Layer(j.optString("name","Layer"),b);l.visible=j.optBoolean("visible",true);l.locked=j.optBoolean("locked",false);l.opacity=(float)j.optDouble("opacity",1);l.x=(float)j.optDouble("x",0);l.y=(float)j.optDouble("y",0);l.scale=(float)j.optDouble("scale",1);l.rotation=(float)j.optDouble("rotation",0);l.blend=j.optInt("blend",0);String mf=j.optString("mask","");if(!mf.isEmpty())l.mask=BitmapFactory.decodeFile(new File(projectDir,mf).getAbsolutePath());layers.add(l);}selected=layers.size()-1;}catch(Exception e){layers.clear();}}
    private byte[] readAll(InputStream in)throws Exception{try(InputStream x=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] q=new byte[16384];int n;while((n=x.read(q))!=-1)b.write(q,0,n);return b.toByteArray();}}
    private Bitmap maskedBitmap(Layer l){Bitmap b=l.bitmap.copy(Bitmap.Config.ARGB_8888,true);if(l.mask!=null){Canvas mc=new Canvas(b);Paint mp=new Paint(3);mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));mc.drawBitmap(l.mask,0,0,mp);}return b;}
    private void drawLayer(Canvas c,Layer l,int width,int height){Bitmap b=maskedBitmap(l);Paint p=new Paint(3);p.setAlpha(Math.round(l.opacity*255));if(l.blend>0){PorterDuff.Mode[] modes={PorterDuff.Mode.SRC_OVER,PorterDuff.Mode.MULTIPLY,PorterDuff.Mode.SCREEN,PorterDuff.Mode.ADD,PorterDuff.Mode.DARKEN,PorterDuff.Mode.LIGHTEN};p.setXfermode(new PorterDuffXfermode(modes[Math.min(l.blend,modes.length-1)]));}float cx=width*(.5f+l.x),cy=height*(.5f+l.y);c.save();c.translate(cx,cy);c.rotate(l.rotation);c.scale(l.scale,l.scale);c.translate(-width/2f,-height/2f);c.drawBitmap(b,0,0,p);c.restore();b.recycle();}
    private Bitmap composite(){if(layers.isEmpty())return null;Bitmap base=layers.get(0).bitmap;Bitmap out=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);for(Layer l:layers)if(l.visible)drawLayer(c,l,out.getWidth(),out.getHeight());return out;}
    private void exportDialog(){if(layers.isEmpty()){toast("Open an image first.");return;}String[] f={"PNG • transparency","JPEG • high quality"};new AlertDialog.Builder(this).setTitle("Export composite image").setItems(f,(d,w)->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(w==0?"image/png":"image/jpeg");i.putExtra(Intent.EXTRA_TITLE,w==0?"KaboasNova-Artwork.png":"KaboasNova-Artwork.jpg");ExportAdGate.showThen(this,()->startActivityForResult(i,SAVE_IMAGE));}).show();}
    private void writeExport(Uri uri){Bitmap b=composite();if(b==null)return;boolean png="image/png".equals(getContentResolver().getType(uri));new Thread(()->{try(OutputStream o=getContentResolver().openOutputStream(uri)){if(o==null)throw new Exception("Destination unavailable");if(!b.compress(png?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,png?100:94,o))throw new Exception("Encoding failed");runOnUiThread(()->toast("Image exported successfully."));}catch(Exception e){runOnUiThread(()->toast("Export failed: "+e.getMessage()));}finally{b.recycle();}}).start();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private class EditorCanvas extends View {
        private final Paint p=new Paint(3);private float lastX,lastY;private boolean drawing=false;
        EditorCanvas(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(35,43,57));if(layers.isEmpty()){p.setColor(MUTED);p.setTextSize(dp(16));c.drawText("Open an image to create a project",dp(18),getHeight()/2f,p);return;}Bitmap b=layers.get(0).bitmap;float scale=Math.min((float)getWidth()/b.getWidth(),(float)getHeight()/b.getHeight());float w=b.getWidth()*scale,h=b.getHeight()*scale,left=(getWidth()-w)/2,top=(getHeight()-h)/2;p.setColor(0xff657286);for(int y=0;y<getHeight();y+=dp(20))for(int x=0;x<getWidth();x+=dp(20))if(((x/dp(20))+(y/dp(20)))%2==0)c.drawRect(x,y,x+dp(20),y+dp(20),p);c.save();c.translate(left,top);c.scale(scale,scale);for(Layer l:layers)if(l.visible)drawLayer(c,l,b.getWidth(),b.getHeight());c.restore();}
        @Override public boolean onTouchEvent(android.view.MotionEvent e){if(layers.isEmpty()||!validQuiet())return false;Layer l=layers.get(selected);if(l.locked)return false;float sc=Math.min((float)getWidth()/l.bitmap.getWidth(),(float)getHeight()/l.bitmap.getHeight());float left=(getWidth()-l.bitmap.getWidth()*sc)/2,top=(getHeight()-l.bitmap.getHeight()*sc)/2;float x=(e.getX()-left)/sc,y=(e.getY()-top)/sc;switch(e.getAction()){case MotionEvent.ACTION_DOWN:if(l==layers.get(0)&&layers.size()>1){status.setText("Tip: create/select a transparent paint layer before drawing.");}checkpoint();lastX=x;lastY=y;drawing=true;return true;case MotionEvent.ACTION_MOVE:if(drawing){Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;Canvas cc=new Canvas(target);Paint q=new Paint(3);q.setColor((editMask?Color.WHITE:brushColor));q.setStrokeWidth(brushSize);q.setStrokeCap(Paint.Cap.ROUND);q.setStrokeJoin(Paint.Join.ROUND);q.setStyle(Paint.Style.STROKE);if(eraser)q.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));cc.drawLine(lastX,lastY,x,y,q);lastX=x;lastY=y;invalidate();}return true;case MotionEvent.ACTION_UP:drawing=false;saveProject();invalidate();return true;}return true;}
    }
    @Override public void onBackPressed(){new AlertDialog.Builder(this).setMessage("Your project is automatically saved. Leave Photo Studio?").setPositiveButton("Leave",(d,w)->finish()).setNegativeButton("Stay",null).show();}
    @Override protected void onDestroy(){for(Snapshot s:undo)dispose(s);for(Snapshot s:redo)dispose(s);super.onDestroy();}
}
