package com.kaboasnova.flashlight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.content.Context;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

// Dedicated layered raster workspace for Kaboas Nova.
public class PhotoStudioActivity extends Activity {
    private static final int BG=Color.rgb(10,16,29), PANEL=Color.rgb(22,32,51), PANEL2=Color.rgb(29,43,66), ACCENT=Color.rgb(65,180,245), WHITE=Color.rgb(242,247,255), MUTED=Color.rgb(160,178,202);
    private static final int PICK_BASE=8101, PICK_LAYER=8102, SAVE_IMAGE=8103, PICK_AI_RESULT=8104;
    private LinearLayout root, tools, layersPanel, layerRows;
    private FrameLayout canvasFrame;
    private EditorCanvas canvasView;
    private TextView status, dimensions;
    private final ArrayList<Layer> layers=new ArrayList<>();
    private int selected=-1, brushColor=Color.WHITE, blendMode=0;
    private float brushSize=18f, brushOpacity=1f, brushHardness=100f, brushSpacing=18f, selectionFeather=0f;
    private Bitmap refinedSelectionMask, strokeBefore;
    private int[] quickSelectionPixels;
    private float quickBrushSize=54f, toneExposure=.35f, smudgeR,smudgeG,smudgeB;
    private boolean quickStrokeActive=false, smudgeLoaded=false;
    private int paintMode=0, brushPreset=0;
    private boolean freeLassoMode=false, magneticLassoMode=false, fuzzyArmed=false, quickSelect=false;
    private float fuzzyTolerance=24f;
    private final ArrayList<PointF> freeLassoPoints=new ArrayList<>();
    private boolean eraser=false, editMask=false, selectionMode=false, selecting=false, ellipseSelection=false, cloneMode=false, cloneDrawing=false, gradientMode=false, eyedropperArmed=false;
    private boolean cloneSourceSet=false;
    private float cloneSourceX,cloneSourceY,cloneOffsetX,cloneOffsetY,gradientStartX,gradientStartY;
    private Bitmap cloneSnapshot;
    private RectF selection;
    private Path selectionPath;
    private boolean polygonSelectionMode=false, selectionInverted=false;
    private final ArrayList<PointF> polygonPoints=new ArrayList<>();
    private float selectionStartX, selectionStartY, shapeStartX, shapeStartY;
    private int drawMode=0; // 0 brush, 1 line, 2 rectangle, 3 ellipse, 4 bucket
    private boolean shapeFilled=false;
    private Uri pendingSave;
    private final ArrayDeque<Snapshot> undo=new ArrayDeque<>(), redo=new ArrayDeque<>();
    private final ArrayDeque<String> undoLabels=new ArrayDeque<>(), redoLabels=new ArrayDeque<>();
    private File projectDir, projectsRoot;
    private String projectName="Untitled";
    private boolean showGrid=false,showRulers=false,snapEnabled=false,showGuides=true;
    private final ArrayList<Float> verticalGuides=new ArrayList<>(),horizontalGuides=new ArrayList<>();
    private static class Group { String id,name; boolean visible=true; Group(String i,String n){id=i;name=n;} }
    private final ArrayList<Group> layerGroups=new ArrayList<>();
    private boolean transformHandles=false,transformDragging=false; private int transformHandleMode=0; private float transformTouchX,transformTouchY,transformStartScale,transformStartRotation,transformStartX,transformStartY,transformStartAngle;

