package com.bmd.scanner;

import android.Manifest;
import android.content.*;
import android.content.pm.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.*;
import androidx.core.view.*;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.*;

/** Picklist intake and the multi-carton end-control. Products are never approved by OCR alone. */
public class PicklistActivity extends AppCompatActivity {
    private Context words;private String language="nl";private ThemeSkin skin;
    PicklistJob job;PicklistData data=new PicklistData();
    private int replacementPage=-1;private JSONObject reviewedCustomer;private boolean customerReviewed;
    private final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
    private ProcessCameraProvider provider;private Preview previewUseCase;private ImageCapture camera;private PreviewView preview;
    private LinearLayout root,body;private TextView message;private String screen="capture";private boolean busy,destroyed,reviewAcknowledged;
    private Toast currentToast;private File exportFile;private final ProductCatalog lotColours=new ProductCatalog();
    private final ActivityResultLauncher<String> permission=registerForActivityResult(
        new ActivityResultContracts.RequestPermission(),ok->{
            if(destroyed||!screen.equals("capture"))return;
            if(ok)bindPageCamera();
            else message.setText(s("permission"));
        });
    private final ActivityResultLauncher<Intent> scan=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{try{job=PicklistJob.load(this,job.directory.getPath());dashboard();}catch(Exception e){fail(e);}});
    private final ActivityResultLauncher<String> save=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),uri->{if(uri!=null&&exportFile!=null)worker.execute(()->{try(InputStream in=new FileInputStream(exportFile);OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException();transfer(in,out);runOnUiThread(()->toast(s("saved")));}catch(Exception e){fail(e);}});});
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);skin=ThemeSkin.active;language=getIntent().getStringExtra("language");if(language==null)language="nl";Configuration cfg=new Configuration(getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(language));words=createConfigurationContext(cfg);LocaleUi.apply(this,language);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);ThemeSkin.window(this);if(state!=null&&state.getString("exportFile")!=null){File saved=new File(state.getString("exportFile"));try{if(saved.isFile()&&new File(getCacheDir(),"exports").getCanonicalFile().equals(saved.getCanonicalFile().getParentFile()))exportFile=saved;}catch(IOException ignored){}}
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){@Override public void handleOnBackPressed(){if(busy)return;if(screen.equals("review"))capturePage();else if(screen.equals("count"))reviewPage();else if(screen.equals("capture")&&!data.pages.isEmpty()){replacementPage=-1;saveDraft();reviewPage();}else finish();}});
        try{String path=state==null?getIntent().getStringExtra("picklistJob"):state.getString("job");boolean fresh=state==null&&getIntent().getBooleanExtra("newControl",false);if(path==null&&!fresh)path=getPreferences(0).getString("lastJob",null);if(path!=null){job=PicklistJob.load(this,path);restoreDraft();}else{job=PicklistJob.create(this);job.controlMode="picking".equals(getIntent().getStringExtra("controlMode"))?"picking":"final";job.captureMode=job.isPicking()?"stack":"box";job.save();}getPreferences(0).edit().putString("lastJob",job.directory.getPath()).apply();
            if(job.confirmed)dashboard();else if(state!=null&&state.getString("screen","").equals("count"))countPage();else if(!data.rows.isEmpty())reviewPage();else capturePage();
        }catch(Exception e){try{job=PicklistJob.create(this);job.controlMode="picking".equals(getIntent().getStringExtra("controlMode"))?"picking":"final";job.captureMode=job.isPicking()?"stack":"box";job.save();capturePage();}catch(Exception ignored){finish();}}
    }
    String s(String key,Object...args){int id=getResources().getIdentifier("ui_"+key,"string",getPackageName());return id==0?key:args.length==0?words.getString(id):words.getString(id,args);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private GradientDrawable surface(){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{skin.top,skin.bottom});d.setCornerRadius(dp(22));d.setStroke(dp(1),skin.accent);return d;}
    private TextView text(String value,int sp,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextColor(skin.text);v.setTextSize(sp);v.setTypeface(ReferenceArt.face(this,false,bold?850:550));v.setIncludeFontPadding(false);v.setPadding(dp(4),dp(6),dp(4),dp(6));return v;}
    private void gap(LinearLayout c,int n){c.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView action(String value,Runnable run,boolean primary){TextView v=text(value,17,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(50));v.setPadding(dp(10),dp(10),dp(10),dp(10));GradientDrawable bg=surface();if(primary)bg.setColor(skin.accent);v.setBackground(bg);v.setTextColor(primary?(skin==ThemeSkin.LIGHT?Color.WHITE:0xff001b29):skin.text);v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->{if(busy)return;if(android.animation.ValueAnimator.areAnimatorsEnabled()){v.setScaleX(.97f);v.setScaleY(.97f);v.animate().scaleX(1).scaleY(1).setDuration(180).start();}run.run();});return v;}
    private void base(String page,String heading,int step){screen=page;if(currentToast!=null)currentToast.cancel();stopCamera();root=column();root.setPadding(dp(10),dp(6),dp(10),dp(10));root.setBackground(new UiArt.Backdrop(this).getBackground());FrameLayout shell=new FrameLayout(this);shell.setBackgroundColor(skin.background);shell.addView(root,new FrameLayout.LayoutParams(-1,-1));ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);
        MenuHeader header=new MenuHeader(this,heading,s("back"),()->{if(!busy)getOnBackPressedDispatcher().onBackPressed();});
        if(page.equals("capture"))header.compact();header.title.setTag("picklist-heading");if(getIntent().hasExtra("orderDossierId"))try{header.setSubtitle(OrderDossier.load(this,getIntent().getStringExtra("orderDossierId")).data.getString("reference"));}catch(Exception error){fail(error);}root.addView(header,new LinearLayout.LayoutParams(-1,-2));

        if(!page.equals("capture")){
            TextView badge=text(s("pl_step",step,s(step==2?"pl_picklist":step==3?"wizard_count":"pl_products")),14,true);badge.setGravity(Gravity.CENTER);badge.setBackground(surface());root.addView(badge,new LinearLayout.LayoutParams(-1,dp(34)));gap(root,6);
        }
        LinearLayout progress=new LinearLayout(this);progress.setGravity(Gravity.CENTER_VERTICAL);String[] keys={"wizard_type","pl_picklist_short","wizard_count","pl_products"};for(int n=0;n<4;n++){
            final int position=n+1;LinearLayout cell=column();cell.setGravity(Gravity.CENTER);View dot=new View(this){final Paint p=new Paint(3);@Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=dp(7);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.5f));p.setColor(position<=step?skin.accent:skin.secondary);c.drawCircle(x,y,r,p);if(position<step){Path check=new Path();check.moveTo(x-r*.5f,y);check.lineTo(x-r*.05f,y+r*.35f);check.lineTo(x+r*.55f,y-r*.4f);c.drawPath(check,p);}else if(position==step){p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r*.45f,p);}}};cell.addView(dot,new LinearLayout.LayoutParams(dp(20),dp(20)));
            TextView label=text(s(keys[n]),11,n+1==step);label.setPadding(0,0,0,0);label.setTextColor(n+1<=step?skin.accent:skin.secondary);label.setGravity(Gravity.CENTER);label.setMaxLines(1);label.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);label.setTag("picklist-progress-"+n);cell.addView(label,new LinearLayout.LayoutParams(-1,dp(18)));progress.addView(cell,new LinearLayout.LayoutParams(0,dp(40),1));
        }root.addView(progress,new LinearLayout.LayoutParams(-1,dp(44)));
        if(page.equals("capture"))return;
        message=text("",13,false);message.setTextColor(skin.secondary);message.setGravity(Gravity.CENTER);root.addView(message,new LinearLayout.LayoutParams(-1,-2));body=column();body.setTag("picklist-"+page);ScrollView scroll=new ScrollView(this);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void footer(String label,Runnable run){gap(root,8);TextView next=action(label,run,true);next.setTag("picklist-next");root.addView(next,new LinearLayout.LayoutParams(-1,-2));}
    private void info(String value){TextView t=text(value,14,false);t.setGravity(Gravity.CENTER);body.addView(t);}
    private void capturePage(){
        base("capture",s("pl_capture"),2);
        FrameLayout finder=new FrameLayout(this);
        finder.setTag("picklist-capture");
        finder.setBackground(surface());
        finder.setClipToOutline(true);
        LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,0,1);
        area.topMargin=dp(8);
        root.addView(finder,area);
        preview=new PreviewView(this);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        preview.setTag("picklist-preview");
        finder.addView(preview,new FrameLayout.LayoutParams(-1,-1));

        // Keep the guide and controls out of the saved page.
        finder.addView(new PageGuide(),new FrameLayout.LayoutParams(-1,-1));
        message=text(captureHint(),14,true);
        message.setTag("picklist-hint");
        message.setGravity(Gravity.CENTER);
        message.setTextColor(Color.WHITE);
        message.setMaxLines(2);
        message.setPadding(dp(8),0,dp(8),0);
        message.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        finder.addView(message,new FrameLayout.LayoutParams(-1,dp(44),Gravity.TOP));

        final int ink=0xff002239;
        LinearLayout shutter=new LinearLayout(this);
        shutter.setTag("picklist-photo");
        shutter.setGravity(Gravity.CENTER);
        shutter.setPadding(dp(12),0,dp(12),0);
        shutter.setContentDescription(s("pl_photo"));
        shutter.setFocusable(true);
        shutter.setElevation(dp(5));
        int accent=skin==ThemeSkin.LIGHT?0xff33d4ec:skin.accent;
        GradientDrawable face=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.WHITE,accent});
        face.setCornerRadius(dp(30));
        face.setStroke(dp(1),0xe6ffffff);
        shutter.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x44002239),face,null));
        shutter.addView(new UiArt.Icon(this,"camera",ink,true),new LinearLayout.LayoutParams(dp(26),dp(26)));
        TextView label=text(s("pl_photo"),18,true);
        label.setTextColor(ink);
        label.setPaddingRelative(dp(8),0,0,0);
        label.setMaxLines(2);
        label.setGravity(Gravity.CENTER);
        label.setAutoSizeTextTypeUniformWithConfiguration(11,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        shutter.addView(label,new LinearLayout.LayoutParams(-2,-1));
        FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(
            Math.min(dp(232),getResources().getDisplayMetrics().widthPixels-dp(56)),dp(54),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        position.bottomMargin=dp(16);
        finder.addView(shutter,position);
        shutter.setOnClickListener(v->{
            if(busy)return;
            if(!hasCameraPermission())permission.launch(Manifest.permission.CAMERA);
            else if(camera==null)bindPageCamera();
            else takePhoto();
        });
        if(hasCameraPermission())bindPageCamera();
        else permission.launch(Manifest.permission.CAMERA);
    }

    private String captureHint(){
        if(replacementPage>=0)return s("gc_retake_page")+" · "+(replacementPage+1);
        return data.pages.isEmpty()?s("pl_frame"):s("pl_pages",data.pages.size());
    }

    private final class PageGuide extends View {
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path brackets=new Path();
        private LinearGradient shade;

        PageGuide(){
            super(PicklistActivity.this);
            pen.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            if(w==0||h==0)return;
            float top=Math.min(dp(44),h*.24f),bottom=Math.min(dp(80),h*.42f);
            shade=new LinearGradient(0,0,0,h,new int[]{0xed00172e,0x9900172e,0,0,0xba00172e},
                new float[]{0,top*.72f/h,top*1.6f/h,1-bottom/h,1},Shader.TileMode.CLAMP);
            brackets.reset();
            float inset=dp(14),length=Math.min(dp(24),(h-top-bottom)/4),radius=length*.4f;
            for(int x:new int[]{1,-1})for(int y:new int[]{1,-1}){
                float left=x==1?inset:w-inset,edge=y==1?top:h-bottom;
                brackets.moveTo(left+x*length,edge);
                brackets.lineTo(left+x*radius,edge);
                brackets.quadTo(left,edge,left,edge+y*radius);
                brackets.lineTo(left,edge+y*length);
            }
        }

        @Override protected void onDraw(Canvas c){
            pen.setStyle(Paint.Style.FILL);
            pen.setShader(shade);
            c.drawRect(0,0,getWidth(),getHeight(),pen);
            pen.setShader(null);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(dp(4));
            pen.setColor(0x99001a30);
            c.drawPath(brackets,pen);
            pen.setStrokeWidth(dp(2));
            pen.setColor(skin.accent);
            c.drawPath(brackets,pen);
        }
    }

    private boolean hasCameraPermission(){
        return ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
    }

    private void bindPageCamera(){
        PreviewView target=preview;
        ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(this);
        future.addListener(()->{
            if(destroyed||!screen.equals("capture")||target!=preview||camera!=null)return;
            try{
                provider=future.get();
                previewUseCase=new Preview.Builder().build();
                previewUseCase.setSurfaceProvider(target.getSurfaceProvider());
                ImageCapture capture=new ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build();
                provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,previewUseCase,capture);
                camera=capture;
                message.setText(captureHint());
            }catch(Exception e){
                stopCamera();
                message.setText(s("pl_camera_denied"));
            }
        },ContextCompat.getMainExecutor(this));
    }

    private void takePhoto(){
        busy=true;
        message.setText(s("pl_reading"));
        File page=new File(job.directory,"page-"+UUID.randomUUID()+".jpg");
        camera.takePicture(new ImageCapture.OutputFileOptions.Builder(page).build(),
            ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){
                @Override public void onImageSaved(ImageCapture.OutputFileResults result){
                    if(!destroyed)readPage(page,"image/jpeg");
                }
                @Override public void onError(ImageCaptureException e){fail(e);}
            });
    }

    void readPage(File page,String mime){
        busy=true;
        message.setText(s("pl_reading"));
        worker.execute(()->{
            try{
                String scanDate=java.time.LocalDate.now().toString();
                List<PicklistData.Page> incoming=PicklistReader.read(this,page,mime);
                PicklistData next=PicklistRevision.apply(data,incoming,replacementPage);
                runOnUiThread(()->{
                    if(destroyed)return;
                    busy=false;
                    replacementPage=-1;
                    data=next;
                    if(job.scannedDate.isEmpty()&&!incoming.isEmpty())job.scannedDate=scanDate;
                    reviewAcknowledged=false;
                    saveDraft();
                    reviewPage();
                });
            }catch(Exception e){fail(e);}
        });
    }
    void reviewPage(){lotColours.colours.clear();base("review",s("pl_review"),2);message.setText(s("pl_rows_total",data.rows.size(),data.total()));if(!data.order.isEmpty())info(s("pl_order",data.order));info(s("pl_pending"));if(!data.kind.isEmpty())info(s("pl_source_warning"));if(data.unparsed>0||data.missingPages>0)info(s("pl_uncertain"));if(data.declared>=0)info(s("pl_source_total",data.declared));if(getIntent().hasExtra("orderDossierId"))customerReview();
        for(int n=0;n<data.rows.size();n++){final int index=n;PicklistData.Row row=data.rows.get(n);LinearLayout line=new LinearLayout(this);line.setPadding(dp(8),dp(6),dp(8),dp(6));line.setGravity(Gravity.CENTER_VERTICAL);line.setBackground(surface());TextView product=text(row.article,16,true);product.setMaxLines(2);line.addView(product,new LinearLayout.LayoutParams(0,-2,1));TextView lot=text(row.lot+"\n"+row.expiry,13,false);lot.setTag("picklist-lot-"+index);lot.setTextColor(skin==ThemeSkin.LIGHT?skin.text:lotColours.colour(row.lot));line.addView(lot,new LinearLayout.LayoutParams(0,-2,1));TextView count=text(Integer.toString(row.quantity),20,true);count.setGravity(Gravity.CENTER);line.addView(count,new LinearLayout.LayoutParams(dp(40),-2));TextView edit=text("✎",23,true);edit.setContentDescription(s("pl_edit"));edit.setOnClickListener(v->editRow(index));line.addView(edit,new LinearLayout.LayoutParams(dp(38),dp(44)));body.addView(line);gap(body,6);}
        body.addView(action("+  "+s("pl_add_row"),()->editRow(-1),false));gap(body,8);body.addView(action(s("pl_source"),this::viewSource,false));TextView addPage=action(s("pl_add_page"),()->{replacementPage=-1;capturePage();},false);addPage.setTag("picklist-add-page");body.addView(addPage);if(!data.pages.isEmpty())body.addView(action(s("gc_retake_page"),this::chooseReplacementPage,false));
        CheckBox ack=new CheckBox(this);ack.setTag("picklist-ack");ack.setText(s("pl_ack"));ack.setTextColor(skin.text);ack.setChecked(reviewAcknowledged);ack.setOnCheckedChangeListener((v,on)->reviewAcknowledged=on);body.addView(ack);footer(s("pl_confirm"),()->{if(!reviewAcknowledged||data.rows.isEmpty()||data.missingPages>0||data.total()<1||data.total()>10000||(data.declared>=0&&data.declared!=data.total())){toast(s("pl_check_rows"));return;}job.rows.clear();job.rows.addAll(data.rows);job.order=data.order;job.allocation=null;data.unparsed=0;saveDraft();if(getIntent().hasExtra("orderDossierId")){confirmDossierPicklist();return;}if(job.isPicking())confirmControl("stack");else countPage();});
    }
    private void confirmDossierPicklist(){try{if(!customerReviewed||reviewedCustomer==null||reviewedCustomer.optBoolean("deliveryProfileUnresolved")){toast(s("gc_customer_ack"));return;}OrderDossier dossier=OrderDossier.load(this,getIntent().getStringExtra("orderDossierId"));if(!job.order.isEmpty()&&!dossier.data.getString("reference").startsWith("BMD-")&&!dossier.data.getString("reference").equalsIgnoreCase(job.order)){toast(s("wf_wrong_order"));return;}LinearLayout panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(12));panel.setBackgroundColor(skin.background);panel.addView(text(dossier.data.getString("reference")+" · "+s("pl_ack"),15,true));EditText reviewer=new EditText(this);reviewer.setText(dossier.data.optString("operator"));reviewer.setHint(s("wf_reviewer"));reviewer.setTextColor(skin.text);reviewer.setSingleLine();panel.addView(reviewer);android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle(s("wf_reviewer")).setView(panel).setPositiveButton(s("done"),null).setNegativeButton(s("back"),null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String name=reviewer.getText().toString().trim();if(name.isEmpty()){reviewer.setError(s("wf_reviewer"));return;}dialog.dismiss();busy=true;message.setText(s("busy"));worker.execute(()->{try{OrderDossier current=OrderDossier.load(this,getIntent().getStringExtra("orderDossierId"));if(reviewedCustomer!=null){String selected=reviewedCustomer.optString("id");if(!current.data.optString("customerId").isEmpty()&&!CustomerIdentity.owns(reviewedCustomer,current.data.optString("customerId")))throw new IOException("Customer mismatch");if(current.data.optString("customerId").isEmpty()){current.data.put("customerId",selected).put("customerCode",reviewedCustomer.optString("customerId")).put("customerName",reviewedCustomer.optString("name")).put("required",OrderRequirements.forCustomer(reviewedCustomer)).put("customerRequired",OrderRequirements.forCustomer(reviewedCustomer));current.save(true,false);}CustomerIdentity.stamp(current.data,reviewedCustomer);current.save(true,false);}current.attachPicklist(job,name);runOnUiThread(()->{busy=false;setResult(RESULT_OK);finish();});}catch(Exception error){fail(error);}});}));dialog.show();}catch(Exception error){fail(error);}}
    private void chooseReplacementPage(){String[] pages=new String[data.pages.size()];for(int i=0;i<pages.length;i++)pages[i]=s("gc_retake_page")+" · "+(i+1);new android.app.AlertDialog.Builder(this).setTitle(s("gc_retake_page")).setItems(pages,(d,n)->new android.app.AlertDialog.Builder(this).setMessage(s("gc_retake_help")).setPositiveButton(s("done"),(a,b)->{replacementPage=n;saveDraft();capturePage();}).setNegativeButton(s("back"),null).show()).show();}
    private void customerReview(){try{
        JSONObject maps;try(InputStream in=getAssets().open("customer-portal/maps.json")){maps=new JSONObject(new String(OrderDossier.read(in,2_000_000),StandardCharsets.UTF_8));}JSONArray options=new CustomerRegister(this,maps.getJSONObject("countries")).read();OrderDossier owner=OrderDossier.load(this,getIntent().getStringExtra("orderDossierId"));StringBuilder original=new StringBuilder();for(PicklistData.Page p:data.pages)original.append(String.join("\n",p.lines)).append('\n');List<JSONObject> matches=new ArrayList<>();for(int i=0;i<options.length();i++){JSONObject c=options.getJSONObject(i);if(CustomerIdentity.mentions(original.toString(),c))matches.add(c);if(reviewedCustomer==null&&CustomerIdentity.owns(c,owner.data.optString("customerId")))reviewedCustomer=CustomerIdentity.forOrder(c,owner.data);}if(reviewedCustomer==null&&matches.size()==1){reviewedCustomer=CustomerIdentity.suggestedProfile(matches.get(0),original.toString());if(reviewedCustomer==null){reviewedCustomer=CustomerIdentity.profile(matches.get(0),"");reviewedCustomer.put("deliveryProfileUnresolved",true);}}
        boolean mismatch=matches.size()==1&&!owner.data.optString("customerId").isEmpty()&&!CustomerIdentity.owns(matches.get(0),owner.data.optString("customerId"));if(mismatch){info(s("gc_wrong_customer"));customerReviewed=false;}
        TextView selected=action(s("wf_customer")+" · "+(reviewedCustomer==null?s("wf_standalone"):CustomerIdentity.label(reviewedCustomer)),()->CustomerChooser.show(this,options,new WorkflowText(this,language),c->{reviewedCustomer=c;customerReviewed=false;reviewPage();}),false);selected.setTag("picklist-customer");body.addView(selected);
        CheckBox checked=new CheckBox(this);checked.setText(s("gc_customer_ack"));checked.setTextColor(skin.text);checked.setTag("picklist-customer-ack");checked.setChecked(customerReviewed);checked.setEnabled(!mismatch&&reviewedCustomer!=null&&!reviewedCustomer.optBoolean("deliveryProfileUnresolved"));if(reviewedCustomer!=null&&reviewedCustomer.optBoolean("deliveryProfileUnresolved"))info(s("wf_delivery_profile_required"));checked.setOnCheckedChangeListener((v,on)->customerReviewed=on);body.addView(checked);
    }catch(Exception e){customerReviewed=false;fail(e);}}
    private void editRow(int index){PicklistData.Row old=index<0?null:data.rows.get(index);LinearLayout panel=column();String[] keys={"pl_article","pl_lot","pl_expiry","pl_quantity"};String[] values=old==null?new String[]{"","","",""}:new String[]{old.article,old.lot,old.expiry,Integer.toString(old.quantity)};EditText[] inputs=new EditText[4];for(int n=0;n<4;n++){panel.addView(text(s(keys[n]),14,true));EditText in=new EditText(this);in.setTextColor(skin.text);in.setText(values[n]);in.setSingleLine();if(n==3)in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);inputs[n]=in;panel.addView(in);}panel.setPadding(dp(16),dp(8),dp(16),dp(8));panel.setBackgroundColor(skin.background);android.app.AlertDialog dlg=new android.app.AlertDialog.Builder(this).setTitle(s("pl_edit")).setView(panel).setPositiveButton(s("done"),null).setNegativeButton(s("back"),null).setNeutralButton(s("delete"),null).create();dlg.setOnShowListener(d->{dlg.getButton(-1).setOnClickListener(v->{try{PicklistData.Row row=new PicklistData.Row(inputs[0].getText().toString(),inputs[1].getText().toString(),inputs[2].getText().toString(),Integer.parseInt(inputs[3].getText().toString()),true);row.sourcePage=old==null?data.pages.size()-1:old.sourcePage;if(index<0)data.rows.add(row);else data.rows.set(index,row);reviewAcknowledged=false;saveDraft();dlg.dismiss();reviewPage();}catch(Exception e){toast(s("pl_check_rows"));}});dlg.getButton(-3).setOnClickListener(v->{if(index>=0)data.rows.remove(index);reviewAcknowledged=false;saveDraft();dlg.dismiss();reviewPage();});});dlg.show();}
    void countPage(){base("count",s("pl_count"),3);message.setText(s("pl_auto"));CartonPlan plan=new CartonPlan(data.total(),job.capacity);if(job.allocation==null||job.allocation.length!=plan.boxes)job.allocation=plan.quantities.clone();TextView total=text(Integer.toString(plan.total),plan.boxes>1?34:52,true);total.setGravity(Gravity.CENTER);total.setTag("picklist-total");body.addView(total);info(s("pl_products"));ImageView art=new ImageView(this);art.setImageResource(R.drawable.wizard_full_box);art.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(art,new LinearLayout.LayoutParams(-1,dp(plan.boxes>1?38:65)));
        LinearLayout stats=new LinearLayout(this);TextView boxes=text(plan.boxes==1?s("pl_box_one"):s("pl_boxes",plan.boxes),24,true);boxes.setTextColor(skin==ThemeSkin.LIGHT?0xff12772c:0xff50f346);boxes.setGravity(Gravity.CENTER);boxes.setTag("picklist-boxes");stats.addView(boxes,new LinearLayout.LayoutParams(0,dp(46),1));TextView average=text(s("pl_average",String.format(Locale.forLanguageTag(language),"%.1f",plan.average())),17,true);average.setGravity(Gravity.CENTER);stats.addView(average,new LinearLayout.LayoutParams(0,dp(58),1));body.addView(stats);
        TextView capacityChoice=action(s(job.capacity==113?"pl_standard":"pl_large")+" · "+plan.dimensions()+" · "+s("pl_max",job.capacity)+"  ▾",()->{new android.app.AlertDialog.Builder(this).setTitle(s("pl_proposal")).setSingleChoiceItems(new String[]{s("pl_standard")+" · 70 × 50 × 30 cm · 113",s("pl_large")+" · 80 × 50 × 30 cm · 125"},job.capacity==113?0:1,(dialog,which)->{job.capacity=which==0?113:125;job.allocation=null;saveDraft();dialog.dismiss();countPage();}).show();},false);capacityChoice.setTextSize(13);capacityChoice.setMinHeight(dp(40));body.addView(capacityChoice);info(s("pl_proposal"));for(int n=0;n<plan.boxes;n++){LinearLayout line=column();line.setBackground(surface());TextView label=text(s("pl_carton",n+1,plan.boxes)+" · "+job.allocation[n]+" / "+plan.capacity+" · "+(plan.capacity-job.allocation[n]==1?s("pl_free_one"):s("pl_free",plan.capacity-job.allocation[n])),12,true);line.addView(label);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(plan.capacity);bar.setProgress(job.allocation[n]);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(skin.accent));line.addView(bar,new LinearLayout.LayoutParams(-1,dp(5)));final int index=n;line.setTag("picklist-allocation-"+n);line.setClickable(true);line.setFocusable(true);line.setOnClickListener(v->editAllocation(index,plan));body.addView(line);gap(body,6);}int allocated=0;for(int amount:job.allocation)allocated+=amount;TextView sum=text(s("pl_plan_total",allocated,plan.total),13,false);sum.setTextColor(allocated==plan.total?skin.secondary:skin==ThemeSkin.LIGHT?0xffac1530:0xffff879a);body.addView(sum);info(s("pl_not_scanned"));body.addView(action(s("pl_adjust"),this::reviewPage,false));footer(s("pl_continue"),()->{try{new CartonPlan(data.total(),job.capacity,job.allocation);choosePackingStage();}catch(Exception e){fail(e);}});
    }
    private void choosePackingStage(){new ControlStagePopup(this,this::s,mode->confirmControl(mode)).show();}
    private void confirmControl(String mode){try{job.captureMode=mode;job.confirmed=true;job.save();dashboard();openCarton(0);}catch(Exception error){fail(error);}}
    private void editAllocation(int index,CartonPlan plan){EditText value=new EditText(this);value.setText(Integer.toString(job.allocation[index]));value.setTextColor(skin.text);value.setBackgroundColor(skin.background);value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);value.setSelectAllOnFocus(true);android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle(s("pl_carton",index+1,plan.boxes)+" · "+s("pl_max",plan.capacity)).setView(value).setPositiveButton(s("done"),null).setNegativeButton(s("back"),null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{int n=Integer.parseInt(value.getText().toString());if(n<1||n>plan.capacity)throw new IllegalArgumentException();job.allocation[index]=n;saveDraft();dialog.dismiss();countPage();}catch(Exception e){value.setError(s("pl_max",plan.capacity));}}));dialog.show();}
    private void openCarton(int index){try{CartonPlan plan=job.plan();String folder=job.cartons.get(index);Intent intent=new Intent(this,BoxScanActivity.class).putExtra("language",language).putExtra("flowMode",job.captureMode).putExtra("expected",plan.quantities[index]).putExtra("picklistJob",job.directory.getPath()).putExtra("cartonIndex",index);if(folder!=null)intent.putExtra("cartonFolder",folder);scan.launch(intent);}catch(Exception e){fail(e);}}
    void dashboard(){base("job",s(job.isPicking()?"picking_control":"pl_control"),4);try{job=PicklistJob.load(this,job.directory.getPath());CartonPlan plan=job.plan();Map<String,Integer> total=job.totals();boolean complete=job.complete();message.setText(s(complete?"pl_matched":"pl_not_complete"));for(int n=0;n<plan.boxes;n++){final int index=n;boolean checked=job.observed(n)!=null;body.addView(action((job.isPicking()?s("picking_control"):s("pl_carton",n+1,plan.boxes))+" · "+plan.quantities[n]+" · "+s(checked?"pl_reviewed":"pl_not_scanned"),()->openCarton(index),false));gap(body,8);}for(PicklistData.Row row:job.rows)info(row.article+" · "+row.lot+" · "+row.expiry+" · "+total.getOrDefault(row.key(),0)+" / "+PicklistData.expected(job.rows).get(row.key()));info(s("pl_no_auto"));if(complete){body.addView(action(s("local_save"),()->buildExport(true),true));gap(body,8);body.addView(action(s("share"),()->buildExport(false),false));}body.addView(action(s("pl_new"),()->{try{job=PicklistJob.create(this);job.controlMode="picking".equals(getIntent().getStringExtra("controlMode"))?"picking":"final";job.captureMode=job.isPicking()?"stack":"box";job.save();data=new PicklistData();getPreferences(0).edit().putString("lastJob",job.directory.getPath()).apply();capturePage();}catch(Exception e){fail(e);}},false));}catch(Exception e){fail(e);}}
    private void buildExport(boolean local){busy=true;worker.execute(()->{try{if(!job.complete())throw new IOException(s("pl_not_complete"));File exports=new File(getCacheDir(),"exports");exports.mkdirs();File out=new File(exports,(job.isPicking()?"BMD-picking-controle-":"BMD-eindcontrole-")+System.currentTimeMillis()+".zip");try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(out))){put(zip,"picklist.json",job.json().toString(2).getBytes(StandardCharsets.UTF_8));StringBuilder csv=new StringBuilder("Product,Lot,Expiry,Expected,Observed\n");Map<String,Integer> counts=job.totals();for(java.util.Map.Entry<String,Integer> entry:PicklistData.expected(job.rows).entrySet()){String key=entry.getKey();String[] parts={key.substring(0,key.indexOf('|')),key.substring(key.indexOf('|')+1,key.lastIndexOf('|')),key.substring(key.lastIndexOf('|')+1)};csv.append(csv(parts[0])).append(',').append(csv(parts[1])).append(',').append(parts[2]).append(',').append(entry.getValue()).append(',').append(counts.getOrDefault(entry.getKey(),0)).append('\n');}put(zip,"control.csv",csv.toString().getBytes(StandardCharsets.UTF_8));for(File file:Objects.requireNonNull(job.directory.listFiles()))if(!file.getName().equals("picklist.json"))zipFile(zip,file,"source/"+file.getName());for(Map.Entry<Integer,String> box:job.cartons.entrySet())for(File file:Objects.requireNonNull(new File(box.getValue()).listFiles()))if(file.isFile())zipFile(zip,file,"carton-"+(box.getKey()+1)+"/"+file.getName());}exportFile=out;runOnUiThread(()->{busy=false;if(local)save.launch(out.getName());else{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",out);startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),s("share")));}});}catch(Exception e){busy=false;fail(e);}});}
    private static String csv(String s){if(s.matches("^[=+@-].*"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
    private static void put(ZipOutputStream z,String name,byte[] bytes)throws IOException{z.putNextEntry(new ZipEntry(name));z.write(bytes);z.closeEntry();}
    private static void zipFile(ZipOutputStream z,File file,String name)throws IOException{z.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(file)){transfer(in,z);}z.closeEntry();}
    private void viewSource(){File[] files=job.directory.listFiles(f->f.getName().startsWith("source-")||f.getName().startsWith("page-"));if(files==null||files.length==0)return;String[] names=new String[files.length];for(int i=0;i<files.length;i++)names[i]=s("pl_picklist")+" "+(i+1)+(files[i].getName().endsWith("pdf")?" · PDF":" · "+s("pl_photo"));new android.app.AlertDialog.Builder(this).setTitle(s("pl_source")).setItems(names,(d,n)->{try{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",files[n]);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,files[n].getName().endsWith("pdf")?"application/pdf":"image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){fail(e);}}).show();}
    private static void transfer(InputStream in,OutputStream out)throws IOException{byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}
    private void saveDraft(){if(job==null||job.confirmed)return;try{job.rows.clear();job.rows.addAll(data.rows);job.save();JSONObject o=new JSONObject().put("order",data.order).put("declared",data.declared).put("unparsed",data.unparsed).put("missing",data.missingPages).put("kind",data.kind);JSONArray pages=new JSONArray();for(PicklistData.Page page:data.pages)pages.put(new JSONObject().put("digest",page.digest).put("lines",new JSONArray(page.lines)));JSONArray ownership=new JSONArray();for(PicklistData.Row row:data.rows)ownership.put(row.sourcePage);o.put("rowPages",ownership).put("replacementPage",replacementPage);o.put("pages",pages);android.util.AtomicFile target=new android.util.AtomicFile(new File(job.directory,"draft.json"));FileOutputStream stream=target.startWrite();try{stream.write(o.toString().getBytes(StandardCharsets.UTF_8));target.finishWrite(stream);}catch(Exception error){target.failWrite(stream);throw error;}}catch(Exception e){fail(e);}}
    private void restoreDraft()throws Exception{File file=new File(job.directory,"draft.json");if(file.exists()){JSONObject o=new JSONObject(new String(java.nio.file.Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));data.order=o.optString("order");data.declared=o.optInt("declared",-1);data.unparsed=o.optInt("unparsed");data.missingPages=o.optInt("missing");data.kind=o.optString("kind");JSONArray pages=o.getJSONArray("pages");for(int n=0;n<pages.length();n++){JSONObject p=pages.getJSONObject(n);List<String> lines=new ArrayList<>();JSONArray ls=p.getJSONArray("lines");for(int i=0;i<ls.length();i++)lines.add(ls.getString(i));data.pages.add(new PicklistData.Page(lines,p.getString("digest")));}}data.rows.addAll(job.rows);if(file.exists()){JSONObject saved=new JSONObject(new String(java.nio.file.Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));JSONArray owners=saved.optJSONArray("rowPages");if(owners!=null&&owners.length()==data.rows.size())for(int i=0;i<owners.length();i++)data.rows.get(i).sourcePage=owners.optInt(i,-1);replacementPage=saved.optInt("replacementPage",-1);}}
    private void stopCamera(){if(provider!=null){if(camera!=null)provider.unbind(camera);if(previewUseCase!=null)provider.unbind(previewUseCase);}camera=null;previewUseCase=null;}
    private void toast(String s){if(currentToast!=null)currentToast.cancel();currentToast=Toast.makeText(this,s,Toast.LENGTH_LONG);currentToast.show();}
    private void fail(Exception e){runOnUiThread(()->{if(!destroyed){busy=false;toast(s("pl_error"));if(message!=null)message.setText(s("pl_error"));android.util.Log.e("BMD-picklist","Read/control failed",e);}});}
    @Override protected void onSaveInstanceState(Bundle out){if(job!=null)out.putString("job",job.directory.getPath());out.putString("screen",screen);if(exportFile!=null)out.putString("exportFile",exportFile.getPath());saveDraft();super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){destroyed=true;stopCamera();worker.shutdown();super.onDestroy();}
}
