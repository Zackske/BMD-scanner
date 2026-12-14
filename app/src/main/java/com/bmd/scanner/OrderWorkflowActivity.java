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
    private LinearLayout root,body;
    private android.app.Dialog archiveOrderDialog, archivePdfDialog;private boolean busy;private File exportFile,cameraFile;private String importPurpose="evidence";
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
        try(InputStream in=getAssets().open("customer-portal/maps.json")){JSONObject countryMaps=new JSONObject(new String(OrderDossier.read(in,2_000_000),StandardCharsets.UTF_8)).getJSONObject("countries");customers=new CustomerRegister(this,countryMaps).read();}catch(Exception e){error(e);}
        String upload=getIntent().getStringExtra("uploadType");
        if(state==null && upload!=null && Arrays.asList(types()).contains(upload)){
            try{
                order=OrderDossier.load(this,orderId);
                JSONArray items=order.data.getJSONArray("evidence");
                for(int i=items.length()-1;i>=0;i--){
                    JSONObject entry=items.getJSONObject(i);
                    if(upload.equals(entry.optString("type"))){
                        evidenceId=entry.getString("id");
                        break;
                    }
                }
                if(evidenceId.isEmpty())evidenceId=order.newEvidence(upload,"");
                JSONObject item=order.evidence(evidenceId);
                if(!item.has("accepted")&&item.getJSONArray("drafts").length()==0&&
                        (item.optJSONArray("pending")==null||item.getJSONArray("pending").length()==0)){
                    if(OrderRequirements.photoEvidence(upload))documentPhoto();
                    else chooseFiles(false);
                }
            }catch(Exception e){error(e);finish();return;}
        }
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){public void handleOnBackPressed(){if(busy)return;if(getIntent().getBooleanExtra("returnToGuided",false)){finish();return;}if(!evidenceId.isEmpty()){evidenceId="";tab="evidence";refresh();}else if(!orderId.isEmpty()){orderId="";refresh();}else finish();}});refresh();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String s(String key){return words.s(key);}
    private LinearLayout col(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView label(String text,int size,boolean bold){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(ThemeSkin.active.text);v.setTypeface(ReferenceArt.face(this,false,bold?850:550));v.setIncludeFontPadding(false);v.setPadding(dp(8),dp(8),dp(8),dp(8));if(android.os.Build.VERSION.SDK_INT>=29)v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);return v;}
    private void gap(LinearLayout view){view.addView(new View(this),new LinearLayout.LayoutParams(1,dp(10)));}
    private TextView button(String text,String tag,Runnable action){TextView v=label(text,16,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(50));v.setMaxLines(3);v.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);v.setBackground(getIntent().hasExtra("uploadType")
                ?UiArt.card(ThemeSkin.active.top,ThemeSkin.active.bottom,ThemeSkin.active.edge,dp(10))
                :UiArt.raised(ThemeSkin.active.top,ThemeSkin.active.bottom,ThemeSkin.active.accent,dp(16)));v.setTag(tag);v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->{if(busy)return;if(android.animation.ValueAnimator.areAnimatorsEnabled()){v.setScaleX(.97f);v.setScaleY(.97f);v.animate().scaleX(1).scaleY(1).setDuration(180).start();}try{action.run();}catch(Exception e){error(e);}});return v;}
    private void add(String text,String tag,Runnable action){body.addView(button(text,tag,action),new LinearLayout.LayoutParams(-1,-2));gap(body);}
    private void base(String title){base(title,false);}
    private void base(String title,boolean activeList){root=col();root.setPadding(dp(12),0,dp(12),dp(10));FrameLayout shell=new FrameLayout(this);UiArt.Backdrop backdrop=new UiArt.Backdrop(this);if(getIntent().hasExtra("deliveryProfileId")||getIntent().getBooleanExtra("allOrderHistory",false))backdrop.withoutBottomRibbon();if(getIntent().getBooleanExtra("allOrderHistory",false)){
            shell.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    new int[]{0xff301b11,0xff724226,0xff24150e}));
        }else if(activeList){
            shell.setBackground(ThemeSkin.activeOrderBackground());
        }else shell.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        shell.addView(root,new FrameLayout.LayoutParams(-1,-1));ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);MenuHeader header=new MenuHeader(this,title,s("back"),()->getOnBackPressedDispatcher().onBackPressed());root.addView(header,new LinearLayout.LayoutParams(-1,-2));if(order!=null)header.setSubtitle(order.data.optString("customerName").isEmpty()?s("wf_standalone"):order.data.optString("customerName"));body=col();body.setTag("workflow-body");ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));if(android.animation.ValueAnimator.areAnimatorsEnabled()){body.setAlpha(0);body.setTranslationY(dp(8));body.animate().alpha(1).translationY(0).setDuration(650).start();}}
    void refresh(){if(isFinishing()||isDestroyed())return;try{if(orderId.isEmpty()){order=null;listPage();}else{order=OrderDossier.load(this,orderId);if(!evidenceId.isEmpty())evidencePage();else dashboard();}}catch(Exception e){error(e);}}
    private void listPage()throws Exception{
        if(getIntent().getBooleanExtra("allOrderHistory",false)){allOrderHistory();return;}
        if(getIntent().hasExtra("deliveryProfileId")&&customerFilter!=null){customerHistoryTiles();return;}boolean active=getIntent().getBooleanExtra("activeOrders",false);base(s(active?"orders_active_list":"wf_orders"),active);if(!active){add(s("results"),"workflow-legacy",this::legacy);add(s("wf_new_order"),"workflow-new-order",()->identity(null));add(s("wf_start_count")+" · "+s("wf_standalone"),"workflow-standalone",()->create(null));add(s("wf_standalone"),"workflow-standalone-list",()->{customerFilter="";refresh();});if(customerFilter!=null)add(s("wf_all_orders"),"workflow-all-orders",()->{customerFilter=null;refresh();});}
        List<OrderDossier> orders=OrderDossier.list(this,customerFilter);
        if(active) {
            orders.removeIf(item -> item.data.has("mergedInto") || (!item.inHistory()&&!item.data.has("picklist")));
            orders.sort(Comparator.comparingLong((OrderDossier item)->item.data.optLong("created"))
                    .thenComparing(item->item.data.optString("id")));
            List<OrderDossier> local=new ArrayList<>(orders);
            orders.removeIf(OrderDossier::inHistory);
            Collections.reverse(orders);
            int unavailable=OrderDossier.unavailable(this).size();
            if(unavailable>0)body.addView(label(s("wf_error")+" · "+unavailable,14,false));
            if(orders.isEmpty() && unavailable==0) {
                TextView empty=label(s("no_active_orders"),20,true);
                empty.setGravity(Gravity.CENTER);
                body.addView(empty);
                return;
            }
            LinearLayout target=body;
            worker.execute(()->{
                try{
                    Map<String,Integer> numbers=activeNumbers(ArchivedOrderHistory.list(this),local);
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing()||body!=target)return;
                        try{activeTiles(orders,numbers);}catch(Exception e){error(e);}
                    });
                }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&target==body)error(e);});}
            });
            return;
        }
        EditText search=edit(s("wf_reference"),"");
        search.setTag("workflow-search");
        body.addView(search);
        LinearLayout rows=col();
        body.addView(rows);
        int unavailable=OrderDossier.unavailable(this).size();if(unavailable>0)body.addView(label(s("wf_error")+" · "+unavailable,14,false));Runnable render=()->{rows.removeAllViews();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);for(OrderDossier item:orders){if(item.data.has("mergedInto"))continue;String caption=GuidedChecks.title(item,words)+"\n"+(item.data.optString("customerName").isEmpty()?s("wf_standalone"):item.data.optString("customerName"))+" · "+s(item.data.optBoolean("countConfirmed")?"wf_count_confirmed":"wf_open");
            if(!caption.toLowerCase(Locale.ROOT).contains(q))continue;
            rows.addView(button(caption,"workflow-order-"+item.data.optString("id"),()->{if(item.data.optBoolean("guided")){openGuidedOrder(item);}else{orderId=item.data.optString("id");evidenceId="";refresh();}}));gap(rows);}};search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){render.run();}public void afterTextChanged(Editable e){}});render.run();
    }
    private String archiveText(String english,String dutch){
        return "nl".equals(Locale.forLanguageTag(language).getLanguage())?dutch:english;
    }

    // Older scans can predate the register import. Resolve tile presentation only, never reassign the order.
    private JSONObject activeTileCustomer(JSONObject data){
        JSONObject owner=CustomerIdentity.owner(customers,data.optString("customerId"));
        if(owner!=null)return owner;
        String name=data.optString("customerName").trim();
        if(name.isEmpty())return null;
        for(int i=0;i<customers.length();i++){
            JSONObject row=customers.optJSONObject(i);
            if(row==null||(!name.equalsIgnoreCase(row.optString("displayName").trim())
                    &&!name.equalsIgnoreCase(row.optString("name").trim())))continue;
            if(owner!=null)return null;
            owner=row;
        }
        return owner;
    }

    private static final java.util.regex.Pattern PORTAL_NUMBER=java.util.regex.Pattern.compile("^(\\d{1,8})\\]");
    static Map<String,Integer> historyCounters(List<JSONObject> archive){
        Map<String,Integer> totals=new HashMap<>(),highest=new HashMap<>();
        for(JSONObject entry:archive){
            String key=entry.optString("customerId")+"/"+entry.optString("profileId");
            totals.merge(key,1,Integer::sum);
            String path=entry.optString("reference");
            java.util.regex.Matcher m=PORTAL_NUMBER.matcher(path.substring(path.lastIndexOf('/')+1));
            if(m.find())highest.merge(key,Integer.parseInt(m.group(1)),Math::max);
        }
        highest.forEach((key,n)->totals.merge(key,n,Math::max));
        return totals;
    }

    private Map<String,Integer> activeNumbers(List<JSONObject> archive,List<OrderDossier> local){
        Map<String,Integer> counters=historyCounters(archive),numbers=new HashMap<>();
        // Count archived local dossiers as well so completing an order doesn't reuse its number.
        for(OrderDossier item:local){
            JSONObject data=item.data,owner=activeTileCustomer(data);
            String customer=owner==null?data.optString("customerId"):owner.optString("id");
            if(customer.isEmpty())customer="name:"+data.optString("customerName").trim().toLowerCase(Locale.ROOT);
            String profile=data.optString("deliveryProfileId");
            if(owner!=null&&!data.has("deliveryProfileId"))
                profile=CustomerIdentity.forOrder(owner,data).optString("deliveryProfileId");
            numbers.put(data.optString("id"),counters.merge(customer+"/"+profile,1,Integer::sum));
        }
        return numbers;
    }

    private void activeTiles(List<OrderDossier> orders,Map<String,Integer> numbers)throws Exception{
        JSONObject maps;
        try(InputStream input=getAssets().open("customer-portal/maps.json")){
            maps=new JSONObject(CustomerRegister.readText(input)).getJSONObject("countries");
        }
        LinearLayout row=null;
        for(int i=0;i<orders.size();i++){
            OrderDossier item=orders.get(i);
            JSONObject data=item.data;
            JSONObject owner=activeTileCustomer(data);
            JSONObject destination=owner;
            try{destination=CustomerIdentity.forOrder(owner,data);}
            catch(IllegalArgumentException obsolete){ /* Keep a removed delivery profile accessible. */ }
            String country=destination==null?data.optString("country"):destination.optString("country");
            String name=data.optString("customerName").trim();
            if(name.isEmpty()&&destination!=null)name=CustomerIdentity.label(destination);
            if(name.isEmpty())name=s("picklist_control");
            String status=data.optString("packingDate");
            if(status.isEmpty())status=s("order_in_progress");
            else status=java.time.LocalDate.parse(status).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"));
            android.graphics.Bitmap flag=archiveFlag(country);
            LinearLayout tile=orderTileFrame(numbers.get(data.optString("id"))+"] "+status,null,archiveColours(country),()->{
                if(item.data.optBoolean("guided"))openGuidedOrder(item);
                else {orderId=data.optString("id");evidenceId="";refresh();}
            });
            tile.setTag("workflow-order-"+data.optString("id"));
            JSONObject map=maps.optJSONObject(country);
            if(map!=null&&flag!=null){
                ImageView icon=new ImageView(this);
                icon.setImageBitmap(countryIcon(map.optString("outline"),flag));
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.setPadding(0,dp(3),0,dp(5));
                tile.addView(icon,new LinearLayout.LayoutParams(-1,dp(67)));
            }
            LinearLayout info=orderTileInset(tile);
            ((android.graphics.drawable.GradientDrawable)info.getBackground()).setColor(0xff093729);
            info.setGravity(Gravity.CENTER);
            activeLine(info,name,18,Color.WHITE,2);
            addOrderDivider(info,0xff76dca7);
            activeLine(info,s("wf_order")+" · "+data.optString("reference"),13,Color.rgb(216,235,247),1);
            int expected=item.rows().stream().mapToInt(p->p.quantity).sum();
            int scanned=item.counts().count();
            activeLine(info,scanned+" / "+expected+" "+s("pl_products"),12,
                    data.optBoolean("countConfirmed")?0xff72e8c5:0xffffd166,1);
            if(i%2==0){
                row=new LinearLayout(this);
                body.addView(row,new LinearLayout.LayoutParams(-1,-2));
                gap(body);
            }
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(230),1);
            if(i%2==0)cell.setMarginEnd(dp(10));
            row.addView(tile,cell);
        }
        if(orders.size()%2==1)row.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
    }

    private void activeLine(LinearLayout parent,String text,int size,int colour,int lines){
        TextView line=label(text,size,true);
        line.setPadding(dp(2),0,dp(2),0);
        line.setGravity(Gravity.CENTER);
        line.setTextColor(colour);
        line.setMaxLines(lines);
        line.setEllipsize(TextUtils.TruncateAt.END);
        line.setAutoSizeTextTypeUniformWithConfiguration(9,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        parent.addView(line,new LinearLayout.LayoutParams(-1,0,lines));
    }

    private android.graphics.Bitmap countryIcon(String outline,android.graphics.Bitmap flag){
        android.graphics.Path shape=androidx.core.graphics.PathParser.createPathFromPathData(outline);
        if(shape==null||shape.isEmpty())return null;
        android.graphics.RectF bounds=new android.graphics.RectF();
        shape.computeBounds(bounds,true);
        int width=dp(114),height=dp(58);
        // Leave room for the outline and shadow on both order screens.
        int inset=dp(4);
        android.graphics.RectF frame=new android.graphics.RectF(inset,inset,width-inset,height-inset);
        android.graphics.Matrix fit=new android.graphics.Matrix();
        fit.setRectToRect(bounds,frame,android.graphics.Matrix.ScaleToFit.CENTER);
        shape.transform(fit);
        shape.computeBounds(bounds,true);
        android.graphics.Bitmap icon=android.graphics.Bitmap.createBitmap(width,height,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(icon);
        android.graphics.Paint paint=new android.graphics.Paint(3);
        paint.setColor(Color.WHITE);
        paint.setStyle(android.graphics.Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.6f));
        paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        paint.setShadowLayer(dp(2),0,dp(1),0xaa00152a);
        canvas.drawPath(shape,paint);
        paint.clearShadowLayer();
        paint.setStyle(android.graphics.Paint.Style.FILL);
        android.graphics.BitmapShader fill=new android.graphics.BitmapShader(flag,android.graphics.Shader.TileMode.CLAMP,android.graphics.Shader.TileMode.CLAMP);
        fit.setRectToRect(new android.graphics.RectF(0,0,flag.getWidth(),flag.getHeight()),bounds,android.graphics.Matrix.ScaleToFit.FILL);
        fill.setLocalMatrix(fit);
        paint.setShader(fill);
        canvas.drawPath(shape,paint);
        return icon;
    }

    static final class HistoryRow {
        final String date, caption, id, number;
        final HistoryArt art;
        final Runnable open;
        HistoryRow(String date,String caption,String id,String number,HistoryArt art,Runnable open){
            this.number=number;this.art=art;
            this.date=date;this.caption=caption;this.id=id;this.open=open;
        }
    }

    static String historyDate(JSONObject data){
        String packed=data.optString("packingDate");
        if(!packed.isEmpty())return packed;
        JSONObject pick=data.optJSONObject("picklist");
        long time=pick==null?0:pick.optLong("time");
        return time>0?java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                :data.optString("createdDate");
    }

    private void allOrderHistory(){
        base(s("historical_orders"));
        LinearLayout target=body;
        worker.execute(()->{
            try{
                List<HistoryRow> rows=new ArrayList<>();
                Map<String,JSONObject> owners=new HashMap<>();
                for(int i=0;i<customers.length();i++){
                    JSONObject owner=customers.getJSONObject(i);
                    for(String id:CustomerIdentity.ids(owner))owners.put(id,owner);
                }
                JSONObject maps;
                try(InputStream input=getAssets().open("customer-portal/maps.json")){
                    maps=new JSONObject(CustomerRegister.readText(input)).getJSONObject("countries");
                }
                Map<String,HistoryArt> artwork=new HashMap<>();
                List<JSONObject> archive=ArchivedOrderHistory.list(this);
                Map<String,Integer> positions=new HashMap<>();
                for(int index=archive.size()-1;index>=0;index--){
                    JSONObject item=archive.get(index);
                    String cid=item.getString("customerId");
                    JSONObject owner=owners.get(cid);
                    String profile=item.optString("profileId");
                    String key=item.getString("reference");
                    String title=key.substring(key.lastIndexOf('/')+1);
                    JSONObject delivery=owner;
                    if(owner!=null&&!profile.isEmpty()){
                        try{delivery=CustomerIdentity.profile(owner,profile);}
                        catch(IllegalArgumentException obsolete){ /* Use the registered parent. */ }
                    }
                    JSONObject destination=delivery;
                    String customer=destination==null?cid:CustomerIdentity.label(destination);
                    List<String> numbers=new ArrayList<>();
                    JSONArray orders=item.optJSONArray("shipmentOrders");
                    for(int i=0;orders!=null&&i<orders.length();i++)numbers.add(orders.optString(i).replace(".",""));
                    if(numbers.isEmpty()){
                        JSONArray invoices=item.optJSONArray("invoices");
                        for(int i=0;invoices!=null&&i<invoices.length();i++)numbers.add("Invoice "+invoices.optString(i));
                    }
                    String caption=customer+"\n"+(orders!=null&&orders.length()>0?s("wf_order")+" · ":"")+String.join(" · ",numbers);
                    String country=destination==null?"":destination.optString("country");
                    HistoryArt art=artwork.computeIfAbsent(country,c->new HistoryArt(c,maps));
                    int position=positions.merge(cid+"/"+profile,1,Integer::sum);
                    java.util.regex.Matcher m=PORTAL_NUMBER.matcher(title);
                    String number=m.find()?m.group(1):String.valueOf(position);
                    rows.add(new HistoryRow(item.getString("date"),caption,item.getString("id"),number,art,()->{
                        List<java.util.regex.Pattern> names=owner==null?Collections.emptyList():archiveCustomerNames(owner,destination);
                        showArchiveDocuments(item,title,customer,names);
                    }));
                }
                Collections.reverse(rows);
                List<OrderDossier> local=OrderDossier.list(this,null);
                local.removeIf(item->item.data.has("mergedInto")||(!item.inHistory()&&!item.data.has("picklist")));
                local.sort(Comparator.comparingLong((OrderDossier item)->item.data.optLong("created"))
                        .thenComparing(item->item.data.optString("id")));
                Map<String,Integer> numbers=activeNumbers(archive,local);
                Collections.reverse(local);
                for(OrderDossier item:local){
                    JSONObject data=item.data;
                    if(data.has("mergedInto")||(!item.inHistory()&&!(data.has("picklist")&&data.optBoolean("countConfirmed"))))continue;
                    String customer=data.optString("customerName").trim();
                    JSONObject destination=activeTileCustomer(data);
                    try{destination=CustomerIdentity.forOrder(destination,data);}
                    catch(IllegalArgumentException obsolete){ /* Use the registered parent. */ }
                    String country=destination==null?data.optString("country"):destination.optString("country");
                    HistoryArt art=artwork.computeIfAbsent(country,c->new HistoryArt(c,maps));
                    String caption=(customer.isEmpty()?s("picklist_control"):customer)+"\n"+s("wf_order")+" · "+data.optString("reference");
                    if(!item.inHistory())caption+=" · "+s("order_in_progress");
                    rows.add(new HistoryRow(historyDate(data),caption,data.getString("id"),String.valueOf(numbers.get(data.getString("id"))),art,()->{
                        if(data.optBoolean("guided"))openGuidedOrder(item);
                        else {orderId=data.optString("id");refresh();}
                    }));
                }
                rows.sort(Comparator.comparing((HistoryRow r)->r.date).reversed());
                runOnUiThread(()->{
                    if(!isFinishing()&&!isDestroyed()&&target==body)displayHistory(rows);
                });
            }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&target==body)error(e);});}
        });
    }

    private final class HistoryArt {
        final int[] colours;
        final android.graphics.Bitmap icon;
        HistoryArt(String country,JSONObject maps){
            colours=archiveColours(country);
            JSONObject map=maps.optJSONObject(country);
            android.graphics.Bitmap flag=archiveFlag(country);
            icon=map==null||flag==null?null:countryIcon(map.optString("outline"),flag);
        }
    }

    private final class HistoryCard extends LinearLayout {
        final TextView badge=orderBadge(""),date=label("",14,true),name=label("",17,true),detail=label("",13,true);
        final ImageView map=new ImageView(OrderWorkflowActivity.this);
        final android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
        HistoryCard(){
            super(OrderWorkflowActivity.this);
            setOrientation(HORIZONTAL);
            setPadding(dp(8),dp(7),dp(7),dp(7));
            setLayoutParams(new AbsListView.LayoutParams(-1,dp(88)));
            surface.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR);
            surface.setCornerRadius(dp(20));
            surface.setStroke(dp(1),Color.rgb(211,226,238));
            setBackground(surface);
            LinearLayout left=col(),head=new LinearLayout(getContext());
            left.setPadding(0,0,dp(6),0);
            addView(left,new LinearLayout.LayoutParams(0,-1,40));
            head.setGravity(Gravity.CENTER_VERTICAL);
            left.addView(head,new LinearLayout.LayoutParams(-1,dp(25)));
            head.addView(badge,new LinearLayout.LayoutParams(dp(23),dp(23)));
            configure(date,14,Color.rgb(13,28,48));
            head.addView(date,new LinearLayout.LayoutParams(0,-1,1));
            map.setScaleType(ImageView.ScaleType.FIT_CENTER);
            map.setPadding(0,dp(3),0,0);
            left.addView(map,new LinearLayout.LayoutParams(-1,0,1));
            LinearLayout info=orderTileInset(this);
            info.setLayoutParams(new LinearLayout.LayoutParams(0,-1,60));
            configure(name,17,Color.WHITE);
            configure(detail,13,0xffffdda6);
            info.addView(name,new LinearLayout.LayoutParams(-1,0,1));
            addOrderDivider(info,0xffe6ad68);
            info.addView(detail,new LinearLayout.LayoutParams(-1,0,1));
        }
        private void configure(TextView text,int size,int colour){
            text.setGravity(Gravity.CENTER);
            text.setMaxLines(1);
            text.setPadding(dp(2),0,dp(2),0);
            text.setTextColor(colour);
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setAutoSizeTextTypeUniformWithConfiguration(9,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        void bind(HistoryRow entry){
            surface.setColors(entry.art.colours);
            map.setImageBitmap(entry.art.icon);
            badge.setText(entry.number);
            date.setText(entry.date.isEmpty()?s("order_in_progress"):java.time.LocalDate.parse(entry.date)
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")));
            String[] parts=entry.caption.split("\n",2);
            name.setText(parts[0]);
            detail.setText(parts.length>1?parts[1]:"");
            setTag("history-order-"+entry.id);
        }
    }

    private void displayHistory(List<HistoryRow> rows){
        if(rows.isEmpty()){
            TextView empty=label(s("orders_empty_history"),18,true);
            empty.setTag("history-empty");
            body.addView(empty);
            return;
        }
        root.removeViewAt(root.getChildCount()-1);
        ListView list=new ListView(this);
        list.setTag("all-order-history");
        list.setDivider(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(9));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return rows.size();}
            public HistoryRow getItem(int i){return rows.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                HistoryRow entry=getItem(i);
                HistoryCard view=recycled==null?new HistoryCard():(HistoryCard)recycled;
                view.bind(entry);
                return view;
            }
        });
        list.setOnItemClickListener((parent,view,index,id)->rows.get(index).open.run());
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    }

    private void customerHistoryTiles()throws Exception{
        base(s("wf_orders"));
        JSONObject customer=CustomerIdentity.owner(customers,customerFilter);
        if(customer==null)return;
        String profile=getIntent().getStringExtra("deliveryProfileId");
        JSONObject delivery=CustomerIdentity.profile(customer,profile);
        body.addView(label(CustomerIdentity.label(delivery),18,true));
        String archiveId=getIntent().getStringExtra("archiveId");
        for(OrderDossier item:OrderDossier.list(this,customerFilter)){
            if(!item.inHistory()||item.data.has("mergedInto")||!Objects.equals(profile,item.data.optString("deliveryProfileId")))continue;
            String id=item.data.optString("id");
            if(id.equals(archiveId)){
                startActivity(guidedOrderIntent(item));
                finish();
                return;
            }
            if(archiveId==null)add(GuidedChecks.title(item,words),"workflow-local-history-"+id,()->openGuidedOrder(item));
        }
        String country=delivery.optString("country",customer.optString("country"));
        int[] colours=archiveColours(country);
        android.graphics.Bitmap flag=archiveFlag(country);
        List<java.util.regex.Pattern> names=archiveCustomerNames(customer,delivery);
        int count=0;
        LinearLayout row=null;
        for(JSONObject item:ArchivedOrderHistory.list(this)){
            if(!customerFilter.equals(item.getString("customerId")))continue;
            if(profile!=null&&!profile.equals(item.getString("profileId")))continue;
            String reference=item.getString("reference");
            String title=reference.substring(reference.lastIndexOf('/')+1);
            if(archiveId!=null){
                if(!archiveId.equals(item.getString("id")))continue;
                showArchiveDocuments(item,title,CustomerIdentity.label(delivery),names);
                archiveOrderDialog.setOnDismissListener(dialog->finish());
                return;
            }
            if(count%2==0){
                row=new LinearLayout(this);
                body.addView(row,new LinearLayout.LayoutParams(-1,-2));
                gap(body);
            }
            View tile=archiveTile(item,title,flag,colours,names,()->showArchiveDocuments(item,title,CustomerIdentity.label(delivery),names));
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(230),1);
            if(count%2==0)cell.setMarginEnd(dp(10));
            row.addView(tile,cell);
            count++;
        }
        if(count%2!=0)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        if(count==0&&body.getChildCount()==1)body.addView(label(archiveText("No archived orders for this customer.","Geen gearchiveerde orders voor deze klant."),15,false));
    }

    private void openGuidedOrder(OrderDossier item){
        child.launch(guidedOrderIntent(item));
    }

    private Intent guidedOrderIntent(OrderDossier item){
        return new Intent(this,GuidedControlActivity.class).putExtra("language",language)
                .putExtra("orderId",item.data.optString("id")).putExtra("showChecklist",true);
    }

    private void addArchiveAction()throws Exception{
        if(!order.data.optBoolean("guided")||order.inHistory())return;
        add(s("archive_active_order"),"workflow-archive-active",()->work(()->{
            OrderDossier current=OrderDossier.load(this,orderId);
            if(!current.readyToArchive())throw new IOException("Order incomplete");
            current.data.put("archivedRevision",current.data.getInt("revision"));
            current.save(false,false);
        }));
        View archive=body.findViewWithTag("workflow-archive-active");
        boolean ready=order.readyToArchive();
        archive.setEnabled(ready);
        archive.setAlpha(ready?1:.45f);
    }

    private int[] archiveColours(String country){
        try(InputStream input=getAssets().open("customer-portal/order-colours.json")){
            JSONArray palette=new JSONObject(new String(OrderDossier.read(input,20000),StandardCharsets.UTF_8)).getJSONArray(country);
            int[] colours=new int[3];
            for(int i=0;i<colours.length;i++){
                String hex=palette.getString(i);
                if(hex.length()==4)hex="#"+hex.charAt(1)+hex.substring(1,3)+hex.substring(2,4)+hex.charAt(3);
                colours[i]=Color.parseColor(hex);
            }
            return colours;
        }catch(Exception missing){
            return new int[]{ThemeSkin.active.accent,ThemeSkin.active.top,ThemeSkin.active.bottom};
        }
    }

    static List<java.util.regex.Pattern> archiveCustomerNames(JSONObject owner,JSONObject delivery){
        Set<String> names=new LinkedHashSet<>();
        for(JSONObject customer:new JSONObject[]{owner,delivery}){
            for(String key:new String[]{"name","displayName","company","profileTitle"}){
                String name=customer.optString(key).trim();
                if(name.length()>=3)names.add(name);
            }
        }
        List<String> sorted=new ArrayList<>(names);
        sorted.sort(Comparator.comparingInt(String::length).reversed());
        List<java.util.regex.Pattern> patterns=new ArrayList<>();
        for(String name:sorted){
            String[] words=name.split("[^\\p{L}\\p{N}]+");
            List<String> tokens=new ArrayList<>();
            for(String word:words)if(!word.isEmpty())tokens.add(java.util.regex.Pattern.quote(word));
            if(!tokens.isEmpty())patterns.add(java.util.regex.Pattern.compile(
                    "(?iu)(?<![\\p{L}\\p{N}])"+String.join("[^\\p{L}\\p{N}]+",tokens)+"(?![\\p{L}\\p{N}])"));
        }
        return patterns;
    }

    static String documentName(String name,List<java.util.regex.Pattern> customerNames){
        String title=new File(name).getName().replaceFirst("(?i)\\.pdf$","");
        for(java.util.regex.Pattern customer:customerNames)title=customer.matcher(title).replaceAll("");
        title=title.replaceAll("\\(\\s*\\)|\\[\\s*\\]","")
                .replaceAll("\\s*[-–—_]\\s*(?:[-–—_]\\s*)+"," - ")
                .replaceAll("^[\\s_–—-]+|[\\s_–—-]+$","").replaceAll("\\s{2,}"," ");
        return title.isEmpty()?"PDF":title;
    }

    private static final java.util.regex.Pattern REFERENCE_DATE=java.util.regex.Pattern.compile(
            "(?<![0-9])(?:[0-9]{1,2}[./-][0-9]{1,2}[./-][0-9]{2,4}|[0-9]{4}-[0-9]{2}-[0-9]{2})(?![0-9])");

    private String customerReferences(JSONObject item){
        Set<String> dates=new LinkedHashSet<>();
        for(String key:new String[]{"invoiceReferences","customerReferences"}){
            JSONArray references=item.optJSONArray(key);
            Set<String> numbers=new LinkedHashSet<>();
            for(int i=0;references!=null&&i<references.length();i++){
                String value=references.optString(i);
                String number=REFERENCE_DATE.matcher(value).replaceAll("")
                        .replaceAll("(?i)\\s*(?:e-?mail|\\bdt\\.?|\\bdate\\b|\\bdated\\b).*$","")
                        .replaceFirst("(?i)^\\s*PO\\s*(?:No\\.?\\s*)?(?=BM\\b)","")
                        .replaceAll("[\\s,;:.]+$","").trim();
                if(number.matches(".*[0-9].*"))numbers.add(number.replaceAll("(?i)\\b(No|Nr)\\.\\s*(?=\\d)","$1 "));
                else if(REFERENCE_DATE.matcher(value).find())dates.add(value);
            }
            if(!numbers.isEmpty())return String.join("\n",numbers);
        }
        if(!dates.isEmpty())return String.join("\n",dates);
        JSONArray invoices=item.optJSONArray("invoices");
        if(invoices!=null&&invoices.length()>0){
            List<String> numbers=new ArrayList<>();
            for(int i=0;i<invoices.length();i++)numbers.add("Invoice "+invoices.optString(i));
            return String.join("\n",numbers);
        }
        return "Date "+item.optString("date");
    }

    static String archiveDocumentPreview(String title){
        if(title.length()<=25)return title;
        java.util.regex.Matcher numbers=java.util.regex.Pattern.compile(
                "\\p{L}*[0-9]+(?:[./-][0-9]+)*[\\p{L}0-9]*").matcher(title);
        List<String> identifiers=new ArrayList<>();
        int first=-1;
        while(numbers.find()){
            if(first<0)first=numbers.start();
            identifiers.add(numbers.group());
        }
        if(identifiers.isEmpty())return title;
        String prefix=title.substring(0,first).trim().replaceFirst("[\\s_–—-]+$","");
        if(prefix.length()>18)prefix=prefix.substring(0,18).trim()+"…";
        String shortTitle=(prefix.isEmpty()?"":prefix+" ")+String.join(" ",identifiers);
        return (shortTitle.length()<title.length()||prefix.endsWith("…"))?shortTitle: title;
    }

    private void addOrderColumn(LinearLayout row,String heading,String value,boolean expand){
        LinearLayout column=col();
        column.setPadding(dp(4),0,dp(4),dp(3));
        TextView title=label(heading,9,true);
        title.setTextColor(Color.rgb(38,61,86));
        title.setPadding(0,0,0,0);
        column.addView(title);
        addOrderDivider(column,Color.rgb(16,39,66),dp(24),0);
        float textWidth=title.getPaint().measureText(heading);
        for(String reference:value.split("\\n")){
            TextView text=archivePreviewLine(reference,true);
            text.setTextColor(Color.rgb(13,28,48));
            text.setPadding(0,0,0,0);
            column.addView(text,new LinearLayout.LayoutParams(-1,-2));
            if(!expand)textWidth=Math.max(textWidth,text.getPaint().measureText(reference));
        }
        int width=(int)Math.ceil(textWidth)+column.getPaddingLeft()+column.getPaddingRight()+dp(1);
        row.addView(column,new LinearLayout.LayoutParams(expand?0:width,-2,expand?1:0));
    }

    private TextView archivePreviewLine(String value,boolean bold){
        TextView text=label(value.replaceAll("\\R"," "),10,bold);
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setAutoSizeTextTypeUniformWithConfiguration(9,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        return text;
    }

    private android.graphics.Bitmap archiveFlag(String country){
        String path="customer-portal/images/art-flags-"+country.toLowerCase(Locale.ROOT);
        for(String extension:new String[]{".webp","-native.png"}){
            try(InputStream input=getAssets().open(path+extension)){
                return android.graphics.BitmapFactory.decodeStream(input);
            }catch(IOException missing){}
        }
        return null;
    }

    private TextView orderBadge(String value){
        TextView number=label(value,11,true);
        number.setGravity(Gravity.CENTER);
        number.setPadding(0,0,0,0);
        number.setMaxLines(1);
        number.setAutoSizeTextTypeUniformWithConfiguration(7,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        number.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable badge=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.rgb(44,69,91),Color.rgb(6,24,42)});
        badge.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        badge.setStroke(dp(1.5f),Color.rgb(204,222,237));
        number.setBackground(badge);
        number.setElevation(dp(2));
        return number;
    }

    private LinearLayout orderTileFrame(String title,android.graphics.Bitmap flag,int[] colours,Runnable action){
        LinearLayout tile=col();
        tile.setPadding(dp(9),dp(8),dp(9),dp(9));
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,colours);
        surface.setCornerRadius(dp(24));
        surface.setStroke(dp(1),Color.rgb(211,226,238));
        tile.setBackground(surface);
        tile.setElevation(dp(4));
        tile.setTag("workflow-archive-tile");
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setOnClickListener(v->action.run());
        LinearLayout top=new LinearLayout(this);
        top.setGravity(Gravity.TOP);
        LinearLayout caption=col();
        LinearLayout dateRow=new LinearLayout(this);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        caption.addView(dateRow);
        java.util.regex.Matcher numbered=java.util.regex.Pattern.compile("^(\\d+)\\]\\s*(.*)$").matcher(title);
        String dateText=title;
        if(numbered.matches()){
            TextView number=orderBadge(numbered.group(1));
            dateRow.addView(number,new LinearLayout.LayoutParams(dp(23),dp(23)));
            dateText=numbered.group(2);
        }
        TextView date=label(dateText,15,true);
        date.setMaxLines(1);
        date.setGravity(Gravity.CENTER_VERTICAL);
        date.setPadding(dp(6),0,dp(2),0);
        date.setAutoSizeTextTypeUniformWithConfiguration(9,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        date.setTextColor(Color.rgb(13,28,48));
        dateRow.addView(date,new LinearLayout.LayoutParams(0,dp(25),1));
        top.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        if(flag!=null){
            ImageView image=new ImageView(this);
            image.setImageBitmap(flag);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams flagSize=new LinearLayout.LayoutParams(dp(27.9f),dp(20.7f));
            flagSize.topMargin=(dp(25)-flagSize.height)/2;
            top.addView(image,flagSize);
        }
        tile.addView(top);
        addOrderDivider(tile,Color.rgb(16,39,66));
        return tile;
    }

    private LinearLayout orderTileInset(LinearLayout tile){
        LinearLayout details=col();
        details.setPadding(dp(4),dp(5),dp(4),dp(5));
        android.graphics.drawable.GradientDrawable inset=new android.graphics.drawable.GradientDrawable();
        inset.setColor(tile instanceof HistoryCard?0xff402416:Color.rgb(21,38,61));inset.setCornerRadius(dp(14));details.setBackground(inset);
        tile.addView(details,new LinearLayout.LayoutParams(-1,0,1));
        return details;
    }

    private View archiveTile(JSONObject item,String title,android.graphics.Bitmap flag,int[] colours,
            List<java.util.regex.Pattern> customerNames,Runnable action){
        LinearLayout tile=orderTileFrame(title,flag,colours,action);
        LinearLayout references=new LinearLayout(this);
        List<String> numbers=new ArrayList<>();
        JSONArray shipmentOrders=item.optJSONArray("shipmentOrders");
        for(int i=0;shipmentOrders!=null&&i<shipmentOrders.length();i++){
            String number=shipmentOrders.optString(i).replace(".","");
            if(number.matches("[0-9]{5,}"))numbers.add(number);
        }
        addOrderColumn(references,"Order(s)",numbers.isEmpty()?"—":String.join("\n",numbers),false);
        View separator=new View(this);
        separator.setBackgroundColor(Color.argb(75,16,39,66));
        references.addView(separator,new LinearLayout.LayoutParams(dp(1),-1));
        addOrderColumn(references,"Ref(s)",customerReferences(item),true);
        tile.addView(references);

        LinearLayout details=orderTileInset(tile);
        JSONArray files=item.optJSONArray("files");
        List<TextView> names=new ArrayList<>();
        for(int i=0;files!=null&&i<files.length();i++){
            JSONObject file=files.optJSONObject(i);
            if(file==null)continue;
            TextView name=archivePreviewLine(archiveDocumentPreview(documentName(file.optString("name"),customerNames)),false);
            name.setTextColor(Color.rgb(217,235,247));
            name.setPadding(dp(6),dp(2),dp(6),dp(2));
            name.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
            names.add(name);
        }
        TextView remaining=label("",10,true);
        remaining.setTextColor(Color.WHITE);
        remaining.setMaxLines(1);
        remaining.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        remaining.setPadding(dp(6),dp(2),dp(6),dp(2));
        details.addOnLayoutChangeListener((view,left,topEdge,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
            if(right-left==oldRight-oldLeft&&bottom-topEdge==oldBottom-oldTop)return;
            details.post(()->fitArchiveDocuments(details,names,remaining));
        });
        return tile;
    }

    private void fitArchiveDocuments(LinearLayout details,List<TextView> names,TextView remaining){
        int width=details.getWidth()-details.getPaddingLeft()-details.getPaddingRight();
        int height=details.getHeight()-details.getPaddingTop()-details.getPaddingBottom();
        if(width<=0||height<=0)return;
        int exactWidth=View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY);
        int unconstrained=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        int visible=0,used=0;
        for(TextView name:names){
            name.measure(exactWidth,unconstrained);
            if(used+name.getMeasuredHeight()>height)break;
            used+=name.getMeasuredHeight();
            visible++;
        }
        if(visible<names.size()){
            remaining.setText("+"+names.size());
            remaining.measure(exactWidth,unconstrained);
            while(visible>0&&used+remaining.getMeasuredHeight()>height){
                used-=names.get(--visible).getMeasuredHeight();
            }
            remaining.setText("+"+(names.size()-visible));
        }
        details.removeAllViews();
        for(int i=0;i<visible;i++)details.addView(names.get(i));
        if(visible<names.size())details.addView(remaining);
    }

    private void addOrderDivider(LinearLayout parent,int colour){
        addOrderDivider(parent,colour,-1,dp(6));
    }

    private void addOrderDivider(LinearLayout parent,int colour,int width,int inset){
        View divider=new View(this);
        android.graphics.drawable.GradientDrawable rule=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{(colour & 0x00ffffff) | 0x78000000,colour & 0x00ffffff});
        rule.setCornerRadius(dp(1));
        divider.setBackground(rule);
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(width,dp(1));
        size.setMarginStart(inset);
        size.setMarginEnd(inset);
        size.topMargin=dp(2);
        size.bottomMargin=dp(4);
        parent.addView(divider,size);
    }

    private android.app.Dialog newArchiveWindow(LinearLayout content){
        android.app.Dialog dialog=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
        FrameLayout shell=new FrameLayout(this);
        shell.addView(new UiArt.Backdrop(this).withoutBottomRibbon(),new FrameLayout.LayoutParams(-1,-1));
        shell.addView(content,new FrameLayout.LayoutParams(-1,-1));
        dialog.setContentView(shell);
        Window window=dialog.getWindow();
        WindowCompat.setDecorFitsSystemWindows(window,false);
        ViewCompat.setOnApplyWindowInsetsListener(content,(v,i)->{
            androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            v.setPadding(in.left,in.top,in.right,in.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        WindowCompat.getInsetsController(window,content).setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(window,content).setAppearanceLightNavigationBars(false);

        dialog.show();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
        ViewCompat.requestApplyInsets(content);
        return dialog;
    }

    private void showArchiveDocuments(JSONObject item,String title,String customer,List<java.util.regex.Pattern> customerNames){
        LinearLayout screen=col();
        MenuHeader header=new MenuHeader(this,s("wf_orders"),s("back"),()->archiveOrderDialog.dismiss());
        header.setPadding(dp(16),dp(8),dp(16),0);
        header.setSubtitle(customer);
        screen.addView(header);
        ScrollView scroll=new ScrollView(this);
        LinearLayout documents=col();
        documents.setPadding(dp(12),0,dp(12),dp(12));
        scroll.addView(documents);
        screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        documents.addView(label(title,18,true));
        String reference=customerReferences(item);
        if(!reference.isEmpty())documents.addView(label(reference,15,false));
        LinearLayout reader=col();
        JSONArray files=item.optJSONArray("files");
        int count=0;
        for(int i=0;files!=null&&i<files.length();i++){
            JSONObject file=files.optJSONObject(i);
            if(file==null||!file.optString("path").endsWith(".pdf"))continue;
            String name=documentName(file.optString("name"),customerNames);
            TextView link=button(name,"workflow-archive-pdf",()->renderArchivePdf(reader,file,name,0,false));
            link.setTextColor(ThemeSkin.active.accent);
            documents.addView(link);
            gap(documents);
            count++;
        }
        if(count==0)documents.addView(label(archiveText("No PDFs for this order.","Geen pdf’s bij deze order."),15,false));
        documents.addView(reader);
        archiveOrderDialog=newArchiveWindow(screen);
    }

    private void showArchivePdf(JSONObject file,String name,int pageIndex){
        LinearLayout screen=col();
        MenuHeader header=new MenuHeader(this,name,s("back"),()->archivePdfDialog.dismiss());
        header.setPadding(dp(16),dp(8),dp(16),0);
        screen.addView(header);
        LinearLayout reader=col();
        screen.addView(reader,new LinearLayout.LayoutParams(-1,0,1));
        archivePdfDialog=newArchiveWindow(screen);
        reader.post(()->renderArchivePdf(reader,file,name,pageIndex,true));
    }

    private void renderArchivePdf(LinearLayout reader,JSONObject file,String name,int pageIndex,boolean fullscreen){
        Object request=new Object();
        reader.setTag(request);
        reader.removeAllViews();
        reader.addView(label(s("busy"),14,false));
        int windowWidth=getWindow().getDecorView().getWidth();
        int width=Math.max(1,Math.min(1400,windowWidth-(fullscreen?0:dp(24))));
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
                    reader.addView(label((fullscreen?"":name+" · ")+(pageIndex+1)+"/"+pages,15,true));
                    LinearLayout navigation=new LinearLayout(this);
                    if(pageIndex>0)navigation.addView(button("‹","workflow-archive-pdf-prev",()->renderArchivePdf(reader,file,name,pageIndex-1,fullscreen)));
                    if(pageIndex+1<pages)navigation.addView(button("›","workflow-archive-pdf-next",()->renderArchivePdf(reader,file,name,pageIndex+1,fullscreen)));
                    if(pages>1)reader.addView(navigation);
                    ImageView preview=new ImageView(this);
                    preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    preview.setContentDescription(name);
                    preview.setImageBitmap(image);
                    if(fullscreen){
                        reader.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
                    }else{
                        preview.setAdjustViewBounds(true);
                        preview.setMaxHeight(dp(350));
                        preview.setFocusable(true);
                        preview.setOnClickListener(v->showArchivePdf(file,name,pageIndex));
                        reader.addView(preview,new LinearLayout.LayoutParams(-1,dp(335)));
                        if(android.animation.ValueAnimator.areAnimatorsEnabled()){

                            preview.setTranslationY(dp(14));
                            preview.animate().translationY(0).setDuration(650).start();
                        }
                        preview.post(()->preview.requestRectangleOnScreen(new android.graphics.Rect(0,0,preview.getWidth(),preview.getHeight()),false));
                    }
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
        base(GuidedChecks.title(order,words));WorkflowCounts counts=order.counts();LinearLayout tabs=new LinearLayout(this);for(String name:new String[]{"count","evidence","transfer"}){TextView b=button(s("wf_"+name),"workflow-tab-"+name,()->{tab=name;refresh();});b.setSelected(tab.equals(name));if(tab.equals(name))b.setTextColor(ThemeSkin.active.accent);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(56),1);p.setMargins(dp(2),0,dp(2),dp(10));tabs.addView(b,p);}root.addView(tabs,1);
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
    private String[] types(){
        List<String> types=new ArrayList<>(OrderRequirements.DOCUMENT_ORDER);
        types.add("customer_invoice");
        if(order!=null&&OrderRequirements.requiredTypes(order.data.optJSONArray("required")).contains("pack_inside"))
            types.addAll(PackingPhotos.slots(order.data));
        else types.addAll(Arrays.asList("closed_box","shipping_label"));
        types.addAll(Arrays.asList("damage","other"));
        return types.toArray(new String[0]);
    }
    String typeName(String type){
        if(type.equals("shipping_label"))return s("wf_shipping_label")+" · "+s("camera");
        return OrderRequirements.documentName(words,type);
    }
    private String requiredName(String type){JSONObject copies=order==null?null:order.data.optJSONObject("requiredCopies");int n=copies==null?0:copies.optInt(type);return (n>0?n+" × ":"")+typeName(type);}
    private void evidenceList()throws Exception{add(s("wf_add_evidence"),"workflow-add-evidence",this::addEvidence);for(String type:PackingPhotos.required(order.data)){boolean done=false;JSONArray es=order.data.getJSONArray("evidence");for(int j=0;j<es.length();j++){JSONObject item=es.getJSONObject(j);if(type.equals(item.getString("type"))&&(item.has("accepted")||item.optBoolean("notApplicable")))done=true;}body.addView(label((done?"✓ ":"○ ")+requiredName(type)+" · "+s("wf_required"),16,true));}
        JSONArray es=order.data.getJSONArray("evidence");for(int i=0;i<es.length();i++){JSONObject item=es.getJSONObject(i);String id=item.getString("id");add(typeName(item.getString("type"))+" · "+s(item.has("accepted")?"saved":"wf_draft"),"workflow-evidence-"+id,()->{evidenceId=id;refresh();});}JSONArray phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);if(p.has("accepted"))add(s("wf_phase")+" "+(i+1)+" · "+s("wf_originals"),"workflow-evidence-phase-"+i,()->files(p.optJSONObject("accepted").optJSONArray("files")));}add(s("wf_checklist_rules"),"workflow-evidence-rules",this::rules);}
    private void addEvidence(){String[] types=types(),labels=new String[types.length];for(int i=0;i<types.length;i++)labels[i]=typeName(types[i]);new android.app.AlertDialog.Builder(this).setTitle(s("wf_document_type")).setItems(labels,(d,n)->{try{JSONArray phases=order.data.getJSONArray("phases");String[] links=new String[phases.length()+1];links[0]=s("wf_order");for(int i=0;i<phases.length();i++)links[i+1]=s("wf_phase")+" "+(i+1);new android.app.AlertDialog.Builder(this).setTitle(s("wf_phase_link")).setItems(links,(a,k)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);evidenceId=current.newEvidence(types[n],k==0?"":current.data.getJSONArray("phases").getJSONObject(k-1).getString("id"));})).show();}catch(Exception e){error(e);}}).show();}
    private void chooseFiles(boolean photo){
        if(photo)imports.launch(new String[]{"image/*","application/pdf"});
        else imports.launch(new String[]{"application/pdf","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document","text/csv"});
    }

    private void evidencePage()throws Exception{JSONObject item=order.evidence(evidenceId);base(typeName(item.getString("type")));if(item.has("accepted")){JSONObject confirmed=item.getJSONObject("accepted");body.addView(label(confirmed.optString("reviewer")+" · "+words.time(confirmed.optLong("time")),14,false));}body.addView(label(order.data.getString("reference")+"\n"+s("wf_draft_help"),15,false));JSONArray pending=item.optJSONArray("pending");if(pending!=null&&pending.length()>0){body.addView(label(s("wf_draft_help"),14,false));add(s("again"),"workflow-evidence-retry",()->work(()->OrderDossier.load(this,orderId).importPending(evidenceId)));add(s("wf_discard"),"workflow-evidence-discard",()->work(()->{OrderDossier current=OrderDossier.load(this,orderId);current.evidence(evidenceId).put("pending",new JSONArray());current.save(true,false);}));}JSONArray drafts=item.getJSONArray("drafts");for(int i=0;i<drafts.length();i++){final int position=i;JSONObject file=drafts.getJSONObject(i);add((i+1)+" · "+s("wf_originals"),"workflow-page-"+i,()->open(file));LinearLayout actions=new LinearLayout(this);actions.addView(button("↑",null,()->movePage(position,-1)),new LinearLayout.LayoutParams(0,dp(44),1));actions.addView(button("↓",null,()->movePage(position,1)),new LinearLayout.LayoutParams(0,dp(44),1));actions.addView(button(s("delete"),null,()->work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONArray next=new JSONArray(),old=current.evidence(evidenceId).getJSONArray("drafts");for(int j=0;j<old.length();j++)if(j!=position)next.put(old.get(j));current.evidence(evidenceId).put("drafts",next);current.save(true,false);})),new LinearLayout.LayoutParams(0,dp(44),1));body.addView(actions);}
        if(item.optString("type").equals("invoice")){add(s("gc_add_invoice"),"workflow-invoice-recognize",()->child.launch(new Intent(this,InvoiceIntakeActivity.class).putExtra("language",language).putExtra("orderId",orderId)));}else {
            boolean photo=OrderRequirements.photoEvidence(item.getString("type"));
            if(photo)add(s("pl_photo"),"workflow-evidence-camera",this::documentPhoto);
            if(!PackingPhotos.isPhoto(item.getString("type")))
                add(s(photo?"pl_pdf":"upload_file"),"workflow-evidence-import",()->chooseFiles(photo));
        }
        if(drafts.length()>0){
            String rule=getIntent().getBooleanExtra("returnToGuided",false) && getIntent().hasExtra("uploadType")
                    ? "" : OrderRequirements.confirmation(this,order.data,item.getString("type"));
            android.widget.CheckBox checked=new android.widget.CheckBox(this);
            if(!rule.isEmpty()){
                checked.setText(s(rule));
                checked.setTextColor(ThemeSkin.active.text);
                checked.setTag("workflow-mark");
                body.addView(checked);
            }
            add(s("wf_confirm_evidence"),"workflow-evidence-confirm",()->{
                if(!rule.isEmpty()&&!checked.isChecked()){checked.setError(s(rule));return;}
                reviewer(who->work(()->{
                    OrderDossier current=OrderDossier.load(this,orderId);
                    current.confirmEvidence(evidenceId,who,rule);
                    if(getIntent().hasExtra("uploadType"))runOnUiThread(this::finish);
                }));
            });
        }
        if(item.has("accepted")){add(s("wf_originals"),"workflow-evidence-original",()->files(item.optJSONObject("accepted").optJSONArray("files")));add(s("pl_edit"),"workflow-evidence-edit",()->work(()->OrderDossier.load(this,orderId).startEvidenceRevision(evidenceId)));}
        JSONObject rules=order.data.optJSONObject("allowNotApplicable");if(rules!=null&&rules.optBoolean(item.getString("type")))add(s("wf_na"),"workflow-na",()->reviewer(who->work(()->OrderDossier.load(this,orderId).notApplicable(evidenceId,who))));}
    private void movePage(int from,int offset){work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONArray pages=current.evidence(evidenceId).getJSONArray("drafts");int to=from+offset;if(to<0||to>=pages.length())return;Object a=pages.get(from),b=pages.get(to);pages.put(from,b).put(to,a);current.save(true,false);});}
    private void documentPhoto(){if(androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){cameraPermission.launch(android.Manifest.permission.CAMERA);return;}try{File dir=new File(getCacheDir(),"exports");dir.mkdirs();cameraFile=new File(dir,"document-"+UUID.randomUUID()+".jpg");photograph.launch(FileProvider.getUriForFile(this,getPackageName()+".provider",cameraFile));}catch(Exception e){error(e);}}
    void importEvidence(List<Uri> uris){work(()->{List<JSONObject> sources=new ArrayList<>();for(Uri uri:uris){String mime=getContentResolver().getType(uri);if(mime==null)throw new IOException("Document type");if(mime.startsWith("image/")&&!OrderRequirements.photoEvidence(order.evidence(evidenceId).getString("type")))throw new IOException("Document required");
            String ext=mime.equals("application/pdf")?".pdf":mime.equals("image/png")?".png":mime.equals("image/webp")?".webp":mime.equals("image/heic")?".heic":mime.equals("image/heif")?".heif":mime.startsWith("image/")?".jpg":mime.contains("spreadsheetml")?".xlsx":mime.contains("wordprocessingml")?".docx":mime.equals("text/csv")?".csv":null;if(ext==null)throw new IOException("Document type");try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ownOrTemporarySource){}sources.add(new JSONObject().put("id",UUID.randomUUID().toString()).put("uri",uri.toString()).put("mime",mime).put("extension",ext));}OrderDossier current=OrderDossier.load(this,orderId);current.queueEvidence(evidenceId,sources);current.importPending(evidenceId);});}
    private void rules(){try{String[] types=types(),labels=new String[types.length];boolean[] selected=new boolean[types.length];Set<String> required=new HashSet<>();JSONArray rs=order.data.getJSONArray("required");for(int i=0;i<rs.length();i++)required.add(rs.getString(i));for(int i=0;i<types.length;i++){labels[i]=typeName(types[i]);selected[i]=required.contains(types[i]);}new android.app.AlertDialog.Builder(this).setTitle(s("wf_required_help")).setMultiChoiceItems(labels,selected,(d,n,on)->selected[n]=on).setPositiveButton(s("done"),(d,n)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONArray next=new JSONArray();for(int i=0;i<types.length;i++)if(selected[i])next.put(types[i]);current.data.put("required",next);current.save(true,false);})).setNeutralButton(s("wf_allow_na"),(d,n)->{boolean[] allowed=new boolean[types.length];new android.app.AlertDialog.Builder(this).setTitle(s("wf_allow_na")).setMultiChoiceItems(labels,allowed,(x,k,on)->allowed[k]=on).setPositiveButton(s("done"),(x,k)->work(()->{OrderDossier current=OrderDossier.load(this,orderId);JSONObject rules=new JSONObject();for(int i=0;i<types.length;i++)rules.put(types[i],allowed[i]);current.data.put("allowNotApplicable",rules);current.save(true,false);})).show();}).setNegativeButton(s("back"),null).show();}catch(Exception e){error(e);}}
    private String transferStatus(){JSONObject transfer=order.data.optJSONObject("transfer");String status=transfer==null?"pending":transfer.optString("status");return s(status.equals("available")?"wf_pc_available":status.equals("awaiting_pc")?"wf_pc_wait":"wf_transfer_wait");}
    private void transferPage()throws Exception{addArchiveAction();body.addView(label(s("wf_pc_help"),15,false));add(s("wf_choose_folder"),"workflow-company-folder",()->companyFolder.launch(OrderTransfer.configured(this)));add(s("wf_transfer"),"workflow-transfer",()->work(()->{OrderDossier current=OrderDossier.load(this,orderId);OrderBundle bundle=OrderBundle.prepare(this,current,words);Uri tree=OrderTransfer.configured(this);if(tree==null)throw new IOException("Choose destination");new OrderTransfer(this,tree).transfer(current,bundle);}));add(s("local_save")+" · ZIP","workflow-save-zip",()->export(true));add(s("share")+" · ZIP","workflow-share-zip",()->export(false));add(s("wf_receipt"),"workflow-pc-receipt",()->receipt.launch(new String[]{"application/json","text/plain"}));boolean ready=order.data.optBoolean("countConfirmed")&&order.canConfirmCount()&&order.evidenceComplete()&&(!order.data.optBoolean("guided")||GuidedChecks.complete(order));for(String tag:new String[]{"workflow-transfer","workflow-save-zip","workflow-share-zip"}){View control=body.findViewWithTag(tag);boolean enabled=ready&&(!tag.equals("workflow-transfer")||OrderTransfer.configured(this)!=null);control.setEnabled(enabled);control.setAlpha(enabled?1:.45f);}View confirmation=body.findViewWithTag("workflow-pc-receipt");boolean hasTransfer=order.data.optJSONObject("transfer")!=null&&order.data.getJSONObject("transfer").has("manifestSha256");confirmation.setEnabled(hasTransfer);confirmation.setAlpha(hasTransfer?1:.45f);if(!ready)body.addView(label(s("wf_missing"),15,true));}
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
    @Override protected void onDestroy(){
        if(archivePdfDialog!=null)archivePdfDialog.dismiss();
        if(archiveOrderDialog!=null)archiveOrderDialog.dismiss();
        worker.shutdown();
        super.onDestroy();
    }
}