    private static class Layer {
        String name;
        Bitmap bitmap;
        String editableText=null; float textSize=64f,textX=0,textY=0,textLineSpacing=1.2f,textShadowRadius=0f,textShadowDx=0f,textShadowDy=0f,textBackgroundPadding=8f; int textColor=Color.WHITE,textFamily=0,textStyle=0,textAlign=0,textShadowColor=Color.BLACK,textBackgroundColor=0xff26364f; boolean textOutline=false,textUnderline=false,textStrike=false,textShadow=false,textBackground=false;
        boolean visible=true, locked=false;
        Bitmap mask;
        float opacity=1f, x=0f, y=0f, scale=1f, rotation=0f;
        int blend=0; String groupId=null; int adjustmentType=0; float adjustmentAmount=0f; float skewX=0f,skewY=0f,perspectiveX=0f,perspectiveY=0f,warpBend=0f;
        Layer(String n, Bitmap b){name=n;bitmap=b;}
    }
    private static class Snapshot {
        ArrayList<Layer> data=new ArrayList<>();
        int selected;
    }

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        projectsRoot=new File(getFilesDir(),"photo-studio-projects");
        if(!projectsRoot.exists())projectsRoot.mkdirs();
        File legacy=new File(getFilesDir(),"photo-studio-pro");
        File firstProject=new File(projectsRoot,"Untitled");
        if(legacy.exists()&&new File(legacy,"project.json").exists()&&!firstProject.exists()){
            if(!legacy.renameTo(firstProject)){firstProject=legacy;}
        }
        if(!firstProject.exists())firstProject.mkdirs();
        projectDir=firstProject;
        projectName=readProjectName(projectDir,"Untitled");
        writeProjectName(projectDir,projectName);
        loadProject();
        buildUi();
    }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private Button btn(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setAllCaps(false);b.setTextColor(WHITE);b.setPadding(dp(8),dp(4),dp(8),dp(4));b.setMinHeight(dp(44));b.setBackground(bg(primary?Color.rgb(25,105,151):PANEL2,12));return b;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private String toolIcon(String title){
        String t=title.toLowerCase(Locale.US);
        if(t.contains("open image"))return "open";if(t.contains("image layer"))return "image";if(t.equals("text"))return "text";if(t.contains("new layer"))return "layer";
        if(t.equals("brush"))return "brush";if(t.equals("eraser"))return "eraser";if(t.contains("ellipse"))return "ellipse";if(t.contains("rect select"))return "rect";if(t.contains("select"))return "crop";
        if(t.contains("crop"))return "crop";if(t.contains("clone"))return "clone";if(t.contains("gradient"))return "gradient";if(t.contains("eyedropper"))return "dropper";
        if(t.contains("color"))return "color";if(t.contains("size"))return "size";if(t.equals("undo"))return "undo";if(t.equals("redo"))return "redo";
        if(t.contains("move")||t.equals("→")||t.equals("↑")||t.equals("↓"))return "move";if(t.contains("rotate"))return "rotate";if(t.equals("fit"))return "fit";
        if(t.contains("gray"))return "gray";if(t.contains("invert"))return "invert";if(t.contains("blur"))return "blur";if(t.contains("adjust"))return "adjust";
        if(t.contains("blend"))return "blend";if(t.contains("mask"))return "mask";if(t.contains("scale"))return "scale";if(t.contains("duplicate"))return "duplicate";
        if(t.contains("merge"))return "merge";if(t.contains("rename"))return "brush";if(t.contains("level"))return "levels";if(t.contains("curve"))return "curve";
        if(t.contains("threshold"))return "threshold";if(t.contains("posterize"))return "posterize";if(t.contains("sharpen"))return "sharpen";if(t.contains("edge"))return "edge";
        if(t.contains("export"))return "export";if(t.contains("add"))return "layer";if(t.contains("hide")||t.contains("show"))return "eye";if(t.contains("delete"))return "delete";if(t.contains("up"))return "up";if(t.contains("lock"))return "lock";return "layer";
    }
    private void addAction(LinearLayout parent,String title,Runnable r){
        LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setGravity(Gravity.CENTER);
        item.setPadding(dp(2),dp(3),dp(2),dp(2));item.setBackground(bg(PANEL2,10));item.setContentDescription(title);
        ToolIcon glyph=new ToolIcon(this,toolIcon(title));
        item.addView(glyph,new LinearLayout.LayoutParams(-1,dp(27)));
        TextView caption=label(title,9,WHITE);caption.setGravity(Gravity.CENTER);caption.setMaxLines(1);caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        item.addView(caption,new LinearLayout.LayoutParams(-1,dp(17)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));parent.addView(item,p);
        item.setOnClickListener(v->r.run());
    }
    private LinearLayout dockPanel, toolOptionsPanel;
    private String activeDock="Tools";
    private TextView workspaceToolName;
    private void addGridAction(LinearLayout parent,String title,Runnable action){
        
        LinearLayout item=new LinearLayout(this);item.setOrientation(1);item.setGravity(Gravity.CENTER);item.setPadding(dp(3),dp(5),dp(3),dp(4));item.setBackground(bg(PANEL2,10));item.setContentDescription(title);
        ToolIcon glyph=new ToolIcon(this,toolIcon(title));item.addView(glyph,new LinearLayout.LayoutParams(-1,dp(28)));
        TextView caption=label(title,10,WHITE);caption.setGravity(Gravity.CENTER);caption.setMaxLines(2);caption.setEllipsize(android.text.TextUtils.TruncateAt.END);item.addView(caption,new LinearLayout.LayoutParams(-1,dp(29)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(62),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));parent.addView(item,p);item.setOnClickListener(v->{showToolOptions(title);action.run();canvasView.invalidate();});
    }
    private void addGridRows(LinearLayout host,String[][] names,Runnable[] actions){
        LinearLayout line=null;for(int i=0;i<names.length;i++){if(i%5==0){line=row();host.addView(line,new LinearLayout.LayoutParams(-1,dp(66)));}final Runnable action=actions[i];addGridAction(line,names[i][0],action);}
    }
    private void showDockTab(String tab){
        activeDock=tab;dockPanel.removeAllViews();
        if("Layers".equals(tab)){TextView heading=label("LAYER STACK  •  tap a layer to select",11,ACCENT);dockPanel.addView(heading);ScrollView sc=new ScrollView(this);sc.setFillViewport(false);sc.addView(layersPanel);dockPanel.addView(sc,new LinearLayout.LayoutParams(-1,0,1));refresh();return;}
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);LinearLayout content=new LinearLayout(this);content.setOrientation(1);sc.addView(content);dockPanel.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        if("Tools".equals(tab))addGridRows(content,new String[][]{{"Move layer",},{"Brush",},{"Eraser",},{"Text",},{"Clone Stamp",},{"Gradient",},{"Eyedropper",},{"Line",},{"Rectangle",},{"Ellipse",},{"Bucket",},{"Image layer",},{"New layer",},{"Open image",}},new Runnable[]{()->{if(valid())setTool(false);},()->setTool(false),()->setTool(true),this::addText,this::toggleClone,this::toggleGradient,this::activateEyedropper,()->setShapeTool(1),()->setShapeTool(2),()->setShapeTool(3),()->setShapeTool(4),this::pickLayer,this::newPaintLayer,this::pickBase});
        else if("Select".equals(tab))addGridRows(content,new String[][]{{"Rect Select",},{"Ellipse Select",},{"Polygon Select",},{"Free Select",},{"Magnetic Lasso",},{"Fuzzy Select",},{"Quick Select",},{"Refine Selection",},{"Finish Polygon",},{"Undo Point",},{"Crop Selection",},{"Invert Selection",},{"Select All",},{"Clear Selection",},{"Fill Selection",},{"Clear Pixels",},{"Alpha to Select",}},new Runnable[]{()->toggleSelection(false),()->toggleSelection(true),this::togglePolygonSelection,()->toggleFreeLasso(false),()->toggleFreeLasso(true),()->armFuzzy(false),()->armFuzzy(true),this::selectionRefineDialog,this::finishPolygonSelection,this::undoPolygonPoint,this::cropSelection,this::invertSelection,this::selectAll,this::clearSelection,this::fillSelection,this::clearSelectionPixels,this::alphaToSelection});
        else if("Brush".equals(tab))addGridRows(content,new String[][]{{"Color",},{"Brush Presets",},{"Brush Settings",},{"Airbrush",},{"Smudge",},{"Dodge",},{"Burn",},{"Undo",},{"Redo",}},new Runnable[]{this::chooseColor,this::brushPresetsDialog,this::brushSettingsDialog,()->activatePaintMode(4),()->activatePaintMode(1),()->activatePaintMode(2),()->activatePaintMode(3),this::undo,this::redo});
        else if("Brushes".equals(tab)){TextView h=label("BRUSH LIBRARY  •  presets and dynamics",11,ACCENT);content.addView(h);addGridRows(content,new String[][]{{"Brush Presets",},{"Brush Settings",},{"Brush size",},{"Opacity",},{"Hardness",},{"Airbrush",},{"Smudge",}},new Runnable[]{this::brushPresetsDialog,this::brushSettingsDialog,()->brushSettingsDialog(),()->brushSettingsDialog(),()->brushSettingsDialog(),()->activatePaintMode(4),()->activatePaintMode(1)});TextView note=label("Choose a preset, then tune size, opacity and hardness in Tool Options.",10,MUTED);content.addView(note);}
        else if("Color".equals(tab))addGridRows(content,new String[][]{{"Adjustments",},{"New Adjustment",},{"Adjustment Settings",},{"Levels",},{"Curves",},{"HSL",},{"Color Balance",},{"Selective Color",},{"Color grading",},{"Auto contrast",},{"Auto levels",},{"Grayscale",},{"Invert",},{"Gaussian blur",},{"Threshold",},{"Posterize",},{"Sharpen",},{"Edge detect",},{"Photo filters",}},new Runnable[]{this::adjustmentsDialog,this::addAdjustmentLayer,this::adjustmentSettings,this::levelsDialog,this::curvesDialog,()->colorTransformDialog(0),()->colorTransformDialog(1),()->colorTransformDialog(2),this::colorGradingDialog,this::autoContrast,this::autoLevels,()->filter(0),()->filter(1),()->filter(2),this::thresholdDialog,this::posterizeDialog,()->convolution(false),()->convolution(true),this::photoFiltersDialog});
        else if("Transform".equals(tab))addGridRows(content,new String[][]{{"Free Transform",},{"Perspective",},{"Skew",},{"Warp",},{"Rotate",},{"Rotate −90",},{"Rotate 180",},{"Flip H",},{"Flip V",},{"Scale −",},{"Scale +",},{"Fit",},{"Move layer up",},{"Move layer down",},{"Move layer top",},{"Reset transform",}},new Runnable[]{this::freeTransformDialog,()->transformModeDialog(1),()->transformModeDialog(2),()->transformModeDialog(3),this::rotateLayer,this::rotateLayerLeft,this::rotateLayer180,()->flipLayer(true,false),()->flipLayer(false,true),()->scaleLayer(.9f),()->scaleLayer(1.1f),this::fitLayer,()->moveLayerTop(),()->{if(valid())moveLayerDown(selected);},this::moveLayerTop,this::fitLayer});
        else if("Workspace".equals(tab))addGridRows(content,new String[][]{{"Guides",},{"Rulers",},{"Grid",},{"Snap",},{"Advanced Picker",},{"Gradient Mask",},{"Mask Feather",},{"Add mask",},{"Edit mask",},{"Invert mask",},{"Apply mask",},{"Remove mask",},{"Group Layers",},{"Ungroup",},{"Group Toggle",},{"Layer effects",},{"Layer properties",},{"Blend mode",},{"Duplicate",},{"Merge down",},{"Rename",}},new Runnable[]{this::guidesDialog,()->{showRulers=!showRulers;saveProject();canvasView.invalidate();},()->{showGrid=!showGrid;saveProject();canvasView.invalidate();},()->{snapEnabled=!snapEnabled;saveProject();status.setText("Snap "+(snapEnabled?"enabled":"disabled"));},this::advancedColorPicker,this::gradientMaskDialog,this::maskFeatherDialog,this::addMask,this::toggleMaskEdit,this::invertMask,this::applyMask,this::removeMask,this::groupSelectedLayers,this::ungroupSelectedLayer,this::toggleSelectedGroup,this::layerEffectsDialog,this::layerProperties,this::chooseBlend,this::duplicateLayer,this::mergeDown,this::renameLayer});
    }
    private LinearLayout leftToolbox, rightDock, rightDockContent, menuStrip, topBar;\n    private FrameLayout toolboxSlot;\n    private TextView toolboxRevealHandle;\n    private boolean toolboxVisible=true,toolboxAnimating=false;
    private FrameLayout mainWorkspace;
    private View leftDockTabs;
    private boolean theaterMode=false;
    private float canvasZoom=1f;
    private TextView theaterExitButton;
    private String activeRightDock="Advanced";

    private void buildUi(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(4),dp(3),dp(4),dp(3));root.setBackgroundColor(BG);

        // GIMP-inspired editor chrome: application menu, tool options, toolbox, canvas and dockable panels.
        topBar=row();LinearLayout header=topBar;header.setGravity(Gravity.CENTER_VERTICAL);
        Button back=btn("‹",false);back.setTextSize(24);header.addView(back,new LinearLayout.LayoutParams(dp(38),dp(42)));back.setOnClickListener(v->finish());
        TextView title=label("KABOAS NOVA  /  PHOTO STUDIO",12,WHITE);title.setTypeface(null,1);header.addView(title,new LinearLayout.LayoutParams(0,dp(42),1));
        Button toolboxBtn=btn("Toolbox",false);toolboxBtn.setTextSize(10);header.addView(toolboxBtn,new LinearLayout.LayoutParams(dp(76),dp(38)));toolboxBtn.setOnClickListener(v->toggleToolbox());\n        Button undoBtn=btn("↶",false);header.addView(undoBtn,new LinearLayout.LayoutParams(dp(38),dp(38)));undoBtn.setOnClickListener(v->undo());
        Button redoBtn=btn("↷",false);header.addView(redoBtn,new LinearLayout.LayoutParams(dp(38),dp(38)));redoBtn.setOnClickListener(v->redo());
        Button export=btn("Export",true);header.addView(export,new LinearLayout.LayoutParams(dp(66),dp(38)));export.setOnClickListener(v->exportDialog());
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(44)));

        HorizontalScrollView menuScroll=new HorizontalScrollView(this);menuScroll.setHorizontalScrollBarEnabled(false);
        menuStrip=row();menuStrip.setPadding(dp(2),dp(1),dp(2),dp(1));
        String[] menus={"File","Edit","Select","View","Image","Layer","Colors","Tools","Filters","Windows","Help"};
        for(String name:menus){TextView m=label(name,11,WHITE);m.setGravity(Gravity.CENTER);m.setPadding(dp(10),0,dp(10),0);m.setBackground(bg(PANEL2,5));menuStrip.addView(m,new LinearLayout.LayoutParams(-2,dp(32)));m.setOnClickListener(v->showMenu(name,m));}
        menuScroll.addView(menuStrip);root.addView(menuScroll,new LinearLayout.LayoutParams(-1,dp(36)));

        dimensions=label("No document • Open an image to begin",10,MUTED);root.addView(dimensions,new LinearLayout.LayoutParams(-1,dp(19)));

        mainWorkspace=new FrameLayout(this);mainWorkspace.setBackground(bg(Color.rgb(34,43,58),8));
        LinearLayout workRow=row();workRow.setGravity(Gravity.TOP);
        leftToolbox=new LinearLayout(this);leftToolbox.setOrientation(1);leftToolbox.setPadding(dp(3),dp(4),dp(3),dp(4));leftToolbox.setBackground(bg(PANEL,10));
        TextView toolsTitle=label("TOOLBOX",10,ACCENT);toolsTitle.setTypeface(null,1);leftToolbox.addView(toolsTitle,new LinearLayout.LayoutParams(-1,dp(24)));
        ScrollView toolScroll=new ScrollView(this);LinearLayout toolGrid=new LinearLayout(this);toolGrid.setOrientation(1);toolScroll.addView(toolGrid);
        addToolboxRows(toolGrid,new String[][]{{"Move layer"},{"Rect Select"},{"Ellipse Select"},{"Free Select"},{"Magnetic Lasso"},{"Fuzzy Select"},{"Quick Select"},{"Crop Selection"},{"Brush"},{"Pencil"},{"Eraser"},{"Airbrush"},{"Smudge"},{"Dodge"},{"Burn"},{"Clone Stamp"},{"Text"},{"Gradient"},{"Bucket"},{"Eyedropper"},{"Color"},{"Reset Transform"},{"Rotate"},{"Scale"},{"Perspective"},{"Shear"},{"Flip H"},{"Flip V"}},new Runnable[]{
            ()->{if(valid()){transformHandles=true;canvasView.invalidate();status.setText("Move layer • drag inside the transform bounds");}},()->toggleSelection(false),()->toggleSelection(true),()->toggleFreeLasso(false),()->toggleFreeLasso(true),()->armFuzzy(false),()->armFuzzy(true),this::cropSelection,
            ()->setTool(false),this::activatePencil,()->setTool(true),()->activatePaintMode(4),()->activatePaintMode(1),()->activatePaintMode(2),()->activatePaintMode(3),this::toggleClone,this::addText,this::toggleGradient,()->setShapeTool(4),this::activateEyedropper,this::chooseColor,this::fitLayer,this::rotateLayer,this::freeTransformDialog,()->transformModeDialog(1),()->transformModeDialog(2),()->flipLayer(true,false),()->flipLayer(false,true)
        });
        leftToolbox.addView(toolScroll,new LinearLayout.LayoutParams(-1,0,1));
        toolboxSlot=new FrameLayout(this);toolboxSlot.addView(leftToolbox,new FrameLayout.LayoutParams(-1,-1));\n        workRow.addView(toolboxSlot,new LinearLayout.LayoutParams(dp(112),-1));

        canvasFrame=new FrameLayout(this);canvasFrame.setBackgroundColor(Color.rgb(35,42,55));canvasView=new EditorCanvas(this);
        canvasFrame.addView(canvasView,new FrameLayout.LayoutParams(-1,-1));
        workRow.addView(canvasFrame,new LinearLayout.LayoutParams(0,-1,1));

        rightDock=new LinearLayout(this);rightDock.setOrientation(1);rightDock.setPadding(dp(3),dp(4),dp(3),dp(3));rightDock.setBackground(bg(PANEL,10));
        LinearLayout dockTabs=row();dockTabs.setGravity(Gravity.CENTER_VERTICAL);
        String[] dockNames={"Advanced","AI Lab","Project Box","Layers","Brushes","History","Display"};
        for(String tab:dockNames){Button b=btn(tab,false);b.setTextSize(9);b.setMinHeight(dp(34));b.setPadding(dp(4),0,dp(4),0);dockTabs.addView(b,new LinearLayout.LayoutParams(0,dp(34),1));b.setOnClickListener(v->showRightDock(tab));}
        rightDock.addView(dockTabs,new LinearLayout.LayoutParams(-1,dp(36)));
        ScrollView dockScroll=new ScrollView(this);dockScroll.setFillViewport(false);
        rightDockContent=new LinearLayout(this);rightDockContent.setOrientation(1);rightDockContent.setPadding(dp(2),dp(3),dp(2),dp(2));
        dockScroll.addView(rightDockContent);rightDock.addView(dockScroll,new LinearLayout.LayoutParams(-1,0,1));
        workRow.addView(rightDock,new LinearLayout.LayoutParams(dp(204),-1));
        mainWorkspace.addView(workRow,new FrameLayout.LayoutParams(-1,-1));
        toolboxRevealHandle=label("›",22,WHITE);toolboxRevealHandle.setGravity(Gravity.CENTER);toolboxRevealHandle.setBackground(bg(Color.rgb(35,75,105),7));toolboxRevealHandle.setVisibility(View.GONE);toolboxRevealHandle.setOnClickListener(v->toggleToolbox());\n        FrameLayout.LayoutParams revealParams=new FrameLayout.LayoutParams(dp(26),dp(58),Gravity.LEFT|Gravity.CENTER_VERTICAL);mainWorkspace.addView(toolboxRevealHandle,revealParams);\n        theaterExitButton=label("✕  Exit Theater",11,WHITE);theaterExitButton.setPadding(dp(10),dp(7),dp(10),dp(7));theaterExitButton.setBackground(bg(PANEL,10));theaterExitButton.setVisibility(View.GONE);theaterExitButton.setOnClickListener(v->toggleTheater());
        FrameLayout.LayoutParams theaterExitParams=new FrameLayout.LayoutParams(-2,dp(38),Gravity.TOP|Gravity.RIGHT);theaterExitParams.setMargins(0,dp(8),dp(8),0);mainWorkspace.addView(theaterExitButton,theaterExitParams);
        root.addView(mainWorkspace,new LinearLayout.LayoutParams(-1,0,1));

        toolOptionsPanel=new LinearLayout(this);toolOptionsPanel.setOrientation(1);toolOptionsPanel.setPadding(dp(8),dp(3),dp(8),dp(3));toolOptionsPanel.setBackground(bg(PANEL,9));
        workspaceToolName=label("TOOL OPTIONS  •  Brush",10,ACCENT);workspaceToolName.setTypeface(null,1);toolOptionsPanel.addView(workspaceToolName,new LinearLayout.LayoutParams(-1,dp(18)));
        showToolOptions("Brush");
        root.addView(toolOptionsPanel,new LinearLayout.LayoutParams(-1,dp(105)));
        status=label("Ready  •  GIMP-style dock workspace",10,MUTED);root.addView(status,new LinearLayout.LayoutParams(-1,dp(19)));
        layersPanel=new LinearLayout(this);
        setContentView(root);showRightDock("Advanced");refresh();
    }

    private void addToolboxRows(LinearLayout host,String[][] names,Runnable[] actions){
        LinearLayout line=null;
        for(int i=0;i<names.length;i++){
            if(i%2==0){line=row();host.addView(line,new LinearLayout.LayoutParams(-1,dp(62)));}
            addGridAction(line,names[i][0],actions[i]);
        }
    }

    private PopupWindow activeMenuPopup;
    private void showMenu(String name,View anchor){
        if(activeMenuPopup!=null&&activeMenuPopup.isShowing())activeMenuPopup.dismiss();
        String[] items;
        Runnable[] actions;
        switch(name){
            case "File":
                items=new String[]{"New Project","Open Project…","Open Image…","Open as Layers…","Save Project","Save Project As…","Export Image…","Close Project"};
                actions=new Runnable[]{this::newProjectDialog,this::openProjectBrowser,this::pickBase,this::pickLayer,this::saveProject,this::renameProjectDialog,this::exportDialog,()->new AlertDialog.Builder(this).setMessage("The project is saved automatically. Return to the project browser?").setPositiveButton("Projects",(d,w)->openProjectBrowser()).setNegativeButton("Cancel",null).show()};
                break;
            case "Edit":
                items=new String[]{"Undo","Redo","Undo History","Select All","Clear Selection","Cut Selected Pixels","Fill with Foreground Color","Clear Selected Pixels","Preferences"};
                actions=new Runnable[]{this::undo,this::redo,()->showRightDock("History"),this::selectAll,this::clearSelection,this::clearSelectionPixels,this::fillSelection,this::clearSelectionPixels,()->showRightDock("Display")};
                break;
            case "Select":
                items=new String[]{"All","None","Invert","Rectangle Select","Ellipse Select","Free Select","Polygon Select","Magnetic Lasso","Fuzzy Select","Quick Selection","Feather / Grow / Shrink…","Crop to Selection","Fill Selection","Clear Selected Pixels","Alpha to Selection"};
                actions=new Runnable[]{this::selectAll,this::clearSelection,this::invertSelection,()->toggleSelection(false),()->toggleSelection(true),()->toggleFreeLasso(false),this::togglePolygonSelection,()->toggleFreeLasso(true),()->armFuzzy(false),()->armFuzzy(true),this::selectionRefineDialog,this::cropSelection,this::fillSelection,this::clearSelectionPixels,this::alphaToSelection};
                break;
            case "View":
                items=new String[]{"Show / Hide Toolbox","Show / Hide Docks","Show / Hide Tool Options","Show / Hide Status Bar","Show / Hide Image Info","Theater Mode","Zoom In","Zoom Out","Fit Canvas","Rulers","Grid","Guides…","Snap to Guides"};
                actions=new Runnable[]{()->this::toggleToolbox,()->rightDock.setVisibility(rightDock.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE),()->toolOptionsPanel.setVisibility(toolOptionsPanel.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE),()->status.setVisibility(status.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE),()->dimensions.setVisibility(dimensions.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE),this::toggleTheater,()->changeCanvasZoom(1.2f),()->changeCanvasZoom(1f/1.2f),this::fitCanvasView,()->{showRulers=!showRulers;saveEditorPreferences();canvasView.invalidate();},()->{showGrid=!showGrid;saveEditorPreferences();canvasView.invalidate();},this::guidesDialog,()->{snapEnabled=!snapEnabled;saveEditorPreferences();status.setText("Snap "+(snapEnabled?"enabled":"disabled"));}};
                break;
            case "Image":
                items=new String[]{"Fit Canvas","Rotate 90° Counter-clockwise","Rotate 180°","Flip Horizontal","Flip Vertical","Image Properties","Duplicate Image"};
                actions=new Runnable[]{this::fitCanvasView,this::rotateLayerLeft,this::rotateLayer180,()->flipLayer(true,false),()->flipLayer(false,true),this::showImageProperties,()->newProjectDialog()};
                break;
            case "Layer":
                items=new String[]{"New Layer…","New Adjustment Layer…","Duplicate Layer","Delete Layer","Raise Layer","Lower Layer","Move Layer to Top","Merge Down","Layer Properties…","Blend Mode…","Add Layer Mask","Edit Layer Mask","Apply Layer Mask","Remove Layer Mask","Group Layers","Ungroup Layer"};
                actions=new Runnable[]{this::newPaintLayer,this::addAdjustmentLayer,this::duplicateLayer,this::deleteSelectedLayer,this::moveLayerUp,this::moveLayerDown,this::moveLayerTop,this::mergeDown,this::layerProperties,this::chooseBlend,this::addMask,this::toggleMaskEdit,this::applyMask,this::removeMask,this::groupSelectedLayers,this::ungroupSelectedLayer};
                break;
            case "Colors":
                items=new String[]{"Color Adjustments…","Levels…","Curves…","Hue / Saturation…","Color Balance…","Selective Color…","Color Grading…","Auto Contrast","Auto Levels","Grayscale","Invert","Threshold…","Posterize…"};
                actions=new Runnable[]{this::adjustmentsDialog,this::levelsDialog,this::curvesDialog,()->colorTransformDialog(0),()->colorTransformDialog(1),()->colorTransformDialog(2),this::colorGradingDialog,this::autoContrast,this::autoLevels,()->filter(0),()->filter(1),this::thresholdDialog,this::posterizeDialog};
                break;
            case "Tools":
                items=new String[]{"Tool Options","Move Tool","Rectangle Select","Ellipse Select","Free Select","Magnetic Lasso","Fuzzy Select","Quick Selection","Crop Tool","Paintbrush","Pencil","Eraser","Airbrush","Clone Stamp","Smudge","Dodge","Burn","Text Tool","Gradient Tool","Bucket Fill","Color Picker","Transform Tool","Brush Presets…","Brush Settings…","Advanced Color Picker…"};
                actions=new Runnable[]{()->showToolOptions("Brush"),()->{if(valid()){transformHandles=true;status.setText("Move Tool • drag the selected layer");canvasView.invalidate();}},()->toggleSelection(false),()->toggleSelection(true),()->toggleFreeLasso(false),()->toggleFreeLasso(true),()->armFuzzy(false),()->armFuzzy(true),this::cropSelection,()->setTool(false),this::activatePencil,()->setTool(true),()->activatePaintMode(4),this::toggleClone,()->activatePaintMode(1),()->activatePaintMode(2),()->activatePaintMode(3),this::addText,this::toggleGradient,()->setShapeTool(4),this::activateEyedropper,this::freeTransformDialog,this::brushPresetsDialog,this::brushSettingsDialog,this::advancedColorPicker};
                break;
            case "Filters":
                items=new String[]{"Gaussian Blur","Sharpen","Edge Detect","Threshold…","Posterize…","Photo Filters…"};
                actions=new Runnable[]{()->filter(2),()->convolution(false),()->convolution(true),this::thresholdDialog,this::posterizeDialog,this::photoFiltersDialog};
                break;
            case "Windows":
                items=new String[]{"Advanced Options","Project Box","Toolbox","Layers","Brushes","Undo History","Display","Reset Workspace","Theater Mode"};
                actions=new Runnable[]{()->showRightDock("Advanced"),()->showRightDock("Project Box"),()->leftToolbox.setVisibility(View.VISIBLE),()->showRightDock("Layers"),()->showRightDock("Brushes"),()->showRightDock("History"),()->showRightDock("Display"),this::resetWorkspace,this::toggleTheater};
                break;
            default:
                items=new String[]{"Photo Studio Help","Tool Guide","About Photo Studio"};
                actions=new Runnable[]{this::showHelpDialog,this::showToolGuide,()->new AlertDialog.Builder(this).setMessage("Kaboas Nova Photo Studio • layered raster editor").setPositiveButton("OK",null).show()};
        }
        LinearLayout menu=new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(5),dp(5),dp(5),dp(5));
        menu.setBackground(bg(PANEL,8));
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout entries=new LinearLayout(this);
        entries.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(entries);
        menu.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<items.length;i++){
            final Runnable action=actions[i];
            TextView item=label(items[i],13,WHITE);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(13),0,dp(10),0);
            item.setMinHeight(dp(42));
            item.setBackgroundResource(android.R.drawable.list_selector_background);
            entries.addView(item,new LinearLayout.LayoutParams(-1,dp(40)));
            item.setOnClickListener(v->{
                if(activeMenuPopup!=null)activeMenuPopup.dismiss();
                action.run();
            });
        }
        int maxHeight=(int)(getResources().getDisplayMetrics().heightPixels*.72f);
        activeMenuPopup=new PopupWindow(menu,dp(252),Math.min(dp(42*items.length+10),maxHeight),true);
        activeMenuPopup.setBackgroundDrawable(bg(PANEL,8));
        activeMenuPopup.setOutsideTouchable(true);
        activeMenuPopup.setElevation(dp(12));
        activeMenuPopup.setOnDismissListener(()->anchor.setBackground(bg(PANEL2,5)));
        anchor.setBackground(bg(Color.rgb(35,75,105),5));
        int[] anchorPos=new int[2];anchor.getLocationOnScreen(anchorPos);\n        int gravity=anchorPos[0]+dp(252)>getResources().getDisplayMetrics().widthPixels?Gravity.END:Gravity.START;\n        activeMenuPopup.showAsDropDown(anchor,0,dp(2),gravity);
    }

    private void addDockRows(LinearLayout host,String[][] names,Runnable[] actions){
        for(int i=0;i<names.length;i++){
            final Runnable action=actions[i];
            final String title=names[i][0];
            Button item=btn("▣   "+title,false);
            item.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
            item.setPadding(dp(10),0,dp(8),0);
            item.setOnClickListener(v->{showToolOptions(title);action.run();});
            host.addView(item,new LinearLayout.LayoutParams(-1,dp(42)));
            View separator=new View(this);separator.setBackgroundColor(Color.argb(35,255,255,255));
            host.addView(separator,new LinearLayout.LayoutParams(-1,dp(1)));
        }
    }

    private void addAiLabPanel(){
        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(11),dp(12),dp(11),dp(12));
        GradientDrawable heroBg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(35,65,105),Color.rgb(35,43,78),Color.rgb(54,37,83)});
        heroBg.setCornerRadius(dp(12));
        hero.setBackground(heroBg);
        TextView eyebrow=label("KABOAS NOVA  /  CREATIVE AI",9,Color.rgb(174,211,255));
        eyebrow.setTypeface(null,1);
        hero.addView(eyebrow);
        TextView heading=label("AI Editing Lab",21,WHITE);
        heading.setTypeface(null,1);
        heading.setPadding(0,dp(4),0,dp(3));
        hero.addView(heading);
        TextView sub=label("A focused workspace for intelligent image workflows.",10,Color.rgb(216,226,246));
        hero.addView(sub);
        rightDockContent.addView(hero,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout context=row();
        context.setGravity(Gravity.CENTER_VERTICAL);
        context.setPadding(dp(3),dp(9),dp(3),dp(8));
        TextView contextTitle=label("ACTIVE CONTEXT",9,ACCENT);
        contextTitle.setTypeface(null,1);
        context.addView(contextTitle,new LinearLayout.LayoutParams(0,dp(22),1));
        TextView contextValue=label(valid()?(selection!=null?"Selection active":"Full image"):"No image loaded",9,
                valid()?Color.rgb(130,220,175):MUTED);
        context.addView(contextValue);
        rightDockContent.addView(context);

        TextView generateTitle=label("GENERATIVE TOOLS",10,WHITE);
        generateTitle.setTypeface(null,1);
        generateTitle.setPadding(dp(3),dp(5),0,dp(6));
        rightDockContent.addView(generateTitle);
        String[][] toolsData={
                {"✦","Generative Fill","Add or replace selected content"},
                {"⌫","Generative Remove","Remove objects from a selection"},
                {"↗","Generative Expand","Extend the image beyond its edges"},
                {"◐","Background Removal","Create a clean subject cutout"}
        };
        for(String[] item:toolsData){
            LinearLayout card=new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(8),dp(7),dp(6),dp(7));
            GradientDrawable cardBg=new GradientDrawable();
            cardBg.setColor(Color.rgb(27,40,61));
            cardBg.setCornerRadius(dp(9));
            cardBg.setStroke(dp(1),Color.rgb(48,67,94));
            card.setBackground(cardBg);
            TextView glyph=label(item[0],18,Color.rgb(154,197,255));
            glyph.setGravity(Gravity.CENTER);
            card.addView(glyph,new LinearLayout.LayoutParams(dp(30),dp(34)));
            LinearLayout copy=new LinearLayout(this);
            copy.setOrientation(LinearLayout.VERTICAL);
            TextView name=label(item[1],10,WHITE);name.setTypeface(null,1);
            TextView desc=label(item[2],8,MUTED);
            copy.addView(name);copy.addView(desc);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);
            cp.leftMargin=dp(5);card.addView(copy,cp);
            rightDockContent.addView(card,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(-1,dp(5));
            View spacer=new View(this);rightDockContent.addView(spacer,gap);
        }

        TextView promptTitle=label("PROMPT",10,WHITE);
        promptTitle.setTypeface(null,1);
        promptTitle.setPadding(dp(3),dp(7),0,dp(5));
        rightDockContent.addView(promptTitle);
        EditText prompt=new EditText(this);
        prompt.setHint("Describe the change you want…");
        prompt.setTextColor(WHITE);
        prompt.setHintTextColor(Color.rgb(125,145,171));
        prompt.setTextSize(10);
        prompt.setGravity(Gravity.TOP|Gravity.LEFT);
        prompt.setMinLines(3);prompt.setMaxLines(5);
        prompt.setPadding(dp(9),dp(8),dp(9),dp(8));
        prompt.setBackground(bg(Color.rgb(15,24,39),9));
        rightDockContent.addView(prompt,new LinearLayout.LayoutParams(-1,dp(82)));

        TextView promptTip=label("Describe the subject, the change, and the visual style.",8,MUTED);
        promptTip.setPadding(dp(4),dp(4),dp(3),dp(8));
        rightDockContent.addView(promptTip);

        TextView localTitle=label("LOCAL IMAGE TOOLS",10,ACCENT);
        localTitle.setTypeface(null,1);
        localTitle.setPadding(dp(3),dp(8),0,dp(5));
        rightDockContent.addView(localTitle);
        addDockRows(rightDockContent,new String[][]{
                {"Smart Enhance"},
                {"Standard Upscale"}
        },new Runnable[]{this::smartEnhance,this::standardUpscaleDialog});

        TextView workflow=label("WORKFLOW",9,Color.rgb(174,211,255));
        workflow.setTypeface(null,1);
        workflow.setPadding(dp(3),dp(11),0,dp(4));
        rightDockContent.addView(workflow);
        TextView steps=label("01  Select an area or choose a layer\n02  Describe the intended edit\n03  Review the result as a separate layer",9,MUTED);
        steps.setPadding(dp(7),dp(7),dp(5),dp(8));
        steps.setBackground(bg(Color.rgb(17,27,43),8));
        rightDockContent.addView(steps,new LinearLayout.LayoutParams(-1,-2));

        TextView footer=label("AI tool panels are designed here as the editor's workspace. Generative execution is not connected in this build.",8,MUTED);
        footer.setPadding(dp(5),dp(9),dp(5),dp(5));
        rightDockContent.addView(footer,new LinearLayout.LayoutParams(-1,-2));
    }

    private void shareCompositeForAi(){
        if(layers.isEmpty()){toast("Open an image first.");return;}
        toast("Preparing merged image for sharing…");
        new Thread(()->{
            Bitmap merged=null;
            try{
                merged=composite();
                if(merged==null)throw new Exception("Nothing to export");
                File folder=new File(getCacheDir(),"ai-handoff");
                if(!folder.exists()&&!folder.mkdirs())throw new Exception("Could not create temporary export folder");
                File target=new File(folder,"KaboasNova-AI-Input.png");
                try(FileOutputStream out=new FileOutputStream(target)){
                    if(!merged.compress(Bitmap.CompressFormat.PNG,100,out))throw new Exception("PNG encoding failed");
                    out.flush();
                }
                Uri contentUri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".fileprovider",target);
                runOnUiThread(()->{
                    Intent send=new Intent(Intent.ACTION_SEND);
                    send.setType("image/png");
                    send.putExtra(Intent.EXTRA_STREAM,contentUri);
                    send.putExtra(Intent.EXTRA_SUBJECT,"Image for AI editing");
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try{startActivity(Intent.createChooser(send,"Send composite to an AI editor"));}
                    catch(Exception e){toast("No compatible sharing app is available.");}
                });
            }catch(Exception e){runOnUiThread(()->toast("Could not prepare image: "+e.getMessage()));}
            finally{if(merged!=null&&!merged.isRecycled())merged.recycle();}
        }).start();
    }

    private void openFirefly(){
        try{
            Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse("https://firefly.adobe.com/"));
            startActivity(intent);
        }catch(Exception e){toast("Could not open Adobe Firefly in a browser.");}
    }

    // Local enhancement: percentile-based tonal normalization with restrained vibrance.
    private void smartEnhance(){
        if(!valid()){toast("Open an image first.");return;}
        Layer layer=layers.get(selected);
        if(layer.locked){toast("Unlock this layer first.");return;}
        if(layer.editableText!=null){toast("Select a raster layer to enhance.");return;}
        int w=layer.bitmap.getWidth(),h=layer.bitmap.getHeight(),count=w*h;
        if((long)count>12000000L){toast("Smart Enhance is limited to 12 megapixels on this device.");return;}
        int[] px=new int[count];layer.bitmap.getPixels(px,0,w,0,0,w,h);
        int[] hist=new int[256];int opaque=0;
        for(int c:px){if(Color.alpha(c)<8)continue;int y=(int)(.299f*Color.red(c)+.587f*Color.green(c)+.114f*Color.blue(c));hist[y]++;opaque++;}
        if(opaque<2){toast("Not enough visible image pixels.");return;}
        int lowTarget=Math.max(0,(int)(opaque*.01f)),highTarget=Math.max(lowTarget+1,(int)(opaque*.99f));
        int cumulative=0,lo=0,hi=255;
        for(int i=0;i<256;i++){cumulative+=hist[i];if(cumulative>=lowTarget){lo=i;break;}}
        cumulative=0;for(int i=0;i<256;i++){cumulative+=hist[i];if(cumulative>=highTarget){hi=i;break;}}
        if(hi<=lo+4){lo=Math.max(0,lo-8);hi=Math.min(255,hi+8);}
        checkpoint();
        float gain=255f/Math.max(1,hi-lo);
        for(int i=0;i<count;i++){
            int c=px[i],a=Color.alpha(c);if(a<8)continue;
            float r=clamp(Math.round((Color.red(c)-lo)*gain));
            float g=clamp(Math.round((Color.green(c)-lo)*gain));
            float b=clamp(Math.round((Color.blue(c)-lo)*gain));
            float gray=.299f*r+.587f*g+.114f*b;
            float saturation=1.08f;
            r=gray+(r-gray)*saturation;g=gray+(g-gray)*saturation;b=gray+(b-gray)*saturation;
            px[i]=Color.argb(a,clamp(Math.round(r)),clamp(Math.round(g)),clamp(Math.round(b)));
        }
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);out.setPixels(px,0,w,0,0,w,h);
        layer.bitmap.recycle();layer.bitmap=out;saveProject();refresh();
        status.setText("Smart Enhance applied • local tonal and vibrance correction");
    }

    private void standardUpscaleDialog(){
        if(!valid()){toast("Open an image first.");return;}
        Layer layer=layers.get(selected);
        if(layer.locked){toast("Unlock this layer first.");return;}
        if(layer.editableText!=null){toast("Select a raster layer to resize.");return;}
        String[] choices={"150%  •  standard interpolation","200%  •  standard interpolation"};
        new AlertDialog.Builder(this).setTitle("Upscale layer").setItems(choices,(d,which)->{
            float factor=which==0?1.5f:2f;int w=Math.round(layer.bitmap.getWidth()*factor),h=Math.round(layer.bitmap.getHeight()*factor);
            if((long)w*h>12000000L){toast("The result would exceed the 12-megapixel safety limit.");return;}
            checkpoint();Bitmap enlarged=Bitmap.createScaledBitmap(layer.bitmap,w,h,true);
            if(enlarged!=layer.bitmap)layer.bitmap.recycle();layer.bitmap=enlarged;
            saveProject();refresh();status.setText("Layer upscaled with standard interpolation • not AI super-resolution");
        }).show();
    }

    private void showRightDock(String tab){
        activeRightDock=tab;rightDockContent.removeAllViews();
        TextView heading=label(tab.toUpperCase(Locale.US)+"  •  DOCK",10,ACCENT);heading.setTypeface(null,1);rightDockContent.addView(heading,new LinearLayout.LayoutParams(-1,dp(23)));
        if("Layers".equals(tab)){
            ScrollView sc=new ScrollView(this);sc.addView(layersPanel);rightDockContent.addView(sc,new LinearLayout.LayoutParams(-1,0,1));refresh();return;
        }
        if("Advanced".equals(tab)){
            addDockRows(rightDockContent,new String[][]{{"Tool Options"},{"Brush Presets"},{"Brush Settings"},{"Advanced Picker"},{"Color"},{"Layer Effects"},{"Layer Properties"},{"Blend Mode"},{"Guides"},{"Grid"},{"Snap"}},new Runnable[]{()->{workspaceToolName.setText("TOOL OPTIONS  •  selected tool");},this::brushPresetsDialog,this::brushSettingsDialog,this::advancedColorPicker,this::chooseColor,this::layerEffectsDialog,this::layerProperties,this::chooseBlend,this::guidesDialog,()->{showGrid=!showGrid;canvasView.invalidate();},()->{snapEnabled=!snapEnabled;status.setText("Snap "+(snapEnabled?"on":"off"));}});
        }else if("AI Lab".equals(tab)){
            addAiLabPanel();
        }else if("Project Box".equals(tab)){
            TextView info=label("PROJECT BROWSER",10,WHITE);rightDockContent.addView(info);
            TextView name=label("Name: "+projectName,11,ACCENT);rightDockContent.addView(name);
            rightDockContent.addView(label(layers.isEmpty()?"No active document":"Document: "+layers.get(0).name,10,MUTED));
            if(!layers.isEmpty())rightDockContent.addView(label("Canvas: "+layers.get(0).bitmap.getWidth()+" × "+layers.get(0).bitmap.getHeight()+" px",10,MUTED));
            rightDockContent.addView(label("Layers: "+layers.size()+"   Selected: "+(selected>=0?selected+1:"—"),10,MUTED));
            rightDockContent.addView(label("Autosave: enabled  •  Editable project files",9,MUTED));
            addDockRows(rightDockContent,new String[][]{{"New Project"},{"Open Project"},{"Rename Project"},{"Open Image"},{"Import Layer"},{"New Layer"},{"Save Project"},{"Export Image"}},new Runnable[]{this::newProjectDialog,this::openProjectBrowser,this::renameProjectDialog,this::pickBase,this::pickLayer,this::newPaintLayer,this::saveProject,this::exportDialog});
        }else if("Brushes".equals(tab)){
            addDockRows(rightDockContent,new String[][]{{"Brush Presets"},{"Brush Settings"},{"Brush Size"},{"Airbrush"},{"Smudge"},{"Dodge"},{"Burn"}},new Runnable[]{this::brushPresetsDialog,this::brushSettingsDialog,this::brushSettingsDialog,()->activatePaintMode(4),()->activatePaintMode(1),()->activatePaintMode(2),()->activatePaintMode(3)});
            rightDockContent.addView(label("Brush dynamics • size / opacity / hardness / spacing",9,MUTED));
        }else if("History".equals(tab)){
            buildHistoryPanel();
        }else if("Display".equals(tab)){
            addDockRows(rightDockContent,new String[][]{{"Theater Mode"},{"Rulers"},{"Grid"},{"Guides"},{"Snap"},{"Fit Canvas"},{"Dark Theme"}},new Runnable[]{this::toggleTheater,()->{showRulers=!showRulers;canvasView.invalidate();},()->{showGrid=!showGrid;canvasView.invalidate();},this::guidesDialog,()->{snapEnabled=!snapEnabled;status.setText("Snap "+(snapEnabled?"on":"off"));},this::fitLayer,()->toast("Dark workspace theme is active.")});
        }
    }

    private String describeHistoryAction(){
        StackTraceElement[] trace=Thread.currentThread().getStackTrace();
        for(StackTraceElement e:trace){
            String n=e.getMethodName();
            if(n.equals("checkpoint")||n.equals("getStackTrace")||n.equals("describeHistoryAction"))continue;
            if(n.equals("onTouchEvent"))return "Canvas edit";
            if(n.equals("onClick"))continue;
            if(n.equals("newPaintLayer"))return "New paint layer";
            if(n.equals("addText"))return "Add text layer";
            if(n.equals("pickBase"))return "Open image";
            if(n.equals("pickLayer"))return "Import image layer";
            if(n.equals("applyAdjustment"))return "Apply adjustment";
            if(n.equals("deleteSelectedLayer"))return "Delete layer";
            if(n.equals("cropSelection"))return "Crop selection";
            if(n.equals("fillSelection"))return "Fill selection";
            if(n.equals("clearSelectionPixels"))return "Clear selected pixels";
            if(n.equals("invertSelection"))return "Invert selection";
            if(n.equals("mergeLayers"))return "Merge layers";
            if(n.equals("duplicateLayer"))return "Duplicate layer";
            if(n.equals("rotateLayer"))return "Rotate layer";
            if(n.equals("flipLayer"))return "Flip layer";
            if(n.endsWith("Dialog"))return n.replace("Dialog","").replaceAll("([a-z])([A-Z])","$1 $2");
            if(n.matches("[a-zA-Z_$][a-zA-Z0-9_$]*"))return n.replaceAll("([a-z])([A-Z])","$1 $2");
        }
        return "Edit";
    }
    private void refreshHistoryIfVisible(){
        if("History".equals(activeRightDock)&&rightDockContent!=null)showRightDock("History");
    }
    private void buildHistoryPanel(){
        TextView summary=label("UNDO  "+undo.size()+"    •    REDO  "+redo.size(),10,MUTED);
        rightDockContent.addView(summary,new LinearLayout.LayoutParams(-1,dp(25)));
        LinearLayout actions=row();
        Button u=btn("Undo",false),r=btn("Redo",false);
        actions.addView(u,new LinearLayout.LayoutParams(0,dp(40),1));actions.addView(r,new LinearLayout.LayoutParams(0,dp(40),1));
        u.setEnabled(!undo.isEmpty());r.setEnabled(!redo.isEmpty());u.setOnClickListener(v->undo());r.setOnClickListener(v->redo());
        rightDockContent.addView(actions);
        Button clear=btn("Clear History",false);rightDockContent.addView(clear,new LinearLayout.LayoutParams(-1,dp(38)));
        clear.setOnClickListener(v->{for(Snapshot q:undo)dispose(q);for(Snapshot q:redo)dispose(q);undo.clear();redo.clear();undoLabels.clear();redoLabels.clear();showRightDock("History");status.setText("Undo history cleared");});
        TextView heading=label("UNDO STEPS  •  tap a step to travel back",9,ACCENT);heading.setPadding(dp(3),dp(8),0,dp(4));rightDockContent.addView(heading);
        int index=0;Iterator<String> it=undoLabels.descendingIterator();
        while(it.hasNext()){
            final int steps=++index;String name=it.next();
            Button item=btn("↶  "+name,false);item.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
            item.setTextColor(steps==1?WHITE:MUTED);item.setPadding(dp(9),0,dp(4),0);
            item.setOnClickListener(v->jumpUndoHistory(steps));
            rightDockContent.addView(item,new LinearLayout.LayoutParams(-1,dp(36)));
        }
        TextView redoHead=label("REDO STEPS  •  tap a step to restore",9,ACCENT);redoHead.setPadding(dp(3),dp(8),0,dp(4));rightDockContent.addView(redoHead);
        index=0;Iterator<String> ri=redoLabels.descendingIterator();
        while(ri.hasNext()){
            final int steps=++index;String name=ri.next();
            Button item=btn("↷  "+name,false);item.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
            item.setPadding(dp(9),0,dp(4),0);item.setOnClickListener(v->jumpRedoHistory(steps));
            rightDockContent.addView(item,new LinearLayout.LayoutParams(-1,dp(36)));
        }
        if(undoLabels.isEmpty()&&redoLabels.isEmpty())rightDockContent.addView(label("No recorded edits yet.",10,MUTED));
    }
    private void jumpUndoHistory(int steps){
        int count=Math.min(steps,undo.size());
        for(int i=0;i<count;i++){
            if(undo.isEmpty())break;
            redo.addLast(snapshotNow());
            String name=undoLabels.isEmpty()?"Edit":undoLabels.removeLast();
            redoLabels.addLast(name);
            restore(undo.removeLast());
        }
        showRightDock("History");
        status.setText("History moved back "+count+" step"+(count==1?"":"s"));
    }
    private void jumpRedoHistory(int steps){
        int count=Math.min(steps,redo.size());
        for(int i=0;i<count;i++){
            if(redo.isEmpty())break;
            undo.addLast(snapshotNow());
            String name=redoLabels.isEmpty()?"Edit":redoLabels.removeLast();
            undoLabels.addLast(name);
            restore(redo.removeLast());
        }
        showRightDock("History");
        status.setText("History restored "+count+" step"+(count==1?"":"s"));
    }

    private void changeCanvasZoom(float factor){canvasZoom=Math.max(.15f,Math.min(8f,canvasZoom*factor));if(canvasView!=null)canvasView.invalidate();if(status!=null)status.setText("Canvas zoom • "+Math.round(canvasZoom*100)+"%");}
    private void fitCanvasView(){canvasZoom=1f;if(canvasView!=null)canvasView.invalidate();if(status!=null)status.setText("Canvas fitted to workspace");}
    private void resetWorkspace(){if(!toolboxVisible)toggleToolbox();rightDock.setVisibility(View.VISIBLE);toolOptionsPanel.setVisibility(View.VISIBLE);status.setVisibility(View.VISIBLE);dimensions.setVisibility(View.VISIBLE);topBar.setVisibility(View.VISIBLE);menuStrip.setVisibility(View.VISIBLE);fitCanvasView();showRightDock("Advanced");showToolOptions("Brush");}
    private void showImageProperties(){if(layers.isEmpty()){toast("Open an image first.");return;}Bitmap b=layers.get(0).bitmap;new AlertDialog.Builder(this).setTitle("Image Properties").setMessage("Canvas: "+b.getWidth()+" × "+b.getHeight()+" px\\nLayers: "+layers.size()+"\\nProject: "+projectName).setPositiveButton("OK",null).show();}
    private void showHelpDialog(){new AlertDialog.Builder(this).setTitle("Photo Studio Help").setMessage("Use the menu bar for file, edit, selection, view, image, layer, color, tool and filter commands. The Toolbox selects tools; Tool Options exposes their settings; docks manage project, layers, brushes and history.").setPositiveButton("OK",null).show();}
    private void showToolGuide(){String guide="Move: drag the selected layer.\\nBrush / Pencil / Eraser: paint on the selected unlocked layer.\\nSelection tools: create a region, then refine, fill, clear or crop.\\nClone: tap a source point, then paint.\\nGradient: drag across the canvas.\\nTransform: use handles or transform dialogs.\\nText: add a live editable text layer.";new AlertDialog.Builder(this).setTitle("Tool Guide").setMessage(guide).setPositiveButton("OK",null).show();}
    private void toggleToolbox(){
        if(toolboxAnimating||toolboxSlot==null)return;
        final int width=dp(112);
        if(toolboxVisible){
            toolboxVisible=false;toolboxAnimating=true;
            leftToolbox.animate().translationX(-width).setDuration(190).withEndAction(()->{
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)toolboxSlot.getLayoutParams();lp.width=0;toolboxSlot.setLayoutParams(lp);leftToolbox.setTranslationX(0);
                toolboxRevealHandle.setVisibility(View.VISIBLE);toolboxRevealHandle.setText("›");toolboxAnimating=false;
            }).start();
        }else{
            toolboxVisible=true;toolboxAnimating=true;
            LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)toolboxSlot.getLayoutParams();lp.width=width;toolboxSlot.setLayoutParams(lp);
            toolboxRevealHandle.setVisibility(View.GONE);leftToolbox.setTranslationX(-width);
            leftToolbox.animate().translationX(0).setDuration(190).withEndAction(()->toolboxAnimating=false).start();
        }
        status.setText(toolboxVisible?"Toolbox expanded":"Toolbox collapsed • tap › to reopen");
    }

    private void toggleTheater(){
        theaterMode=!theaterMode;
        int visibility=theaterMode?View.GONE:View.VISIBLE;
        topBar.setVisibility(visibility);menuStrip.setVisibility(visibility);dimensions.setVisibility(visibility);
        leftToolbox.setVisibility(visibility);rightDock.setVisibility(visibility);toolOptionsPanel.setVisibility(visibility);
        status.setVisibility(theaterMode?View.GONE:View.VISIBLE);
        theaterExitButton.setVisibility(theaterMode?View.VISIBLE:View.GONE);
        status.setText(theaterMode?"Theater mode":"Standard dock workspace");
    }

    private void addBrushOption(LinearLayout parent,String title,int min,int max,int initial,java.util.function.IntConsumer changed){
        LinearLayout line=row();TextView name=label(title,10,MUTED);line.addView(name,new LinearLayout.LayoutParams(dp(86),dp(30)));SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(Math.max(0,Math.min(max-min,initial-min)));line.addView(bar,new LinearLayout.LayoutParams(0,dp(30),1));TextView value=label(String.valueOf(initial),10,WHITE);line.addView(value,new LinearLayout.LayoutParams(dp(36),dp(30)));bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){boolean changedOnce;public void onStartTrackingTouch(SeekBar b){if(!changedOnce){checkpoint();changedOnce=true;}}public void onStopTrackingTouch(SeekBar b){if(changedOnce)saveProject();}public void onProgressChanged(SeekBar b,int p,boolean user){int v=p+min;value.setText(String.valueOf(v));changed.accept(v);}});parent.addView(line);
    }
    private void showToolOptions(String tool){
        if(toolOptionsPanel==null)return;
        toolOptionsPanel.removeAllViews();
        workspaceToolName=label("TOOL OPTIONS  •  "+tool.toUpperCase(Locale.US),10,ACCENT);
        workspaceToolName.setTypeface(null,1);
        toolOptionsPanel.addView(workspaceToolName,new LinearLayout.LayoutParams(-1,dp(18)));
        String t=tool.toLowerCase(Locale.US);
        if(t.contains("brush")||t.contains("pencil")||t.contains("eraser")||t.contains("airbrush")||t.contains("smudge")||t.contains("dodge")||t.contains("burn")||t.contains("clone")){
            addBrushOption(toolOptionsPanel,"Size",1,240,(int)brushSize,v->brushSize=v);
            addBrushOption(toolOptionsPanel,"Opacity",1,100,Math.round(brushOpacity*100),v->brushOpacity=v/100f);
            addBrushOption(toolOptionsPanel,"Hardness",1,100,Math.round(brushHardness),v->brushHardness=v);
        }else if(t.contains("select")||t.contains("lasso")){
            addBrushOption(toolOptionsPanel,"Feather",0,100,Math.round(selectionFeather),v->selectionFeather=v);
            Button refine=btn("Refine Selection",false);toolOptionsPanel.addView(refine,new LinearLayout.LayoutParams(-1,dp(34)));refine.setOnClickListener(v->selectionRefineDialog());
        }else if(t.contains("text")){
            Button edit=btn("Edit Text Properties",false);toolOptionsPanel.addView(edit,new LinearLayout.LayoutParams(-1,dp(34)));edit.setOnClickListener(v->editTextLayer());
        }else if(t.contains("transform")||t.contains("rotate")||t.contains("scale")||t.contains("perspective")){
            Button handles=btn(transformHandles?"Hide Transform Handles":"Show Transform Handles",false);toolOptionsPanel.addView(handles,new LinearLayout.LayoutParams(-1,dp(34)));handles.setOnClickListener(v->{transformHandles=!transformHandles;handles.setText(transformHandles?"Hide Transform Handles":"Show Transform Handles");canvasView.invalidate();});
        }else{
            TextView hint=label("Options for "+tool+" • use the active tool controls and dock panels.",9,MUTED);
            toolOptionsPanel.addView(hint,new LinearLayout.LayoutParams(-1,dp(30)));
        }
    }

    private class ToolIcon extends View {
        private final String key; private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        ToolIcon(Context context,String k){super(context);key=k;paint.setColor(ACCENT);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStyle(Paint.Style.STROKE);}
        private void line(Canvas c,float x1,float y1,float x2,float y2){c.drawLine(x1,y1,x2,y2,paint);}
        private void rect(Canvas c,float l,float t,float r,float b){c.drawRoundRect(l,t,r,b,2,2,paint);}
        private void circle(Canvas c,float x,float y,float r){c.drawCircle(x,y,r,paint);}
        private void path(Canvas c,float... pts){Path p=new Path();p.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)p.lineTo(pts[i],pts[i+1]);c.drawPath(p,paint);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float s=Math.min(getWidth(),getHeight())/26f;canvas.save();canvas.translate((getWidth()-24*s)/2,(getHeight()-24*s)/2);canvas.scale(s,s);Canvas c=canvas;
            switch(key){
                case "open":rect(c,3,6,21,21);path(c,3,9,9,9,11,12,21,12);break;
                case "image":rect(c,5,4,20,19);rect(c,3,7,18,22);circle(c,14,11,2);path(c,4,18,9,13,13,17,16,14,19,18);break;
                case "text":paint.setStyle(Paint.Style.FILL);paint.setTextSize(19);c.drawText("T",5,20,paint);paint.setStyle(Paint.Style.STROKE);line(c,4,5,20,5);break;
                case "layer":rect(c,4,5,20,20);line(c,12,9,12,16);line(c,8.5f,12.5f,15.5f,12.5f);break;
                case "brush":path(c,5,19,17,7,20,10,8,22,5,19);line(c,4,22,10,22);break;
                case "eraser":path(c,4,16,13,5,21,12,12,21,7,21,4,18,4,16);line(c,10,18,16,11);break;
                case "rect":paint.setPathEffect(new DashPathEffect(new float[]{2,2},0));rect(c,4,5,20,19);paint.setPathEffect(null);break;
                case "ellipse":paint.setPathEffect(new DashPathEffect(new float[]{2,2},0));c.drawOval(4,5,20,19,paint);paint.setPathEffect(null);break;
                case "crop":path(c,9,3,3,3,3,9);path(c,15,3,15,15,21,15);path(c,3,15,3,21,15,21);break;
                case "clone":circle(c,8,9,4);circle(c,16,15,4);line(c,10,12,13,13);break;
                case "gradient":rect(c,3,5,21,19);for(int i=0;i<5;i++){paint.setAlpha(45+i*40);line(c,5+i*3.5f,7,5+i*3.5f,17);}paint.setAlpha(255);break;
                case "dropper":path(c,7,18,17,8,20,11,10,21,7,18);line(c,15,6,18,3);line(c,18,3,21,6);break;
                case "color":circle(c,12,12,9);paint.setStyle(Paint.Style.FILL);c.drawArc(3,3,21,21,-90,180,true,paint);paint.setStyle(Paint.Style.STROKE);break;
                case "size":line(c,12,3,12,21);path(c,8,7,12,3,16,7);path(c,8,17,12,21,16,17);break;
                case "undo":c.drawArc(5,5,21,21,205,235,false,paint);path(c,4,5,4,11,10,11);break;
                case "redo":c.drawArc(3,5,19,21,-55,235,false,paint);path(c,20,5,20,11,14,11);break;
                case "move":line(c,12,3,12,21);line(c,3,12,21,12);path(c,9,6,12,3,15,6);path(c,9,18,12,21,15,18);path(c,6,9,3,12,6,15);path(c,18,9,21,12,18,15);break;
                case "rotate":c.drawArc(4,4,20,20,35,285,false,paint);path(c,17,3,21,4,20,8);break;
                case "fit":path(c,9,3,3,3,3,9);path(c,15,3,21,3,21,9);path(c,3,15,3,21,9,21);path(c,21,15,21,21,15,21);break;
                case "gray":circle(c,12,12,9);c.drawArc(3,3,21,21,-90,180,false,paint);break;
                case "invert":circle(c,12,12,9);line(c,12,3,12,21);break;
                case "blur":for(int i=0;i<3;i++)circle(c,12,12,3+i*3);break;
                case "adjust":for(int y=6;y<=18;y+=6){line(c,4,y,20,y);circle(c,y==6?9:y==12?15:11,y,2);}break;
                case "blend":circle(c,9,12,6);circle(c,15,12,6);break;
                case "mask":rect(c,3,4,21,20);line(c,12,4,12,20);break;
                case "scale":path(c,4,9,4,4,9,4);path(c,15,4,20,4,20,9);path(c,4,15,4,20,9,20);path(c,15,20,20,20,20,15);break;
                case "duplicate":rect(c,7,4,20,17);rect(c,4,7,17,20);break;
                case "merge":path(c,4,7,12,12,20,7);path(c,4,17,12,12,20,17);break;
                case "levels":for(int i=0;i<5;i++)rect(c,4+i*3.5f,18-(i%3)*4,6+i*3.5f,20);break;
                case "curve":Path curve=new Path();curve.moveTo(3,19);curve.cubicTo(8,19,7,5,13,12);curve.cubicTo(17,17,18,5,21,5);c.drawPath(curve,paint);break;
                case "threshold":rect(c,4,4,20,20);line(c,12,4,12,20);line(c,4,12,20,12);break;
                case "posterize":for(int y=5;y<20;y+=5)for(int x=5;x<20;x+=5)rect(c,x,y,x+3,y+3);break;
                case "sharpen":path(c,12,2,14,9,21,12,14,14,12,22,10,14,3,12,10,9,12,2);break;
                case "edge":path(c,4,20,8,5,12,17,16,5,20,20);break;
                case "eye":c.drawOval(2,7,22,17,paint);circle(c,12,12,3);break;
                case "up":path(c,5,14,12,6,19,14);line(c,12,6,12,21);break;
                case "delete":rect(c,5,7,19,21);line(c,3,5,21,5);line(c,9,3,15,3);line(c,9,10,9,18);line(c,15,10,15,18);break;
                case "lock":rect(c,5,10,19,21);c.drawArc(8,3,16,14,180,180,false,paint);break;
                case "export":line(c,12,17,12,3);path(c,7,8,12,3,17,8);path(c,4,15,4,21,20,21,20,15);break;
                default:circle(c,12,12,8);line(c,8,12,16,12);line(c,12,8,12,16);break;
            }canvas.restore();}
    }
    private void setTool(boolean erase){selectionMode=false;cloneMode=false;gradientMode=false;drawMode=0;eraser=erase;status.setText(erase?"Eraser active • draw on selected paint layer":"Brush active • draw on selected paint layer");}
    private void activatePencil(){if(!valid())return;selectionMode=false;cloneMode=false;gradientMode=false;drawMode=0;paintMode=0;eraser=false;brushPreset=4;brushHardness=100f;brushSpacing=5f;brushOpacity=1f;status.setText("Pencil active • crisp ink stroke");}
    private void setShapeTool(int mode){if(!valid())return;selectionMode=false;cloneMode=false;gradientMode=false;eyedropperArmed=false;drawMode=mode;eraser=false;String[] names={"Brush","Line","Rectangle","Ellipse","Bucket"};status.setText(names[mode]+" tool active • draw on selected layer");}
    private void toggleClone(){if(!valid())return;if(editMask){toast("Switch back to pixel editing before using Clone Stamp.");return;}selectionMode=false;gradientMode=false;cloneMode=true;cloneSourceSet=false;status.setText("Clone Stamp • tap once to set source, then paint");}
    private void toggleGradient(){if(!valid())return;selectionMode=false;cloneMode=false;gradientMode=true;status.setText("Gradient • drag across the canvas to apply foreground-to-transparent");}
    private void activateEyedropper(){if(!valid())return;selectionMode=false;cloneMode=false;gradientMode=false;status.setText("Eyedropper • tap a pixel to sample its color");eyedropperArmed=true;}
    private void toggleSelection(boolean ellipse){if(layers.isEmpty()){toast("Open an image first.");return;}releaseSelectionMask();selectionInverted=false;selectionPath=null;polygonPoints.clear();selectionMode=true;selecting=false;ellipseSelection=ellipse;freeLassoMode=false;polygonSelectionMode=false;quickSelect=false;fuzzyArmed=false;status.setText(ellipse?"Ellipse selection • drag on canvas":"Rectangle selection • drag on canvas");}
    private void clearSelection(){selection=null;selectionPath=null;releaseSelectionMask();polygonPoints.clear();freeLassoPoints.clear();freeLassoMode=false;magneticLassoMode=false;fuzzyArmed=false;quickSelect=false;quickStrokeActive=false;quickSelectionPixels=null;selectionInverted=false;polygonSelectionMode=false;selectionMode=false;selecting=false;ellipseSelection=false;canvasView.invalidate();status.setText("Selection cleared");}
    private void toggleFreeLasso(boolean magnetic){if(layers.isEmpty()){toast("Open an image first.");return;}releaseSelectionMask();selection=null;selectionPath=null;polygonPoints.clear();freeLassoPoints.clear();polygonSelectionMode=false;ellipseSelection=false;freeLassoMode=true;magneticLassoMode=magnetic;quickSelect=false;fuzzyArmed=false;selectionMode=true;selecting=false;status.setText(magnetic?"Magnetic Lasso • trace a high-contrast edge":"Free Select • draw a closed outline");canvasView.invalidate();}
    private void armFuzzy(boolean quick){if(!valid())return;releaseSelectionMask();quickSelect=quick;fuzzyTolerance=quick?42f:24f;fuzzyArmed=!quick;selectionMode=true;freeLassoMode=false;polygonSelectionMode=false;ellipseSelection=false;if(quick){Bitmap bm=layers.get(selected).bitmap;int n=bm.getWidth()*bm.getHeight();if((long)bm.getWidth()*bm.getHeight()>6000000L){quickSelect=false;selectionMode=false;toast("Quick Selection is limited to 6 megapixels.");return;}quickSelectionPixels=new int[n];quickBrushSize=Math.max(28f,brushSize*3f);selection=null;selectionPath=null;selectionInverted=false;status.setText("Quick Selection Brush • paint over the subject; brush size "+Math.round(quickBrushSize)+" px");}else status.setText("Fuzzy Select • tap a connected color region");}
    private void buildFuzzySelection(int sx,int sy){Bitmap bm=layers.get(selected).bitmap;int w=bm.getWidth(),h=bm.getHeight();if((long)w*h>6000000L){toast("Selection limited to 6 megapixels.");return;}int[] px=new int[w*h];bm.getPixels(px,0,w,0,0,w,h);int seed=px[sy*w+sx];boolean[] seen=new boolean[px.length],selectedPixels=new boolean[px.length];int[] q=new int[px.length];int head=0,tail=0;q[tail++]=sy*w+sx;seen[sy*w+sx]=true;while(head<tail){int idx=q[head++],x=idx%w,y=idx/w,c=px[idx];int diff=Math.abs(Color.red(c)-Color.red(seed))+Math.abs(Color.green(c)-Color.green(seed))+Math.abs(Color.blue(c)-Color.blue(seed));if(diff>fuzzyTolerance*3)continue;selectedPixels[idx]=true;if(x>0&&!seen[idx-1]){seen[idx-1]=true;q[tail++]=idx-1;}if(x+1<w&&!seen[idx+1]){seen[idx+1]=true;q[tail++]=idx+1;}if(y>0&&!seen[idx-w]){seen[idx-w]=true;q[tail++]=idx-w;}if(y+1<h&&!seen[idx+w]){seen[idx+w]=true;q[tail++]=idx+w;}}Path p=new Path();for(int y=0;y<h;y++){int x=0;while(x<w){while(x<w&&!selectedPixels[y*w+x])x++;int left=x;while(x<w&&selectedPixels[y*w+x])x++;if(x>left)p.addRect(left,y,x,y+1,Path.Direction.CW);}}releaseSelectionMask();selectionPath=p;if(selection==null)selection=new RectF();p.computeBounds(selection,true);selectionMode=false;selectionInverted=false;canvasView.invalidate();status.setText("Fuzzy connected-color selection ready");}
    private void selectionRefineDialog(){if(selection==null||layers.isEmpty()){toast("Create a selection first.");return;}LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(14),dp(8),dp(14),dp(8));TextView tv=label("Radius: 4 px",13,WHITE);box.addView(tv);SeekBar radius=new SeekBar(this);radius.setMax(64);radius.setProgress(4);box.addView(radius);radius.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){tv.setText("Radius: "+Math.max(1,v)+" px");}});new AlertDialog.Builder(this).setTitle("Selection mask refinement").setView(box).setItems(new String[]{"Feather • soft edge","Grow • expand mask","Shrink • contract mask"},(d,which)->applySelectionRefinement(which,Math.max(1,radius.getProgress()))).setNegativeButton("Cancel",null).show();}
    private void resizeSelection(float d){if(selection==null)return;applySelectionRefinement(d>=0?1:2,Math.max(1,Math.round(Math.abs(d))));}
    private void togglePolygonSelection(){if(layers.isEmpty()){toast("Open an image first.");return;}releaseSelectionMask();selectionInverted=false;selection=null;selectionPath=null;polygonPoints.clear();ellipseSelection=false;selecting=false;selectionMode=true;polygonSelectionMode=true;quickSelect=false;fuzzyArmed=false;freeLassoMode=false;status.setText("Polygon Lasso • tap around the subject, then Finish Polygon");canvasView.invalidate();}
    private void undoPolygonPoint(){if(!polygonSelectionMode||polygonPoints.isEmpty()){toast("There is no lasso point to undo.");return;}polygonPoints.remove(polygonPoints.size()-1);rebuildPolygonPath(false);canvasView.invalidate();status.setText("Lasso point removed • "+polygonPoints.size()+" points");}
    private void rebuildPolygonPath(boolean close){selectionPath=new Path();if(polygonPoints.isEmpty()){selection=null;return;}selectionPath.moveTo(polygonPoints.get(0).x,polygonPoints.get(0).y);float minX=polygonPoints.get(0).x,maxX=minX,minY=polygonPoints.get(0).y,maxY=minY;for(int i=1;i<polygonPoints.size();i++){PointF p=polygonPoints.get(i);selectionPath.lineTo(p.x,p.y);minX=Math.min(minX,p.x);maxX=Math.max(maxX,p.x);minY=Math.min(minY,p.y);maxY=Math.max(maxY,p.y);}if(close&&polygonPoints.size()>=3)selectionPath.close();selection=new RectF(minX,minY,maxX,maxY);}
    private void finishPolygonSelection(){if(!polygonSelectionMode)return;if(polygonPoints.size()<3){toast("A polygon selection needs at least three points.");return;}rebuildPolygonPath(true);polygonSelectionMode=false;selectionMode=false;status.setText("Polygon selection ready • paint, fill, clear or crop within its boundary");canvasView.invalidate();}
    private boolean insideSelection(float x,float y){if(selection==null)return false;boolean inside;if(refinedSelectionMask!=null&&!refinedSelectionMask.isRecycled()){int ix=(int)x,iy=(int)y;inside=ix>=0&&iy>=0&&ix<refinedSelectionMask.getWidth()&&iy<refinedSelectionMask.getHeight()&&Color.alpha(refinedSelectionMask.getPixel(ix,iy))>8;}else{inside=selection.contains(x,y);if(inside){if(selectionPath==null)inside=ellipseSelection?ellipseContains(x,y):true;else{Region region=new Region();Region bounds=new Region((int)Math.floor(selection.left),(int)Math.floor(selection.top),(int)Math.ceil(selection.right),(int)Math.ceil(selection.bottom));region.setPath(selectionPath,bounds);inside=region.contains((int)x,(int)y);}}}return selectionInverted?!inside:inside;}
    private boolean ellipseContains(float x,float y){float rx=Math.max(1f,selection.width()/2f),ry=Math.max(1f,selection.height()/2f);float dx=(x-selection.centerX())/rx,dy=(y-selection.centerY())/ry;return dx*dx+dy*dy<=1f;}
    private void clipSelection(Canvas c){if(selection==null)return;Path shape=new Path();if(selectionPath!=null)shape.set(selectionPath);else if(ellipseSelection)shape.addOval(selection,Path.Direction.CW);else shape.addRect(selection,Path.Direction.CW);if(selectionInverted){Path outside=new Path();outside.addRect(0,0,c.getWidth(),c.getHeight(),Path.Direction.CW);outside.setFillType(Path.FillType.EVEN_ODD);outside.addPath(shape);c.clipPath(outside);}else c.clipPath(shape);}
    private void activatePaintMode(int mode){if(!valid())return;if(editMask){toast("Switch to pixel editing first.");return;}selectionMode=false;cloneMode=false;gradientMode=false;drawMode=0;paintMode=mode;eraser=false;status.setText(new String[]{"Brush","Smudge","Dodge","Burn","Airbrush"}[mode]+" active");}
    private void brushPresetsDialog(){String[] names={"Hard Round","Soft Round","Airbrush","Chalk","Ink Pen","Texture"};new AlertDialog.Builder(this).setTitle("Brush Presets").setItems(names,(d,w)->{brushPreset=w;brushHardness=w==1||w==2?25:100;brushSpacing=w==3||w==5?35:12;paintMode=w==2?4:0;status.setText(names[w]+" • spacing "+brushSpacing+"%");}).show();}
    private Paint shapePaint(){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(editMask?Color.WHITE:brushColor);p.setAlpha(Math.round(brushOpacity*255));p.setStrokeWidth(brushSize);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(shapeFilled&&drawMode>=2&&drawMode<=3?Paint.Style.FILL:Paint.Style.STROKE);if(brushHardness<100f){float blur=Math.max(.5f,brushSize*(100f-brushHardness)/250f);p.setMaskFilter(new BlurMaskFilter(blur,BlurMaskFilter.Blur.NORMAL));}if(brushPreset==2||paintMode==4){p.setMaskFilter(new BlurMaskFilter(Math.max(1,brushSize*.7f),BlurMaskFilter.Blur.NORMAL));p.setAlpha(Math.round(brushOpacity*100));}if(eraser)p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));return p;}
    private void drawShape(float x,float y){if(!validQuiet())return;Layer l=layers.get(selected);if(l.locked)return;Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;Canvas c=new Canvas(target);clipSelection(c);Paint p=shapePaint();if(drawMode==1)c.drawLine(shapeStartX,shapeStartY,x,y,p);else{RectF r=new RectF(Math.min(shapeStartX,x),Math.min(shapeStartY,y),Math.max(shapeStartX,x),Math.max(shapeStartY,y));if(drawMode==2)c.drawRect(r,p);else if(drawMode==3)c.drawOval(r,p);}saveProject();status.setText(drawMode==1?"Line drawn":drawMode==2?"Rectangle drawn":"Ellipse drawn");}
    private Bitmap buildSelectionMask(int width,int height){if(refinedSelectionMask!=null&&!refinedSelectionMask.isRecycled()&&refinedSelectionMask.getWidth()==width&&refinedSelectionMask.getHeight()==height)return refinedSelectionMask.copy(Bitmap.Config.ARGB_8888,true);Bitmap mask=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas mc=new Canvas(mask);Path shape=new Path();if(selectionPath!=null)shape.set(selectionPath);else if(ellipseSelection)shape.addOval(selection,Path.Direction.CW);else if(selection!=null)shape.addRect(selection,Path.Direction.CW);Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG);edge.setColor(Color.WHITE);if(selectionInverted){mc.drawColor(Color.WHITE);edge.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));}mc.drawPath(shape,edge);return mask;}
    private void applySelectionFill(Bitmap target,int color,boolean clear){
        int width=target.getWidth(),height=target.getHeight();
        if((long)width*height>12000000L){toast("Feathered selection operations are limited to 12 megapixels.");return;}
        Bitmap mask=buildSelectionMask(width,height);
        int[] pixels=new int[width*height],coverage=new int[width*height];
        target.getPixels(pixels,0,width,0,0,width,height);
        mask.getPixels(coverage,0,width,0,0,width,height);
        mask.recycle();
        for(int i=0;i<pixels.length;i++){
            int cov=Color.alpha(coverage[i]);
            if(cov==0)continue;
            int dst=pixels[i],da=Color.alpha(dst);
            if(clear){
                pixels[i]=Color.argb(da*(255-cov)/255,Color.red(dst),Color.green(dst),Color.blue(dst));
            }else{
                int sa=Color.alpha(color)*cov/255;
                if(sa==0)continue;
                int outA=sa+da*(255-sa)/255;
                if(outA==0){pixels[i]=Color.TRANSPARENT;continue;}
                int r=(Color.red(color)*sa+Color.red(dst)*da*(255-sa)/255)/outA;
                int g=(Color.green(color)*sa+Color.green(dst)*da*(255-sa)/255)/outA;
                int b=(Color.blue(color)*sa+Color.blue(dst)*da*(255-sa)/255)/outA;
                pixels[i]=Color.argb(outA,r,g,b);
            }
        }
        target.setPixels(pixels,0,width,0,0,width,height);
    }
    private void fillSelection(){
        if(!valid())return;if(selection==null){toast("Create a selection first.");return;}
        Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer first.");return;}
        checkpoint();Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;
        applySelectionFill(target,editMask?Color.WHITE:brushColor,false);
        saveProject();canvasView.invalidate();status.setText(selectionFeather>0?"Feathered selection filled":"Selection filled with foreground color");
    }
    private void clearSelectionPixels(){
        if(!valid())return;if(selection==null){toast("Create a selection first.");return;}
        Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer first.");return;}
        checkpoint();Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;
        applySelectionFill(target,Color.TRANSPARENT,true);
        saveProject();canvasView.invalidate();status.setText(selectionFeather>0?"Feathered selection cleared":"Selected pixels cleared");
    }

    private void releaseSelectionMask(){if(refinedSelectionMask!=null&&!refinedSelectionMask.isRecycled())refinedSelectionMask.recycle();refinedSelectionMask=null;}
    private void applySelectionRefinement(int mode,int radius){if(selection==null||layers.isEmpty())return;int w=layers.get(selected).bitmap.getWidth(),h=layers.get(selected).bitmap.getHeight();if((long)w*h>8000000L){toast("Selection refinement is limited to 8 megapixels.");return;}Bitmap mask=buildSelectionMask(w,h);if(mode==0)blurMask(mask,radius);else morphologyMask(mask,radius,mode==1);releaseSelectionMask();refinedSelectionMask=mask;selectionFeather=0;selectionInverted=false;selectionPath=selectionMaskToPath(mask);selection=selectionMaskBounds(mask);ellipseSelection=false;canvasView.invalidate();status.setText(mode==0?"Feather applied to selection mask":mode==1?"Selection mask expanded":"Selection mask contracted");}
    private RectF selectionMaskBounds(Bitmap mask){int w=mask.getWidth(),h=mask.getHeight(),minX=w,minY=h,maxX=-1,maxY=-1;int[] row=new int[w];for(int y=0;y<h;y++){mask.getPixels(row,0,w,0,y,w,1);for(int x=0;x<w;x++)if(Color.alpha(row[x])>0){if(x<minX)minX=x;if(x>maxX)maxX=x;if(y<minY)minY=y;if(y>maxY)maxY=y;}}return maxX<minX?new RectF(0,0,0,0):new RectF(minX,minY,maxX+1,maxY+1);}
    private Path selectionMaskToPath(Bitmap mask){int w=mask.getWidth(),h=mask.getHeight();int[] row=new int[w];Path p=new Path();for(int y=0;y<h;y++){mask.getPixels(row,0,w,0,y,w,1);int x=0;while(x<w){while(x<w&&Color.alpha(row[x])<128)x++;int left=x;while(x<w&&Color.alpha(row[x])>=128)x++;if(x>left)p.addRect(left,y,x,y+1,Path.Direction.CW);}}return p;}
    private void applySelectionCoverage(Bitmap target,Bitmap before){if(before==null||before.isRecycled()||selection==null)return;Bitmap mask=buildSelectionMask(target.getWidth(),target.getHeight());int w=target.getWidth(),h=target.getHeight(),n=w*h;if((long)n>8000000L){mask.recycle();before.recycle();return;}int[] old=new int[n],now=new int[n],coverage=new int[n];before.getPixels(old,0,w,0,0,w,h);target.getPixels(now,0,w,0,0,w,h);mask.getPixels(coverage,0,w,0,0,w,h);for(int i=0;i<n;i++){int a=Color.alpha(coverage[i]);if(selectionInverted)a=255-a;if(a>=255)continue;if(a<=0){now[i]=old[i];continue;}int x=now[i],o=old[i];int oa=Color.alpha(o),na=Color.alpha(x);now[i]=Color.argb((na*a+oa*(255-a))/255,(Color.red(x)*a+Color.red(o)*(255-a))/255,(Color.green(x)*a+Color.green(o)*(255-a))/255,(Color.blue(x)*a+Color.blue(o)*(255-a))/255);}target.setPixels(now,0,w,0,0,w,h);mask.recycle();before.recycle();}
    private void quickSelectBrush(float cx,float cy){if(!validQuiet()||quickSelectionPixels==null)return;Bitmap bm=layers.get(selected).bitmap;int w=bm.getWidth(),h=bm.getHeight();int r=Math.max(4,Math.round(quickBrushSize*.5f));int l=Math.max(0,(int)cx-r),t=Math.max(0,(int)cy-r),rr=Math.min(w-1,(int)cx+r),bb=Math.min(h-1,(int)cy+r);int bw=rr-l+1,bh=bb-t+1;if(bw<=0||bh<=0)return;boolean[] seen=new boolean[bw*bh];int[] q=new int[bw*bh];int sx=Math.max(l,Math.min(rr,Math.round(cx))),sy=Math.max(t,Math.min(bb,Math.round(cy)));int seed=bm.getPixel(sx,sy);int head=0,tail=0,start=(sy-t)*bw+(sx-l);q[tail++]=start;seen[start]=true;while(head<tail){int pos=q[head++],px=l+pos%bw,py=t+pos/bw;float dx=px-cx,dy=py-cy;if(dx*dx+dy*dy>r*r)continue;int c=bm.getPixel(px,py);int diff=Math.abs(Color.red(c)-Color.red(seed))+Math.abs(Color.green(c)-Color.green(seed))+Math.abs(Color.blue(c)-Color.blue(seed));if(diff>fuzzyTolerance*3)continue;quickSelectionPixels[py*w+px]=Color.WHITE;if(px>l){int z=pos-1;if(!seen[z]){seen[z]=true;q[tail++]=z;}}if(px<rr){int z=pos+1;if(!seen[z]){seen[z]=true;q[tail++]=z;}}if(py>t){int z=pos-bw;if(!seen[z]){seen[z]=true;q[tail++]=z;}}if(py<bb){int z=pos+bw;if(!seen[z]){seen[z]=true;q[tail++]=z;}}}}
    private void finishQuickSelectionStroke(){if(quickSelectionPixels==null||layers.isEmpty())return;Bitmap mask=Bitmap.createBitmap(layers.get(selected).bitmap.getWidth(),layers.get(selected).bitmap.getHeight(),Bitmap.Config.ARGB_8888);mask.setPixels(quickSelectionPixels,0,mask.getWidth(),0,0,mask.getWidth(),mask.getHeight());releaseSelectionMask();refinedSelectionMask=mask;selectionPath=selectionMaskToPath(mask);if(selection==null)selection=new RectF();selectionPath.computeBounds(selection,true);ellipseSelection=false;selectionInverted=false;canvasView.invalidate();status.setText("Quick Selection • brush again to add more • switch tools to apply");}
    private PointF snapMagneticEdge(Bitmap bm,float x,float y,PointF previous){int w=bm.getWidth(),h=bm.getHeight(),radius=12;int cx=Math.max(1,Math.min(w-2,Math.round(x))),cy=Math.max(1,Math.min(h-2,Math.round(y)));float best=-Float.MAX_VALUE,bx=x,by=y;float pdx=previous==null?0:x-previous.x,pdy=previous==null?0:y-previous.y,plen=(float)Math.hypot(pdx,pdy);for(int yy=Math.max(1,cy-radius);yy<=Math.min(h-2,cy+radius);yy+=2)for(int xx=Math.max(1,cx-radius);xx<=Math.min(w-2,cx+radius);xx+=2){float dist=(float)Math.hypot(xx-x,yy-y);if(dist>radius)continue;float gx=lum(bm.getPixel(xx+1,yy))-lum(bm.getPixel(xx-1,yy));float gy=lum(bm.getPixel(xx,yy+1))-lum(bm.getPixel(xx,yy-1));float mag=(float)Math.hypot(gx,gy);float align=1f;if(plen>2&&mag>0){float dot=Math.abs((gx*(-pdy)+gy*pdx)/(mag*plen));align=1f-.65f*Math.min(1,dot);}float score=mag*align-dist*3.2f;if(score>best){best=score;bx=xx;by=yy;}}return new PointF(bx,by);}
    private float lum(int c){return .2126f*Color.red(c)+.7152f*Color.green(c)+.0722f*Color.blue(c);}
    private float linear(float c){c/=255f;return c<=.04045f?c/12.92f:(float)Math.pow((c+.055f)/1.055f,2.4);}
    private int srgb(float c){c=Math.max(0,Math.min(1,c));float v=c<=.0031308f?12.92f*c:1.055f*(float)Math.pow(c,1/2.4)-.055f;return clamp(Math.round(v*255));}
    private int selectionCoverageAt(int x,int y){if(selection==null)return 255;if(refinedSelectionMask!=null&&!refinedSelectionMask.isRecycled()){if(x<0||y<0||x>=refinedSelectionMask.getWidth()||y>=refinedSelectionMask.getHeight())return 0;int a=Color.alpha(refinedSelectionMask.getPixel(x,y));return selectionInverted?255-a:a;}return insideSelection(x+.5f,y+.5f)?255:0;}
    private void beginSmudge(Bitmap target,float x,float y){int ix=Math.max(0,Math.min(target.getWidth()-1,(int)x)),iy=Math.max(0,Math.min(target.getHeight()-1,(int)y));int c=target.getPixel(ix,iy);smudgeR=Color.red(c);smudgeG=Color.green(c);smudgeB=Color.blue(c);smudgeLoaded=true;}
    private void smudgeStroke(Bitmap target,float x,float y){
        if(!smudgeLoaded)beginSmudge(target,x,y);
        int radius=Math.max(2,Math.round(brushSize*.5f)),w=target.getWidth(),h=target.getHeight();
        int left=Math.max(0,(int)x-radius),top=Math.max(0,(int)y-radius),right=Math.min(w-1,(int)x+radius),bottom=Math.min(h-1,(int)y+radius);
        if(right<left||bottom<top)return;
        int[] row=new int[right-left+1];
        for(int py=top;py<=bottom;py++){
            target.getPixels(row,0,row.length,left,py,row.length,1);
            for(int j=0;j<row.length;j++){
                int px=left+j;float dist=(float)Math.hypot(px-x,py-y);
                if(dist>radius)continue;
                int cov=selectionCoverageAt(px,py);if(cov<=0)continue;
                float fall=1f-dist/radius,amount=fall*fall*brushOpacity*.72f*(cov/255f);
                int c=row[j];
                int nr=clamp(Math.round(Color.red(c)*(1-amount)+smudgeR*amount));
                int ng=clamp(Math.round(Color.green(c)*(1-amount)+smudgeG*amount));
                int nb=clamp(Math.round(Color.blue(c)*(1-amount)+smudgeB*amount));
                row[j]=Color.argb(Color.alpha(c),nr,ng,nb);
            }
            target.setPixels(row,0,row.length,left,py,row.length,1);
        }
        int sx=Math.max(0,Math.min(w-1,(int)x)),sy=Math.max(0,Math.min(h-1,(int)y));
        int picked=target.getPixel(sx,sy);float pickup=.22f*brushOpacity;
        smudgeR=smudgeR*(1-pickup)+Color.red(picked)*pickup;
        smudgeG=smudgeG*(1-pickup)+Color.green(picked)*pickup;
        smudgeB=smudgeB*(1-pickup)+Color.blue(picked)*pickup;
    }
    private void toneStroke(Bitmap target,float x,float y,boolean dodge){int radius=Math.max(2,Math.round(brushSize*.5f)),w=target.getWidth(),h=target.getHeight(),left=Math.max(0,(int)x-radius),top=Math.max(0,(int)y-radius),right=Math.min(w-1,(int)x+radius),bottom=Math.min(h-1,(int)y+radius);int[] row=new int[right-left+1];for(int py=top;py<=bottom;py++){target.getPixels(row,0,row.length,left,py,row.length,1);for(int j=0;j<row.length;j++){int px=left+j;float dist=(float)Math.hypot(px-x,py-y);if(dist>radius)continue;int cov=selectionCoverageAt(px,py);if(cov<=0)continue;float fall=1f-dist/radius;float strength=Math.min(.95f,fall*fall*toneExposure*brushOpacity*(cov/255f));int c=row[j];if(Color.alpha(c)==0)continue;float r=linear(Color.red(c)),g=linear(Color.green(c)),b=linear(Color.blue(c));if(dodge){r=r+(1-r)*strength;g=g+(1-g)*strength;b=b+(1-b)*strength;}else{r=r*(1-strength);g=g*(1-strength);b=b*(1-strength);}row[j]=Color.argb(Color.alpha(c),srgb(r),srgb(g),srgb(b));}target.setPixels(row,0,row.length,left,py,row.length,1);}}
    private void chooseTextColor(Layer l){EditText hex=new EditText(this);hex.setSingleLine(true);hex.setHint("#RRGGBB or #AARRGGBB");hex.setText(String.format(Locale.US,"#%08X",l.textColor));new AlertDialog.Builder(this).setTitle("Text color").setView(hex).setPositiveButton("Set",(d,w)->{try{l.textColor=Color.parseColor(hex.getText().toString().trim());canvasView.invalidate();}catch(Exception e){toast("Invalid color value.");}}).setNegativeButton("Cancel",null).show();}
    private void alphaToSelection(){
        if(!valid())return;Layer layer=layers.get(selected);
        Bitmap source=maskedBitmap(layer);int width=source.getWidth(),height=source.getHeight();
        if((long)width*height>12000000L){source.recycle();toast("Alpha selection is limited to 12 megapixels.");return;}
        int[] pixels=new int[width*height];source.getPixels(pixels,0,width,0,0,width,height);source.recycle();
        Path path=new Path();int minX=width,minY=height,maxX=-1,maxY=-1;
        for(int y=0;y<height;y++){
            int x=0;
            while(x<width){
                while(x<width&&Color.alpha(pixels[y*width+x])<8)x++;
                int left=x;
                while(x<width&&Color.alpha(pixels[y*width+x])>=8)x++;
                if(x>left){path.addRect(left,y,x,y+1,Path.Direction.CW);minX=Math.min(minX,left);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y+1);}
            }
        }
        if(maxX<0){toast("The active layer has no visible pixels.");return;}
        selectionPath=path;selection=new RectF(minX,minY,maxX,maxY);ellipseSelection=false;
        selectionInverted=false;selectionMode=false;polygonSelectionMode=false;freeLassoMode=false;fuzzyArmed=false;
        canvasView.invalidate();status.setText("Selection loaded from layer alpha • transparent pixels excluded");
    }
    private void invertLayerAlpha(){
        if(!valid())return;Layer layer=layers.get(selected);
        if(layer.locked){toast("Unlock this layer first.");return;}
        Bitmap target=layer.bitmap;int width=target.getWidth(),height=target.getHeight();
        if((long)width*height>12000000L){toast("Alpha inversion is limited to 12 megapixels.");return;}
        checkpoint();int[] pixels=new int[width*height];target.getPixels(pixels,0,width,0,0,width,height);
        for(int i=0;i<pixels.length;i++){int p=pixels[i];pixels[i]=Color.argb(255-Color.alpha(p),Color.red(p),Color.green(p),Color.blue(p));}
        target.setPixels(pixels,0,width,0,0,width,height);saveProject();canvasView.invalidate();status.setText("Layer alpha inverted • RGB channels preserved");
    }
    private void floodFill(int sx,int sy){if(!validQuiet())return;Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer first.");return;}Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;int w=target.getWidth(),h=target.getHeight();if((long)w*h>12000000L){toast("Bucket fill is limited to 12 megapixels for memory safety.");return;}sx=Math.max(0,Math.min(w-1,sx));sy=Math.max(0,Math.min(h-1,sy));if(selection!=null&&!insideSelection(sx+.5f,sy+.5f)){toast("Tap inside the active selection.");return;}int[] pixels=new int[w*h];target.getPixels(pixels,0,w,0,0,w,h);int start=sy*w+sx,old=pixels[start],replacement=editMask?Color.WHITE:brushColor;if(old==replacement)return;int tolerance=28,head=0,tail=0;int[] queue=new int[pixels.length];boolean[] seen=new boolean[pixels.length];queue[tail++]=start;seen[start]=true;while(head<tail){int idx=queue[head++],px=idx%w,py=idx/w,col=pixels[idx];if(Math.abs(Color.red(col)-Color.red(old))>tolerance||Math.abs(Color.green(col)-Color.green(old))>tolerance||Math.abs(Color.blue(col)-Color.blue(old))>tolerance||Math.abs(Color.alpha(col)-Color.alpha(old))>tolerance)continue;if(selection!=null&&!insideSelection(px+.5f,py+.5f))continue;pixels[idx]=replacement;if(px>0&&!seen[idx-1]){seen[idx-1]=true;queue[tail++]=idx-1;}if(px+1<w&&!seen[idx+1]){seen[idx+1]=true;queue[tail++]=idx+1;}if(py>0&&!seen[idx-w]){seen[idx-w]=true;queue[tail++]=idx-w;}if(py+1<h&&!seen[idx+w]){seen[idx+w]=true;queue[tail++]=idx+w;}}checkpoint();target.setPixels(pixels,0,w,0,0,w,h);saveProject();canvasView.invalidate();status.setText("Bucket fill applied • tolerance 28");}
    private void pickBase(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK_BASE);}
    private void pickLayer(){if(layers.isEmpty()){toast("Open a base image first.");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK_LAYER);}
    private void pickAiResultAsLayer(){if(layers.isEmpty()){toast("Open a base image before importing an AI result.");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,PICK_AI_RESULT);}
    @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(res!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        if(req==PICK_BASE||req==PICK_LAYER||req==PICK_AI_RESULT){try(InputStream in=getContentResolver().openInputStream(u)){Bitmap src=BitmapFactory.decodeStream(in);if(src==null)throw new Exception("Unsupported image");if(req==PICK_BASE){clearLayers();layers.add(new Layer("Background",src.copy(Bitmap.Config.ARGB_8888,true)));}else{Bitmap base=layers.get(0).bitmap;Bitmap full=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(full);float scale=Math.min((float)base.getWidth()/src.getWidth(),(float)base.getHeight()/src.getHeight());float w=src.getWidth()*scale,h=src.getHeight()*scale;c.drawBitmap(src,null,new RectF((base.getWidth()-w)/2,(base.getHeight()-h)/2,(base.getWidth()+w)/2,(base.getHeight()+h)/2),new Paint(3));String layerName=req==PICK_AI_RESULT?"AI Result • Imported": "Image layer "+layers.size();layers.add(new Layer(layerName,full));}if(!src.isRecycled())src.recycle();selected=layers.size()-1;checkpoint();saveProject();refresh();status.setText(req==PICK_AI_RESULT?"AI result imported as a new editable layer":"Image layer imported");}catch(Exception e){toast("Could not open image: "+e.getMessage());}}
        else if(req==SAVE_IMAGE)writeExport(u);
    }
    private void clearLayers(){for(Layer l:layers){if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();}layers.clear();undo.clear();redo.clear();editMask=false;selection=null;selectionPath=null;polygonPoints.clear();polygonSelectionMode=false;selectionMode=false;ellipseSelection=false;}
    private void deleteSelectedLayer(){
        if(!valid())return;
        if(layers.size()==1){toast("The base layer cannot be deleted. Add another layer first.");return;}
        checkpoint();
        Layer removed=layers.remove(selected);
        if(removed.bitmap!=null&&!removed.bitmap.isRecycled())removed.bitmap.recycle();
        if(removed.mask!=null&&!removed.mask.isRecycled())removed.mask.recycle();
        selected=Math.max(0,Math.min(selected,layers.size()-1));
        saveProject();refresh();status.setText("Layer deleted");
    }
    private void newPaintLayer(){if(layers.isEmpty()){toast("Open an image first.");return;}Bitmap b=Bitmap.createBitmap(layers.get(0).bitmap.getWidth(),layers.get(0).bitmap.getHeight(),Bitmap.Config.ARGB_8888);checkpoint();layers.add(new Layer("Paint layer "+(layers.size()),b));selected=layers.size()-1;saveProject();refresh();}
    private void addText(){
        if(layers.isEmpty()){toast("Open an image first.");return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        EditText input=new EditText(this);input.setHint("Enter text • multiple lines supported");input.setMinLines(2);input.setMaxLines(5);input.setGravity(Gravity.TOP|Gravity.START);panel.addView(input,new LinearLayout.LayoutParams(-1,dp(104)));
        TextView sizeText=label("Font size: 64 px",13,WHITE);panel.addView(sizeText);SeekBar size=new SeekBar(this);size.setMax(190);size.setProgress(54);panel.addView(size);
        Spinner family=new Spinner(this);String[] families={"Sans serif","Serif","Monospace","Cursive"};family.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,families));panel.addView(label("Typeface",12,MUTED));panel.addView(family);
        Spinner style=new Spinner(this);String[] styles={"Regular","Bold","Italic","Bold italic"};style.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,styles));panel.addView(label("Style",12,MUTED));panel.addView(style);
        Spinner alignment=new Spinner(this);String[] aligns={"Left","Center","Right"};alignment.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,aligns));panel.addView(label("Alignment",12,MUTED));panel.addView(alignment);
        TextView xText=label("Horizontal position: 8%",13,WHITE);panel.addView(xText);SeekBar xPos=new SeekBar(this);xPos.setMax(84);xPos.setProgress(0);panel.addView(xPos);
        TextView yText=label("Vertical position: 50%",13,WHITE);panel.addView(yText);SeekBar yPos=new SeekBar(this);yPos.setMax(90);yPos.setProgress(40);panel.addView(yPos);
        CheckBox outline=new CheckBox(this);outline.setText("Add dark text outline");outline.setTextColor(WHITE);panel.addView(outline);
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int v,boolean u){sizeText.setText("Font size: "+(10+v)+" px");}});
        xPos.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int v,boolean u){xText.setText("Horizontal position: "+(8+v)+"%");}});
        yPos.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int v,boolean u){yText.setText("Vertical position: "+(5+v)+"%");}});
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Typography • New text layer").setView(scroll).setPositiveButton("Create layer",(d,w)->{
            String value=input.getText().toString();if(value.trim().isEmpty())return;Bitmap base=layers.get(0).bitmap;Bitmap bitmap=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);
            String[] names={"sans-serif","serif","monospace","cursive"};int fontStyle=new int[]{Typeface.NORMAL,Typeface.BOLD,Typeface.ITALIC,Typeface.BOLD_ITALIC}[style.getSelectedItemPosition()];
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);paint.setColor(brushColor);paint.setTextSize(10+size.getProgress());paint.setTypeface(Typeface.create(names[family.getSelectedItemPosition()],fontStyle));
            int a=alignment.getSelectedItemPosition();paint.setTextAlign(a==1?Paint.Align.CENTER:a==2?Paint.Align.RIGHT:Paint.Align.LEFT);
            float px=base.getWidth()*(a==1?.5f:a==2?.92f:(8+xPos.getProgress())/100f);float baseline=base.getHeight()*(5+yPos.getProgress())/100f;float lineHeight=paint.getTextSize()*1.2f;
            for(String line:value.split("\\n",-1)){if(outline.isChecked()){Paint stroke=new Paint(paint);stroke.setColor(Color.BLACK);stroke.setStyle(Paint.Style.STROKE);stroke.setStrokeJoin(Paint.Join.ROUND);stroke.setStrokeWidth(Math.max(2,paint.getTextSize()*.07f));canvas.drawText(line,px,baseline,stroke);}canvas.drawText(line,px,baseline,paint);baseline+=lineHeight;}
            checkpoint();Layer textLayer=new Layer("Text • "+value.substring(0,Math.min(16,value.length())),bitmap);textLayer.editableText=value;textLayer.textSize=paint.getTextSize();textLayer.textColor=brushColor;textLayer.textFamily=family.getSelectedItemPosition();textLayer.textStyle=style.getSelectedItemPosition();textLayer.textAlign=alignment.getSelectedItemPosition();textLayer.textX=px;textLayer.textY=base.getHeight()*(5+yPos.getProgress())/100f;textLayer.textOutline=outline.isChecked();layers.add(textLayer);selected=layers.size()-1;saveProject();refresh();status.setText("Editable text layer created");
        }).setNegativeButton("Cancel",null).show();
    }
    private void editTextLayer(){textPropertiesDialog();}

    private void textPropertiesDialog(){if(!valid())return;Layer l=layers.get(selected);if(l.editableText==null){toast("Select an editable text layer.");return;}LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(14),dp(8),dp(14),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(panel);EditText content=new EditText(this);content.setText(l.editableText);content.setMinLines(2);content.setMaxLines(6);content.setGravity(Gravity.TOP|Gravity.START);panel.addView(label("Text content",12,MUTED));panel.addView(content,new LinearLayout.LayoutParams(-1,dp(100)));TextView sizeLabel=label("Font size: "+Math.round(l.textSize)+" px",12,WHITE);panel.addView(sizeLabel);SeekBar size=new SeekBar(this);size.setMax(300);size.setProgress(Math.max(1,Math.min(300,Math.round(l.textSize)-8)));panel.addView(size);size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){sizeLabel.setText("Font size: "+(8+v)+" px");}});Spinner family=new Spinner(this);family.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Sans serif","Serif","Monospace","Cursive"}));family.setSelection(Math.max(0,Math.min(3,l.textFamily)));panel.addView(label("Typeface",12,MUTED));panel.addView(family);Spinner style=new Spinner(this);style.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Regular","Bold","Italic","Bold italic"}));style.setSelection(Math.max(0,Math.min(3,l.textStyle)));panel.addView(label("Style",12,MUTED));panel.addView(style);Spinner align=new Spinner(this);align.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Left","Center","Right"}));align.setSelection(Math.max(0,Math.min(2,l.textAlign)));panel.addView(label("Alignment",12,MUTED));panel.addView(align);EditText x=new EditText(this);x.setSingleLine(true);x.setInputType(8194);x.setHint("X position in pixels");x.setText(String.valueOf(l.textX));panel.addView(label("X position (px)",12,MUTED));panel.addView(x);EditText y=new EditText(this);y.setSingleLine(true);y.setInputType(8194);y.setHint("Baseline Y position in pixels");y.setText(String.valueOf(l.textY));panel.addView(label("Y position (px)",12,MUTED));panel.addView(y);TextView lineLabel=label("Line spacing: "+String.format(Locale.US,"%.2f",l.textLineSpacing)+"×",12,WHITE);panel.addView(lineLabel);SeekBar lineSpacing=new SeekBar(this);lineSpacing.setMax(220);lineSpacing.setProgress(Math.max(0,Math.min(220,Math.round((l.textLineSpacing-.8f)*100))));panel.addView(lineSpacing);lineSpacing.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){lineLabel.setText("Line spacing: "+String.format(Locale.US,"%.2f",.8f+v/100f)+"×");}});CheckBox outline=new CheckBox(this);outline.setText("Outline");outline.setTextColor(WHITE);outline.setChecked(l.textOutline);panel.addView(outline);CheckBox underline=new CheckBox(this);underline.setText("Underline");underline.setTextColor(WHITE);underline.setChecked(l.textUnderline);panel.addView(underline);CheckBox strike=new CheckBox(this);strike.setText("Strikethrough");strike.setTextColor(WHITE);strike.setChecked(l.textStrike);panel.addView(strike);CheckBox shadow=new CheckBox(this);shadow.setText("Drop shadow");shadow.setTextColor(WHITE);shadow.setChecked(l.textShadow);panel.addView(shadow);CheckBox background=new CheckBox(this);background.setText("Text background panel");background.setTextColor(WHITE);background.setChecked(l.textBackground);panel.addView(background);Button color=btn("Text color • "+String.format(Locale.US,"#%08X",l.textColor),false);panel.addView(color);color.setOnClickListener(v->chooseTextColor(l));new AlertDialog.Builder(this).setTitle("Typography • Full properties").setView(scroll).setPositiveButton("Apply",(d,w)->{String v=content.getText().toString();if(v.trim().isEmpty()){toast("Text cannot be empty.");return;}try{float px=Float.parseFloat(x.getText().toString().trim()),py=Float.parseFloat(y.getText().toString().trim());checkpoint();l.editableText=v;l.name="Text • "+v.substring(0,Math.min(16,v.length()));l.textSize=8+size.getProgress();l.textFamily=family.getSelectedItemPosition();l.textStyle=style.getSelectedItemPosition();l.textAlign=align.getSelectedItemPosition();l.textX=px;l.textY=py;l.textLineSpacing=.8f+lineSpacing.getProgress()/100f;l.textOutline=outline.isChecked();l.textUnderline=underline.isChecked();l.textStrike=strike.isChecked();l.textShadow=shadow.isChecked();l.textBackground=background.isChecked();saveProject();refresh();status.setText("Text properties updated • editable text remains vector-like metadata");}catch(Exception e){toast("Enter valid numeric X/Y positions.");}}).setNegativeButton("Cancel",null).show();}
    private void chooseColor(){String[] names={"White","Black","Red","Orange","Yellow","Green","Cyan","Blue","Purple"};int[] colors={Color.WHITE,Color.BLACK,Color.RED,0xffff9800,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,0xffaa66ff};new AlertDialog.Builder(this).setTitle("Brush color").setItems(names,(d,w)->{brushColor=colors[w];status.setText("Brush color: "+names[w]);}).show();}
    private void chooseBlend(){if(!valid())return;String[] names={"Normal","Multiply","Screen","Add","Darken","Lighten","Source Atop","Destination Over","Xor","Source In","Source Out","Destination Atop"};new AlertDialog.Builder(this).setTitle("Layer blend mode").setItems(names,(d,w)->{checkpoint();layers.get(selected).blend=w;saveProject();refresh();}).show();}
    private void filter(int type){if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Layer is locked.");return;}checkpoint();if(type==2){Bitmap blurred=gaussianBlur(l.bitmap,5);l.bitmap.recycle();l.bitmap=blurred;saveProject();refresh();return;}Bitmap out=Bitmap.createBitmap(l.bitmap.getWidth(),l.bitmap.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);Paint p=new Paint(3);if(type==0){ColorMatrix m=new ColorMatrix();m.setSaturation(0);p.setColorFilter(new ColorMatrixColorFilter(m));}else if(type==1){ColorMatrix m=new ColorMatrix(new float[]{-1,0,0,0,255,0,-1,0,0,255,0,0,-1,0,255,0,0,0,1,0});p.setColorFilter(new ColorMatrixColorFilter(m));}c.drawBitmap(l.bitmap,0,0,p);l.bitmap.recycle();l.bitmap=out;saveProject();refresh();}
    private Bitmap gaussianBlur(Bitmap src,int radius){int w=src.getWidth(),h=src.getHeight();int[] in=new int[w*h],tmp=new int[w*h],out=new int[w*h];src.getPixels(in,0,w,0,0,w,h);float sigma=Math.max(1f,radius/2f);float[] k=new float[radius*2+1];float sum=0;for(int i=-radius;i<=radius;i++){float v=(float)Math.exp(-(i*i)/(2*sigma*sigma));k[i+radius]=v;sum+=v;}for(int i=0;i<k.length;i++)k[i]/=sum;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){float a=0,r=0,g=0,b=0;for(int i=-radius;i<=radius;i++){int xx=Math.max(0,Math.min(w-1,x+i)),col=in[y*w+xx];float q=k[i+radius];a+=Color.alpha(col)*q;r+=Color.red(col)*q;g+=Color.green(col)*q;b+=Color.blue(col)*q;}tmp[y*w+x]=Color.argb((int)a,(int)r,(int)g,(int)b);}
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){float a=0,r=0,g=0,b=0;for(int i=-radius;i<=radius;i++){int yy=Math.max(0,Math.min(h-1,y+i)),col=tmp[yy*w+x];float q=k[i+radius];a+=Color.alpha(col)*q;r+=Color.red(col)*q;g+=Color.green(col)*q;b+=Color.blue(col)*q;}out[y*w+x]=Color.argb((int)a,(int)r,(int)g,(int)b);}
        Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);result.setPixels(out,0,w,0,0,w,h);return result;}
    private void adjustmentsDialog(){if(!valid())return;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));int[] v={0,100,100,0};String[] labels={"Brightness","Contrast","Saturation","Hue"};int[] max={200,200,200,360};int[] min={-100,0,0,-180};SeekBar[] bars=new SeekBar[4];TextView[] values=new TextView[4];for(int i=0;i<4;i++){final int n=i;TextView t=label(labels[i]+": "+v[i],13,WHITE);box.addView(t);SeekBar s=new SeekBar(this);s.setMax(max[i]-min[i]);s.setProgress(v[i]-min[i]);box.addView(s);bars[i]=s;values[i]=t;s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){v[n]=p+min[n];t.setText(labels[n]+": "+v[n]);}});}new AlertDialog.Builder(this).setTitle("Color adjustments").setView(box).setPositiveButton("Apply",(d,w)->applyAdjustments(v[0],v[1]/100f,v[2]/100f,v[3])).setNegativeButton("Cancel",null).show();}
    private void applyAdjustments(int brightness,float contrast,float saturation,float hue){if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Layer is locked.");return;}checkpoint();ColorMatrix color=new ColorMatrix();color.setSaturation(saturation);ColorMatrix hueMatrix=new ColorMatrix();hueMatrix.setRotate(0,hue);hueMatrix.postConcat(makeHueRotate(1,hue));hueMatrix.postConcat(makeHueRotate(2,hue));color.postConcat(hueMatrix);float t=(1f-contrast)*128f+brightness*2.55f;ColorMatrix tone=new ColorMatrix(new float[]{contrast,0,0,0,t,0,contrast,0,0,t,0,0,contrast,0,t,0,0,0,1,0});color.postConcat(tone);Bitmap out=Bitmap.createBitmap(l.bitmap.getWidth(),l.bitmap.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);Paint p=new Paint(3);p.setColorFilter(new ColorMatrixColorFilter(color));c.drawBitmap(l.bitmap,0,0,p);l.bitmap.recycle();l.bitmap=out;saveProject();refresh();}
    private ColorMatrix makeHueRotate(int axis,float degrees){ColorMatrix m=new ColorMatrix();m.setRotate(axis,degrees);return m;}
    private void applyLookup(int[] lut){if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Layer is locked.");return;}checkpoint();int w=l.bitmap.getWidth(),h=l.bitmap.getHeight();int[] px=new int[w*h];l.bitmap.getPixels(px,0,w,0,0,w,h);for(int i=0;i<px.length;i++){int p=px[i];px[i]=Color.argb(Color.alpha(p),lut[Color.red(p)],lut[Color.green(p)],lut[Color.blue(p)]);}Bitmap n=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);n.setPixels(px,0,w,0,0,w,h);l.bitmap.recycle();l.bitmap=n;saveProject();refresh();}
    private void levelsDialog(){if(!valid())return;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));int[] v={0,100,255};String[] names={"Input black point","Gamma ×100","Input white point"};int[] mins={0,20,155},maxs={100,300,255};for(int i=0;i<3;i++){final int k=i;TextView t=label(names[i]+": "+v[i],13,WHITE);box.addView(t);SeekBar b=new SeekBar(this);b.setMax(maxs[i]-mins[i]);b.setProgress(v[i]-mins[i]);box.addView(b);b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean u){v[k]=p+mins[k];t.setText(names[k]+": "+v[k]);}});}new AlertDialog.Builder(this).setTitle("Levels").setView(box).setPositiveButton("Apply",(d,w)->{if(v[2]<=v[0]){toast("White point must be above black point.");return;}int[] lut=new int[256];double gamma=v[1]/100.0;for(int i=0;i<256;i++){double x=Math.max(0,Math.min(1,(i-v[0])/(double)(v[2]-v[0])));lut[i]=(int)Math.round(255*Math.pow(x,1.0/gamma));}applyLookup(lut);}).setNegativeButton("Cancel",null).show();}
    private void colorTransformDialog(int kind){if(!valid())return;String title=kind==0?"HSL":kind==1?"Color Balance":"Selective Color";String[] names=kind==0?new String[]{"Hue","Saturation","Lightness"}:kind==1?new String[]{"Red / Cyan","Green / Magenta","Blue / Yellow"}:new String[]{"Reds","Greens","Blues"};int[] values={100,100,100};LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(14),dp(8),dp(14),dp(8));for(int i=0;i<3;i++){final int k=i;TextView t=label(names[i]+": 0",12,WHITE);box.addView(t);SeekBar b=new SeekBar(this);b.setMax(200);b.setProgress(100);box.addView(b);b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int v,boolean u){values[k]=v;t.setText(names[k]+": "+(v-100));}});}new AlertDialog.Builder(this).setTitle(title).setView(box).setPositiveButton("Apply",(d,w)->applyColorTransform(kind,values)).setNegativeButton("Cancel",null).show();}
    private void applyColorTransform(int kind,int[] v){Layer l=layers.get(selected);if(l.locked){toast("Unlock layer first.");return;}int w=l.bitmap.getWidth(),h=l.bitmap.getHeight();if((long)w*h>16000000L){toast("Limited to 16 megapixels.");return;}checkpoint();int[] px=new int[w*h];l.bitmap.getPixels(px,0,w,0,0,w,h);float[] hsv=new float[3];for(int i=0;i<px.length;i++){int c=px[i],a=Color.alpha(c),r=Color.red(c),g=Color.green(c),b=Color.blue(c);if(kind==0){Color.colorToHSV(c,hsv);hsv[0]=(hsv[0]+v[0]-100+360)%360;hsv[1]=Math.max(0,Math.min(1,hsv[1]*v[1]/100f));hsv[2]=Math.max(0,Math.min(1,hsv[2]+(v[2]-100)/200f));px[i]=Color.HSVToColor(a,hsv);}else if(kind==1){px[i]=Color.argb(a,clamp(r+v[0]-100),clamp(g+v[1]-100),clamp(b+v[2]-100));}else{Color.colorToHSV(c,hsv);int sector=Math.min(2,(int)(hsv[0]/120));hsv[1]=Math.max(0,Math.min(1,hsv[1]+(v[sector]-100)/180f));px[i]=Color.HSVToColor(a,hsv);}}l.bitmap.setPixels(px,0,w,0,0,w,h);saveProject();refresh();status.setText((kind==0?"HSL":kind==1?"Color Balance":"Selective Color")+" applied");}
    private void curvesDialog(){if(!valid())return;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));int[] v={64,128,192};String[] names={"Shadows (input 64)","Midtones (input 128)","Highlights (input 192)"};for(int i=0;i<3;i++){final int k=i;TextView t=label(names[i]+" → "+v[i],13,WHITE);box.addView(t);SeekBar b=new SeekBar(this);b.setMax(255);b.setProgress(v[i]);box.addView(b);b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean u){v[k]=p;t.setText(names[k]+" → "+p);}});}new AlertDialog.Builder(this).setTitle("RGB Curves • control points").setView(box).setPositiveButton("Apply",(d,w)->{int[] xs={0,64,128,192,255},ys={0,v[0],v[1],v[2],255},lut=new int[256];for(int x=0;x<256;x++){int seg=0;while(seg<3&&x>xs[seg+1])seg++;float f=(x-xs[seg])/(float)(xs[seg+1]-xs[seg]);lut[x]=Math.max(0,Math.min(255,Math.round(ys[seg]+f*(ys[seg+1]-ys[seg]))));}applyLookup(lut);}).setNegativeButton("Cancel",null).show();}
    private void thresholdDialog(){if(!valid())return;SeekBar b=new SeekBar(this);b.setMax(255);b.setProgress(128);new AlertDialog.Builder(this).setTitle("Threshold level").setMessage("Pixels below the selected level become black; others become white.").setView(b).setPositiveButton("Apply",(d,w)->{int cut=b.getProgress();int[] lut=new int[256];for(int i=0;i<256;i++)lut[i]=i<cut?0:255;applyLookup(lut);}).setNegativeButton("Cancel",null).show();}
    private void posterizeDialog(){if(!valid())return;SeekBar b=new SeekBar(this);b.setMax(14);b.setProgress(4);new AlertDialog.Builder(this).setTitle("Posterize levels").setMessage("Choose 2–16 tonal levels per channel.").setView(b).setPositiveButton("Apply",(d,w)->{int levels=b.getProgress()+2;int step=255/(levels-1);int[] lut=new int[256];for(int i=0;i<256;i++)lut[i]=Math.min(255,Math.round(i/(float)step)*step);applyLookup(lut);}).setNegativeButton("Cancel",null).show();}
    private void convolution(boolean edge){if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Layer is locked.");return;}checkpoint();int w=l.bitmap.getWidth(),h=l.bitmap.getHeight();int[] src=new int[w*h],dst=new int[w*h];l.bitmap.getPixels(src,0,w,0,0,w,h);int[] k=edge?new int[]{-1,-1,-1,-1,8,-1,-1,-1,-1}:new int[]{0,-1,0,-1,5,-1,0,-1,0};for(int y=0;y<h;y++)for(int x=0;x<w;x++){int rr=0,gg=0,bb=0,n=0;for(int ky=-1;ky<=1;ky++)for(int kx=-1;kx<=1;kx++){int xx=Math.max(0,Math.min(w-1,x+kx)),yy=Math.max(0,Math.min(h-1,y+ky)),p=src[yy*w+xx],q=k[n++];rr+=Color.red(p)*q;gg+=Color.green(p)*q;bb+=Color.blue(p)*q;}if(edge){rr+=128;gg+=128;bb+=128;}int a=Color.alpha(src[y*w+x]);dst[y*w+x]=Color.argb(a,clamp(rr),clamp(gg),clamp(bb));}Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);out.setPixels(dst,0,w,0,0,w,h);l.bitmap.recycle();l.bitmap=out;saveProject();refresh();}
    private int clamp(int v){return Math.max(0,Math.min(255,v));}
    private void drawCloneStamp(float x,float y){Layer l=layers.get(selected);if(cloneSnapshot==null)return;float radius=Math.max(1f,brushSize/2f);float sx=x+cloneOffsetX,sy=y+cloneOffsetY;int sl=Math.max(0,(int)(sx-radius)),st=Math.max(0,(int)(sy-radius)),sr=Math.min(cloneSnapshot.getWidth(),(int)(sx+radius)),sb=Math.min(cloneSnapshot.getHeight(),(int)(sy+radius));int dl=(int)(x-radius)+(sl-(int)(sx-radius)),dt=(int)(y-radius)+(st-(int)(sy-radius)),dr=dl+(sr-sl),db=dt+(sb-st);if(sr<=sl||sb<=st)return;Bitmap target=l.bitmap;Canvas cc=new Canvas(target);clipSelection(cc);Path circle=new Path();circle.addCircle(x,y,radius,Path.Direction.CW);cc.save();cc.clipPath(circle);cc.drawBitmap(cloneSnapshot,new Rect(sl,st,sr,sb),new Rect(dl,dt,dr,db),new Paint(3));cc.restore();}
    private Bitmap cropSelectionBitmap(Bitmap source,int left,int top,int width,int height){Bitmap cropped=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas cropCanvas=new Canvas(cropped);cropCanvas.drawBitmap(source,new Rect(left,top,left+width,top+height),new Rect(0,0,width,height),new Paint(3));if(selectionPath==null&&!ellipseSelection&&refinedSelectionMask==null)return cropped;Bitmap alpha=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas ac=new Canvas(alpha);if(refinedSelectionMask!=null&&!refinedSelectionMask.isRecycled()){ac.drawBitmap(refinedSelectionMask,new Rect(left,top,left+width,top+height),new Rect(0,0,width,height),new Paint(3));}else{Path shape;if(selectionPath!=null){shape=new Path(selectionPath);Matrix move=new Matrix();move.setTranslate(-left,-top);shape.transform(move);}else{shape=new Path();shape.addOval(new RectF(selection.left-left,selection.top-top,selection.right-left,selection.bottom-top),Path.Direction.CW);}Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);fill.setColor(Color.WHITE);ac.drawPath(shape,fill);}Canvas cc=new Canvas(cropped);Paint keep=new Paint(3);keep.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));cc.drawBitmap(alpha,0,0,keep);keep.setXfermode(null);alpha.recycle();return cropped;}
    private void cropSelection(){if(selectionInverted){toast("Invert the selection back before cropping.");return;}if(polygonSelectionMode){toast("Finish the polygon selection first.");return;}if(selection==null||layers.isEmpty()){toast("Create a selection first.");return;}Bitmap base=layers.get(0).bitmap;int left=Math.max(0,Math.min(base.getWidth()-1,(int)Math.floor(selection.left))),top=Math.max(0,Math.min(base.getHeight()-1,(int)Math.floor(selection.top)));int right=Math.max(left+1,Math.min(base.getWidth(),(int)Math.ceil(selection.right))),bottom=Math.max(top+1,Math.min(base.getHeight(),(int)Math.ceil(selection.bottom)));int nw=right-left,nh=bottom-top;checkpoint();int ow=base.getWidth(),oh=base.getHeight();for(Layer l:layers){Bitmap n=cropSelectionBitmap(l.bitmap,left,top,nw,nh);l.bitmap.recycle();l.bitmap=n;if(l.mask!=null){Bitmap mn=cropSelectionBitmap(l.mask,left,top,nw,nh);l.mask.recycle();l.mask=mn;}l.x=((ow*(.5f+l.x)-left)/nw)-.5f;l.y=((oh*(.5f+l.y)-top)/nh)-.5f;}releaseSelectionMask();selection=null;selectionPath=null;polygonPoints.clear();polygonSelectionMode=false;selectionMode=false;saveProject();refresh();status.setText("Selection cropped • "+nw+" × "+nh+" px");}
    private void cropSquare(){if(layers.isEmpty())return;Bitmap base=layers.get(0).bitmap;int size=Math.min(base.getWidth(),base.getHeight());int left=(base.getWidth()-size)/2,top=(base.getHeight()-size)/2;checkpoint();for(Layer l:layers){Bitmap n=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);new Canvas(n).drawBitmap(l.bitmap,new Rect(left,top,left+size,top+size),new Rect(0,0,size,size),new Paint(3));l.bitmap.recycle();l.bitmap=n;if(l.mask!=null){Bitmap mn=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);new Canvas(mn).drawBitmap(l.mask,new Rect(left,top,left+size,top+size),new Rect(0,0,size,size),new Paint(3));l.mask.recycle();l.mask=mn;}}saveProject();refresh();}
    private void moveLayer(float x,float y){if(!valid())return;checkpoint();layers.get(selected).x+=x/layers.get(selected).bitmap.getWidth();layers.get(selected).y+=y/layers.get(selected).bitmap.getHeight();saveProject();canvasView.invalidate();}
    private void rotateLayer(){if(!valid())return;checkpoint();layers.get(selected).rotation+=90;saveProject();canvasView.invalidate();}
    private void rotateLayerLeft(){if(!valid())return;checkpoint();layers.get(selected).rotation-=90;saveProject();canvasView.invalidate();status.setText("Layer rotated −90°");}
    private void moveLayerUp(){if(!valid())return;if(selected>=layers.size()-1){toast("Layer is already at the top.");return;}checkpoint();Collections.swap(layers,selected,selected+1);selected++;saveProject();refresh();status.setText("Layer raised");}
    private void moveLayerDown(){if(!valid())return;if(selected<=0){toast("Layer is already at the bottom.");return;}checkpoint();Collections.swap(layers,selected,selected-1);selected--;saveProject();refresh();status.setText("Layer lowered");}
    private void moveLayerTop(){if(!valid()||selected==layers.size()-1)return;checkpoint();Layer l=layers.remove(selected);layers.add(l);selected=layers.size()-1;saveProject();refresh();status.setText("Layer moved to top");}
    private void selectAll(){if(layers.isEmpty())return;selection=new RectF(0,0,layers.get(0).bitmap.getWidth(),layers.get(0).bitmap.getHeight());selectionPath=null;polygonPoints.clear();polygonSelectionMode=false;ellipseSelection=false;selectionInverted=false;selectionMode=false;selecting=false;canvasView.invalidate();status.setText("Full canvas selected");}
    private void invertSelection(){if(selection==null){toast("Create a selection first.");return;}selectionInverted=!selectionInverted;canvasView.invalidate();status.setText(selectionInverted?"Selection inverted • editing outside boundary":"Selection restored • editing inside boundary");}
    private void transformDialog(){if(!valid())return;Layer l=layers.get(selected);LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));String[] names={"Position X (px)","Position Y (px)","Scale (%)","Rotation (degrees)"};EditText[] fields=new EditText[4];float[] values={l.x*l.bitmap.getWidth(),l.y*l.bitmap.getHeight(),l.scale*100f,l.rotation};for(int i=0;i<4;i++){TextView t=label(names[i],12,MUTED);box.addView(t);EditText e=new EditText(this);e.setSingleLine(true);e.setInputType( android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);e.setText(String.format(Locale.US,"%.2f",values[i]));e.setTextColor(WHITE);box.addView(e);fields[i]=e;}ScrollView scroll=new ScrollView(this);scroll.addView(box);new AlertDialog.Builder(this).setTitle("Layer transform • numeric controls").setView(scroll).setPositiveButton("Apply",(d,w)->{try{float x=Float.parseFloat(fields[0].getText().toString()),y=Float.parseFloat(fields[1].getText().toString()),scale=Float.parseFloat(fields[2].getText().toString()),rotation=Float.parseFloat(fields[3].getText().toString());if(scale<=0||scale>1000)throw new IllegalArgumentException();checkpoint();l.x=x/l.bitmap.getWidth();l.y=y/l.bitmap.getHeight();l.scale=scale/100f;l.rotation=rotation;saveProject();canvasView.invalidate();status.setText("Numeric layer transform applied");}catch(Exception ex){toast("Enter valid numbers. Scale must be above 0 and at most 1000%.");}}).setNegativeButton("Cancel",null).show();}
    private Bitmap transformed(Bitmap source, boolean horizontal, boolean vertical, boolean rotate180){
        int w=source.getWidth(),h=source.getHeight();Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);Matrix m=new Matrix();
        if(rotate180)m.setRotate(180,w/2f,h/2f);
        else m.setScale(horizontal?-1f:1f,vertical?-1f:1f,w/2f,h/2f);
        c.drawBitmap(source,m,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));return out;
    }
    private void flipLayer(boolean horizontal,boolean vertical){
        if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer first.");return;}
        checkpoint();Bitmap next=transformed(l.bitmap,horizontal,vertical,false);l.bitmap.recycle();l.bitmap=next;
        if(l.mask!=null){Bitmap mask=transformed(l.mask,horizontal,vertical,false);l.mask.recycle();l.mask=mask;}
        saveProject();refresh();status.setText(horizontal?"Layer flipped horizontally":"Layer flipped vertically");
    }
    private void rotateLayer180(){
        if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer first.");return;}
        checkpoint();Bitmap next=transformed(l.bitmap,false,false,true);l.bitmap.recycle();l.bitmap=next;
        if(l.mask!=null){Bitmap mask=transformed(l.mask,false,false,true);l.mask.recycle();l.mask=mask;}
        saveProject();refresh();status.setText("Layer rotated 180°");
    }
    private void brushSettingsDialog(){if(!valid())return;LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(8));TextView sizeT=label("Size: "+Math.round(brushSize)+" px",12,WHITE);box.addView(sizeT);SeekBar size=new SeekBar(this);size.setMax(239);size.setProgress(Math.round(brushSize)-1);box.addView(size);size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){sizeT.setText("Size: "+(v+1)+" px");}});TextView opacityT=label("Opacity: "+Math.round(brushOpacity*100)+"%",12,WHITE);box.addView(opacityT);SeekBar opacity=new SeekBar(this);opacity.setMax(100);opacity.setProgress(Math.round(brushOpacity*100));box.addView(opacity);opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){opacityT.setText("Opacity: "+v+"%");}});TextView hardT=label("Hardness: "+Math.round(brushHardness)+"%",12,WHITE);box.addView(hardT);SeekBar hard=new SeekBar(this);hard.setMax(100);hard.setProgress(Math.round(brushHardness));box.addView(hard);hard.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){hardT.setText("Hardness: "+v+"%");}});TextView expT=label("Dodge/Burn exposure: "+Math.round(toneExposure*100)+"%",12,WHITE);box.addView(expT);SeekBar exp=new SeekBar(this);exp.setMax(90);exp.setProgress(Math.round(toneExposure*100));box.addView(exp);exp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){expT.setText("Dodge/Burn exposure: "+v+"%");}});new AlertDialog.Builder(this).setTitle("Brush engine settings").setView(box).setPositiveButton("Apply",(d,w)->{brushSize=size.getProgress()+1;brushOpacity=opacity.getProgress()/100f;brushHardness=hard.getProgress();toneExposure=exp.getProgress()/100f;quickBrushSize=Math.max(28,brushSize*3);status.setText("Brush and tone exposure settings updated");}).setNegativeButton("Cancel",null).show();}
    private void photoFiltersDialog(){
        String[] names={"Sepia","Warm tone","Cool tone","Vintage","Solarize","Posterize","High contrast","Faded"};
        new AlertDialog.Builder(this).setTitle("Photo filters").setItems(names,(d,which)->applyCreativeFilter(which)).show();
    }
    private void applyCreativeFilter(int mode){
        if(!valid())return;Layer layer=layers.get(selected);if(layer.locked){toast("Unlock this layer first.");return;}
        int w=layer.bitmap.getWidth(),h=layer.bitmap.getHeight();if((long)w*h>16000000L){toast("Filter limited to 16 megapixels for memory safety.");return;}
        checkpoint();int[] px=new int[w*h];layer.bitmap.getPixels(px,0,w,0,0,w,h);
        for(int i=0;i<px.length;i++){
            int c=px[i],a=Color.alpha(c),r=Color.red(c),g=Color.green(c),b=Color.blue(c),nr=r,ng=g,nb=b;
            switch(mode){
                case 0: nr=Math.round(.393f*r+.769f*g+.189f*b);ng=Math.round(.349f*r+.686f*g+.168f*b);nb=Math.round(.272f*r+.534f*g+.131f*b);break;
                case 1: nr=r+22;ng=g+8;nb=b-10;break;
                case 2: nr=r-10;ng=g+8;nb=b+24;break;
                case 3: nr=Math.round(.90f*(.45f*r+.78f*g+.18f*b)+18);ng=Math.round(.90f*(.39f*r+.68f*g+.16f*b)+14);nb=Math.round(.90f*(.30f*r+.52f*g+.13f*b)+8);break;
                case 4: nr=r<128?255-r:r;ng=g<128?255-g:g;nb=b<128?255-b:b;break;
                case 5: nr=Math.round(Math.round(r/85f)*85);ng=Math.round(Math.round(g/85f)*85);nb=Math.round(Math.round(b/85f)*85);break;
                case 6: int y=(r*299+g*587+b*114)/1000;nr=ng=nb=y<128?0:255;break;
                case 7: nr=Math.round(r*.78f+240*.22f);ng=Math.round(g*.78f+232*.22f);nb=Math.round(b*.78f+215*.22f);break;
            }
            px[i]=Color.argb(a,clamp(nr),clamp(ng),clamp(nb));
        }
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);out.setPixels(px,0,w,0,0,w,h);layer.bitmap.recycle();layer.bitmap=out;saveProject();refresh();status.setText("Photo filter applied • "+new String[]{"Sepia","Warm tone","Cool tone","Vintage","Solarize","Posterize","High contrast","Faded"}[mode]);
    }
    // Six-channel photographic grading: exposure, white balance, tint, vibrance and tonal recovery.
    private void colorGradingDialog(){
        if(!valid())return;
        String[] names={"Exposure (EV)","Temperature","Tint","Vibrance","Shadows","Highlights"};
        int[] values={100,100,100,100,100,100};
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        for(int i=0;i<names.length;i++){
            final int index=i;
            TextView value=label(names[i]+": 0",12,WHITE);panel.addView(value);
            SeekBar bar=new SeekBar(this);bar.setMax(200);bar.setProgress(100);panel.addView(bar);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
                public void onProgressChanged(SeekBar s,int p,boolean user){values[index]=p;int v=p-100;value.setText(names[index]+": "+(index==0?String.format(Locale.US,"%.2f EV",v/50f):v));}
            });
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Color grading • global controls").setView(scroll)
            .setPositiveButton("Apply",(d,w)->applyColorGrading(values))
            .setNegativeButton("Cancel",null).show();
    }
    private void applyColorGrading(int[] values){
        if(!valid())return;Layer layer=layers.get(selected);
        if(layer.locked){toast("Unlock this layer first.");return;}
        int width=layer.bitmap.getWidth(),height=layer.bitmap.getHeight();
        if((long)width*height>16000000L){toast("Color grading is limited to 16 megapixels.");return;}
        checkpoint();
        int exposure=values[0]-100,temperature=values[1]-100,tint=values[2]-100;
        float vibrance=(values[3]-100)/100f,shadows=(values[4]-100)/100f,highlights=(values[5]-100)/100f;
        float gain=(float)Math.pow(2.0,exposure/50f);
        float redGain=gain*(1f+temperature*.0022f),blueGain=gain*(1f-temperature*.0022f),greenGain=gain*(1f-tint*.0012f);
        int[] pixels=new int[width*height];layer.bitmap.getPixels(pixels,0,width,0,0,width,height);
        float[] hsv=new float[3];
        for(int i=0;i<pixels.length;i++){
            int color=pixels[i],alpha=Color.alpha(color);if(alpha==0)continue;
            float r=Math.min(255,Color.red(color)*redGain),g=Math.min(255,Color.green(color)*greenGain),b=Math.min(255,Color.blue(color)*blueGain);
            float luminance=(.2126f*r+.7152f*g+.0722f*b)/255f;
            float shadowWeight=(1f-luminance)*(1f-luminance),highlightWeight=luminance*luminance;
            float tonal=shadows*shadowWeight*.42f+highlights*highlightWeight*.32f;
            r+=tonal*255f;g+=tonal*255f;b+=tonal*255f;
            int adjusted=Color.rgb(clamp(Math.round(r)),clamp(Math.round(g)),clamp(Math.round(b)));
            Color.colorToHSV(adjusted,hsv);
            float sat=hsv[1];hsv[1]=Math.max(0f,Math.min(1f,sat+vibrance*(1f-sat)*(sat<.8f?1f:.35f)));
            pixels[i]=Color.HSVToColor(alpha,hsv);
        }
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);result.setPixels(pixels,0,width,0,0,width,height);
        layer.bitmap.recycle();layer.bitmap=result;saveProject();refresh();status.setText("Color grading applied • exposure, white balance, vibrance and tonal controls");
    }
    private void autoContrast(){
        if(!valid())return;Layer layer=layers.get(selected);if(layer.locked){toast("Unlock this layer first.");return;}
        int width=layer.bitmap.getWidth(),height=layer.bitmap.getHeight();if((long)width*height>16000000L){toast("Auto contrast is limited to 16 megapixels.");return;}
        int[] pixels=new int[width*height];layer.bitmap.getPixels(pixels,0,width,0,0,width,height);int min=255,max=0;
        for(int color:pixels){if(Color.alpha(color)==0)continue;int y=(int)(.299f*Color.red(color)+.587f*Color.green(color)+.114f*Color.blue(color));min=Math.min(min,y);max=Math.max(max,y);}
        if(max<=min){toast("The layer has no usable tonal range.");return;}
        checkpoint();float scale=255f/(max-min);
        for(int i=0;i<pixels.length;i++){int color=pixels[i],a=Color.alpha(color);if(a==0)continue;
            int r=clamp(Math.round((Color.red(color)-min)*scale)),g=clamp(Math.round((Color.green(color)-min)*scale)),b=clamp(Math.round((Color.blue(color)-min)*scale));
            pixels[i]=Color.argb(a,r,g,b);
        }
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);result.setPixels(pixels,0,width,0,0,width,height);
        layer.bitmap.recycle();layer.bitmap=result;saveProject();refresh();status.setText("Auto contrast applied • input range "+min+"–"+max);
    }
    private void autoLevels(){
        if(!valid())return;Layer layer=layers.get(selected);if(layer.locked){toast("Unlock this layer first.");return;}
        int width=layer.bitmap.getWidth(),height=layer.bitmap.getHeight();if((long)width*height>16000000L){toast("Auto levels is limited to 16 megapixels.");return;}
        int[] pixels=new int[width*height];layer.bitmap.getPixels(pixels,0,width,0,0,width,height);
        int[] low={255,255,255},high={0,0,0};
        for(int color:pixels){if(Color.alpha(color)==0)continue;int[] channel={Color.red(color),Color.green(color),Color.blue(color)};for(int k=0;k<3;k++){low[k]=Math.min(low[k],channel[k]);high[k]=Math.max(high[k],channel[k]);}}
        for(int k=0;k<3;k++)if(high[k]<=low[k]){toast("A channel has no usable tonal range.");return;}
        checkpoint();
        for(int i=0;i<pixels.length;i++){int color=pixels[i],a=Color.alpha(color);if(a==0)continue;
            int r=clamp(Math.round((Color.red(color)-low[0])*255f/(high[0]-low[0])));
            int g=clamp(Math.round((Color.green(color)-low[1])*255f/(high[1]-low[1])));
            int b=clamp(Math.round((Color.blue(color)-low[2])*255f/(high[2]-low[2])));
            pixels[i]=Color.argb(a,r,g,b);
        }
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);result.setPixels(pixels,0,width,0,0,width,height);
        layer.bitmap.recycle();layer.bitmap=result;saveProject();refresh();status.setText("Auto levels applied • RGB channels normalized independently");
    }
    private void layerEffectsDialog(){
        if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer before applying effects.");return;}
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(8),dp(16),dp(8));
        String[] effectNames={"Drop Shadow","Outer Glow","Outline"};
        Spinner effect=new Spinner(this);effect.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,effectNames));box.addView(label("Effect",12,MUTED));box.addView(effect);
        String[] colors={"Black","White","Blue","Red","Gold"};
        final int[] colorValues={Color.BLACK,Color.WHITE,Color.rgb(60,160,255),Color.rgb(245,70,75),Color.rgb(255,190,55)};
        Spinner color=new Spinner(this);color.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,colors));box.addView(label("Effect color",12,MUTED));box.addView(color);
        final SeekBar[] bars=new SeekBar[3];final TextView[] labels=new TextView[3];String[] names={"Blur / thickness","Offset X","Offset Y"};int[] max={48,80,80};int[] initial={12,6,8};
        for(int i=0;i<3;i++){final int index=i;labels[i]=label(names[i]+": "+initial[i],12,WHITE);box.addView(labels[i]);bars[i]=new SeekBar(this);bars[i].setMax(max[i]);bars[i].setProgress(initial[i]);box.addView(bars[i]);bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int v,boolean user){labels[index].setText(names[index]+": "+v);}});}
        new AlertDialog.Builder(this).setTitle("Raster layer effects").setView(box).setPositiveButton("Apply",(d,w)->applyLayerEffect(effect.getSelectedItemPosition(),colorValues[color.getSelectedItemPosition()],bars[0].getProgress(),bars[1].getProgress()-40,bars[2].getProgress()-40)).setNegativeButton("Cancel",null).show();
    }
    private void applyLayerEffect(int type,int color,int radius,int offsetX,int offsetY){
        if(!valid())return;Layer l=layers.get(selected);if(l.locked){toast("Unlock this layer before applying effects.");return;}
        int w=l.bitmap.getWidth(),h=l.bitmap.getHeight();if((long)w*h>12000000L){toast("Layer effects are limited to 12 megapixels.");return;}
        Bitmap alpha=null,effect=null;
        try{
            alpha=l.bitmap.extractAlpha();effect=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas ec=new Canvas(effect);
            Paint ep=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);ep.setColorFilter(new PorterDuffColorFilter(color,PorterDuff.Mode.SRC_IN));
            if(type==1)ep.setMaskFilter(new BlurMaskFilter(Math.max(1,radius),BlurMaskFilter.Blur.NORMAL));
            else if(type==2)ep.setMaskFilter(new BlurMaskFilter(Math.max(1,radius),BlurMaskFilter.Blur.OUTER));
            else ep.setMaskFilter(new BlurMaskFilter(Math.max(1,radius),BlurMaskFilter.Blur.NORMAL));
            ec.drawBitmap(alpha,type==0?offsetX:0,type==0?offsetY:0,ep);
            ep.setMaskFilter(null);ep.setColorFilter(null);
            if(type==0){Paint original=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);ec.drawBitmap(l.bitmap,0,0,original);}
            else {Paint original=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);ec.drawBitmap(l.bitmap,0,0,original);}
            checkpoint();if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();l.bitmap=effect;effect=null;
            saveProject();refresh();status.setText(type==0?"Drop shadow rasterized into layer":type==1?"Outer glow rasterized into layer":"Outline rasterized into layer");
        }catch(Exception e){toast("Could not apply layer effect: "+e.getMessage());}
        finally{if(alpha!=null&&!alpha.isRecycled())alpha.recycle();if(effect!=null&&!effect.isRecycled())effect.recycle();}
    }
    private void renameLayer(){if(!valid())return;EditText e=new EditText(this);e.setText(layers.get(selected).name);new AlertDialog.Builder(this).setTitle("Rename layer").setView(e).setPositiveButton("Save",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty()){layers.get(selected).name=n;saveProject();refresh();}}).setNegativeButton("Cancel",null).show();}
    private void scaleLayer(float factor){if(!valid())return;checkpoint();Layer l=layers.get(selected);l.scale=Math.max(.05f,Math.min(8f,l.scale*factor));saveProject();canvasView.invalidate();}
    private static final int ADJ_NONE=0,ADJ_BRIGHTNESS=1,ADJ_CONTRAST=2,ADJ_SATURATION=3,ADJ_TEMPERATURE=4,ADJ_HUE=5;
    private boolean groupVisible(String id){if(id==null)return true;for(Group g:layerGroups)if(g.id.equals(id))return g.visible;return true;}
    private void addAdjustmentLayer(){if(!valid())return;Layer base=layers.get(selected);checkpoint();Bitmap blank=Bitmap.createBitmap(base.bitmap.getWidth(),base.bitmap.getHeight(),Bitmap.Config.ARGB_8888);Layer a=new Layer("Adjustment • Brightness",blank);a.adjustmentType=ADJ_BRIGHTNESS;layers.add(selected+1,a);selected++;saveProject();refresh();adjustmentSettings();}
    private void adjustmentSettings(){if(!valid())return;Layer l=layers.get(selected);if(l.adjustmentType==ADJ_NONE){toast("Select an Adjustment Layer first.");return;}String[] names={"Brightness","Contrast","Saturation","Temperature","Hue"};int[] types={ADJ_BRIGHTNESS,ADJ_CONTRAST,ADJ_SATURATION,ADJ_TEMPERATURE,ADJ_HUE};int initial=0;for(int i=0;i<types.length;i++)if(types[i]==l.adjustmentType)initial=i;LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(4));Spinner sp=new Spinner(this);sp.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));sp.setSelection(initial);box.addView(sp);TextView value=label("Amount: "+Math.round(l.adjustmentAmount),12,WHITE);box.addView(value);SeekBar bar=new SeekBar(this);bar.setMax(200);bar.setProgress(Math.max(0,Math.min(200,Math.round(l.adjustmentAmount+100))));box.addView(bar);bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){value.setText("Amount: "+(v-100));}});new AlertDialog.Builder(this).setTitle("Non-destructive adjustment").setView(box).setPositiveButton("Apply",(d,w)->{checkpoint();l.adjustmentType=types[sp.getSelectedItemPosition()];l.adjustmentAmount=bar.getProgress()-100;if(l.adjustmentType==ADJ_SATURATION)l.adjustmentAmount=bar.getProgress()/100f;saveProject();refresh();status.setText("Adjustment layer updated • source pixels preserved");}).setNegativeButton("Cancel",null).show();}
    private void applyAdjustmentToBitmap(Bitmap b,Layer layer){int w=b.getWidth(),h=b.getHeight();if((long)w*h>16000000L)return;int n=w*h;int[] px=new int[n],maskPixels=layer.mask==null?null:new int[n];b.getPixels(px,0,w,0,0,w,h);if(maskPixels!=null)layer.mask.getPixels(maskPixels,0,w,0,0,w,h);float amount=layer.adjustmentAmount;for(int i=0;i<n;i++){int c=px[i],a=Color.alpha(c);if(a==0)continue;float coverage=layer.opacity;if(maskPixels!=null)coverage*=Color.alpha(maskPixels[i])/255f;if(coverage<=0)continue;float r=Color.red(c),g=Color.green(c),bl=Color.blue(c);if(layer.adjustmentType==ADJ_BRIGHTNESS){r+=amount;g+=amount;bl+=amount;}else if(layer.adjustmentType==ADJ_CONTRAST){float v=Math.max(-254,Math.min(254,amount));float f=(259f*(v+255f))/(255f*(259f-v));r=f*(r-128)+128;g=f*(g-128)+128;bl=f*(bl-128)+128;}else if(layer.adjustmentType==ADJ_SATURATION){float gray=.213f*r+.715f*g+.072f*bl;r=gray+(r-gray)*amount;g=gray+(g-gray)*amount;bl=gray+(bl-gray)*amount;}else if(layer.adjustmentType==ADJ_TEMPERATURE){r+=amount;bl-=amount;}else if(layer.adjustmentType==ADJ_HUE){float[] hsv=new float[3];Color.RGBToHSV((int)r,(int)g,(int)bl,hsv);hsv[0]=(hsv[0]+amount+360)%360;int z=Color.HSVToColor(hsv);r=Color.red(z);g=Color.green(z);bl=Color.blue(z);}int nr=clamp(Math.round(r)),ng=clamp(Math.round(g)),nb=clamp(Math.round(bl));px[i]=Color.argb(a,Math.round(Color.red(c)*(1-coverage)+nr*coverage),Math.round(Color.green(c)*(1-coverage)+ng*coverage),Math.round(Color.blue(c)*(1-coverage)+nb*coverage));}b.setPixels(px,0,w,0,0,w,h);}
    
    private void groupSelectedLayers(){if(layers.size()<2){toast("Add at least two layers before grouping.");return;}LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(14),dp(8),dp(14),dp(4));TextView hint=label("Choose the layers to place in one group:",12,MUTED);box.addView(hint);CheckBox[] checks=new CheckBox[layers.size()];for(int i=layers.size()-1;i>=0;i--){final int ix=i;CheckBox cb=new CheckBox(this);cb.setText(layers.get(i).name);cb.setTextColor(WHITE);cb.setChecked(i==selected);checks[i]=cb;box.addView(cb);}new AlertDialog.Builder(this).setTitle("Create layer group").setView(box).setPositiveButton("Group selected",(d,w)->{int count=0;for(CheckBox cb:checks)if(cb!=null&&cb.isChecked())count++;if(count<2){toast("Select at least two layers.");return;}String id="group-"+System.currentTimeMillis();Group g=new Group(id,"Group "+(layerGroups.size()+1));layerGroups.add(g);checkpoint();for(int i=0;i<layers.size();i++)if(checks[i]!=null&&checks[i].isChecked())layers.get(i).groupId=id;saveProject();refresh();status.setText("Grouped "+count+" selected layers • "+g.name);}).setNegativeButton("Cancel",null).show();}
    private void ungroupSelectedLayer(){if(!valid())return;Layer l=layers.get(selected);if(l.groupId==null){toast("Selected layer is not grouped.");return;}String id=l.groupId;checkpoint();for(Layer x:layers)if(id.equals(x.groupId))x.groupId=null;for(int i=layerGroups.size()-1;i>=0;i--)if(layerGroups.get(i).id.equals(id))layerGroups.remove(i);saveProject();refresh();status.setText("Layer group dissolved.");}
    private void toggleSelectedGroup(){if(!valid())return;String id=layers.get(selected).groupId;if(id==null){toast("Select a grouped layer first.");return;}Group found=null;for(Group g:layerGroups)if(g.id.equals(id))found=g;if(found==null){found=new Group(id,"Layer Group");layerGroups.add(found);}found.visible=!found.visible;for(Layer x:layers)if(id.equals(x.groupId))x.visible=found.visible;saveProject();refresh();status.setText(found.name+(found.visible?" visible":" hidden"));}
    private float snapToGuide(float value,ArrayList<Float> guides){if(!snapEnabled)return value;float best=value,dist=12f;for(Float g:guides)if(Math.abs(g-value)<dist){dist=Math.abs(g-value);best=g;}float grid=24f,gridValue=Math.round(value/grid)*grid;if(Math.abs(gridValue-value)<dist)best=gridValue;return best;}
    private EditText numericField(LinearLayout box,String title,float value){box.addView(label(title,12,MUTED));EditText e=new EditText(this);e.setSingleLine(true);e.setText(String.format(Locale.US,"%.2f",value));e.setTextColor(WHITE);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);box.addView(e);return e;}
    private void freeTransformDialog(){if(!valid())return;Layer l=layers.get(selected);transformHandles=!transformHandles;LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(6),dp(16),dp(4));EditText x=numericField(box,"X offset (px)",l.x*l.bitmap.getWidth()),y=numericField(box,"Y offset (px)",l.y*l.bitmap.getHeight()),sc=numericField(box,"Scale (%)",l.scale*100),rot=numericField(box,"Rotation (degrees)",l.rotation);new AlertDialog.Builder(this).setTitle("Free Transform • drag corner/edge handles, rotate above the layer, or move inside").setView(box).setPositiveButton("Apply",(d,w)->{try{checkpoint();float nx=Float.parseFloat(x.getText().toString()),ny=Float.parseFloat(y.getText().toString());if(snapEnabled){nx=snapToGuide(nx,verticalGuides);ny=snapToGuide(ny,horizontalGuides);}l.x=nx/l.bitmap.getWidth();l.y=ny/l.bitmap.getHeight();l.scale=Math.max(.01f,Math.min(10f,Float.parseFloat(sc.getText().toString())/100));l.rotation=Float.parseFloat(rot.getText().toString());saveProject();refresh();status.setText("Free transform applied");}catch(Exception ex){toast("Invalid transform values.");}}).setNegativeButton("Close handles",(d,w)->{transformHandles=false;transformDragging=false;canvasView.invalidate();}).show();canvasView.invalidate();}
    private void transformModeDialog(int mode){if(!valid())return;Layer l=layers.get(selected);LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(4));EditText a=numericField(box,mode==1?"Perspective horizontal (%)":mode==2?"Skew X (degrees)":"Warp bend (px)",mode==1?l.perspectiveX:mode==2?l.skewX:l.warpBend);EditText b=numericField(box,mode==1?"Perspective vertical (%)":"Skew Y (degrees)",mode==1?l.perspectiveY:l.skewY);new AlertDialog.Builder(this).setTitle(mode==1?"Perspective transform":mode==2?"Skew transform":"Warp transform").setView(box).setPositiveButton("Apply",(d,w)->{try{checkpoint();float av=Float.parseFloat(a.getText().toString()),bv=Float.parseFloat(b.getText().toString());if(mode==1){l.perspectiveX=Math.max(-45,Math.min(45,av));l.perspectiveY=Math.max(-45,Math.min(45,bv));}else if(mode==2){l.skewX=(float)Math.tan(Math.toRadians(Math.max(-80,Math.min(80,av))));l.skewY=(float)Math.tan(Math.toRadians(Math.max(-80,Math.min(80,bv))));}else l.warpBend=Math.max(-l.bitmap.getHeight()*.45f,Math.min(l.bitmap.getHeight()*.45f,av));saveProject();refresh();status.setText("Transform applied.");}catch(Exception ex){toast("Invalid transform values.");}}).setNegativeButton("Cancel",null).show();}
    private void gradientMaskDialog(){if(!valid())return;Layer l=layers.get(selected);if(l.mask==null){toast("Add a layer mask first.");return;}String[] options={"Left → Right","Top → Bottom","Radial"};new AlertDialog.Builder(this).setTitle("Gradient mask").setItems(options,(d,choice)->{checkpoint();int w=l.mask.getWidth(),h=l.mask.getHeight();Canvas c=new Canvas(l.mask);Paint p=new Paint(3);if(choice==0)p.setShader(new LinearGradient(0,0,w,0,Color.WHITE,Color.BLACK,Shader.TileMode.CLAMP));else if(choice==1)p.setShader(new LinearGradient(0,0,0,h,Color.WHITE,Color.BLACK,Shader.TileMode.CLAMP));else p.setShader(new RadialGradient(w/2f,h/2f,Math.max(w,h)*.7f,Color.WHITE,Color.BLACK,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);editMask=false;saveProject();refresh();status.setText("Gradient mask applied");}).show();}
    private void maskFeatherDialog(){if(!valid())return;Layer l=layers.get(selected);if(l.mask==null){toast("Add a layer mask first.");return;}LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(4));TextView tv=label("Edge radius: 4 px",12,WHITE);box.addView(tv);SeekBar bar=new SeekBar(this);bar.setMax(40);bar.setProgress(4);box.addView(bar);bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){tv.setText("Edge radius: "+v+" px");}});AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Mask edge refinement").setView(box).setPositiveButton("Feather",null).setNeutralButton("Expand",null).setNegativeButton("Contract",null).create();dialog.setOnShowListener(v->{dialog.getButton(-1).setOnClickListener(w->applyMaskRefinement(l,bar.getProgress(),0,dialog));dialog.getButton(-3).setOnClickListener(w->applyMaskRefinement(l,bar.getProgress(),1,dialog));dialog.getButton(-2).setOnClickListener(w->applyMaskRefinement(l,bar.getProgress(),2,dialog));});dialog.show();}
    private void applyMaskRefinement(Layer l,int radius,int mode,AlertDialog dialog){if(radius<=0){toast("Choose a radius above zero.");return;}if(l.mask==null){toast("This layer has no mask.");return;}checkpoint();if(mode==0)blurMask(l.mask,radius);else morphologyMask(l.mask,radius,mode==1);saveProject();refresh();status.setText((mode==0?"Layer mask feathered":mode==1?"Layer mask expanded":"Layer mask contracted")+" • "+radius+" px");dialog.dismiss();}
    private void morphologyMask(Bitmap mask,int radius,boolean expand){int w=mask.getWidth(),h=mask.getHeight();if((long)w*h>12000000L){toast("Mask refinement limited to 12 megapixels.");return;}int[] src=new int[w*h],tmp=new int[w*h],out=new int[w*h],deque=new int[Math.max(w,h)+1];mask.getPixels(src,0,w,0,0,w,h);for(int y=0;y<h;y++){int head=0,tail=0;for(int x=0;x<=Math.min(w-1,radius);x++){int v=Color.red(src[y*w+x]);while(head<tail&&(expand?Color.red(src[y*w+deque[tail-1]])<=v:Color.red(src[y*w+deque[tail-1]])>=v))tail--;deque[tail++]=x;}for(int x=0;x<w;x++){while(head<tail&&deque[head]<x-radius)head++;tmp[y*w+x]=Color.red(src[y*w+deque[head]]);int add=x+radius+1;if(add<w){int v=Color.red(src[y*w+add]);while(head<tail&&(expand?Color.red(src[y*w+deque[tail-1]])<=v:Color.red(src[y*w+deque[tail-1]])>=v))tail--;deque[tail++]=add;}}}for(int x=0;x<w;x++){int head=0,tail=0;for(int y=0;y<=Math.min(h-1,radius);y++){int v=tmp[y*w+x];while(head<tail&&(expand?tmp[deque[tail-1]*w+x]<=v:tmp[deque[tail-1]*w+x]>=v))tail--;deque[tail++]=y;}for(int y=0;y<h;y++){while(head<tail&&deque[head]<y-radius)head++;int v=tmp[deque[head]*w+x];out[y*w+x]=Color.argb(v,v,v,v);int add=y+radius+1;if(add<h){v=tmp[add*w+x];while(head<tail&&(expand?tmp[deque[tail-1]*w+x]<=v:tmp[deque[tail-1]*w+x]>=v))tail--;deque[tail++]=add;}}}mask.setPixels(out,0,w,0,0,w,h);}
    private void blurMask(Bitmap mask,int radius){int w=mask.getWidth(),h=mask.getHeight();if((long)w*h>12000000L){toast("Mask refinement limited to 12 megapixels.");return;}int[] src=new int[w*h],tmp=new int[w*h],out=new int[w*h];mask.getPixels(src,0,w,0,0,w,h);for(int y=0;y<h;y++){int sum=0,count=0;for(int x=0;x<=Math.min(w-1,radius);x++){sum+=Color.red(src[y*w+x]);count++;}for(int x=0;x<w;x++){tmp[y*w+x]=sum/Math.max(1,count);int remove=x-radius;if(remove>=0){sum-=Color.red(src[y*w+remove]);count--;}int add=x+radius+1;if(add<w){sum+=Color.red(src[y*w+add]);count++;}}}for(int x=0;x<w;x++){int sum=0,count=0;for(int y=0;y<=Math.min(h-1,radius);y++){sum+=tmp[y*w+x];count++;}for(int y=0;y<h;y++){int v=sum/Math.max(1,count);out[y*w+x]=Color.argb(v,v,v,v);int remove=y-radius;if(remove>=0){sum-=tmp[remove*w+x];count--;}int add=y+radius+1;if(add<h){sum+=tmp[add*w+x];count++;}}}mask.setPixels(out,0,w,0,0,w,h);}
    private void guidesDialog(){if(layers.isEmpty()){toast("Open an image first.");return;}LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(4));EditText x=numericField(box,"Vertical guide X (px)",layers.get(0).bitmap.getWidth()/2f),y=numericField(box,"Horizontal guide Y (px)",layers.get(0).bitmap.getHeight()/2f);new AlertDialog.Builder(this).setTitle("Rulers & guides").setView(box).setPositiveButton("Add guides",(d,w)->{try{verticalGuides.add(Float.parseFloat(x.getText().toString()));horizontalGuides.add(Float.parseFloat(y.getText().toString()));showGuides=true;saveProject();canvasView.invalidate();status.setText("Guides added • snapping "+(snapEnabled?"on":"off"));}catch(Exception ex){toast("Enter valid guide coordinates.");}}).setNeutralButton("Clear guides",(d,w)->{verticalGuides.clear();horizontalGuides.clear();saveProject();canvasView.invalidate();}).setNegativeButton("Cancel",null).show();}
    private void advancedColorPicker(){LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(4));int[] hsv= new int[3];float[] current=new float[3];Color.colorToHSV(brushColor,current);hsv[0]=Math.round(current[0]);hsv[1]=Math.round(current[1]*100);hsv[2]=Math.round(current[2]*100);String[] hn={"Hue (degrees)","Saturation (%)","Value / Brightness (%)"};int[] max={360,100,100};SeekBar[] hb=new SeekBar[3];TextView[] hl=new TextView[3];for(int i=0;i<3;i++){final int k=i;hl[i]=label(hn[i]+": "+hsv[i],12,WHITE);box.addView(hl[i]);hb[i]=new SeekBar(this);hb[i].setMax(max[i]);hb[i].setProgress(Math.min(max[i],hsv[i]));box.addView(hb[i]);hb[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){hsv[k]=v;hl[k].setText(hn[k]+": "+v);}});}int[] vals={Color.red(brushColor),Color.green(brushColor),Color.blue(brushColor),Color.alpha(brushColor)};String[] names={"Red","Green","Blue","Alpha"};SeekBar[] bars=new SeekBar[4];TextView[] labels=new TextView[4];for(int i=0;i<4;i++){final int k=i;labels[i]=label(names[i]+": "+vals[i],12,WHITE);box.addView(labels[i]);bars[i]=new SeekBar(this);bars[i].setMax(255);bars[i].setProgress(vals[i]);box.addView(bars[i]);bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean u){vals[k]=v;labels[k].setText(names[k]+": "+v);}});}EditText hex=new EditText(this);hex.setSingleLine(true);hex.setHint("#AARRGGBB or #RRGGBB");hex.setTextColor(WHITE);box.addView(hex);new AlertDialog.Builder(this).setTitle("Advanced HSV + RGBA color picker").setView(box).setPositiveButton("Use color",(d,w)->{try{String h=hex.getText().toString().trim();if(!h.isEmpty())brushColor=Color.parseColor(h);else{float[] chosen={hsv[0],hsv[1]/100f,hsv[2]/100f};int rgb=Color.HSVToColor(chosen);brushColor=Color.argb(vals[3],Color.red(rgb),Color.green(rgb),Color.blue(rgb));}status.setText("Foreground "+String.format(Locale.US,"#%08X",brushColor));}catch(Exception ex){toast("Invalid hex color.");}}).setNegativeButton("Cancel",null).show();}

    private void addMask(){if(!valid())return;Layer l=layers.get(selected);if(l.mask!=null){toast("This layer already has a mask.");return;}checkpoint();l.mask=Bitmap.createBitmap(l.bitmap.getWidth(),l.bitmap.getHeight(),Bitmap.Config.ARGB_8888);l.mask.eraseColor(Color.WHITE);editMask=true;saveProject();refresh();status.setText("Layer mask created • transparent strokes hide pixels.");}
    private void invertMask(){
        if(!valid())return;Layer l=layers.get(selected);if(l.mask==null){toast("Add a layer mask first.");return;}
        checkpoint();int w=l.mask.getWidth(),h=l.mask.getHeight();int[] px=new int[w*h];l.mask.getPixels(px,0,w,0,0,w,h);
        for(int i=0;i<px.length;i++){int p=px[i];px[i]=Color.argb(Color.alpha(p),255-Color.red(p),255-Color.green(p),255-Color.blue(p));}
        l.mask.setPixels(px,0,w,0,0,w,h);editMask=false;saveProject();refresh();status.setText("Layer mask inverted • hidden and revealed areas swapped");
    }
    private void applyMask(){
        if(!valid())return;Layer l=layers.get(selected);if(l.mask==null){toast("This layer has no mask to apply.");return;}
        if(l.locked){toast("Unlock this layer before applying its mask.");return;}
        checkpoint();Bitmap merged=maskedBitmap(l);if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();l.bitmap=merged;
        if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();l.mask=null;editMask=false;saveProject();refresh();status.setText("Layer mask applied • transparency baked into pixels");
    }
    private void removeMask(){
        if(!valid())return;Layer l=layers.get(selected);if(l.mask==null){toast("This layer has no mask.");return;}
        new AlertDialog.Builder(this).setTitle("Remove layer mask")
            .setMessage("Remove the mask and reveal the layer's original pixels?")
            .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{
                checkpoint();if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();l.mask=null;editMask=false;saveProject();refresh();status.setText("Layer mask removed • original pixels retained");
            }).show();
    }
    private void toggleMaskEdit(){if(!valid())return;if(layers.get(selected).mask==null){toast("Add a layer mask first.");return;}editMask=!editMask;status.setText(editMask?"Mask editing active • Eraser hides; Brush restores":"Layer pixel editing active");}
    private void duplicateLayer(){if(!valid())return;Layer src=layers.get(selected);checkpoint();Layer n=new Layer(src.name+" copy",src.bitmap.copy(Bitmap.Config.ARGB_8888,true));n.visible=src.visible;n.opacity=src.opacity;n.x=src.x;n.y=src.y;n.scale=src.scale;n.rotation=src.rotation;n.blend=src.blend;n.locked=false;if(src.mask!=null)n.mask=src.mask.copy(Bitmap.Config.ARGB_8888,true);layers.add(selected+1,n);selected++;saveProject();refresh();}
    private void mergeDown(){if(!valid())return;if(selected<=0){toast("There is no layer below this one.");return;}Layer top=layers.get(selected),bottom=layers.get(selected-1);if(bottom.locked){toast("Unlock the lower layer before merging.");return;}checkpoint();Bitmap merged=bottom.bitmap.copy(Bitmap.Config.ARGB_8888,true);Canvas mc=new Canvas(merged);if(top.visible)drawLayer(mc,top,merged.getWidth(),merged.getHeight());bottom.bitmap.recycle();bottom.bitmap=merged;if(top.mask!=null&&!top.mask.isRecycled())top.mask.recycle();if(!top.bitmap.isRecycled())top.bitmap.recycle();layers.remove(selected);selected--;saveProject();refresh();}
    private void fitLayer(){if(!valid())return;checkpoint();Layer l=layers.get(selected);l.x=0;l.y=0;l.scale=1;l.rotation=0;saveProject();canvasView.invalidate();}
    private void checkpoint(){String label=describeHistoryAction();Snapshot s=new Snapshot();s.selected=selected;for(Layer l:layers){Layer n=new Layer(l.name,l.bitmap.copy(Bitmap.Config.ARGB_8888,true));n.visible=l.visible;n.locked=l.locked;n.opacity=l.opacity;n.x=l.x;n.y=l.y;n.scale=l.scale;n.rotation=l.rotation;n.blend=l.blend;n.groupId=l.groupId;n.adjustmentType=l.adjustmentType;n.adjustmentAmount=l.adjustmentAmount;n.skewX=l.skewX;n.skewY=l.skewY;n.perspectiveX=l.perspectiveX;n.perspectiveY=l.perspectiveY;n.warpBend=l.warpBend;n.editableText=l.editableText;n.textSize=l.textSize;n.textX=l.textX;n.textY=l.textY;n.textColor=l.textColor;n.textFamily=l.textFamily;n.textStyle=l.textStyle;n.textAlign=l.textAlign;n.textOutline=l.textOutline;n.textLineSpacing=l.textLineSpacing;n.textUnderline=l.textUnderline;n.textStrike=l.textStrike;n.textShadow=l.textShadow;n.textShadowColor=l.textShadowColor;n.textShadowRadius=l.textShadowRadius;n.textShadowDx=l.textShadowDx;n.textShadowDy=l.textShadowDy;n.textBackground=l.textBackground;n.textBackgroundColor=l.textBackgroundColor;n.textBackgroundPadding=l.textBackgroundPadding;if(l.mask!=null)n.mask=l.mask.copy(Bitmap.Config.ARGB_8888,true);s.data.add(n);}undo.addLast(s);undoLabels.addLast(label);while(undo.size()>12){dispose(undo.removeFirst());if(!undoLabels.isEmpty())undoLabels.removeFirst();}while(!redo.isEmpty())dispose(redo.removeFirst());redoLabels.clear();refreshHistoryIfVisible();}
    private void dispose(Snapshot s){for(Layer l:s.data){if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();}}
    private void restore(Snapshot s){for(Layer l:layers){if(l.bitmap!=null&&!l.bitmap.isRecycled())l.bitmap.recycle();if(l.mask!=null&&!l.mask.isRecycled())l.mask.recycle();}layers.clear();for(Layer l:s.data)layers.add(l);selected=Math.min(s.selected,layers.size()-1);saveProject();refresh();}
    private void undo(){if(undo.isEmpty()){toast("Nothing to undo.");return;}redo.addLast(snapshotNow());String label=undoLabels.isEmpty()?"Edit":undoLabels.removeLast();redoLabels.addLast(label);restore(undo.removeLast());refreshHistoryIfVisible();}
    private void redo(){if(redo.isEmpty()){toast("Nothing to redo.");return;}undo.addLast(snapshotNow());String label=redoLabels.isEmpty()?"Edit":redoLabels.removeLast();undoLabels.addLast(label);restore(redo.removeLast());refreshHistoryIfVisible();}
    private Snapshot snapshotNow(){Snapshot s=new Snapshot();s.selected=selected;for(Layer l:layers){Layer n=new Layer(l.name,l.bitmap.copy(Bitmap.Config.ARGB_8888,true));n.visible=l.visible;n.locked=l.locked;n.opacity=l.opacity;n.x=l.x;n.y=l.y;n.scale=l.scale;n.rotation=l.rotation;n.blend=l.blend;n.groupId=l.groupId;n.adjustmentType=l.adjustmentType;n.adjustmentAmount=l.adjustmentAmount;n.skewX=l.skewX;n.skewY=l.skewY;n.perspectiveX=l.perspectiveX;n.perspectiveY=l.perspectiveY;n.warpBend=l.warpBend;n.editableText=l.editableText;n.textSize=l.textSize;n.textX=l.textX;n.textY=l.textY;n.textColor=l.textColor;n.textFamily=l.textFamily;n.textStyle=l.textStyle;n.textAlign=l.textAlign;n.textOutline=l.textOutline;n.textLineSpacing=l.textLineSpacing;n.textUnderline=l.textUnderline;n.textStrike=l.textStrike;n.textShadow=l.textShadow;n.textShadowColor=l.textShadowColor;n.textShadowRadius=l.textShadowRadius;n.textShadowDx=l.textShadowDx;n.textShadowDy=l.textShadowDy;n.textBackground=l.textBackground;n.textBackgroundColor=l.textBackgroundColor;n.textBackgroundPadding=l.textBackgroundPadding;if(l.mask!=null)n.mask=l.mask.copy(Bitmap.Config.ARGB_8888,true);s.data.add(n);}return s;}
    private boolean valid(){if(selected<0||selected>=layers.size()){toast("Select a layer first.");return false;}return true;}
    private View iconButton(String key,String description,Runnable action){FrameLayout frame=new FrameLayout(this);frame.setBackground(bg(PANEL2,8));ToolIcon icon=new ToolIcon(this,key);frame.addView(icon,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));frame.setContentDescription(description);frame.setOnClickListener(v->action.run());return frame;}
    private void refresh(){if(canvasView!=null)canvasView.invalidate();if(dimensions!=null&&!layers.isEmpty()){Bitmap b=layers.get(0).bitmap;dimensions.setText(b.getWidth()+" × "+b.getHeight()+" px   •   "+layers.size()+" layers");}if(layersPanel==null)return;layersPanel.removeAllViews();for(int i=layers.size()-1;i>=0;i--){final int index=i;Layer l=layers.get(i);LinearLayout line=row();line.setPadding(dp(6),dp(2),dp(6),dp(2));line.setBackground(bg(i==selected?Color.rgb(31,69,96):PANEL,8));ToolIcon layerGlyph=new ToolIcon(this,l.mask!=null?"mask":"layer");line.addView(layerGlyph,new LinearLayout.LayoutParams(dp(28),dp(32)));TextView name=label(l.name+(l.locked?"  • locked":""),12,i==selected?WHITE:MUTED);line.addView(name,new LinearLayout.LayoutParams(0,dp(38),1));name.setOnClickListener(v->{selected=index;refresh();});View eye=iconButton("eye",l.visible?"Hide layer":"Show layer",()->{checkpoint();l.visible=!l.visible;saveProject();refresh();});line.addView(eye,new LinearLayout.LayoutParams(dp(38),dp(36)));View up=iconButton("up","Move layer up",()->{if(index<layers.size()-1){checkpoint();Collections.swap(layers,index,index+1);selected=index+1;saveProject();refresh();}});line.addView(up,new LinearLayout.LayoutParams(dp(38),dp(36)));View del=iconButton("delete","Delete layer",()->{if(layers.size()==1){toast("A document must keep one layer.");return;}checkpoint();Layer gone=layers.remove(index);gone.bitmap.recycle();if(gone.mask!=null)gone.mask.recycle();selected=Math.max(0,Math.min(layers.size()-1,selected));saveProject();refresh();});line.addView(del,new LinearLayout.LayoutParams(dp(38),dp(36)));layersPanel.addView(line);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)line.getLayoutParams();p.height=dp(42);p.bottomMargin=dp(3);line.setLayoutParams(p);}
        if(validQuiet()){Layer l=layers.get(selected);LinearLayout props=row();TextView op=label("Opacity "+Math.round(l.opacity*100)+"%",11,WHITE);props.addView(op,new LinearLayout.LayoutParams(dp(90),dp(38)));SeekBar bar=new SeekBar(this);bar.setMax(100);bar.setProgress((int)(l.opacity*100));props.addView(bar,new LinearLayout.LayoutParams(0,dp(38),1));bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){boolean saved;public void onStartTrackingTouch(SeekBar s){if(!saved){checkpoint();saved=true;}}public void onStopTrackingTouch(SeekBar s){saveProject();}public void onProgressChanged(SeekBar s,int v,boolean user){l.opacity=v/100f;op.setText("Opacity "+v+"%");canvasView.invalidate();}});Button lock=btn(l.locked?"Unlock":"Lock",false);props.addView(lock,new LinearLayout.LayoutParams(dp(70),dp(38)));lock.setOnClickListener(v->{l.locked=!l.locked;saveProject();refresh();});layersPanel.addView(props);}}
    private void layerProperties(){
        if(!valid())return;
        Layer l=layers.get(selected);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(8),dp(18),dp(4));
        TextView nameLabel=label("Layer name",12,MUTED);box.addView(nameLabel);
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(l.name);name.setTextColor(WHITE);box.addView(name);
        TextView opacityLabel=label("Opacity: "+Math.round(l.opacity*100)+"%",12,MUTED);box.addView(opacityLabel);
        SeekBar opacity=new SeekBar(this);opacity.setMax(100);opacity.setProgress(Math.round(l.opacity*100));box.addView(opacity);
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean user){opacityLabel.setText("Opacity: "+v+"%");}});
        TextView blendLabel=label("Blend mode",12,MUTED);box.addView(blendLabel);
        String[] blendNames={"Normal","Multiply","Screen","Add","Darken","Lighten","Source Atop","Destination Over","Xor","Source In","Source Out","Destination Atop"};
        Spinner blend=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,blendNames);blend.setAdapter(adapter);blend.setSelection(Math.max(0,Math.min(blendNames.length-1,l.blend)));box.addView(blend);
        CheckBox visible=new CheckBox(this);visible.setText("Layer visible");visible.setTextColor(WHITE);visible.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));visible.setChecked(l.visible);box.addView(visible);
        CheckBox locked=new CheckBox(this);locked.setText("Protect layer from editing");locked.setTextColor(WHITE);locked.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));locked.setChecked(l.locked);box.addView(locked);
        new AlertDialog.Builder(this).setTitle("Layer properties").setView(box).setPositiveButton("Apply",(d,w)->{
            String n=name.getText().toString().trim();if(n.isEmpty())n=l.name;
            checkpoint();l.name=n;l.opacity=opacity.getProgress()/100f;l.blend=blend.getSelectedItemPosition();l.visible=visible.isChecked();l.locked=locked.isChecked();saveProject();refresh();status.setText("Layer properties updated.");
        }).setNegativeButton("Cancel",null).show();
    }
    private void moveLayerDown(int index){
        if(index<=0||index>=layers.size())return;checkpoint();Collections.swap(layers,index,index-1);selected=index-1;saveProject();refresh();
    }
    private boolean validQuiet(){return selected>=0&&selected<layers.size();}
    private String safeProjectFolder(String name){
        String value=name==null?"":name.trim().replaceAll("[^A-Za-z0-9 _-]","").replaceAll("\\s+"," ");
        return value.isEmpty()?"Untitled":value.length()>40?value.substring(0,40).trim():value;
    }
    private String readProjectName(File dir,String fallback){
        File f=new File(dir,"project_name.txt");
        if(!f.exists())return fallback;
        try{return safeProjectFolder(new String(readAll(new FileInputStream(f)),"UTF-8"));}catch(Exception e){return fallback;}
    }
    private void writeProjectName(File dir,String name){
        try(FileOutputStream o=new FileOutputStream(new File(dir,"project_name.txt"))){o.write(name.getBytes("UTF-8"));}catch(Exception ignored){}
    }
    private void clearHistoryStacks(){
        for(Snapshot q:undo)dispose(q);for(Snapshot q:redo)dispose(q);
        undo.clear();redo.clear();undoLabels.clear();redoLabels.clear();
    }
    private void newProjectDialog(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Project name");input.setText("New Project");
        new AlertDialog.Builder(this).setTitle("Create project").setView(input)
            .setPositiveButton("Create",(d,w)->{
                String name=safeProjectFolder(input.getText().toString());
                saveProject();
                File dir=new File(projectsRoot,name);int n=2;
                while(dir.exists()){dir=new File(projectsRoot,name+" "+(n++));}
                if(!dir.mkdirs()){toast("Could not create project folder.");return;}
                clearLayers();clearHistoryStacks();projectDir=dir;projectName=dir.getName();writeProjectName(projectDir,projectName);selected=-1;refresh();showRightDock("Project Box");status.setText("Created project • "+projectName);
            }).setNegativeButton("Cancel",null).show();
    }
    private void openProjectBrowser(){
        if(projectsRoot==null||!projectsRoot.exists()){toast("No saved projects folder.");return;}
        File[] dirs=projectsRoot.listFiles(File::isDirectory);
        if(dirs==null||dirs.length==0){toast("No saved projects yet.");return;}
        Arrays.sort(dirs,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        String[] names=new String[dirs.length];
        for(int i=0;i<dirs.length;i++)names[i]=readProjectName(dirs[i],dirs[i].getName())+(dirs[i].equals(projectDir)?"  •  OPEN":"");
        new AlertDialog.Builder(this).setTitle("Open saved project").setItems(names,(d,which)->{
            File chosen=dirs[which];if(chosen.equals(projectDir))return;
            saveProject();clearLayers();clearHistoryStacks();projectDir=chosen;projectName=readProjectName(chosen,chosen.getName());loadProject();refresh();showRightDock("Project Box");status.setText("Opened project • "+projectName);
        }).setNegativeButton("Cancel",null).show();
    }
    private void renameProjectDialog(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(projectName);
        new AlertDialog.Builder(this).setTitle("Rename project").setView(input)
            .setPositiveButton("Save",(d,w)->{
                String name=safeProjectFolder(input.getText().toString());
                File target=new File(projectsRoot,name);
                if(!target.equals(projectDir)&&target.exists()){toast("A project with that name already exists.");return;}
                File old=projectDir;
                if(!target.equals(old)&&!old.renameTo(target)){toast("Could not rename project folder.");return;}
                projectDir=target;projectName=name;writeProjectName(projectDir,projectName);showRightDock("Project Box");status.setText("Project renamed • "+projectName);
            }).setNegativeButton("Cancel",null).show();
    }

    private void saveProject(){if(layers.isEmpty())return;try{saveEditorPreferences();JSONArray arr=new JSONArray();for(int i=0;i<layers.size();i++){Layer l=layers.get(i);String fn="layer-"+i+".png";File tmp=new File(projectDir,fn+".tmp"),dst=new File(projectDir,fn);try(FileOutputStream o=new FileOutputStream(tmp)){l.bitmap.compress(Bitmap.CompressFormat.PNG,100,o);}if(dst.exists())dst.delete();tmp.renameTo(dst);JSONObject j=new JSONObject();j.put("file",fn);j.put("name",l.name);j.put("visible",l.visible);j.put("locked",l.locked);j.put("opacity",l.opacity);j.put("x",l.x);j.put("y",l.y);j.put("scale",l.scale);j.put("rotation",l.rotation);j.put("blend",l.blend);if(l.groupId!=null)j.put("groupId",l.groupId);j.put("adjustmentType",l.adjustmentType);j.put("adjustmentAmount",l.adjustmentAmount);j.put("skewX",l.skewX);j.put("skewY",l.skewY);j.put("perspectiveX",l.perspectiveX);j.put("perspectiveY",l.perspectiveY);j.put("warpBend",l.warpBend);if(l.editableText!=null){j.put("editableText",l.editableText);j.put("textSize",l.textSize);j.put("textX",l.textX);j.put("textY",l.textY);j.put("textColor",l.textColor);j.put("textFamily",l.textFamily);j.put("textStyle",l.textStyle);j.put("textAlign",l.textAlign);j.put("textOutline",l.textOutline);j.put("textLineSpacing",l.textLineSpacing);j.put("textUnderline",l.textUnderline);j.put("textStrike",l.textStrike);j.put("textShadow",l.textShadow);j.put("textShadowColor",l.textShadowColor);j.put("textShadowRadius",l.textShadowRadius);j.put("textShadowDx",l.textShadowDx);j.put("textShadowDy",l.textShadowDy);j.put("textBackground",l.textBackground);j.put("textBackgroundColor",l.textBackgroundColor);j.put("textBackgroundPadding",l.textBackgroundPadding);}if(l.mask!=null){String mf="mask-"+i+".png";try(FileOutputStream mo=new FileOutputStream(new File(projectDir,mf))){l.mask.compress(Bitmap.CompressFormat.PNG,100,mo);}j.put("mask",mf);}arr.put(j);}File f=new File(projectDir,"project.json.tmp");try(FileOutputStream o=new FileOutputStream(f)){o.write(arr.toString().getBytes("UTF-8"));}File target=new File(projectDir,"project.json");if(target.exists())target.delete();f.renameTo(target);status.setText("Project auto-saved • "+layers.size()+" editable layers");}catch(Exception e){status.setText("Project save failed: "+e.getMessage());}}
    private void loadProject(){loadEditorPreferences();File f=new File(projectDir,"project.json");if(!f.exists())return;try{JSONArray a=new JSONArray(new String(readAll(new FileInputStream(f)),"UTF-8"));for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);Bitmap b=BitmapFactory.decodeFile(new File(projectDir,j.getString("file")).getAbsolutePath());if(b==null)continue;Layer l=new Layer(j.optString("name","Layer"),b);l.visible=j.optBoolean("visible",true);l.locked=j.optBoolean("locked",false);l.opacity=(float)j.optDouble("opacity",1);l.x=(float)j.optDouble("x",0);l.y=(float)j.optDouble("y",0);l.scale=(float)j.optDouble("scale",1);l.rotation=(float)j.optDouble("rotation",0);l.blend=j.optInt("blend",0);l.groupId=j.optString("groupId",null);l.adjustmentType=j.optInt("adjustmentType",0);l.adjustmentAmount=(float)j.optDouble("adjustmentAmount",0);l.skewX=(float)j.optDouble("skewX",0);l.skewY=(float)j.optDouble("skewY",0);l.perspectiveX=(float)j.optDouble("perspectiveX",0);l.perspectiveY=(float)j.optDouble("perspectiveY",0);l.warpBend=(float)j.optDouble("warpBend",0);if(j.has("editableText")){l.editableText=j.optString("editableText");l.textSize=(float)j.optDouble("textSize",64);l.textX=(float)j.optDouble("textX",0);l.textY=(float)j.optDouble("textY",0);l.textColor=j.optInt("textColor",Color.WHITE);l.textFamily=j.optInt("textFamily",0);l.textStyle=j.optInt("textStyle",0);l.textAlign=j.optInt("textAlign",0);l.textOutline=j.optBoolean("textOutline",false);l.textLineSpacing=(float)j.optDouble("textLineSpacing",1.2);l.textUnderline=j.optBoolean("textUnderline",false);l.textStrike=j.optBoolean("textStrike",false);l.textShadow=j.optBoolean("textShadow",false);l.textShadowColor=j.optInt("textShadowColor",Color.BLACK);l.textShadowRadius=(float)j.optDouble("textShadowRadius",0);l.textShadowDx=(float)j.optDouble("textShadowDx",0);l.textShadowDy=(float)j.optDouble("textShadowDy",0);l.textBackground=j.optBoolean("textBackground",false);l.textBackgroundColor=j.optInt("textBackgroundColor",0xff26364f);l.textBackgroundPadding=(float)j.optDouble("textBackgroundPadding",8);}String mf=j.optString("mask","");if(!mf.isEmpty())l.mask=BitmapFactory.decodeFile(new File(projectDir,mf).getAbsolutePath());layers.add(l);}selected=layers.size()-1;for(Layer l:layers)if(l.groupId!=null){boolean exists=false;for(Group g:layerGroups)if(g.id.equals(l.groupId))exists=true;if(!exists)layerGroups.add(new Group(l.groupId,"Layer Group"));}}catch(Exception e){layers.clear();}}
    private void saveEditorPreferences(){try{JSONObject j=new JSONObject();j.put("showGrid",showGrid);j.put("showRulers",showRulers);j.put("showGuides",showGuides);j.put("snapEnabled",snapEnabled);JSONArray v=new JSONArray(),h=new JSONArray();for(Float x:verticalGuides)v.put(x);for(Float y:horizontalGuides)h.put(y);j.put("vertical",v);j.put("horizontal",h);try(FileOutputStream o=new FileOutputStream(new File(projectDir,"editor-settings.json"))){o.write(j.toString().getBytes("UTF-8"));}}catch(Exception ignored){}}
    private void loadEditorPreferences(){try{File f=new File(projectDir,"editor-settings.json");if(!f.exists())return;JSONObject j=new JSONObject(new String(readAll(new FileInputStream(f)),"UTF-8"));showGrid=j.optBoolean("showGrid",false);showRulers=j.optBoolean("showRulers",false);showGuides=j.optBoolean("showGuides",true);snapEnabled=j.optBoolean("snapEnabled",false);JSONArray v=j.optJSONArray("vertical"),h=j.optJSONArray("horizontal");if(v!=null)for(int i=0;i<v.length();i++)verticalGuides.add((float)v.getDouble(i));if(h!=null)for(int i=0;i<h.length();i++)horizontalGuides.add((float)h.getDouble(i));}catch(Exception ignored){}}
    private byte[] readAll(InputStream in)throws Exception{try(InputStream x=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] q=new byte[16384];int n;while((n=x.read(q))!=-1)b.write(q,0,n);return b.toByteArray();}}
    private Bitmap maskedBitmap(Layer l){Bitmap b=l.bitmap.copy(Bitmap.Config.ARGB_8888,true);if(l.mask!=null){Canvas mc=new Canvas(b);Paint mp=new Paint(3);mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));mc.drawBitmap(l.mask,0,0,mp);}return b;}
    private void drawLayer(Canvas c,Layer l,int width,int height){if(l.adjustmentType!=ADJ_NONE)return;if(l.editableText!=null){drawLiveText(c,l);return;}Bitmap b=maskedBitmap(l);Paint p=new Paint(3);p.setAlpha(Math.round(l.opacity*255));if(l.blend>0){PorterDuff.Mode[] modes={PorterDuff.Mode.SRC_OVER,PorterDuff.Mode.MULTIPLY,PorterDuff.Mode.SCREEN,PorterDuff.Mode.ADD,PorterDuff.Mode.DARKEN,PorterDuff.Mode.LIGHTEN,PorterDuff.Mode.SRC_ATOP,PorterDuff.Mode.DST_OVER,PorterDuff.Mode.XOR,PorterDuff.Mode.SRC_IN,PorterDuff.Mode.SRC_OUT,PorterDuff.Mode.DST_ATOP};p.setXfermode(new PorterDuffXfermode(modes[Math.min(l.blend,modes.length-1)]));}float cx=width*(.5f+l.x),cy=height*(.5f+l.y);c.save();c.translate(cx,cy);c.rotate(l.rotation);c.scale(l.scale,l.scale);c.skew(l.skewX,l.skewY);c.translate(-width/2f,-height/2f);if(l.perspectiveX!=0||l.perspectiveY!=0||l.warpBend!=0){int cols=12,rows=12;float[] mesh=new float[(cols+1)*(rows+1)*2];int at=0;for(int gy=0;gy<=rows;gy++){float v=gy/(float)rows;for(int gx=0;gx<=cols;gx++){float u=gx/(float)cols;float px=u*width+l.perspectiveX*.01f*width*(.5f-v);float py=v*height+l.perspectiveY*.01f*height*(u-.5f)+(float)(Math.sin(Math.PI*u)*Math.sin(Math.PI*v)*l.warpBend);mesh[at++]=px;mesh[at++]=py;}}c.drawBitmapMesh(b,cols,rows,mesh,0,null,0,p);}else c.drawBitmap(b,0,0,p);c.restore();b.recycle();}
    private void drawLiveText(Canvas c,Layer l){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);String[] fam={"sans-serif","serif","monospace","cursive"};int[] styles={Typeface.NORMAL,Typeface.BOLD,Typeface.ITALIC,Typeface.BOLD_ITALIC};p.setTypeface(Typeface.create(fam[Math.max(0,Math.min(3,l.textFamily))],styles[Math.max(0,Math.min(3,l.textStyle))]));p.setTextSize(l.textSize);p.setColor(l.textColor);p.setTextAlign(l.textAlign==1?Paint.Align.CENTER:l.textAlign==2?Paint.Align.RIGHT:Paint.Align.LEFT);p.setUnderlineText(l.textUnderline);p.setStrikeThruText(l.textStrike);String[] lines=l.editableText.split("\\n",-1);float lineHeight=l.textSize*Math.max(.8f,Math.min(3f,l.textLineSpacing));float maxWidth=0;for(String line:lines)maxWidth=Math.max(maxWidth,p.measureText(line));if(l.textBackground){Paint bg=new Paint(Paint.ANTI_ALIAS_FLAG);bg.setColor(l.textBackgroundColor);float left=l.textAlign==1?l.textX-maxWidth/2:l.textAlign==2?l.textX-maxWidth:l.textX;c.drawRoundRect(left-l.textBackgroundPadding,l.textY-l.textSize-l.textBackgroundPadding,left+maxWidth+l.textBackgroundPadding,l.textY+(lines.length-1)*lineHeight+l.textSize*.25f+l.textBackgroundPadding,dp(5),dp(5),bg);}float y=l.textY;for(String line:lines){if(l.textShadow)p.setShadowLayer(Math.max(1,l.textSize*.08f),l.textSize*.04f,l.textSize*.05f,l.textShadowColor);if(l.textOutline){Paint o=new Paint(p);o.clearShadowLayer();o.setStyle(Paint.Style.STROKE);o.setStrokeWidth(Math.max(2,l.textSize*.07f));o.setColor(Color.BLACK);c.drawText(line,l.textX,y,o);}c.drawText(line,l.textX,y,p);p.clearShadowLayer();y+=lineHeight;}}
    private Bitmap composite(){if(layers.isEmpty())return null;Bitmap base=layers.get(0).bitmap;Bitmap out=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);for(Layer l:layers){if(!l.visible||!groupVisible(l.groupId))continue;if(l.adjustmentType!=ADJ_NONE){applyAdjustmentToBitmap(out,l);continue;}drawLayer(c,l,out.getWidth(),out.getHeight());}return out;}
    private void exportDialog(){if(layers.isEmpty()){toast("Open an image first.");return;}String[] f={"PNG • transparency","JPEG • high quality"};new AlertDialog.Builder(this).setTitle("Export composite image").setItems(f,(d,w)->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(w==0?"image/png":"image/jpeg");i.putExtra(Intent.EXTRA_TITLE,w==0?"KaboasNova-Artwork.png":"KaboasNova-Artwork.jpg");ExportAdGate.showThen(this,()->startActivityForResult(i,SAVE_IMAGE));}).show();}
    private void writeExport(Uri uri){Bitmap b=composite();if(b==null)return;boolean png="image/png".equals(getContentResolver().getType(uri));new Thread(()->{try(OutputStream o=getContentResolver().openOutputStream(uri)){if(o==null)throw new Exception("Destination unavailable");if(!b.compress(png?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,png?100:94,o))throw new Exception("Encoding failed");runOnUiThread(()->toast("Image exported successfully."));}catch(Exception e){runOnUiThread(()->toast("Export failed: "+e.getMessage()));}finally{b.recycle();}}).start();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private class EditorCanvas extends View {
        private final Paint p=new Paint(3);private float lastX,lastY;private boolean drawing=false;
        EditorCanvas(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(35,43,57));if(layers.isEmpty()){p.setColor(MUTED);p.setTextSize(dp(16));c.drawText("Open an image to create a project",dp(18),getHeight()/2f,p);return;}Bitmap b=layers.get(0).bitmap;float scale=Math.min((float)getWidth()/b.getWidth(),(float)getHeight()/b.getHeight())*canvasZoom;float w=b.getWidth()*scale,h=b.getHeight()*scale,left=(getWidth()-w)/2,top=(getHeight()-h)/2;p.setColor(0xff657286);for(int y=0;y<getHeight();y+=dp(20))for(int x=0;x<getWidth();x+=dp(20))if(((x/dp(20))+(y/dp(20)))%2==0)c.drawRect(x,y,x+dp(20),y+dp(20),p);c.save();c.translate(left,top);c.scale(scale,scale);Bitmap preview=composite();if(preview!=null){c.drawBitmap(preview,0,0,new Paint(3));preview.recycle();}c.restore();if(showGrid){Paint gp=new Paint(3);gp.setColor(0x5578a8d8);gp.setStrokeWidth(1);float step=dp(24);for(float gx=left;gx<left+w;gx+=step)c.drawLine(gx,top,gx,top+h,gp);for(float gy=top;gy<top+h;gy+=step)c.drawLine(left,gy,left+w,gy,gp);}if(showRulers){Paint rp=new Paint(3);rp.setColor(0xffd8e2ef);rp.setTextSize(dp(9));for(int xx=0;xx<=b.getWidth();xx+=Math.max(1,b.getWidth()/10)){float q=left+xx*scale;c.drawLine(q,top,q,top+dp(7),rp);c.drawText(String.valueOf(xx),q+2,top+dp(17),rp);}for(int yy=0;yy<=b.getHeight();yy+=Math.max(1,b.getHeight()/10)){float q=top+yy*scale;c.drawLine(left,q,left+dp(7),q,rp);c.drawText(String.valueOf(yy),left+dp(9),q-2,rp);}}if(showGuides){Paint gp=new Paint(3);gp.setColor(0xff42d7c8);for(Float q:verticalGuides)c.drawLine(left+q*scale,top,left+q*scale,top+h,gp);for(Float q:horizontalGuides)c.drawLine(left,top+q*scale,left+w,top+q*scale,gp);}if(transformHandles&&validQuiet()){Layer tl=layers.get(selected);Paint hp=new Paint(3);hp.setColor(0xffffbd4a);hp.setStyle(Paint.Style.STROKE);hp.setStrokeWidth(dp(2));float cx=left+w*.5f+tl.x*b.getWidth()*scale,cy=top+h*.5f+tl.y*b.getHeight()*scale,hw=w*.5f*tl.scale,hh=h*.5f*tl.scale;c.drawRect(cx-hw,cy-hh,cx+hw,cy+hh,hp);hp.setStyle(Paint.Style.FILL);float[][] handles={{cx-hw,cy-hh},{cx,cy-hh},{cx+hw,cy-hh},{cx+hw,cy},{cx+hw,cy+hh},{cx,cy+hh},{cx-hw,cy+hh},{cx-hw,cy}};for(float[] q:handles)c.drawCircle(q[0],q[1],dp(6),hp);hp.setStyle(Paint.Style.STROKE);c.drawLine(cx,cy-hh,cx,cy-hh-dp(24),hp);hp.setStyle(Paint.Style.FILL);c.drawCircle(cx,cy-hh-dp(24),dp(6),hp);}if(selection!=null){Paint sp=new Paint(3);sp.setColor(ACCENT);sp.setStyle(Paint.Style.STROKE);sp.setStrokeWidth(dp(2));sp.setPathEffect(new DashPathEffect(new float[]{dp(7),dp(4)},0));RectF sr=new RectF(left+selection.left*scale,top+selection.top*scale,left+selection.right*scale,top+selection.bottom*scale);if(selectionPath!=null){Path shown=new Path(selectionPath);Matrix matrix=new Matrix();matrix.setScale(scale,scale);matrix.postTranslate(left,top);shown.transform(matrix);c.drawPath(shown,sp);}else if(ellipseSelection)c.drawOval(sr,sp);else c.drawRect(sr,sp);}if(polygonSelectionMode&&!polygonPoints.isEmpty()){Paint lp=new Paint(3);lp.setColor(ACCENT);lp.setStyle(Paint.Style.STROKE);lp.setStrokeWidth(dp(2));Path shown=new Path();for(int i=0;i<polygonPoints.size();i++){PointF pt=polygonPoints.get(i);float px=left+pt.x*scale,py=top+pt.y*scale;if(i==0)shown.moveTo(px,py);else shown.lineTo(px,py);c.drawCircle(px,py,dp(3),lp);}c.drawPath(shown,lp);}}
        @Override public boolean onTouchEvent(android.view.MotionEvent e){if(layers.isEmpty()||!validQuiet())return false;Layer l=layers.get(selected);if(l.locked&&!selectionMode)return false;float sc=Math.min((float)getWidth()/l.bitmap.getWidth(),(float)getHeight()/l.bitmap.getHeight())*canvasZoom;float left=(getWidth()-l.bitmap.getWidth()*sc)/2,top=(getHeight()-l.bitmap.getHeight()*sc)/2;float x=(e.getX()-left)/sc,y=(e.getY()-top)/sc;if(transformHandles&&validQuiet()&&!l.locked){float cx=l.bitmap.getWidth()*(.5f+l.x),cy=l.bitmap.getHeight()*(.5f+l.y),hw=l.bitmap.getWidth()*.5f*l.scale,hh=l.bitmap.getHeight()*.5f*l.scale;if(e.getAction()==MotionEvent.ACTION_DOWN){float[][] pts={{cx-hw,cy-hh},{cx,cy-hh},{cx+hw,cy-hh},{cx+hw,cy},{cx+hw,cy+hh},{cx,cy+hh},{cx-hw,cy+hh},{cx-hw,cy},{cx,cy-hh-dp(24)/Math.max(.001f,sc)}};transformHandleMode=0;float best=Float.MAX_VALUE;for(int k=0;k<pts.length;k++){float dist=(float)Math.hypot(x-pts[k][0],y-pts[k][1]);if(dist<best&&dist<dp(22)/Math.max(.001f,sc)){best=dist;transformHandleMode=k+1;}}if(transformHandleMode==0&&Math.abs(x-cx)<hw&&Math.abs(y-cy)<hh)transformHandleMode=0;else if(transformHandleMode==0)transformHandleMode=0;checkpoint();transformDragging=true;transformTouchX=x;transformTouchY=y;transformStartScale=l.scale;transformStartRotation=l.rotation;transformStartX=l.x;transformStartY=l.y;transformStartAngle=(float)Math.atan2(y-cy,x-cx);return true;}if(e.getAction()==MotionEvent.ACTION_MOVE&&transformDragging){float dx=x-transformTouchX,dy=y-transformTouchY;if(transformHandleMode==0){l.x=transformStartX+dx/l.bitmap.getWidth();l.y=transformStartY+dy/l.bitmap.getHeight();if(snapEnabled){l.x=snapToGuide(l.x*l.bitmap.getWidth(),verticalGuides)/l.bitmap.getWidth();l.y=snapToGuide(l.y*l.bitmap.getHeight(),horizontalGuides)/l.bitmap.getHeight();}}else if(transformHandleMode==2||transformHandleMode==6){l.scale=Math.max(.05f,Math.min(10f,transformStartScale*(1f+dy/Math.max(1,l.bitmap.getHeight()))));}else if(transformHandleMode==4||transformHandleMode==8){l.scale=Math.max(.05f,Math.min(10f,transformStartScale*(1f+dx/Math.max(1,l.bitmap.getWidth()))));}else if(transformHandleMode==9){float a=(float)Math.atan2(y-cy,x-cx);l.rotation=transformStartRotation+(float)Math.toDegrees(a-transformStartAngle);}else{float factor=1f+(dx+dy)*(transformHandleMode<=3?1f:-1f)/Math.max(1,l.bitmap.getWidth()+l.bitmap.getHeight());l.scale=Math.max(.05f,Math.min(10f,transformStartScale*factor));}invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP&&transformDragging){transformDragging=false;saveProject();status.setText("Free transform updated");invalidate();return true;}}if(selectionMode){if(quickSelect){if(e.getAction()==MotionEvent.ACTION_DOWN){quickStrokeActive=true;quickSelectBrush(x,y);invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_MOVE&&quickStrokeActive){quickSelectBrush(x,y);return true;}if(e.getAction()==MotionEvent.ACTION_UP&&quickStrokeActive){quickStrokeActive=false;finishQuickSelectionStroke();return true;}return true;}if(fuzzyArmed&&e.getAction()==MotionEvent.ACTION_DOWN){fuzzyArmed=false;selectionMode=false;buildFuzzySelection(Math.max(0,Math.min(l.bitmap.getWidth()-1,(int)x)),Math.max(0,Math.min(l.bitmap.getHeight()-1,(int)y)));return true;}if(freeLassoMode){if(e.getAction()==MotionEvent.ACTION_DOWN){freeLassoPoints.clear();PointF first=magneticLassoMode?snapMagneticEdge(l.bitmap,x,y,null):new PointF(x,y);freeLassoPoints.add(first);selecting=true;return true;}if(e.getAction()==MotionEvent.ACTION_MOVE&&selecting){PointF prev=freeLassoPoints.get(freeLassoPoints.size()-1);if(Math.hypot(x-prev.x,y-prev.y)>3){PointF next=magneticLassoMode?snapMagneticEdge(l.bitmap,x,y,prev):new PointF(x,y);if(Math.hypot(next.x-prev.x,next.y-prev.y)>2)freeLassoPoints.add(next);}invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP&&selecting){selecting=false;if(freeLassoPoints.size()>2){selectionPath=new Path();selectionPath.moveTo(freeLassoPoints.get(0).x,freeLassoPoints.get(0).y);for(int k=1;k<freeLassoPoints.size();k++)selectionPath.lineTo(freeLassoPoints.get(k).x,freeLassoPoints.get(k).y);selectionPath.close();if(selection==null)selection=new RectF();selectionPath.computeBounds(selection,true);selectionMode=false;freeLassoMode=false;status.setText("Lasso selection ready");}invalidate();return true;}return true;}if(polygonSelectionMode){if(e.getAction()==MotionEvent.ACTION_DOWN){float px=Math.max(0,Math.min(l.bitmap.getWidth(),x)),py=Math.max(0,Math.min(l.bitmap.getHeight(),y));polygonPoints.add(new PointF(px,py));rebuildPolygonPath(false);status.setText("Polygon Lasso • "+polygonPoints.size()+" points • tap Finish Polygon when done");invalidate();}return true;}if(e.getAction()==MotionEvent.ACTION_DOWN){selectionStartX=x;selectionStartY=y;selection=new RectF(x,y,x,y);selecting=true;invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_MOVE&&selecting){selection.set(Math.min(selectionStartX,x),Math.min(selectionStartY,y),Math.max(selectionStartX,x),Math.max(selectionStartY,y));invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP&&selecting){selection.set(Math.min(selectionStartX,x),Math.min(selectionStartY,y),Math.max(selectionStartX,x),Math.max(selectionStartY,y));selecting=false;selectionMode=false;status.setText("Selection ready • Crop Selection or apply a tool");invalidate();return true;}return true;}if(eyedropperArmed){if(e.getAction()==MotionEvent.ACTION_DOWN){int ix=Math.max(0,Math.min(l.bitmap.getWidth()-1,(int)x)),iy=Math.max(0,Math.min(l.bitmap.getHeight()-1,(int)y));brushColor=(editMask&&l.mask!=null)?l.mask.getPixel(ix,iy):l.bitmap.getPixel(ix,iy);eyedropperArmed=false;status.setText("Sampled color • "+String.format("#%08X",brushColor));}return true;}if(cloneMode){if(e.getAction()==MotionEvent.ACTION_DOWN){if(!cloneSourceSet){cloneSourceX=x;cloneSourceY=y;cloneSourceSet=true;status.setText("Clone source set • paint to clone from this point");return true;}checkpoint();if(cloneSnapshot!=null&&!cloneSnapshot.isRecycled())cloneSnapshot.recycle();cloneSnapshot=l.bitmap.copy(Bitmap.Config.ARGB_8888,true);cloneOffsetX=cloneSourceX-x;cloneOffsetY=cloneSourceY-y;cloneDrawing=true;return true;}if(e.getAction()==MotionEvent.ACTION_MOVE&&cloneDrawing&&cloneSnapshot!=null){drawCloneStamp(x,y);invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP&&cloneDrawing){cloneDrawing=false;if(cloneSnapshot!=null&&!cloneSnapshot.isRecycled())cloneSnapshot.recycle();cloneSnapshot=null;saveProject();invalidate();return true;}return true;}if(gradientMode){if(e.getAction()==MotionEvent.ACTION_DOWN){gradientStartX=x;gradientStartY=y;checkpoint();return true;}if(e.getAction()==MotionEvent.ACTION_UP){Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;Canvas gc=new Canvas(target);clipSelection(gc);int startColor=(editMask&&l.mask!=null)?Color.WHITE:brushColor;LinearGradient shader=new LinearGradient(gradientStartX,gradientStartY,x,y,startColor,Color.TRANSPARENT,Shader.TileMode.CLAMP);Paint gp=new Paint(3);gp.setShader(shader);gc.drawRect(0,0,target.getWidth(),target.getHeight(),gp);saveProject();gradientMode=false;status.setText("Gradient applied");invalidate();return true;}return true;}switch(e.getAction()){case MotionEvent.ACTION_DOWN:
                if(drawMode==4){floodFill((int)x,(int)y);return true;}
                if(l==layers.get(0)&&layers.size()>1)status.setText("Tip: create/select a transparent paint layer before drawing.");
                checkpoint();Bitmap paintTarget=(editMask&&l.mask!=null)?l.mask:l.bitmap;if(refinedSelectionMask!=null&&selection!=null)strokeBefore=paintTarget.copy(Bitmap.Config.ARGB_8888,true);if(paintMode==1){beginSmudge(paintTarget,x,y);smudgeStroke(paintTarget,x,y);}else if(paintMode==2||paintMode==3){toneStroke(paintTarget,x,y,paintMode==2);}lastX=x;lastY=y;shapeStartX=x;shapeStartY=y;drawing=true;return true;
            case MotionEvent.ACTION_MOVE:
                if(drawing&&drawMode==0){Bitmap target=(editMask&&l.mask!=null)?l.mask:l.bitmap;Canvas cc=new Canvas(target);if(refinedSelectionMask==null)clipSelection(cc);Paint q=shapePaint();if(paintMode==1){smudgeStroke(target,x,y);}else if(paintMode==2||paintMode==3){toneStroke(target,x,y,paintMode==2);}else{float dist=(float)Math.hypot(x-lastX,y-lastY),step=Math.max(1,brushSize*brushSpacing/100f);int n=Math.max(1,(int)(dist/step));for(int j=0;j<=n;j++){float z=j/(float)n;cc.drawCircle(lastX+(x-lastX)*z,lastY+(y-lastY)*z,brushSize*.5f,q);}}lastX=x;lastY=y;invalidate();}
                else if(drawing)invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if(drawing&&drawMode>=1&&drawMode<=3)drawShape(x,y);
                drawing=false;if(strokeBefore!=null){Bitmap finalTarget=(editMask&&l.mask!=null)?l.mask:l.bitmap;applySelectionCoverage(finalTarget,strokeBefore);strokeBefore=null;}saveProject();smudgeLoaded=false;invalidate();return true;}return true;}
    }
    @Override public void onBackPressed(){new AlertDialog.Builder(this).setMessage("Your project is automatically saved. Leave Photo Studio?").setPositiveButton("Leave",(d,w)->finish()).setNegativeButton("Stay",null).show();}
    @Override protected void onDestroy(){for(Snapshot s:undo)dispose(s);for(Snapshot s:redo)dispose(s);super.onDestroy();}
}
