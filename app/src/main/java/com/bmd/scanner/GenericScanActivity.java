package com.bmd.scanner;

import android.Manifest;
import android.app.Dialog;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.core.resolutionselector.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.*;
import androidx.exifinterface.media.ExifInterface;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Full-screen QR/barcode reader. Stock mode also counts BMD items and opens supported app links. */
public class GenericScanActivity extends AppCompatActivity {
    private Context words;private String language="nl";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LinkedHashMap<String,GenericCode> history=new LinkedHashMap<>();
    private volatile boolean scanning;
    private volatile int scanRun;
    private ScanOverlay marks;
    private boolean listComplete;
    private String pendingStockCsv;

    private final ActivityResultLauncher<String> saveStockCsv=registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"),uri->{
                String csv=pendingStockCsv;
                pendingStockCsv=null;
                if(uri==null||csv==null)return;
                try(OutputStream out=getContentResolver().openOutputStream(uri)){
                    if(out==null)throw new IOException();
                    out.write(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    notifyUser(s("saved"));
                }catch(IOException failure){notifyUser(s("generic_error"));}
            });

    private boolean stockControl(){return getIntent().getBooleanExtra("stockControl",false);}

    private final StockLedger ledger=new StockLedger();
    private StockButtons sheetButton,finishButton,liveButton;
    private boolean foreground;

    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;scanRun++;super.onPause();}

    private void saveLedger(Bundle out){
        ArrayList<String> items=new ArrayList<>();
        for(StockLedger.Row r:ledger.rows.values()){
            Collections.addAll(items,r.article,r.gtin,r.lot,r.expiry,String.valueOf(r.quantity));
        }
        out.putStringArrayList("stock-rows",items);
        out.putStringArrayList("stock-serials",new ArrayList<>(ledger.serials));
        out.putStringArrayList("stock-visible",ledger.keys());
        out.putIntArray("stock-copies",ledger.copies());
        out.putBoolean("stock-live",scanning);
    }
    private void restoreLedger(Bundle state){
        scanning=state==null||state.getBoolean("stock-live",true);
        if(state==null)return;
        ArrayList<String> items=state.getStringArrayList("stock-rows");
        if(items==null)return;
        for(int i=0;i+4<items.size();i+=5){
            StockLedger.Row r=new StockLedger.Row(items.get(i),items.get(i+1),items.get(i+2),items.get(i+3));
            r.quantity=Integer.parseInt(items.get(i+4));
            ledger.rows.put(r.key(),r);
            ledger.total+=r.quantity;
        }
        ledger.serials.addAll(state.getStringArrayList("stock-serials"));
        ledger.restoreVisible(state.getStringArrayList("stock-visible"),state.getIntArray("stock-copies"));
    }

    private void stockDock(LinearLayout dock){
        dock.setBackground(null);
        dock.setGravity(Gravity.CENTER);
        sheetButton=new StockButtons(this,StockButtons.Type.COUNT);
        sheetButton.setTag("generic-history");
        sheetButton.setOnClickListener(v->{if(!paused)stockList(false);});
        dock.addView(sheetButton,new LinearLayout.LayoutParams(dp(54),dp(54)));
        FrameLayout center=new FrameLayout(this);
        liveButton=new StockButtons(this,StockButtons.Type.SHUTTER);
        liveButton.setTag("stock-shutter");
        liveButton.setOnClickListener(v->{if(!paused)setLive(!scanning);});
        center.addView(liveButton,new FrameLayout.LayoutParams(dp(88),dp(88),Gravity.CENTER));
        dock.addView(center,new LinearLayout.LayoutParams(0,dp(88),1));
        finishButton=new StockButtons(this,StockButtons.Type.FINISH);
        finishButton.setTag("generic-save");
        finishButton.setContentDescription(s("stock_finish"));
        finishButton.setOnClickListener(v->{if(!paused)stockList(true);});
        dock.addView(finishButton,new LinearLayout.LayoutParams(dp(54),dp(54)));
        updateStock();
    }
    private void setLive(boolean active){
        scanRun++;
        scanning=active;
        if(!active)marks.update(Collections.emptyList());
        liveButton.setSelected(active);
        liveButton.setContentDescription(s(active?"stock_pause":"wf_resume"));
        hint.setText(s(active?"generic_hint":"wf_resume"));
        hint.setOnClickListener(active?null:v->{if(!paused)setLive(true);});
        hint.setVisibility(!active||ledger.total==0?View.VISIBLE:View.GONE);
    }
    private void updateStock(){
        int visibility=ledger.total==0?View.INVISIBLE:View.VISIBLE;
        sheetButton.setVisibility(visibility);
        finishButton.setVisibility(visibility);
        sheetButton.number(ledger.total);
        sheetButton.setContentDescription(s("wf_count")+" · "+ledger.total);
        if(hint!=null&&scanning&&ledger.total>0)hint.setVisibility(View.GONE);
    }
    private void stockList(boolean finish){
        if(finish)setLive(false);
        LinearLayout rows=column();
        for(StockLedger.Row r:ledger.rows.values()){
            LinearLayout line=new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(13),dp(10),dp(13),dp(10));
            line.setBackground(ScannerControls.toolbar(this));
            LinearLayout labels=column();
            labels.addView(text(r.label(),17));
            if(!r.article.isEmpty()&&!r.gtin.isEmpty())labels.addView(text("GTIN "+r.gtin,13));
            if(!r.lot.isEmpty())labels.addView(text("LOT "+r.lot,14));
            if(!r.expiry.isEmpty())labels.addView(text("EXP 20"+r.expiry.substring(0,2)+"-"+r.expiry.substring(2,4)+"-"+r.expiry.substring(4),13));
            line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            TextView qty=text("× "+r.quantity,20);
            qty.setTextColor(0xff79efd2);
            line.addView(qty);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.bottomMargin=dp(8);
            rows.addView(line,lp);
        }
        if(finish){
            String csv=ledger.csv();
            int included=0;
            for(StockLedger.Row r:ledger.rows.values())if(!r.gtin.isEmpty())included+=r.quantity;
            if(included<ledger.total){
                TextView warning=text("GTIN · "+included+" / "+ledger.total,16);
                warning.setTextColor(0xffffcc69);
                rows.addView(warning);
            }
            if(!csv.isEmpty()){
                rows.addView(action(s("generic_copy")+" · GTIN",()->{
                    ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("GTIN",csv.trim()));
                    if(Build.VERSION.SDK_INT<33)notifyUser(s("generic_copied"));
                }));
                addExport(rows,csv);
            }
        }
        showPanel(s(finish?"stock_finish":"wf_count")+" · "+ledger.total,rows,"",finish?null:sheetButton);
    }

    void observeStock(List<GenericCode> seen,long time){
        int before=ledger.total;
        GenericCode other=ledger.observe(seen,time);
        if(before!=ledger.total)updateStock();
        if(before!=ledger.total||other!=null)signalScan();
        if(other!=null){
            scanRun++;
            if(!openApp(other))showCode(other);
        }
    }

    // Only public viewing routes may launch directly. Never parse intent extras from a QR.
    private boolean openApp(GenericCode code){
        String target=code.value.trim();
        String packageName=StockLedger.appPackage(target);
        if(packageName==null)return false;
        Intent intent=new Intent(Intent.ACTION_VIEW).setPackage(packageName);
        if("com.android.calendar".equals(packageName)){
            intent.setDataAndType(Uri.parse(target),"time/epoch");
        }else intent.setData(Uri.parse(target)).addCategory(Intent.CATEGORY_BROWSABLE);
        try{startActivity(intent);return true;}
        catch(ActivityNotFoundException|SecurityException unavailable){return false;}
    }

    private void addExport(LinearLayout rows,String csv){
            rows.addView(action(s("save")+" · CSV",()->{
                pendingStockCsv=csv;
                resultDialog.dismiss();
                saveStockCsv.launch("BMD-stock.csv");
            }));
            rows.addView(action(s("share")+" · CSV",()->{
                try{
                    File directory=new File(getCacheDir(),"exports");
                    if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException();
                    File file=File.createTempFile("BMD-stock-", ".csv",directory);
                    try(FileOutputStream out=new FileOutputStream(file)){out.write(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
                    Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".provider",file);
                    Intent share=new Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM,uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    share.setClipData(ClipData.newRawUri("CSV",uri));
                    resultDialog.dismiss();
                    startActivity(Intent.createChooser(share,s("share")));
                }catch(IOException|RuntimeException failure){notifyUser(s("generic_error"));}
            }));
    }

    private void scanActions(){
        LinearLayout rows=column();
        rows.addView(action(s("photos"),()->{resultDialog.dismiss();paused=true;gallery.launch(new String[]{"image/*"});}));
        if(!history.isEmpty()&&!listComplete){
            rows.addView(action(s("checklist")+" ✓",()->{
                listComplete=true;
                scanActions();
            }));
        }
        if(!history.isEmpty()&&listComplete){
            StringBuilder csv=new StringBuilder("Format,Code\r\n");
            for(GenericCode code:history.values())csv.append(WorkflowCounts.csv(code.format)).append(',').append(WorkflowCounts.csv(code.value)).append("\r\n");
            addExport(rows,csv.toString());
        }
        showPanel(s("save_options"),rows);
    }

    private long lastFrame;
    private volatile boolean paused,destroyed,zooming;private volatile int epoch;
    private FrameLayout host;private PreviewView preview;private TextView hint,count;
    private View settingsAnchor;private ScannerControls.Torch torch;private PinchCameraZoom pinch;private ScannerSettingsPopup settings;
    private long lastFocus;private float lastFocusX=-1,lastFocusY=-1,touchX,touchY;private int zoomRequest;
    private ProcessCameraProvider provider;private androidx.camera.core.Camera camera;private Preview live;private ImageAnalysis analysis;
    private Dialog resultDialog;private boolean torchPending,importing;private float zoomRatio=1;private Toast toast;
    private final ActivityResultLauncher<String> permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{if(ok)bind();else hint.setText(s("permission"));});
    private final ActivityResultLauncher<String[]> gallery=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri==null){paused=false;return;}readPhoto(uri);});

    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);language=getIntent().getStringExtra("language");if(language==null)language="nl";Configuration cfg=new Configuration(getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(language));words=createConfigurationContext(cfg);LocaleUi.apply(this,language);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);ThemeSkin.window(this);if(state!=null){pendingStockCsv=state.getString("stock-csv");ArrayList<String> values=state.getStringArrayList("values"),formats=state.getStringArrayList("formats");if(values!=null&&formats!=null&&values.size()==formats.size())for(int i=0;i<values.size();i++){GenericCode c=new GenericCode(values.get(i),formats.get(i));history.put(c.key(),c);}}
        if(stockControl())restoreLedger(state);
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){public void handleOnBackPressed(){if(settings!=null){settings.close();return;}if(resultDialog!=null){resultDialog.dismiss();return;}finish();}});layout();
    }
    @android.annotation.SuppressLint("DiscouragedApi") private String s(String key,Object...args){int id=getResources().getIdentifier("ui_"+key,"string",getPackageName());return id==0?key:args.length==0?words.getString(id):words.getString(id,args);}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(Color.WHITE);t.setTypeface(ReferenceArt.face(this,false,650));t.setIncludeFontPadding(false);return t;}
    private void layout(){host=new FrameLayout(this);host.setTag("generic-camera");host.setBackgroundColor(ThemeSkin.active.background);ViewCompat.setOnApplyWindowInsetsListener(host,(view,insets)->{InsetsPadding.apply(view,insets);return insets;});setContentView(host);
        preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);preview.setContentDescription(s(stockControl()?"stock_control":"generic_scan"));host.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        marks=new ScanOverlay(this);
        if(stockControl())marks.stockMode();
        host.addView(marks,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(5),dp(2),dp(5),dp(2));bar.setBackground(ScannerControls.toolbar(this));bar.setTag("generic-toolbar");View back=new BackButton(this,s("back"),true);back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
        torch=new ScannerControls.Torch(this,s("on"),s("off"),s("flash"));torch.available(false);torch.setOnClickListener(v->toggleTorch());bar.addView(torch,new LinearLayout.LayoutParams(0,dp(44),1));settingsAnchor=new FrameLayout(this);ScannerControls.Gear gear=new ScannerControls.Gear(this);((FrameLayout)settingsAnchor).addView(gear,new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.CENTER));settingsAnchor.setTag("generic-settings");settingsAnchor.setContentDescription(s("settings"));settingsAnchor.setClickable(true);settingsAnchor.setFocusable(true);settingsAnchor.setOnClickListener(v->{if(settings!=null||paused)return;paused=true;gear.animate().rotationBy(90).setDuration(UiArt.TURN_MS).start();settings=new ScannerSettingsPopup(host,settingsAnchor,this::s,()->{settings=null;paused=false;bind();});});bar.addView(settingsAnchor,new LinearLayout.LayoutParams(dp(44),dp(44)));FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,dp(50),Gravity.TOP|Gravity.CENTER_HORIZONTAL);bp.setMargins(dp(6),dp(6),dp(6),0);host.addView(bar,bp);
        LinearLayout dock=new LinearLayout(this);dock.setGravity(Gravity.CENTER_VERTICAL);dock.setPadding(dp(10),0,dp(10),0);dock.setBackground(ScannerControls.dock(this));
        if(stockControl())stockDock(dock);else{
        count=text(Integer.toString(history.size()),19);count.setTag("generic-history");count.setGravity(Gravity.CENTER);count.setBackground(ScannerControls.glass(this));count.setContentDescription(s("generic_results"));count.setOnClickListener(v->{if(!paused)showResults(new ArrayList<>(history.values()));});dock.addView(count,new LinearLayout.LayoutParams(dp(48),dp(48)));FrameLayout center=new FrameLayout(this);
        View shutter=new ScannerControls.Save(this,s("scan_button"),s("scan"));
        shutter.setTag("generic-shutter");
        shutter.setOnClickListener(v->{
            if(paused)return;
            scanRun++;
            scanning=!scanning;
            shutter.setSelected(scanning);
            shutter.setContentDescription(scanning?"■ "+s("scan"):s("scan"));
            if(!scanning)marks.update(Collections.emptyList());
        });
        center.addView(shutter,new FrameLayout.LayoutParams(dp(54),dp(54),Gravity.CENTER));
        dock.addView(center,new LinearLayout.LayoutParams(0,dp(60),1));
        FrameLayout photo=new FrameLayout(this);photo.setBackground(ScannerControls.glass(this));photo.setContentDescription(s("save_options"));photo.setTag("generic-save");photo.setClickable(true);photo.setFocusable(true);UiArt.Icon icon=new UiArt.Icon(this,"document",ScannerControls.accent(),true);photo.addView(icon,new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.CENTER));photo.setOnClickListener(v->{if(!paused&&!scanning)scanActions();});dock.addView(photo,new LinearLayout.LayoutParams(dp(48),dp(48)));}
        FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(-1,dp(stockControl()?92:60),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);dp.setMargins(dp(6),0,dp(6),dp(12));host.addView(dock,dp);
        hint=text(s("generic_hint"),14);hint.setGravity(Gravity.CENTER);hint.setPadding(dp(12),dp(8),dp(12),dp(8));hint.setBackground(ScannerControls.toolbar(this));FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);hp.setMargins(dp(18),0,dp(18),dp(86));host.addView(hint,hp);if(stockControl()){hp.bottomMargin=dp(114);setLive(scanning);}
        TextView hud=text("",20);hud.setTag("pinch-zoom-ratio");hud.setGravity(Gravity.CENTER);hud.setBackground(ScannerControls.toolbar(this));FrameLayout.LayoutParams zp=new FrameLayout.LayoutParams(dp(104),dp(44),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);zp.bottomMargin=dp(132);host.addView(hud,zp);pinch=new PinchCameraZoom(this,preview,hud,new PinchCameraZoom.Listener(){public boolean ready(){return camera!=null&&!paused;}public void begin(){zooming=true;}public void change(float ratio){setZoom(ratio);}public void end(){zooming=false;}});
        preview.setTag("generic-preview");preview.setOnTouchListener((v,event)->{if(event.getPointerCount()==1){touchX=event.getX();touchY=event.getY();}return pinch.touch(event);});preview.setOnClickListener(v->focusPreview(touchX,touchY,true));
        host.post(()->{int shortSide=Math.min(getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels);int width=Math.min(host.getWidth()-dp(12),shortSide-dp(12));for(View v:new View[]{bar,dock}){FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();lp.width=width;lp.leftMargin=lp.rightMargin=0;v.setLayoutParams(lp);}if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)bind();else permission.launch(Manifest.permission.CAMERA);});
    }
    private ResolutionSelector resolution(){int choice=CameraResolutionOptions.normalize(getSharedPreferences("MainActivity",0).getInt("cameraResolution",1));ResolutionSelector.Builder b=new ResolutionSelector.Builder();if(choice==CameraResolutionOptions.HIGHEST)b.setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY);else{CameraResolutionOptions.Target t=CameraResolutionOptions.TARGETS[choice];b.setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY);b.setResolutionStrategy(new ResolutionStrategy(new android.util.Size(t.longEdge(),t.shortEdge()),ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER));}return b.build();}
    private void bind(){
        if(destroyed||ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        final int token=++epoch;final boolean restoreTorch=torch!=null&&torch.lit();ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);
        f.addListener(()->{if(destroyed||token!=epoch)return;try{
            provider=f.get();stopUseCases();int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();
            live=new Preview.Builder().setResolutionSelector(resolution()).setTargetRotation(rotation).build();
            analysis=new ImageAnalysis.Builder().setResolutionSelector(resolution()).setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
            live.setSurfaceProvider(preview.getSurfaceProvider());analysis.setAnalyzer(worker,img->analyze(img,token));
            UseCaseGroup.Builder group=new UseCaseGroup.Builder().addUseCase(live).addUseCase(analysis);if(preview.getViewPort()!=null)group.setViewPort(preview.getViewPort());
            camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,group.build());lastFocus=0;lastFocusX=lastFocusY=-1;
            torch.available(camera.getCameraInfo().hasFlashUnit());
            camera.getCameraInfo().getTorchState().removeObservers(this);camera.getCameraInfo().getTorchState().observe(this,value->{if(token==epoch&&!destroyed)torch.state(value==TorchState.ON,false);});
            if(restoreTorch&&camera.getCameraInfo().hasFlashUnit())camera.getCameraControl().enableTorch(true);
            ZoomState zoom=camera.getCameraInfo().getZoomState().getValue();if(zoom!=null){zoomRatio=Math.max(zoom.getMinZoomRatio(),Math.min(zoom.getMaxZoomRatio(),zoomRatio));pinch.configure(zoom.getMinZoomRatio(),zoom.getMaxZoomRatio(),zoomRatio,Locale.forLanguageTag(language));camera.getCameraControl().setZoomRatio(zoomRatio);}
            preview.getPreviewStreamState().removeObservers(this);preview.getPreviewStreamState().observe(this,state->{if(token==epoch&&!destroyed&&state==PreviewView.StreamState.STREAMING){touchX=preview.getWidth()/2f;touchY=preview.getHeight()/2f;focusPreview(touchX,touchY,false);}});
        }catch(Exception e){hint.setText(s("generic_error"));}},ContextCompat.getMainExecutor(this));
    }

    @androidx.annotation.OptIn(markerClass=androidx.camera.view.TransformExperimental.class)
    private void analyze(ImageProxy image,int token){
        long now=SystemClock.elapsedRealtime();if(!scanning||destroyed||paused||zooming||token!=epoch||now-lastFrame<250){image.close();return;}lastFrame=now;
        int run=scanRun;
        try{
            androidx.camera.view.transform.ImageProxyTransformFactory factory=new androidx.camera.view.transform.ImageProxyTransformFactory();
            factory.setUsingRotationDegrees(true);
            factory.setUsingCropRect(true);
            androidx.camera.view.transform.OutputTransform source=factory.getOutputTransform(image);
            GenericCodeReader.Frame frame=GenericCodeReader.readFrame(image,getSharedPreferences("MainActivity",0).getInt("sensitivity",1));
            runOnUiThread(()->{if(!scanning||run!=scanRun||destroyed||paused||zooming||token!=epoch)return;
                if(frame.focus!=null&&analysis!=null){try{MeteringPoint point=new SurfaceOrientedMeteringPointFactory(1,1,analysis).createPoint(frame.focus[0],frame.focus[1],.18f);focus(point,frame.focus[0],frame.focus[1],false);}catch(IllegalStateException ignored){}}
                if(!foreground)return;
                if(stockControl()){
                    List<GenericCode> seen=new ArrayList<>();
                    for(ScanTracker.Detection d:frame.locations)seen.add(new GenericCode(d.value,d.kind));
                    observeStock(seen,now);
                }else{
                    int before=history.size();
                    for(GenericCode code:frame.codes)history.putIfAbsent(code.key(),code);
                    if(history.size()!=before){listComplete=false;signalScan();}
                    count.setText(Integer.toString(history.size()));
                }

                androidx.camera.view.transform.OutputTransform target=preview.getOutputTransform();
                if(target==null)return;
                androidx.camera.view.transform.CoordinateTransform transform=new androidx.camera.view.transform.CoordinateTransform(source,target);
                ScanTracker visible=new ScanTracker();
                for(ScanTracker.Detection code:frame.locations){
                    
                    RectF bounds=new RectF(code.left,code.top,code.right,code.bottom);
                    transform.mapRect(bounds);
                    float width=preview.getWidth(),height=preview.getHeight();
                    if(width>0&&height>0)visible.importCode(new ScanTracker.Detection(code.value,code.kind,
                            bounds.left/width,bounds.top/height,bounds.right/width,bounds.bottom/height),now);
                }
                marks.update(visible.items());
            });
        }catch(Exception e){runOnUiThread(()->{if(!destroyed&&token==epoch)hint.setText(s("generic_error"));});}finally{image.close();}
    }
    private void focusPreview(float x,float y,boolean userTap){
        if(preview==null||preview.getWidth()<1||preview.getHeight()<1||x<0||y<0||x>preview.getWidth()||y>preview.getHeight())return;
        focus(preview.getMeteringPointFactory().createPoint(x,y,.18f),x/preview.getWidth(),y/preview.getHeight(),userTap);
    }
    private void focus(MeteringPoint point,float x,float y,boolean force){
        if(destroyed||paused||zooming||camera==null)return;long now=SystemClock.elapsedRealtime();
        if(!force&&(now-lastFocus<1200||(Math.abs(x-lastFocusX)<.1f&&Math.abs(y-lastFocusY)<.1f&&now-lastFocus<3000)))return;
        FocusMeteringAction action=new FocusMeteringAction.Builder(point,FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE).setAutoCancelDuration(2,TimeUnit.SECONDS).build();
        if(!camera.getCameraInfo().isFocusMeteringSupported(action))return;lastFocus=now;lastFocusX=x;lastFocusY=y;final int token=epoch;
        ListenableFuture<FocusMeteringResult> request=camera.getCameraControl().startFocusAndMetering(action);
        request.addListener(()->{if(destroyed||token!=epoch)return;try{request.get();}catch(Exception ignored){/* Fixed-focus cameras and interrupted focus must keep scanning. */}},ContextCompat.getMainExecutor(this));
    }

    private void toggleTorch(){if(camera==null||torchPending||!camera.getCameraInfo().hasFlashUnit())return;boolean next=!torch.lit();torchPending=true;torch.pending(true);int token=epoch;ListenableFuture<Void> f=camera.getCameraControl().enableTorch(next);f.addListener(()->{if(destroyed||token!=epoch)return;torchPending=false;torch.pending(false);try{f.get();torch.state(next,true);}catch(Exception e){notifyUser(s("generic_error"));}},ContextCompat.getMainExecutor(this));}
    private void setZoom(float ratio){if(camera==null)return;ZoomState state=camera.getCameraInfo().getZoomState().getValue();if(state==null)return;
        float target=Math.max(state.getMinZoomRatio(),Math.min(state.getMaxZoomRatio(),ratio));zoomRatio=target;int token=epoch,request=++zoomRequest;
        ListenableFuture<Void> f=camera.getCameraControl().setZoomRatio(target);f.addListener(()->{if(destroyed||token!=epoch||request!=zoomRequest)return;try{f.get();}catch(Exception e){if(camera!=null){ZoomState actual=camera.getCameraInfo().getZoomState().getValue();if(actual!=null){zoomRatio=actual.getZoomRatio();pinch.restore(zoomRatio);}}}},ContextCompat.getMainExecutor(this));
    }

    void showResults(List<GenericCode> results){if(results.isEmpty()){notifyUser(s("generic_empty"));return;}for(GenericCode c:results)if(history.putIfAbsent(c.key(),c)==null)listComplete=false;count.setText(Integer.toString(history.size()));paused=true;signalScan();if(results.size()==1){showCode(results.get(0));return;}LinearLayout rows=column();for(GenericCode c:results)rows.addView(action(c.format+"\n"+c.value,()->showCode(c)));showPanel(s("generic_results"),rows);}
    void showCode(GenericCode code){
        if(resultDialog!=null){resultDialog.setOnDismissListener(null);resultDialog.dismiss();}paused=true;
        GenericResultSheet result=CodeResultSheets.create(this,code,key->s(key),this::notifyUser);resultDialog=result;
        result.setOnDismissListener(dialog->{if(resultDialog==result)resultDialog=null;paused=false;hint.setText(s(stockControl()&&!scanning?"wf_resume":"generic_hint"));});result.show();
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private View action(String label,Runnable run){TextView t=text(label,16);t.setPadding(dp(12),dp(12),dp(12),dp(12));t.setMinHeight(dp(48));t.setBackground(ScannerControls.toolbar(this));t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->run.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);t.setLayoutParams(p);return t;}
    private void showPanel(String title,LinearLayout contents){showPanel(title,contents,"");}
    private void showPanel(String title,LinearLayout contents,String format){showPanel(title,contents,format,null);}
    private void showPanel(String title,LinearLayout contents,String format,View anchor){if(resultDialog!=null){resultDialog.setOnDismissListener(null);resultDialog.dismiss();}paused=true;GenericResultSheet d=new GenericResultSheet(this,title,format,s("close"),contents);d.anchor=anchor;resultDialog=d;d.setOnDismissListener(v->{if(resultDialog==d)resultDialog=null;paused=false;hint.setText(s(stockControl()&&!scanning?"wf_resume":"generic_hint"));});d.show();}
    private void readPhoto(Uri uri){paused=true;importing=true;hint.setText(s("busy"));final int token=epoch;worker.execute(()->{Bitmap bitmap=null;try{BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,bounds);}if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException("Image");BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>3072)options.inSampleSize*=2;try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,options);}if(bitmap==null)throw new IOException("Image");try(InputStream in=getContentResolver().openInputStream(uri)){ExifInterface exif=new ExifInterface(in);Matrix transform=new Matrix();if(exif.isFlipped())transform.postScale(-1,1);transform.postRotate(exif.getRotationDegrees());if(!transform.isIdentity()){Bitmap corrected=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),transform,true);if(corrected!=bitmap){bitmap.recycle();bitmap=corrected;}}}List<GenericCode> found=GenericCodeReader.read(bitmap);runOnUiThread(()->{if(destroyed||token!=epoch)return;importing=false;paused=false;hint.setText(s("generic_hint"));showResults(found);});}catch(Exception e){runOnUiThread(()->{if(destroyed||token!=epoch)return;importing=false;paused=false;hint.setText(s("generic_error"));});}finally{if(bitmap!=null)bitmap.recycle();}});}
    private void signalScan(){ScanFeedback.signal(host);}
    private void notifyUser(String value){if(toast!=null)toast.cancel();toast=Toast.makeText(this,value,Toast.LENGTH_SHORT);toast.show();}
    private void stopUseCases(){if(provider!=null){if(live!=null)provider.unbind(live);if(analysis!=null)provider.unbind(analysis);}camera=null;torchPending=false;if(torch!=null)torch.pending(false);}
    @Override protected void onSaveInstanceState(Bundle out){if(stockControl())saveLedger(out);ArrayList<String> values=new ArrayList<>(),formats=new ArrayList<>();for(GenericCode c:history.values()){values.add(c.value);formats.add(c.format);}out.putStringArrayList("values",values);out.putStringArrayList("formats",formats);out.putString("stock-csv",pendingStockCsv);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){destroyed=true;epoch++;if(resultDialog!=null)resultDialog.dismiss();if(settings!=null)settings.dispose();if(pinch!=null)pinch.dispose();stopUseCases();worker.shutdown();if(toast!=null)toast.cancel();super.onDestroy();}
    /** Keep camera overlays inside system bars in either orientation. */
    private static final class InsetsPadding {static void apply(View v,WindowInsetsCompat insets){androidx.core.graphics.Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(safe.left,safe.top,safe.right,safe.bottom);}}
}
