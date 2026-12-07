package com.bmd.scanner;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.view.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

/** One durable order, its phase revisions, evidence checklist and verified PC handoff. */
public class OrderWorkflowActivity extends AppCompatActivity {
    WorkflowText words;OrderDossier order;String language,customerFilter,orderId="",evidenceId="",tab="count";JSONArray customers=new JSONArray();
    private LinearLayout root,body;private boolean busy;private File exportFile,cameraFile;private String importPurpose="evidence";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<Intent> child=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->refresh());
    private final ActivityResultLauncher<String[]> imports=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),uris->{if(!uris.isEmpty())importEvidence(uris);});
    private final ActivityResultLauncher<String[]> receipt=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri!=null)work(()->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();OrderDossier current=OrderDossier.load(this,orderId);OrderTransfer.acknowledge(current,new JSONObject(new String(OrderDossier.read(in,100000),StandardCharsets.UTF_8)));}});});
    private final ActivityResultLauncher<Uri> companyFolder=registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(),uri->{if(uri!=null){try{OrderTransfer.configure(this,uri);refresh();}catch(Exception e){error(e);}}});
    private final ActivityResultLauncher<String> saveZip=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),uri->{if(uri!=null&&exportFile!=null)work(()->{try(InputStream in=new FileInputStream(exportFile);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException();copy(in,out);}});});
    private final ActivityResultLauncher<Uri> photograph=registerForActivityResult(new ActivityResultContracts.TakePicture(),ok->{if(ok&&cameraFile!=null)importEvidence(Collections.singletonList(FileProvider.getUriForFile(this,getPackageName()+".provider",cameraFile)));});
    private final ActivityResultLauncher<String> cameraPermission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{if(ok)documentPhoto();});
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);language=getIntent().getStringExtra("language");if(language==null)language=getSharedPreferences("MainActivity",0).getString("language","nl");words=new WorkflowText(this,language);LocaleUi.apply(this,language);ThemeSkin.window(this);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        customerFilter=getIntent().getStringExtra("customerId");orderId=state==null?getIntent().getStringExtra("orderId"):state.getString("orderId");if(orderId==null)orderId="";tab=state==null?(getIntent().getStringExtra("openTab")!=null?getIntent().getStringExtra("openTab"):(getIntent().getBooleanExtra("documents",false)?"evidence":"count")):state.getString("tab","count");if(state!=null){evidenceId=state.getString("evidenceId","");String camera=state.getString("cameraFile");if(camera!=null)cameraFile=new File(camera);String exported=state.getString("exportFile");if(exported!=null)exportFile=new File(exported);}
        try(InputStream in=getAssets().open("customer-portal/maps.json")){customers=new CustomerRegister(this,new JSONObject(new String(OrderDossier.read(in,2_000_000),StandardCharsets.UTF_8)).getJSONObject("countries")).read();}catch(Exception e){error(e);}
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){public void handleOnBackPressed(){if(busy)return;if(getIntent().getBooleanExtra("returnToGuided",false)){finish();return;}if(!evidenceId.isEmpty()){evidenceId="";tab="evidence";refresh();}else if(!orderId.isEmpty()){orderId="";refresh();}else finish();}});refresh();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String s(String key){return words.s(key);}
    private LinearLayout col(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView label(String text,int size,boolean bold){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(ThemeSkin.active.text);v.setTypeface(ReferenceArt.face(this,false,bold?850:550));v.setIncludeFontPadding(false);v.setPadding(dp(8),dp(8),dp(8),dp(8));if(android.os.Build.VERSION.SDK_INT>=29)v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);return v;}
    private void gap(LinearLayout view){view.addView(new View(this),new LinearLayout.LayoutParams(1,dp(10)));}
    private TextView button(String text,String tag,Runnable action){TextView v=label(text,16,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(50));v.setMaxLines(3);v.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);v.setBackground(UiArt.raised(ThemeSkin.active.top,ThemeSkin.active.bottom,ThemeSkin.active.accent,dp(16)));v.setTag(tag);v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->{if(busy)return;if(android.animation.ValueAnimator.areAnimatorsEnabled()){v.setScaleX(.97f);v.setScaleY(.97f);v.animate().scaleX(1).scaleY(1).setDuration(180).start();}try{action.run();}catch(Exception e){error(e);}});return v;}
    private void add(String text,String tag,Runnable action){body.addView(button(text,tag,action),new LinearLayout.LayoutParams(-1,-2));gap(body);}
    private void base(String title,String key){root=col();root.setPadding(dp(12),0,dp(12),dp(10));FrameLayout shell=new FrameLayout(this);shell.addView(new UiArt.Backdrop(this),new FrameLayout.LayoutParams(-1,-1));shell.addView(root,new FrameLayout.LayoutParams(-1,-1));ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);MenuHeader header=new MenuHeader(this,key,title,s("back"),()->getOnBackPressedDispatcher().onBackPressed());root.addView(header,new LinearLayout.LayoutParams(-1,-2));if(order!=null)header.setSubtitle(order.data.optString("customerName").isEmpty()?s("wf_standalone"):order.data.optString("customerName"));body=col();body.setTag("workflow-body");ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));if(android.animation.ValueAnimator.areAnimatorsEnabled()){body.setAlpha(0);body.setTranslationY(dp(8));body.animate().alpha(1).translationY(0).setDuration(650).start();}}
    void refresh(){if(isFinishing()||isDestroyed())return;try{if(orderId.isEmpty()){order=null;listPage();}else{order=OrderDossier.load(this,orderId);if(!evidenceId.isEmpty())evidencePage();else dashboard();}}catch(Exception e){error(e);}}
    private void listPage()throws Exception{if(getIntent().hasExtra("deliveryProfileId")&&customerFilter!=null){customerHistoryTiles();return;}base(s("wf_orders"),"portal");add(s("results"),"workflow-legacy",this::legacy);add(s("wf_new_order"),"workflow-new-order",()->identity(null));add(s("wf_start_count")+" · "+s("wf_standalone"),"workflow-standalone",()->create(null));add(s("wf_standalone"),"workflow-standalone-list",()->{customerFilter="";refresh();});if(customerFilter!=null)add(s("wf_all_orders"),"workflow-all-orders",()->{customerFilter=null;refresh();});
        EditText search=edit(s("wf_reference"),"");search.setTag("workflow-search");body.addView(search);LinearLayout rows=col();body.addView(rows);List<OrderDossier> orders=OrderDossier.list(this,customerFilter);int unavailable=OrderDossier.unavailable(this).size();if(unavailable>0)body.addView(label(s("wf_error")+" · "+unavailable,14,false));Runnable render=()->{rows.removeAllViews();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);for(OrderDossier item:orders){if(item.data.has("mergedInto"))continue;String caption=GuidedChecks.title(item,words)+"\n"+(item.data.optString("customerName").isEmpty()?s("wf_standalone"):item.data.optString("customerName"))+" · "+s(item.data.optBoolean("countConfirmed")?"wf_count_confirmed":"wf_open");if(!caption.toLowerCase(Locale.ROOT).contains(q))continue;rows.addView(button(caption,"workflow-order-"+item.data.optString("id"),()->{if(item.data.optBoolean("guided")){child.launch(new Intent(this,GuidedControlActivity.class).putExtra("language",language).putExtra("orderId",item.data.optString("id")));}else{orderId=item.data.optString("id");evidenceId="";refresh();}}));gap(rows);}};search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){render.run();}public void afterTextChanged(Editable e){}});render.run();
    }
    private String archiveText(String english,String dutch){
        return "nl".equals(Locale.forLanguageTag(language).getLanguage())?dutch:english;
    }

    private void customerHistoryTiles()throws Exception{
        base(s("wf_orders"),"portal");
        JSONObject customer=CustomerIdentity.owner(customers,customerFilter);
        if(customer==null)return;
        String profile=getIntent().getStringExtra("deliveryProfileId");
        JSONObject delivery=CustomerIdentity.profile(customer,profile);
        body.addView(label(CustomerIdentity.label(delivery),18,true));
        int count=0;
        LinearLayout row=null;
        LinearLayout documents=col();
        List<JSONObject> archived=ArchivedOrderHistory.list(this);
        Collections.reverse(archived);
        for(JSONObject item:archived){
            if(!customerFilter.equals(item.getString("customerId")))continue;
            if(profile!=null&&!profile.equals(item.getString("profileId")))continue;
            String reference=item.getString("reference");
            String title=reference.substring(reference.lastIndexOf('/')+1);
            if(count%2==0){
                row=new LinearLayout(this);
                body.addView(row,new LinearLayout.LayoutParams(-1,-2));
                gap(body);
            }
            TextView tile=button(title,"workflow-archive-tile",()->showArchiveDocuments(documents,item,title));
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(72),1);
            if(count%2==0)cell.setMarginEnd(dp(10));
            row.addView(tile,cell);
            count++;
        }
        if(count%2!=0)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        if(count==0)body.addView(label(archiveText("No archived orders for this customer.","Geen gearchiveerde orders voor deze klant."),15,false));
        body.addView(documents);
    }

    private void showArchiveDocuments(LinearLayout documents,JSONObject item,String title){
        documents.removeAllViews();
        documents.addView(label(title,18,true));
        LinearLayout reader=col();
        JSONArray files=item.optJSONArray("files");
        int count=0;
        for(int i=0;files!=null&&i<files.length();i++){
            JSONObject file=files.optJSONObject(i);
            if(file==null||!file.optString("path").endsWith(".pdf"))continue;
            String name=file.optString("name");
            TextView link=button(name,"workflow-archive-pdf",()->renderArchivePdf(reader,file,0));
            link.setTextColor(ThemeSkin.active.accent);
            documents.addView(link);
            gap(documents);
            count++;
        }
        if(count==0)documents.addView(label(archiveText("No PDFs for this order.","Geen pdf’s bij deze order."),15,false));
        documents.addView(reader);
        revealArchiveView(documents);
    }

    private void renderArchivePdf(LinearLayout reader,JSONObject file,int pageIndex){
        Object request=new Object();
        reader.setTag(request);
        reader.removeAllViews();
        reader.addView(label(s("busy"),14,false));
        revealArchiveView(reader);
        int width=Math.max(1,Math.min(1400,body.getWidth()-dp(16)));
        worker.execute(()->{
            File original=null;
            try{
                original=ArchivedOrderHistory.copyOriginal(this,file);
                android.graphics.Bitmap image;
                int pages;
                try(android.graphics.pdf.PdfRenderer pdf=new android.graphics.pdf.PdfRenderer(
                        android.os.ParcelFileDescriptor.open(original,android.os.ParcelFileDescriptor.MODE_READ_ONLY));
                    android.graphics.pdf.PdfRenderer.Page page=pdf.openPage(pageIndex)){
                    pages=pdf.getPageCount();
                    int height=Math.max(1,Math.min(2000,Math.round((float)page.getHeight()*width/page.getWidth())));
                    image=android.graphics.Bitmap.createBitmap(width,height,android.graphics.Bitmap.Config.ARGB_8888);
                    image.eraseColor(android.graphics.Color.WHITE);
                    page.render(image,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed()||!reader.isAttachedToWindow()||reader.getTag()!=request){image.recycle();return;}
                    reader.removeAllViews();
                    reader.addView(label(file.optString("name")+" · "+(pageIndex+1)+"/"+pages,15,true));
                    LinearLayout navigation=new LinearLayout(this);
                    if(pageIndex>0)navigation.addView(button("‹","workflow-archive-pdf-prev",()->renderArchivePdf(reader,file,pageIndex-1)));
                    if(pageIndex+1<pages)navigation.addView(button("›","workflow-archive-pdf-next",()->renderArchivePdf(reader,file,pageIndex+1)));
                    if(pages>1)reader.addView(navigation);
                    ImageView preview=new ImageView(this);
                    preview.setAdjustViewBounds(true);
                    preview.setContentDescription(file.optString("name"));
                    preview.setImageBitmap(image);
                    reader.addView(preview,new LinearLayout.LayoutParams(-1,-2));
                    revealArchiveView(reader);
                });
            }catch(Exception failure){
                runOnUiThread(()->{
                    if(!reader.isAttachedToWindow()||reader.getTag()!=request)return;
                    reader.removeAllViews();
                    reader.addView(label(archiveText("Could not open this PDF.","Deze pdf kon niet worden geopend."),15,false));
                });
            }finally{
                if(original!=null)original.delete();
            }
        });
    }

    private void revealArchiveView(View view){
        view.post(()->view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),dp(56)),false));
    }

    private EditText edit(String hint,String value){EditText v=new EditText(this);v.setText(value);v.setHint(hint);v.setTextColor(ThemeSkin.active.text);v.setHintTextColor(ThemeSkin.active.secondary);v.setSingleLine();v.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});v.setTextSize(16);v.setPadding(dp(10),dp(10),dp(10),dp(10));return v;}
    private void identity(OrderDossier existing){LinearLayout panel=col();panel.setPadding(dp(16),dp(12),dp(16),dp(12));panel.setBackgroundColor(ThemeSkin.active.background);List<String> names=new ArrayList<>();names.add(s("wf_standalone"));int selected=0;for(int i=0;i<customers.length();i++){JSONObject c=customers.optJSONObject(i);names.add(c.optString("name"));if(CustomerIdentity.owns(c,existing==null?customerFilter:existing.data.optString("customerId","no")))selected=i+1;}Spinner picker=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);picker.setAdapter(adapter);picker.setSelection(selected);panel.addView(label(s("wf_customer"),14,true));panel.addView(picker);EditText reference=edit(s("wf_reference"),existing==null?"":existing.data.optString("reference"));panel.addView(reference);EditText reviewer=edit(s("wf_reviewer"),existing==null?getPreferences(0).getString("operator",""):existing.data.optString("operator"));panel.addView(reviewer);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle(s(existing==null?"wf_new_order":"wf_link_order")).setView(panel).setPositiveButton(s("done"),null).setNegativeButton(s("back"),null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{JSONObject customer=picker.getSelectedItemPosition()==0?null:customers.optJSONObject(picker.getSelectedItemPosition()-1);String ref=reference.getText().toString().trim(),who=reviewer.getText().toString().trim();getPreferences(0).edit().putString("operator",who).apply();dialog.dismiss();CustomerChooser.Chosen save=chosen->work(()->{
            if(existing==null){OrderDossier created=createOrder(chosen,ref);created.data.put("operator",who);created.save(true,false);orderId=created.data.getString("id");}
            else{OrderDossier current=OrderDossier.load(this,orderId);boolean same=CustomerIdentity.owns(chosen,current.data.optString("customerId"));if(!same)current.data.put("customerId",chosen==null?"":chosen.optString("id")).put("customerCode",chosen==null?"":chosen.optString("customerId")).put("customerName",chosen==null?"":chosen.optString("name")).put("required",requirements(chosen));CustomerIdentity.stamp(current.data,chosen);current.data.put("reference",ref.isEmpty()?current.data.getString("reference"):ref);current.save(true,false);}
        });String destination=getIntent().getStringExtra("deliveryProfileId");if(existing==null&&destination!=null&&customer!=null&&CustomerIdentity.owns(customer,customerFilter)&&CustomerIdentity.profiles(customer).stream().anyMatch(p->destination.equals(p.optString("deliveryProfileId"))))save.choose(CustomerIdentity.profile(customer,destination));else if(existing!=null&&customer!=null&&CustomerIdentity.owns(customer,existing.data.optString("customerId"))&&existing.data.has("deliveryProfileId"))save.choose(CustomerIdentity.forOrder(customer,existing.data));else CustomerChooser.delivery(this,customer,words,save);}));dialog.show();}
    private JSONArray requirements(JSONObject customer){return OrderRequirements.forCustomer(customer);}
    private OrderDossier createOrder(JSONObject c,String reference)throws Exception{OrderDossier created=OrderDossier.create(this,c==null?"":c.optString("id"),c==null?"":c.optString("customerId"),c==null?"":c.optString("name"),reference,requirements(c));CustomerIdentity.stamp(created.data,c);created.save(true,false);return created;}
    private void create(JSONObject customer){work(()->{OrderDossier created=createOrder(customer,"");created.data.put("operator",getPreferences(0).getString("operator",""));created.save(true,false);orderId=created.data.getString("id");});}
    private void dashboard()throws Exception{
        base(GuidedChecks.title(order,words),"box");WorkflowCounts counts=order.counts();LinearLayout tabs=new LinearLayout(this);for(String name:new String[]{"count","evidence","transfer"}){TextView b=button(s("wf_"+name),"workflow-tab-"+name,()->{tab=name;refresh();});b.setSelected(tab.equals(name));if(tab.equals(name))b.setTextColor(ThemeSkin.active.accent);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(56),1);p.setMargins(dp(2),0,dp(2),dp(10));tabs.addView(b,p);}root.addView(tabs,1);
        TextView state=label(s("wf_count")+": "+counts.count()+" · "+s(order.data.optBoolean("countConfirmed")?(order.rows().isEmpty()?"wf_counted_no_list":"wf_count_confirmed"):"wf_open")+"\n"+s("wf_evidence")+": "+s(order.evidenceComplete()?"saved":"wf_missing")+" · "+s("wf_transfer")+": "+transferStatus(),14,true);state.setTag("workflow-status");body.addView(state);gap(body);
        if(tab.equals("evidence")){evidenceList();return;}if(tab.equals("transfer")){transferPage();return;}
        if(order.rows().isEmpty()){body.addView(label(s("wf_picklist_optional"),15,false));add(s("wf_add_picklist"),"workflow-picklist",this::picklist);add(s("wf_skip_picklist"),"workflow-skip-picklist",()->newPhase(null));}else{add(s("pl_picklist"),"workflow-picklist",this::picklist);body.addView(label(s("wf_count")+" · "+counts.count()+" / "+order.rows().stream().mapToInt(r->r.quantity).sum(),23,true));}
        add(s("wf_new_phase"),"workflow-new-phase",()->newPhase(null));JSONArray phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);String id=p.getString("id");LinearLayout card=col();card.setPadding(dp(10),dp(8),dp(10),dp(10));card.setBackground(UiArt.card(ThemeSkin.active.top,ThemeSkin.active.bottom,ThemeSkin.active.accent,dp(18)));String title=s("wf_phase")+" "+(i+1)+" · "+s(p.getString("mode").equals("box")?"wf_in_box":"wf_before_packing");card.addView(label(title,18,true));if(p.has("accepted")){JSONObject accepted=p.getJSONObject("accepted");card.addView(label(s("wf_count")+": "+accepted.getInt("count")+" · "+accepted.optString("reviewer")+"\n"+words.time(accepted.optLong("time")),15,false));card.addView(button(s("wf_originals"),"workflow-phase-originals-"+id,()->files(p.optJSONObject("accepted").optJSONArray("files"))));}if(p.has("draft"))card.addView(label(s("wf_previous_kept"),14,false));card.addView(button(s(p.has("draft")?"wf_resume":"wf_recapture"),"workflow-phase-"+id,()->{if(p.has("draft"))openPhase(id,p.optString("mode"),p.optString("draft"));else newPhase(id);}));if(p.has("draft")||!p.has("accepted"))card.addView(button(s("wf_discard"),"workflow-discard-"+id,()->work(()->OrderDossier.load(this,orderId).discardDraft(id))));body.addView(card);gap(body);}
        Map<String,Integer> expected=PicklistData.expected(order.rows()),observed=counts.totals();Set<String> keys=new LinkedHashSet<>(expected.keySet());keys.addAll(observed.keySet());ProductCatalog colours=new ProductCatalog();for(String key:keys){String[] parts=key.split("\\|",-1);TextView row=label(parts[0]+" · "+parts[1]+" · "+parts[2]+"\n"+observed.getOrDefault(key,0)+" / "+(expected.containsKey(key)?expected.get(key):0),15,true);row.setTextColor(colours.colour(parts[1]));row.setTag("workflow-line-"+key);body.addView(row);}if(counts.unknown()>0)body.addView(label(s("wf_unassigned")+": "+counts.unknown(),16,true));if(!order.rows().isEmpty())add(s("pl_mapping"),"workflow-mapping",this::mapping);
        TextView finish=button(s("wf_close_count"),"workflow-finish",()->reviewer(who->work(()->OrderDossier.load(this,orderId).confirmCount(who))));finish.setEnabled(order.canConfirmCount());finish.setAlpha(finish.isEnabled()?1:.45f);body.addView(finish);gap(body);add(s(order.data.optString("customerId").isEmpty()?"wf_link_order":"wf_reference"),"workflow-link",()->identity(order));
    }
    private void newPhase(String existing){String[] choices={s("wf_in_box"),s("wf_before_packing")};new android.app.AlertDialog.Builder(this).setTitle(s(existing==null?"wf_new_phase":"wf_recapture")).setItems(choices,(d,n)->{String mode=n==0?"box":"stack";try{OrderDossier current=OrderDossier.load(this,orderId);String id=existing==null?current.newPhase(mode):existing;if(existing!=null){current.phase(id).put("mode",mode);current.save(true,true);}openPhase(id,mode,null);}catch(Exception e){error(e);}}).setNegativeButton(s("back"),null).show();}
    private void openPhase(String id,String mode,String draft){Intent intent=new Intent(this,BoxScanActivity.class).putExtra("language",language).putExtra("orderDossierId",orderId).putExtra("orderPhaseId",id).putExtra("flowMode",mode).putExtra("expected",0);if(draft!=null&&!draft.isEmpty())intent.putExtra("cartonFolder",draft);child.launch(intent);}
    private void picklist(){Runnable capture=()->child.launch(new Intent(this,PicklistActivity.class).putExtra("language",language).putExtra("orderDossierId",orderId).putExtra("newControl",true));if(order.data.has("picklist"))new android.app.AlertDialog.Builder(this).setTitle(s("pl_picklist")).setItems(new String[]{s("wf_originals"),s("wf_add_picklist")},(d,n)->{if(n==0)files(order.data.optJSONObject("picklist").optJSONArray("files"));else capture.run();}).show();else capture.run();}
    private void legacy(){try{List<String> names=new ArrayList<>();List<Intent> intents=new ArrayList<>();File[] lists=new File(getFilesDir(),"picklists").listFiles();if(lists!=null)for(File file:lists)if(new File(file,"picklist.json").isFile()){PicklistJob job=PicklistJob.load(this,file.getPath());names.add(s("pl_picklist")+" · "+(job.order.isEmpty()?file.getName():job.order));intents.add(new Intent(this,PicklistActivity.class).putExtra("language",language).putExtra("picklistJob",file.getPath()));}File[] boxes=new File(getFilesDir(),"boxes").listFiles();if(boxes!=null)for(File file:boxes)if(new File(file,"session.json").isFile()){JSONObject session=new JSONObject(new String(Files.readAllBytes(new File(file,"session.json").toPath()),StandardCharsets.UTF_8));if(session.has("orderDossierId")||session.has("picklistJob"))continue;names.add(s("wf_phase")+" · "+file.getName());intents.add(new Intent(this,BoxScanActivity.class).putExtra("language",language).putExtra("legacyFolder",file.getPath()));}new android.app.AlertDialog.Builder(this).setTitle(s("results")).setItems(names.toArray(new String[0]),(d,n)->child.launch(intents.get(n))).show();}catch(Exception e){error(e);}}
    private void mapping(){try{Set<String> gtins=new LinkedHashSet<>();JSONArray phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);if(!p.has("accepted"))continue;JSONArray items=p.getJSONObject("accepted").getJSONObject("session").getJSONArray("items");for(int j=0;j<items.length();j++){LotData parsed=LotData.parse(items.getJSONObject(j).getString("value"));if(!parsed.gtin.isEmpty())gtins.add(parsed.gtin);}}String[] values=gtins.toArray(new String[0]);new android.app.AlertDialog.Builder(this).setTitle(s("pl_mapping")).setItems(values,(d,n)->{Set<String> articles=new LinkedHashSet<>();try{for(PicklistData.Row row:order.rows())articles.add(row.article);}catch(Exception e){error(e);return;}String[] choices=articles.toArray(new String[0]);new android.app.AlertDialog.Builder(this).setTitle(values[n]).setItems(choices,(x,k)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);current.data.getJSONObject("gtinArticles").put(values[n],choices[k]);current.save(true,true);})).show();}).show();}catch(Exception e){error(e);}}
    private String[] types(){return new String[]{"invoice","shipment","customer_invoice","coo","eur1","coc","awb","nefeza","closed_box","shipping_label","damage","other"};}
    String typeName(String type){return words.type(type);}
    private String requiredName(String type){JSONObject copies=order==null?null:order.data.optJSONObject("requiredCopies");int n=copies==null?0:copies.optInt(type);return (n>0?n+" × ":"")+typeName(type);}
    private void evidenceList()throws Exception{add(s("wf_add_evidence"),"workflow-add-evidence",this::addEvidence);JSONArray required=order.data.getJSONArray("required");for(int i=0;i<required.length();i++){String type=required.getString(i);boolean done=false;JSONArray es=order.data.getJSONArray("evidence");for(int j=0;j<es.length();j++){JSONObject item=es.getJSONObject(j);if(type.equals(item.getString("type"))&&(item.has("accepted")||item.optBoolean("notApplicable")))done=true;}body.addView(label((done?"✓ ":"○ ")+requiredName(type)+" · "+s("wf_required"),16,true));}
        JSONArray es=order.data.getJSONArray("evidence");for(int i=0;i<es.length();i++){JSONObject item=es.getJSONObject(i);String id=item.getString("id");add(typeName(item.getString("type"))+" · "+s(item.has("accepted")?"saved":"wf_draft"),"workflow-evidence-"+id,()->{evidenceId=id;refresh();});}JSONArray phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);if(p.has("accepted"))add(s("wf_phase")+" "+(i+1)+" · "+s("wf_originals"),"workflow-evidence-phase-"+i,()->files(p.optJSONObject("accepted").optJSONArray("files")));}add(s("wf_checklist_rules"),"workflow-evidence-rules",this::rules);}
    private void addEvidence(){String[] types=types(),labels=new String[types.length];for(int i=0;i<types.length;i++)labels[i]=typeName(types[i]);new android.app.AlertDialog.Builder(this).setTitle(s("wf_document_type")).setItems(labels,(d,n)->{try{JSONArray phases=order.data.getJSONArray("phases");String[] links=new String[phases.length()+1];links[0]=s("wf_order");for(int i=0;i<phases.length();i++)links[i+1]=s("wf_phase")+" "+(i+1);new android.app.AlertDialog.Builder(this).setTitle(s("wf_phase_link")).setItems(links,(a,k)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);evidenceId=current.newEvidence(types[n],k==0?"":current.data.getJSONArray("phases").getJSONObject(k-1).getString("id"));})).show();}catch(Exception e){error(e);}}).show();}
    private void evidencePage()throws Exception{JSONObject item=order.evidence(evidenceId);base(typeName(item.getString("type")),"document");if(item.has("accepted")){JSONObject confirmed=item.getJSONObject("accepted");body.addView(label(confirmed.optString("reviewer")+" · "+words.time(confirmed.optLong("time")),14,false));}body.addView(label(order.data.getString("reference")+"\n"+s("wf_draft_help"),15,false));JSONArray pending=item.optJSONArray("pending");if(pending!=null&&pending.length()>0){body.addView(label(s("wf_draft_help"),14,false));add(s("again"),"workflow-evidence-retry",()->work(()->OrderDossier.load(this,orderId).importPending(evidenceId)));add(s("wf_discard"),"workflow-evidence-discard",()->work(()->{OrderDossier current=OrderDossier.load(this,orderId);current.evidence(evidenceId).put("pending",new JSONArray());current.save(true,false);}));}JSONArray drafts=item.getJSONArray("drafts");for(int i=0;i<drafts.length();i++){final int position=i;JSONObject file=drafts.getJSONObject(i);add((i+1)+" · "+s("wf_originals"),"workflow-page-"+i,()->open(file));LinearLayout actions=new LinearLayout(this);actions.addView(button("↑",null,()->movePage(position,-1)),new LinearLayout.LayoutParams(0,dp(44),1));actions.addView(button("↓",null,()->movePage(position,1)),new LinearLayout.LayoutParams(0,dp(44),1));actions.addView(button(s("delete"),null,()->work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONArray next=new JSONArray(),old=current.evidence(evidenceId).getJSONArray("drafts");for(int j=0;j<old.length();j++)if(j!=position)next.put(old.get(j));current.evidence(evidenceId).put("drafts",next);current.save(true,false);})),new LinearLayout.LayoutParams(0,dp(44),1));body.addView(actions);}
        if(item.optString("type").equals("invoice")){add(s("gc_add_invoice"),"workflow-invoice-recognize",()->child.launch(new Intent(this,InvoiceIntakeActivity.class).putExtra("language",language).putExtra("orderId",orderId)));}else add(s("pl_photo"),"workflow-evidence-camera",this::documentPhoto);if(!item.optString("type").equals("invoice"))add(s("pl_pdf"),"workflow-evidence-import",()->imports.launch(new String[]{"application/pdf","image/*","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/vnd.openxmlformats-officedocument.wordprocessingml.document","text/csv"}));if(drafts.length()>0)add(s("wf_confirm_evidence"),"workflow-evidence-confirm",()->reviewer(who->work(()->OrderDossier.load(this,orderId).confirmEvidence(evidenceId,who))));if(item.has("accepted")){add(s("wf_originals"),"workflow-evidence-original",()->files(item.optJSONObject("accepted").optJSONArray("files")));add(s("pl_edit"),"workflow-evidence-edit",()->work(()->OrderDossier.load(this,orderId).startEvidenceRevision(evidenceId)));}
        JSONObject rules=order.data.optJSONObject("allowNotApplicable");if(rules!=null&&rules.optBoolean(item.getString("type")))add(s("wf_na"),"workflow-na",()->reviewer(who->work(()->OrderDossier.load(this,orderId).notApplicable(evidenceId,who))));}
    private void movePage(int from,int offset){work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONArray pages=current.evidence(evidenceId).getJSONArray("drafts");int to=from+offset;if(to<0||to>=pages.length())return;Object a=pages.get(from),b=pages.get(to);pages.put(from,b).put(to,a);current.save(true,false);});}
    private void documentPhoto(){if(androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){cameraPermission.launch(android.Manifest.permission.CAMERA);return;}try{File dir=new File(getCacheDir(),"exports");dir.mkdirs();cameraFile=new File(dir,"document-"+UUID.randomUUID()+".jpg");photograph.launch(FileProvider.getUriForFile(this,getPackageName()+".provider",cameraFile));}catch(Exception e){error(e);}}
    void importEvidence(List<Uri> uris){work(()->{List<JSONObject> sources=new ArrayList<>();for(Uri uri:uris){String mime=getContentResolver().getType(uri);if(mime==null)throw new IOException("Document type");String ext=mime.equals("application/pdf")?".pdf":mime.equals("image/png")?".png":mime.equals("image/webp")?".webp":mime.equals("image/heic")?".heic":mime.equals("image/heif")?".heif":mime.startsWith("image/")?".jpg":mime.contains("spreadsheetml")?".xlsx":mime.contains("wordprocessingml")?".docx":mime.equals("text/csv")?".csv":null;if(ext==null)throw new IOException("Document type");try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ownOrTemporarySource){}sources.add(new JSONObject().put("id",UUID.randomUUID().toString()).put("uri",uri.toString()).put("mime",mime).put("extension",ext));}OrderDossier current=OrderDossier.load(this,orderId);current.queueEvidence(evidenceId,sources);current.importPending(evidenceId);});}
    private void rules(){try{String[] types=types(),labels=new String[types.length];boolean[] selected=new boolean[types.length];Set<String> required=new HashSet<>();JSONArray rs=order.data.getJSONArray("required");for(int i=0;i<rs.length();i++)required.add(rs.getString(i));for(int i=0;i<types.length;i++){labels[i]=typeName(types[i]);selected[i]=required.contains(types[i]);}new android.app.AlertDialog.Builder(this).setTitle(s("wf_required_help")).setMultiChoiceItems(labels,selected,(d,n,on)->selected[n]=on).setPositiveButton(s("done"),(d,n)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONArray next=new JSONArray();for(int i=0;i<types.length;i++)if(selected[i])next.put(types[i]);current.data.put("required",next);current.save(true,false);})).setNeutralButton(s("wf_allow_na"),(d,n)->{boolean[] allowed=new boolean[types.length];new android.app.AlertDialog.Builder(this).setTitle(s("wf_allow_na")).setMultiChoiceItems(labels,allowed,(x,k,on)->allowed[k]=on).setPositiveButton(s("done"),(x,k)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONObject rules=new JSONObject();for(int i=0;i<types.length;i++)rules.put(types[i],allowed[i]);current.data.put("allowNotApplicable",rules);current.save(true,false);})).show();}).setNegativeButton(s("back"),null).show();}catch(Exception e){error(e);}}
    private String transferStatus(){JSONObject transfer=order.data.optJSONObject("transfer");String status=transfer==null?"pending":transfer.optString("status");return s(status.equals("available")?"wf_pc_available":status.equals("awaiting_pc")?"wf_pc_wait":"wf_transfer_wait");}
    private void transferPage()throws Exception{body.addView(label(s("wf_pc_help"),15,false));add(s("wf_choose_folder"),"workflow-company-folder",()->companyFolder.launch(OrderTransfer.configured(this)));add(s("wf_transfer"),"workflow-transfer",()->work(()->{OrderDossier current=OrderDossier.load(this,orderId);OrderBundle bundle=OrderBundle.prepare(this,current,words);Uri tree=OrderTransfer.configured(this);if(tree==null)throw new IOException("Choose destination");new OrderTransfer(this,tree).transfer(current,bundle);}));add(s("local_save")+" · ZIP","workflow-save-zip",()->export(true));add(s("share")+" · ZIP","workflow-share-zip",()->export(false));add(s("wf_receipt"),"workflow-pc-receipt",()->receipt.launch(new String[]{"application/json","text/plain"}));boolean ready=order.data.optBoolean("countConfirmed")&&order.canConfirmCount()&&order.evidenceComplete()&&(!order.data.optBoolean("guided")||GuidedChecks.complete(order));for(String tag:new String[]{"workflow-transfer","workflow-save-zip","workflow-share-zip"}){View control=body.findViewWithTag(tag);boolean enabled=ready&&(!tag.equals("workflow-transfer")||OrderTransfer.configured(this)!=null);control.setEnabled(enabled);control.setAlpha(enabled?1:.45f);}View confirmation=body.findViewWithTag("workflow-pc-receipt");boolean hasTransfer=order.data.optJSONObject("transfer")!=null&&order.data.getJSONObject("transfer").has("manifestSha256");confirmation.setEnabled(hasTransfer);confirmation.setAlpha(hasTransfer?1:.45f);if(!ready)body.addView(label(s("wf_missing"),15,true));}
    private void export(boolean local){work(()->{OrderDossier current=OrderDossier.load(this,orderId);OrderBundle bundle=OrderBundle.prepare(this,current,words);OrderTransfer.awaitManualReceipt(current,bundle);exportFile=bundle.zip;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;if(local)saveZip.launch(exportFile.getName());else{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",exportFile);startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),s("share")));}});});}
    private void files(JSONArray files){if(files==null)return;List<JSONObject> items=new ArrayList<>();List<String> labels=new ArrayList<>();for(int i=0;i<files.length();i++){JSONObject file=files.optJSONObject(i);String path=file.optString("path");if(path.endsWith(".json"))continue;items.add(file);labels.add((items.size())+" · "+path.substring(path.lastIndexOf('/')+1));}new android.app.AlertDialog.Builder(this).setTitle(s("wf_originals")).setItems(labels.toArray(new String[0]),(d,n)->open(items.get(n))).show();}
    private void open(JSONObject file){work(()->{OrderDossier current=OrderDossier.load(this,orderId);current.verify(file);String name=new File(file.getString("path")).getName();File exports=new File(getCacheDir(),"exports");exports.mkdirs();File copy=new File(exports,UUID.randomUUID()+"-"+name);OrderDossier.copy(current.child(file.getString("path")),copy);runOnUiThread(()->{try{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",copy);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,file.optString("mime",OrderTransfer.mime(name))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){error(e);}});});}
    interface Reviewer {void accept(String name);}
    private void reviewer(Reviewer done){EditText input=edit(s("wf_reviewer"),order.data.optString("operator",getPreferences(0).getString("operator","")));android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle(s("wf_reviewer")).setView(input).setPositiveButton(s("done"),null).setNegativeButton(s("back"),null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String name=input.getText().toString().trim();if(name.isEmpty()){input.setError(s("wf_reviewer"));return;}getPreferences(0).edit().putString("operator",name).apply();dialog.dismiss();done.accept(name);}));dialog.show();}
    interface Work {void run()throws Exception;}
    private void work(Work action){if(busy)return;busy=true;if(root!=null){TextView progress=label(s("busy"),15,true);progress.setTag("workflow-busy");root.addView(progress,1);}worker.execute(()->{try{action.run();runOnUiThread(()->{busy=false;refresh();});}catch(Exception e){runOnUiThread(()->{busy=false;error(e);refresh();});}});}
    private void error(Exception error){android.util.Log.e("BMD-order","Order operation failed",error);if(!isFinishing()&&!isDestroyed())Toast.makeText(this,words==null?"BMD":s("wf_error"),Toast.LENGTH_LONG).show();}
    private static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.flush();}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("orderId",orderId);state.putString("evidenceId",evidenceId);state.putString("tab",tab);if(cameraFile!=null)state.putString("cameraFile",cameraFile.getPath());if(exportFile!=null)state.putString("exportFile",exportFile.getPath());super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
