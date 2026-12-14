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

    private boolean picklistCapture(){return getIntent().hasExtra(PicklistCapture.DIRECTORY);}
    private boolean overview(){return getIntent().getBooleanExtra(PicklistCapture.OVERVIEW,false);}
    private Bitmap reviewFrame;
    private List<ScanTracker.Detection> reviewProducts;
    private boolean writingCapture;
    private TextView step;
    private MarkerHelpPopup markerHelp;
    private boolean markerAcknowledged;

    private StockLedger ledger=new StockLedger(true);
    private final DetailReader detail=new DetailReader();
    private final ProductCatalog lotPalette=new ProductCatalog();
    private BoxFusion fusion=new BoxFusion();
    private StockButtons sheetButton,finishButton,liveButton;
    private boolean foreground;

    @Override protected void onResume(){super.onResume();foreground=true;if(host!=null)fullscreen();}
    @Override protected void onPause(){foreground=false;scanRun++;if(pending!=null)abortShot(s("generic_error"));super.onPause();}

    private void saveLedger(Bundle out){
        ArrayList<String> items=new ArrayList<>();
        for(StockLedger.Row r:ledger.rows.values()){
            Collections.addAll(items,r.article,r.gtin,r.lot,r.expiry,String.valueOf(r.quantity));
        }
        out.putStringArrayList("stock-rows",items);
        out.putStringArrayList("stock-serials",new ArrayList<>(ledger.serials));
        out.putStringArrayList("stock-visible",ledger.keys());
        out.putIntArray("stock-copies",ledger.copies());
        out.putBoolean("mode-off",modeOff);out.putBoolean("one-shot",single);out.putBoolean("stock-live",scanning);
    }
    private void restoreLedger(Bundle state){
        single=state==null||state.getBoolean("one-shot",true);
        modeOff=state!=null&&state.getBoolean("mode-off",false);
        scanning=!modeOff&&!single&&state.getBoolean("stock-live",true);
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

    private ImageCapture photoCapture;
    private LinearLayout shotActions,stockControls;
    private StockLedger staged;
    private int paletteSize;
    private TextView addShot;
    private TextView choice(String title,int bg,String tag){
        TextView view=text(title,15);
        view.setGravity(Gravity.CENTER);
        view.setMaxLines(2);
        view.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        view.setBackgroundColor(bg);
        view.setTag(tag);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(54),1);
        lp.setMargins(dp(4),0,dp(4),0);
        shotActions.addView(view,lp);
        return view;
    }
    private void installReview(LinearLayout dock){
        stockControls=dock;
        shotActions=new LinearLayout(this);
        shotActions.setGravity(Gravity.CENTER);
        shotActions.setVisibility(View.GONE);
        TextView retry=choice(s("again"),0xff124460,"shot-retry");
        retry.setOnClickListener(v->finishReview(false));
        addShot=choice(s("shot_add"),0xff00684f,"shot-add");
        addShot.setOnClickListener(v->finishReview(true));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(68),Gravity.BOTTOM);
        lp.setMargins(dp(10),0,dp(10),dp(14));
        host.addView(shotActions,lp);
    }
    private void reviewShot(List<GenericCode> seen,int width,int height){
        // Live is a preview in an order. Only products visible in this evidence
        // image may enter the carton, never a sum of previous video frames.
        staged=picklistCapture()?new StockLedger(true).previewBatch(seen):ledger.previewBatch(seen);
        if(step!=null)step.setVisibility(View.GONE);
        stockControls.setVisibility(View.INVISIBLE);
        shotActions.setVisibility(View.VISIBLE);
        paintModes();
        hint.setOnClickListener(null);
        hint.setVisibility(View.VISIBLE);
        int skipped=seen.size()-staged.total;
        String line=s("shot_batch",staged.total,ledger.total);
        if(picklistCapture()){
            int expected=getIntent().getIntExtra(PicklistCapture.TARGET,0);
            line=expected>0?s("box_progress",staged.total,expected):s("detected",staged.total);
            if(!single)line+="  ·  Live "+ledger.total;
            if(overview())line=s("overview");
        }
        if(skipped>0)line+="\n"+s("shot_duplicate")+" × "+skipped;
        else if(overview())line+=" · A / B / C / D";
        else if(staged.total==0)line+="\n"+s("shot_none");
        else line+="\n"+s("shot_verify");
        android.text.SpannableStringBuilder detailLine=new android.text.SpannableStringBuilder(line);
        Map<String,Integer> lots=new LinkedHashMap<>();
        for(StockLedger.Row r:staged.rows.values())lots.merge(r.lot,r.quantity,Integer::sum);
        if(!lots.isEmpty()&&lots.size()<=3&&marks.getHeight()>dp(510)){
            detailLine.append("\n");
            int rowStart=detailLine.length();
            for(String lot:lots.keySet()){
                if(detailLine.length()>rowStart)detailLine.append("   ");
                int start=detailLine.length();
                detailLine.append("●\u00a0");
                detailLine.setSpan(new android.text.style.ForegroundColorSpan(lotPalette.colour(lot)),start,start+1,0);
                detailLine.append(lot.isEmpty()?"—":lot).append("\u00a0×\u00a0").append(String.valueOf(lots.get(lot)));
            }
            if(lots.size()==3)detailLine.setSpan(new android.text.style.RelativeSizeSpan(.86f),rowStart,detailLine.length(),0);
        }
        hint.setText(detailLine);
        boolean enabled=overview()||(staged.total>0&&(!picklistCapture()||skipped==0));
        addShot.setEnabled(enabled);
        addShot.setAlpha(enabled?1f:.45f);
        addShot.setText(picklistCapture()?s("wizard_next"):s("shot_add")+"  +"+staged.total);
    }
    private void savePicklistPhoto(){
        if(reviewFrame==null||reviewProducts==null||!addShot.isEnabled())return;
        writingCapture=true;
        addShot.setEnabled(false);
        addShot.setText(s("busy"));
        final Bitmap image=reviewFrame;
        final List<ScanTracker.Detection> codes=reviewProducts;
        worker.execute(()->{
            try{
                Intent result=PicklistCapture.save(this,getIntent(),image,codes);
                runOnUiThread(()->{
                    if(destroyed||isFinishing())return;
                    setResult(RESULT_OK,result.putExtra("markerAcknowledged",markerAcknowledged));
                    signalScan();
                    finish();
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(destroyed||isFinishing())return;
                    writingCapture=false;
                    addShot.setEnabled(true);
                    addShot.setText(s("wizard_next"));
                    notifyUser(s("generic_error"));
                });
            }
        });
    }
    private void finishReview(boolean accept){
        if(staged==null||writingCapture)return;
        if(accept&&picklistCapture()){savePicklistPhoto();return;}
        reviewFrame=null;
        reviewProducts=null;
        if(step!=null)step.setVisibility(View.VISIBLE);
        StockLedger batch=staged;
        staged=null;
        if(accept){
            ledger.appendBatch(batch);
            signalScan();
        }else lotPalette.colours.entrySet().removeIf(e->e.getValue()>=paletteSize);
        marks.update(Collections.emptyList());
        still.clear();torch.setVisibility(View.VISIBLE);preview.setAlpha(1f);
        shotActions.setVisibility(View.GONE);stockControls.setVisibility(View.VISIBLE);
        updateStock();refreshShot();
        if(picklistCapture()&&!single)setLive(true);
    }
    private void takePhoto(OneShot job){
        photoCapture.takePicture(worker,new ImageCapture.OnImageCapturedCallback(){
            @Override public void onCaptureSuccess(ImageProxy image){
                if(destroyed||pending!=job){image.close();return;}
                captureShot(job,image,true);
            }
            @Override public void onError(ImageCaptureException e){
                runOnUiThread(()->{
                    if(!destroyed&&pending==job){
                        abortShot(s("generic_error"));
                        useVideoFallback=true;
                        bind();
                    }
                });
            }
        });
    }
    private boolean useVideoFallback;
    private void bindScanner(int rotation,int token){
        focusTapTime=-10000;
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        live.setSurfaceProvider(preview.getSurfaceProvider());
        if(single&&!useVideoFallback){
            try{
                photoCapture=new ImageCapture.Builder().setResolutionSelector(boxResolution())
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setJpegQuality(98).setTargetRotation(rotation).build();
                UseCaseGroup.Builder captureGroup=new UseCaseGroup.Builder().addUseCase(live).addUseCase(photoCapture);
                if(preview.getViewPort()!=null)captureGroup.setViewPort(preview.getViewPort());
                camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,captureGroup.build());
                return;
            }catch(IllegalArgumentException ex){
                provider.unbind(live);
                if(photoCapture!=null)provider.unbind(photoCapture);
                photoCapture=null;
                useVideoFallback=true;
            }
        }
        analysis=new ImageAnalysis.Builder().setResolutionSelector(single?boxResolution():resolution())
            .setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
        analysis.setAnalyzer(worker,img->analyze(img,token));
        UseCaseGroup.Builder group=new UseCaseGroup.Builder().addUseCase(live).addUseCase(analysis);
        if(preview.getViewPort()!=null)group.setViewPort(preview.getViewPort());
        camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,group.build());
    }
    private boolean single,modeOff;
    private volatile OneShot pending;
    private ShotReview still;
    private TextView reviewZoom;
    private TextView oneMode;
    private void fullscreen(){
        if(!stockControl())return;
        WindowInsetsControllerCompat controller=WindowCompat.getInsetsController(getWindow(),host);
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());
    }
    private void addModes(LinearLayout bar){
        oneMode=text("One-Shot",13);
        mode=text("Live",13);
        oneMode.setTag("mode-one-shot");
        mode.setTag("mode-live");
        for(TextView v:new TextView[]{oneMode,mode}){
            v.setGravity(Gravity.CENTER);
            v.setSingleLine(true);
            v.setOnClickListener(t->selectMode(t==oneMode));
            bar.addView(v,new LinearLayout.LayoutParams(dp(v==oneMode?79:51),dp(42)));
        }
        paintModes();
    }
    private void paintModes(){
        for(TextView v:new TextView[]{oneMode,mode}){
            boolean active=!modeOff&&(v==oneMode)==single;
            v.setSelected(active);
            v.setEnabled(staged==null&&pending==null);
            v.setTextColor(active?0xff03243a:0xffe6f8ff);
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(dp(20));bg.setColor(active?0xff63ecff:0x00000000);
            v.setBackground(bg);
        }
    }
    private float[] focusRegion(){
        int width=preview.getWidth(),height=preview.getHeight();
        if(width<1||height<1)return new float[]{.5f,.5f};
        int w=Math.max(1,width*640/Math.max(width,height)),h=Math.max(1,height*640/Math.max(width,height));
        Bitmap original=preview.getBitmap();
        if(original==null)return new float[]{.5f,.5f};
        Bitmap sample=Bitmap.createScaledBitmap(original,w,h,true);
        if(sample!=original)original.recycle();
        try{
            int[] rgb=new int[w*h];
            sample.getPixels(rgb,0,w,0,0,w,h);
            return LabelFocus.pick(rgb,w,h);
        }finally{sample.recycle();}
    }
    private TextView mode;
    private void refreshShot(){
        paintModes();
        liveButton.setEnabled(!modeOff);
        liveButton.setAlpha(modeOff?.35f:1f);
        if(picklistCapture())updateStock();
        if(modeOff){
            hint.setText(s("shot_choose"));
            hint.setOnClickListener(null);
            hint.setVisibility(View.VISIBLE);
            return;
        }
        if(!single)return;
        hint.setVisibility(View.GONE);
        hint.setOnClickListener(null);
        liveButton.setContentDescription(s("capture_photo"));
        hint.setText("");
    }
    private void clearBox(){
        ledger=new StockLedger(true);
        fusion=new BoxFusion();
        lotPalette.colours.clear();
        marks.update(Collections.emptyList());
        preview.setAlpha(1f);still.clear();torch.setVisibility(View.VISIBLE);
        updateStock();
    }
    private void selectMode(boolean wantSingle){
        if(paused||pending!=null||staged!=null)return;
        if(wantSingle!=single){switchMode();return;}
        modeOff=!modeOff;
        setLive(!single&&!modeOff);
        refreshShot();
    }
    private void switchMode(){
        if(paused||pending!=null||staged!=null)return;
        Runnable change=()->{
            clearBox();modeOff=false;single=!single;
            setLive(!single);refreshShot();bind();
        };
        if(ledger.total==0)change.run();
        else new android.app.AlertDialog.Builder(this).setMessage(s("confirm_reset")+"\n"+(single?"One-Shot → Live":"Live → One-Shot"))
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(s("apply"),(d,i)->change.run()).show();
    }
    // Meter before collecting the burst, with a fallback for fixed-focus devices.
    private MeteringPoint shotPoint(){
        boolean tapped=SystemClock.elapsedRealtime()-focusTapTime<5000;
        focusTapTime=-10000;
        float[] target=tapped?null:focusRegion();
        return preview.getMeteringPointFactory().createPoint(tapped?focusTapX:preview.getWidth()*target[0],
            tapped?focusTapY:preview.getHeight()*target[1],tapped?.15f:.20f);
    }
    private void prepareShot(OneShot job){
        shotReady=false;
        pending=job;paintModes();
        hint.setOnClickListener(null);
        showStatus(s("shot_hold"));
        Runnable ready=()->{
            if(!destroyed&&pending==job&&!shotReady){
                shotReady=true;
                if(photoCapture!=null)takePhoto(job);
            }
        };
        // A completed CameraX future can also mean AF failed or was cancelled.
        // Give AF one more chance on the same label, with a bounded wait.
        hint.postDelayed(ready,1800);
        try{
            MeteringPoint point=shotPoint();
            meterShot(job,point,ready,true);
        }catch(IllegalStateException|IllegalArgumentException ex){hint.postDelayed(ready,250);}
    }
    private void meterShot(OneShot job,MeteringPoint point,Runnable ready,boolean retry){
        if(destroyed||pending!=job||shotReady)return;
        try{
            FocusMeteringAction af=new FocusMeteringAction.Builder(point,FocusMeteringAction.FLAG_AF).build();
            FocusMeteringAction action=new FocusMeteringAction.Builder(point,
                FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE)
                .setAutoCancelDuration(3,TimeUnit.SECONDS).build();
            if(camera.getCameraInfo().isFocusMeteringSupported(action)){
                boolean canFocus=camera.getCameraInfo().isFocusMeteringSupported(af);
                ListenableFuture<FocusMeteringResult> focus=camera.getCameraControl().startFocusAndMetering(action);
                focus.addListener(()->{
                    if(destroyed||pending!=job||shotReady)return;
                    boolean sharp=false;
                    try{sharp=focus.get().isFocusSuccessful();}
                    catch(InterruptedException ex){Thread.currentThread().interrupt();}
                    catch(ExecutionException|CancellationException ignored){}
                    if(canFocus&&!sharp&&retry){
                        hint.postDelayed(()->meterShot(job,point,ready,false),100);
                    }else hint.postDelayed(ready,sharp?120:300);
                },ContextCompat.getMainExecutor(this));
            }else hint.postDelayed(ready,250);
        }catch(IllegalStateException|IllegalArgumentException e){hint.postDelayed(ready,250);}
    }
    private volatile boolean shotReady;
    private long focusTapTime=-10000;
    private float focusTapX,focusTapY;

    private ResolutionSelector boxResolution(){
        // Prefer useful optical detail over preview FPS, with a memory limit for the burst.
        return new ResolutionSelector.Builder()
            .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .setResolutionFilter((sizes,rotation)->{
                List<android.util.Size> selected=new ArrayList<>(sizes);
                selected.sort(Comparator.comparingLong(s->{
                    long pixels=(long)s.getWidth()*s.getHeight();
                    return pixels<=(useVideoFallback?8500000L:13000000L)?-pixels:pixels;
                }));
                return selected;
            }).build();
    }
    private void shoot(){
        if(modeOff||pending!=null||paused||camera==null||markerHelp!=null||zooming)return;
        if(staged!=null)return;
        scanRun++;
        liveButton.setSelected(true);
        OneShot job=new OneShot();
        prepareShot(job);
        hint.postDelayed(()->{if(!destroyed&&pending==job)abortShot(s("generic_error"));},20000);
    }
    private void showStatus(String msg){
        hint.setVisibility(View.VISIBLE);
        hint.setText(msg);
    }
    private void abortShot(String msg){
        pending=null;paintModes();
        liveButton.setSelected(false);
        showStatus(msg);
    }
    private void captureShot(OneShot job,ImageProxy image,boolean photo){
        try{
            try{if(photo)job.still(image);else if(!job.add(image))return;}finally{image.close();}
            if(pending!=job)return;
            Bitmap frame=job.frame();
            runOnUiThread(()->{
                if(pending==job&&!destroyed)hint.setText(s("shot_reading"));
            });
            List<ScanTracker.Detection> found=OneShot.scan(frame);
            runOnUiThread(()->{
                if(destroyed||pending!=job||!foreground)return;
                pending=null;
                liveButton.setSelected(false);
                if(picklistCapture()){
                    reviewFrame=frame;
                    reviewProducts=PicklistCapture.normalise(found,frame);
                }

                float w=frame.getWidth(),h=frame.getHeight();
                preview.setAlpha(0f);
                torch.setVisibility(View.GONE);
                List<ScanTracker.Item> items=new ArrayList<>();
                List<GenericCode> seen=new ArrayList<>();
                long now=SystemClock.elapsedRealtime();
                for(ScanTracker.Detection d:found){
                    seen.add(new GenericCode(d.value,d.kind));
                    ScanTracker.Item item=new ScanTracker.Item(items.size()+1,new ScanTracker.Detection(d.value,d.kind,
                        d.left/w,d.top/h,d.right/w,d.bottom/h),now);
                    item.confirmed=true;items.add(item);
                }
                paletteSize=lotPalette.colours.size();
                marks.update(Collections.emptyList());
                still.show(frame,items);
                reviewShot(seen,frame.getWidth(),frame.getHeight());

            });
        }catch(Exception e){
            android.util.Log.e("BMDShot","Scan failed",e);
            runOnUiThread(()->{if(!destroyed&&pending==job)abortShot(s("generic_error"));});
        }
    }
    private void stockDock(LinearLayout dock){
        dock.setBackground(null);
        dock.setGravity(Gravity.CENTER);
        sheetButton=new StockButtons(this,StockButtons.Type.COUNT);
        sheetButton.setTag("generic-history");
        sheetButton.setOnClickListener(v->{if(!paused&&pending==null)stockList(false);});
        dock.addView(sheetButton,new LinearLayout.LayoutParams(dp(54),dp(54)));
        FrameLayout center=new FrameLayout(this);
        liveButton=new StockButtons(this,StockButtons.Type.SHUTTER);
        liveButton.setTag("stock-shutter");
        liveButton.setOnClickListener(v->{if(modeOff||pending!=null||staged!=null)return;if(single)shoot();else if(!paused)setLive(!scanning);});
        center.addView(liveButton,new FrameLayout.LayoutParams(dp(88),dp(88),Gravity.CENTER));
        dock.addView(center,new LinearLayout.LayoutParams(0,dp(88),1));
        finishButton=new StockButtons(this,StockButtons.Type.FINISH);
        finishButton.setTag("generic-save");
        finishButton.setContentDescription(s(picklistCapture()?"capture_photo":"stock_finish"));
        finishButton.setOnClickListener(v->{
            if(paused||pending!=null||staged!=null)return;
            if(picklistCapture()){
                if(modeOff||single||camera==null||markerHelp!=null||zooming)return;
                setLive(false);
                shoot();
            }else stockList(true);
        });
        dock.addView(finishButton,new LinearLayout.LayoutParams(dp(54),dp(54)));
        updateStock();
    }
    private void setLive(boolean active){
        scanRun++;
        scanning=active&&!modeOff;
        if(!active)marks.update(Collections.emptyList());
        liveButton.setSelected(active);
        liveButton.setContentDescription(s(active?"stock_pause":"wf_resume"));
        hint.setText(s(active?"generic_hint":"wf_resume"));
        hint.setOnClickListener(active?null:v->{if(!paused)setLive(true);});
        hint.setVisibility(active?View.GONE:View.VISIBLE);
    }
    private void updateStock(){
        int visibility=ledger.total==0?View.INVISIBLE:View.VISIBLE;
        sheetButton.setVisibility(visibility);
        finishButton.setVisibility(picklistCapture()&&!single&&!modeOff?View.VISIBLE:visibility);
        sheetButton.number(ledger.total);
        sheetButton.setContentDescription(s("wf_count")+" · "+ledger.total);
        if(hint!=null&&scanning&&ledger.total>0)hint.setVisibility(View.GONE);
    }
    private View restartControl(){
        LinearLayout group=column();
        LinearLayout confirm=column();
        View restart=action("↻  "+s("shot_restart"),()->{
            group.getChildAt(0).setVisibility(View.GONE);
            confirm.setVisibility(View.VISIBLE);
        });
        restart.setTag("stock-restart");
        group.addView(restart);
        confirm.addView(text(s("wf_count")+" · "+ledger.total+"\n"+s("confirm_reset"),16));
        View cancel=action(s("cancel"),()->{
            confirm.setVisibility(View.GONE);
            restart.setVisibility(View.VISIBLE);
        });
        cancel.setTag("stock-restart-cancel");
        confirm.addView(cancel);
        View reset=action("↻  "+s("shot_restart"),()->{
            if(resultDialog==null||!resultDialog.isShowing())return;
            setLive(false);
            clearBox();
            resultDialog.dismiss();
            if(single||modeOff)refreshShot();
        });
        reset.setTag("stock-restart-confirm");
        confirm.addView(reset);
        confirm.setVisibility(View.GONE);
        group.addView(confirm);
        return group;
    }
    private void stockList(boolean finish){
        if(finish&&!single)setLive(false);
        LinearLayout rows=column();
        if(!finish)rows.addView(restartControl());
        for(StockLedger.Row r:ledger.rows.values()){
            LinearLayout line=new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(13),dp(10),dp(13),dp(10));
            line.setBackground(ScannerControls.toolbar(this));
            LinearLayout labels=column();
            labels.addView(text(r.label(),17));
            if(!r.article.isEmpty()&&!r.gtin.isEmpty())labels.addView(text("GTIN "+r.gtin,13));
            TextView lotLabel=text(r.lot.isEmpty()?"LOT —":"LOT "+r.lot,14);
            android.text.SpannableString marker=new android.text.SpannableString("●  "+lotLabel.getText());
            marker.setSpan(new android.text.style.ForegroundColorSpan(lotPalette.colour(r.lot)),0,1,0);
            lotLabel.setText(marker);
            labels.addView(lotLabel);
            if(!r.expiry.isEmpty())labels.addView(text("EXP 20"+r.expiry.substring(0,2)+"-"+r.expiry.substring(2,4)+"-"+r.expiry.substring(4),13));
            line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            TextView qty=text("× "+r.quantity,20);
            qty.setTextColor(0xff79efd2);
            line.addView(qty);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.bottomMargin=dp(8);
            rows.addView(line,lp);
        }
        if(finish&&!picklistCapture()){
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
        if(before!=ledger.total){
            for(StockLedger.Row row:ledger.rows.values())lotPalette.colour(row.lot);
            updateStock();
        }
        if(before!=ledger.total||(other!=null&&!picklistCapture()))signalScan();
        if(other!=null&&!picklistCapture()){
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
    private final ActivityResultLauncher<String> permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{if(ok)bind();else showStatus(s("permission"));});
    private final ActivityResultLauncher<String[]> gallery=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri==null){paused=false;return;}readPhoto(uri);});

    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);language=getIntent().getStringExtra("language");if(language==null)language="nl";Configuration cfg=new Configuration(getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(language));words=createConfigurationContext(cfg);LocaleUi.apply(this,language);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);ThemeSkin.window(this);if(state!=null){pendingStockCsv=state.getString("stock-csv");ArrayList<String> values=state.getStringArrayList("values"),formats=state.getStringArrayList("formats");if(values!=null&&formats!=null&&values.size()==formats.size())for(int i=0;i<values.size();i++){GenericCode c=new GenericCode(values.get(i),formats.get(i));history.put(c.key(),c);}}
        if(stockControl())restoreLedger(state);
        if(picklistCapture()){
            ArrayList<String> lots=getIntent().getStringArrayListExtra("picklistLots");
            if(lots!=null)for(String lot:lots)lotPalette.colour(lot);
        }
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){public void handleOnBackPressed(){if(settings!=null){settings.close();return;}if(resultDialog!=null){resultDialog.dismiss();return;}if(!writingCapture)finish();}});layout();
    }
    @android.annotation.SuppressLint("DiscouragedApi") private String s(String key,Object...args){int id=getResources().getIdentifier("ui_"+key,"string",getPackageName());return id==0?key:args.length==0?words.getString(id):words.getString(id,args);}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(Color.WHITE);t.setTypeface(ReferenceArt.face(this,false,650));t.setIncludeFontPadding(false);return t;}
    private void layout(){host=new FrameLayout(this);host.setTag("generic-camera");host.setBackgroundColor(ThemeSkin.active.background);ViewCompat.setOnApplyWindowInsetsListener(host,(view,insets)->{InsetsPadding.apply(view,insets);return insets;});setContentView(host);
        preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);preview.setContentDescription(s(stockControl()?"stock_control":"generic_scan"));host.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        if(stockControl()){
            reviewZoom=text("+  "+s("shot_zoom"),14);
            reviewZoom.setGravity(Gravity.CENTER);
            reviewZoom.setSingleLine(true);
            reviewZoom.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            reviewZoom.setTag("shot-zoom");
            reviewZoom.setVisibility(View.GONE);
            reviewZoom.setTextColor(0xff95f1ff);
            still=new ShotReview(this,lotPalette,reviewZoom,words);
            FrameLayout.LayoutParams reviewArea=new FrameLayout.LayoutParams(-1,-1);
            reviewArea.topMargin=dp(62);
            reviewArea.bottomMargin=dp(200);
            host.addView(still,reviewArea);
        }
        marks=new ScanOverlay(this);
        if(stockControl()){
            marks.stockMode();
            marks.catalog(lotPalette);
            for(StockLedger.Row row:ledger.rows.values())lotPalette.colour(row.lot);
        }
        host.addView(marks,new FrameLayout.LayoutParams(-1,-1));
        if(picklistCapture()){
            step=text(getIntent().getStringExtra(PicklistCapture.CAPTION),14);
            step.setTag("picklist-scan-step");
            step.setGravity(Gravity.CENTER);
            step.setMaxLines(2);
            step.setPadding(dp(12),dp(6),dp(12),dp(6));
            step.setBackground(ScannerControls.toolbar(this));
            FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            params.setMargins(dp(10),dp(64),dp(10),0);
            host.addView(step,params);
            if(overview()){
                step.setOnClickListener(v->{
                    if(markerHelp==null&&pending==null&&staged==null)
                        markerHelp=new MarkerHelpPopup(this,this::s,()->{markerHelp=null;markerAcknowledged=true;});
                });
                step.post(()->{if(!destroyed&&!isFinishing())step.performClick();});
            }
        }
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(5),dp(2),dp(5),dp(2));bar.setBackground(ScannerControls.toolbar(this));bar.setTag("generic-toolbar");View back=new BackButton(this,s("back"),true);back.setOnClickListener(v->{if(!writingCapture)finish();});bar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
        torch=new ScannerControls.Torch(this,s("on"),s("off"),s("flash"));torch.available(false);torch.setOnClickListener(v->toggleTorch());bar.addView(torch,new LinearLayout.LayoutParams(0,dp(44),1));if(stockControl()){addModes(bar);fullscreen();}else{settingsAnchor=new FrameLayout(this);ScannerControls.Gear gear=new ScannerControls.Gear(this);((FrameLayout)settingsAnchor).addView(gear,new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.CENTER));settingsAnchor.setTag("generic-settings");settingsAnchor.setContentDescription(s("settings"));settingsAnchor.setClickable(true);settingsAnchor.setFocusable(true);settingsAnchor.setOnClickListener(v->{if(settings!=null||paused||staged!=null||pending!=null)return;paused=true;gear.animate().rotationBy(90).setDuration(UiArt.TURN_MS).start();settings=new ScannerSettingsPopup(host,settingsAnchor,this::s,()->{settings=null;paused=false;bind();});});bar.addView(settingsAnchor,new LinearLayout.LayoutParams(dp(44),dp(44)));}FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,dp(50),Gravity.TOP|Gravity.CENTER_HORIZONTAL);bp.setMargins(dp(6),dp(6),dp(6),0);host.addView(bar,bp);
        if(stockControl())bar.addView(reviewZoom,2,new LinearLayout.LayoutParams(0,dp(44),1));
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
        FrameLayout.LayoutParams dp=new FrameLayout.LayoutParams(-1,dp(stockControl()?92:60),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);dp.setMargins(dp(6),0,dp(6),dp(12));host.addView(dock,dp);if(stockControl())installReview(dock);

        hint=text(s("generic_hint"),14);hint.setGravity(Gravity.CENTER);hint.setPadding(dp(12),dp(8),dp(12),dp(8));hint.setBackground(ScannerControls.toolbar(this));FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);hp.setMargins(dp(18),0,dp(18),dp(86));host.addView(hint,hp);if(stockControl()){hp.bottomMargin=dp(114);setLive(scanning);refreshShot();}
        TextView hud=text("",20);hud.setTag("pinch-zoom-ratio");hud.setGravity(Gravity.CENTER);hud.setBackground(ScannerControls.toolbar(this));FrameLayout.LayoutParams zp=new FrameLayout.LayoutParams(dp(104),dp(44),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);zp.bottomMargin=dp(132);host.addView(hud,zp);pinch=new PinchCameraZoom(this,preview,hud,new PinchCameraZoom.Listener(){public boolean ready(){return camera!=null&&!paused;}public void begin(){zooming=true;}public void change(float ratio){setZoom(ratio);}public void end(){zooming=false;}});
        if(stockControl())hint.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(staged==null)return;
            FrameLayout.LayoutParams area=(FrameLayout.LayoutParams)still.getLayoutParams();
            int bottom=host.getHeight()-host.getPaddingBottom()-t+dp(6);
            if(area.bottomMargin!=bottom){
                area.bottomMargin=bottom;
                still.post(still::requestLayout);
            }
        });
        preview.setTag("generic-preview");preview.setOnTouchListener((v,event)->{if(staged!=null||pending!=null)return true;if(event.getPointerCount()==1){touchX=event.getX();touchY=event.getY();}return pinch.touch(event);});preview.setOnClickListener(v->{
            if(pending!=null||staged!=null)return;
            if(single){
                focusTapTime=SystemClock.elapsedRealtime();focusTapX=touchX;focusTapY=touchY;
                notifyUser(s("shot_focus"));
            }
            focusPreview(touchX,touchY,true);
        });
        host.post(()->{int shortSide=Math.min(getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels);int width=Math.min(host.getWidth()-dp(12),shortSide-dp(12));for(View v:new View[]{bar,dock}){FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();lp.width=width;lp.leftMargin=lp.rightMargin=0;v.setLayoutParams(lp);}if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)bind();else permission.launch(Manifest.permission.CAMERA);});
    }
    private ResolutionSelector resolution(){int choice=CameraResolutionOptions.normalize(getSharedPreferences("MainActivity",0).getInt("cameraResolution",1));ResolutionSelector.Builder b=new ResolutionSelector.Builder();if(choice==CameraResolutionOptions.HIGHEST)b.setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY);else{CameraResolutionOptions.Target t=CameraResolutionOptions.TARGETS[choice];b.setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY);b.setResolutionStrategy(new ResolutionStrategy(new android.util.Size(t.longEdge(),t.shortEdge()),ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER));}return b.build();}
    private void bind(){
        if(destroyed||ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        final int token=++epoch;final boolean restoreTorch=torch!=null&&torch.lit();ListenableFuture<ProcessCameraProvider> f=ProcessCameraProvider.getInstance(this);
        f.addListener(()->{if(destroyed||token!=epoch)return;try{
            provider=f.get();stopUseCases();int rotation=preview.getDisplay()==null?Surface.ROTATION_0:preview.getDisplay().getRotation();
            live=new Preview.Builder().setResolutionSelector(single?new ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build():resolution()).setTargetRotation(rotation).build();
            bindScanner(rotation,token);lastFocus=0;lastFocusX=lastFocusY=-1;
            torch.available(camera.getCameraInfo().hasFlashUnit());
            camera.getCameraInfo().getTorchState().removeObservers(this);camera.getCameraInfo().getTorchState().observe(this,value->{if(token==epoch&&!destroyed)torch.state(value==TorchState.ON,false);});
            if(restoreTorch&&camera.getCameraInfo().hasFlashUnit())camera.getCameraControl().enableTorch(true);
            ZoomState zoom=camera.getCameraInfo().getZoomState().getValue();if(zoom!=null){zoomRatio=Math.max(zoom.getMinZoomRatio(),Math.min(zoom.getMaxZoomRatio(),zoomRatio));pinch.configure(zoom.getMinZoomRatio(),zoom.getMaxZoomRatio(),zoomRatio,Locale.forLanguageTag(language));camera.getCameraControl().setZoomRatio(zoomRatio);}
            preview.getPreviewStreamState().removeObservers(this);preview.getPreviewStreamState().observe(this,state->{if(token==epoch&&!destroyed&&state==PreviewView.StreamState.STREAMING){touchX=preview.getWidth()/2f;touchY=preview.getHeight()/2f;focusPreview(touchX,touchY,false);}});
        }catch(Exception e){showStatus(s("generic_error"));}},ContextCompat.getMainExecutor(this));
    }

    @androidx.annotation.OptIn(markerClass=androidx.camera.view.TransformExperimental.class)
    private void analyze(ImageProxy image,int token){
        OneShot job=pending;
        if(job!=null&&shotReady&&!paused&&!destroyed&&!zooming&&token==epoch){captureShot(job,image,false);return;}
        long now=SystemClock.elapsedRealtime();if(!scanning||destroyed||paused||zooming||token!=epoch||now-lastFrame<(stockControl()?100:250)){image.close();return;}lastFrame=now;
        int run=scanRun;
        try{
            androidx.camera.view.transform.ImageProxyTransformFactory factory=new androidx.camera.view.transform.ImageProxyTransformFactory();
            factory.setUsingRotationDegrees(true);
            factory.setUsingCropRect(true);
            androidx.camera.view.transform.OutputTransform source=factory.getOutputTransform(image);
            int sensitivity=stockControl()?0:getSharedPreferences("MainActivity",0).getInt("sensitivity",1);
            GenericCodeReader.Frame frame=stockControl()?detail.read(image,sensitivity):GenericCodeReader.readFrame(image,sensitivity);
            runOnUiThread(()->{if(!scanning||run!=scanRun||destroyed||paused||zooming||token!=epoch)return;
                if(frame.focus!=null&&analysis!=null){try{MeteringPoint point=new SurfaceOrientedMeteringPointFactory(1,1,analysis).createPoint(frame.focus[0],frame.focus[1],.18f);focus(point,frame.focus[0],frame.focus[1],false);}catch(IllegalStateException ignored){}}
                if(!foreground)return;
                if(stockControl()){
                    observeStock(fusion.collect(frame.locations,now),now);
                }else{
                    int before=history.size();
                    for(GenericCode code:frame.codes)history.putIfAbsent(code.key(),code);
                    if(history.size()!=before){listComplete=false;signalScan();}
                    count.setText(Integer.toString(history.size()));
                }

                androidx.camera.view.transform.OutputTransform target=preview.getOutputTransform();
                if(target==null)return;
                androidx.camera.view.transform.CoordinateTransform transform=new androidx.camera.view.transform.CoordinateTransform(source,target);
                List<ScanTracker.Item> mappedItems=new ArrayList<>();
                for(ScanTracker.Detection code:frame.locations){

                    RectF bounds=new RectF(code.left,code.top,code.right,code.bottom);
                    transform.mapRect(bounds);
                    float width=preview.getWidth(),height=preview.getHeight();
                    int id=stockControl()?fusion.id(code):mappedItems.size()+1;
                    if(id>0&&width>0&&height>0){ScanTracker.Item mapped=new ScanTracker.Item(id,new ScanTracker.Detection(code.value,code.kind,
                            bounds.left/width,bounds.top/height,bounds.right/width,bounds.bottom/height),now);mapped.confirmed=true;mappedItems.add(mapped);}
                }
                marks.update(mappedItems);
            });
        }catch(Exception e){runOnUiThread(()->{if(!destroyed&&token==epoch)showStatus(s("generic_error"));});}finally{image.close();}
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
        result.setOnDismissListener(dialog->{if(resultDialog==result)resultDialog=null;paused=false;if(single||modeOff)refreshShot();else hint.setText(s(stockControl()&&!scanning?"wf_resume":"generic_hint"));});result.show();
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private View action(String label,Runnable run){TextView t=text(label,16);t.setPadding(dp(12),dp(12),dp(12),dp(12));t.setMinHeight(dp(48));t.setBackground(ScannerControls.toolbar(this));t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->run.run());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);t.setLayoutParams(p);return t;}
    private void showPanel(String title,LinearLayout contents){showPanel(title,contents,"");}
    private void showPanel(String title,LinearLayout contents,String format){showPanel(title,contents,format,null);}
    private void showPanel(String title,LinearLayout contents,String format,View anchor){if(resultDialog!=null){resultDialog.setOnDismissListener(null);resultDialog.dismiss();}paused=true;GenericResultSheet d=new GenericResultSheet(this,title,format,s("close"),contents);d.anchor=anchor;resultDialog=d;d.setOnDismissListener(v->{if(resultDialog==d)resultDialog=null;paused=false;if(single||modeOff)refreshShot();else hint.setText(s(stockControl()&&!scanning?"wf_resume":"generic_hint"));});d.show();}
    private void readPhoto(Uri uri){paused=true;importing=true;hint.setText(s("busy"));final int token=epoch;worker.execute(()->{Bitmap bitmap=null;try{BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,bounds);}if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException("Image");BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>3072)options.inSampleSize*=2;try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,options);}if(bitmap==null)throw new IOException("Image");try(InputStream in=getContentResolver().openInputStream(uri)){ExifInterface exif=new ExifInterface(in);Matrix transform=new Matrix();if(exif.isFlipped())transform.postScale(-1,1);transform.postRotate(exif.getRotationDegrees());if(!transform.isIdentity()){Bitmap corrected=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),transform,true);if(corrected!=bitmap){bitmap.recycle();bitmap=corrected;}}}List<GenericCode> found=GenericCodeReader.read(bitmap);runOnUiThread(()->{if(destroyed||token!=epoch)return;importing=false;paused=false;hint.setText(s("generic_hint"));showResults(found);});}catch(Exception e){runOnUiThread(()->{if(destroyed||token!=epoch)return;importing=false;paused=false;hint.setText(s("generic_error"));});}finally{if(bitmap!=null)bitmap.recycle();}});}
    private void signalScan(){ScanFeedback.signal(host);}
    private void notifyUser(String value){if(toast!=null)toast.cancel();toast=Toast.makeText(this,value,Toast.LENGTH_SHORT);toast.show();}
    private void stopUseCases(){if(provider!=null){if(live!=null)provider.unbind(live);if(analysis!=null)provider.unbind(analysis);if(photoCapture!=null)provider.unbind(photoCapture);photoCapture=null;analysis=null;}camera=null;torchPending=false;if(torch!=null)torch.pending(false);}
    @Override protected void onSaveInstanceState(Bundle out){if(stockControl())saveLedger(out);ArrayList<String> values=new ArrayList<>(),formats=new ArrayList<>();for(GenericCode c:history.values()){values.add(c.value);formats.add(c.format);}out.putStringArrayList("values",values);out.putStringArrayList("formats",formats);out.putString("stock-csv",pendingStockCsv);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){destroyed=true;epoch++;if(markerHelp!=null)markerHelp.dispose();if(resultDialog!=null)resultDialog.dismiss();if(settings!=null)settings.dispose();if(pinch!=null)pinch.dispose();stopUseCases();detail.close();worker.shutdown();if(toast!=null)toast.cancel();super.onDestroy();}
    /** Keep camera overlays inside system bars in either orientation. */
    private static final class InsetsPadding {static void apply(View v,WindowInsetsCompat insets){androidx.core.graphics.Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(safe.left,safe.top,safe.right,safe.bottom);}}
}
