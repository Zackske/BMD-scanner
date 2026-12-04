package com.bmd.scanner;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.core.view.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.text.Normalizer;
import android.text.Editable;
import android.text.TextWatcher;

/** Individual offline instruction destinations; original documents stay in private storage. */
public class WorkInstructionsActivity extends AppCompatActivity {
    WorkflowText words;private String language;private LinearLayout root,grid;private boolean busy;
    private String group="",parentQuery="";private int parentY;
    private static final String[] GROUP_IDS={"group-fedex","group-dhl","group-ups","group-outlook"};
    private String query="";private int listY;private ScrollView instructionScroll;private boolean imported;private View importer;
    private final Map<String,View> tiles=new LinkedHashMap<>();
    private static final String[] MENU_IDS={"cartons","packing","fedex-shipment","fedex-cancel","fedex-return","fedex-missing-invoice","fedex-address","fedex-invoices","dhl-shipment","dhl-cancel","dhl-return","dhl-missing-invoice","dhl-address","dhl-invoices","ups-shipment","ups-cancel","ups-return","ups-missing-invoice","ups-address","ups-invoices","outlook-folders","outlook-signature","pickup-email","shipping-email"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> picker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri==null)return;busy=true;toast("wi_importing");worker.execute(()->{boolean success=false;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();new WorkInstructionStore(this).importZip(in);success=true;}catch(Exception invalid){/* A rejected package never replaces the previous package. */}boolean ok=success;runOnUiThread(()->{busy=false;if(!isFinishing()&&!isDestroyed()){if(!ok)toast("wi_pack_error");else show();}});});});
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);language=getIntent().getStringExtra("language");if(!Arrays.asList(MainActivity.LANGS).contains(language))language="nl";words=new WorkflowText(this,language);LocaleUi.apply(this,language);ThemeSkin.window(this);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);if(state!=null){query=state.getString("wi-query","");listY=state.getInt("wi-scroll",0);group=state.getString("wi-group","");parentQuery=state.getString("wi-parent-query","");parentY=state.getInt("wi-parent-scroll",0);}show();}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("wi-group",group);state.putString("wi-parent-query",parentQuery);state.putInt("wi-parent-scroll",parentY);state.putString("wi-query",query);state.putInt("wi-scroll",instructionScroll==null?listY:instructionScroll.getScrollY());super.onSaveInstanceState(state);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void toast(String key){Toast.makeText(this,words.s(key),Toast.LENGTH_LONG).show();}
    private TextView label(String value){TextView v=new TextView(this);v.setText(value);v.setTextColor(ThemeSkin.active.text);v.setTypeface(ReferenceArt.face(this,false,850));v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);v.setPadding(dp(7),dp(5),dp(7),dp(5));return v;}
    private void show(){
        if(instructionScroll!=null)listY=instructionScroll.getScrollY();
        imported=new WorkInstructionStore(this).hasImportedPackage();
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(0,0,0,dp(12));FrameLayout shell=new FrameLayout(this);shell.addView(new UiArt.Backdrop(this).withoutBottomRibbon(),new FrameLayout.LayoutParams(-1,-1));shell.addView(root,new FrameLayout.LayoutParams(-1,-1));ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);
        MenuHeader heading=new MenuHeader(this,"book",group.isEmpty()?words.s("work_instructions"):groupTitle(group),words.s("back"),this::navigateBack);heading.setPadding(dp(16),dp(8),dp(16),0);root.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        FrameLayout results=new FrameLayout(this);results.setPadding(dp(14),0,dp(14),0);root.addView(results,new LinearLayout.LayoutParams(-1,0,1));
        importer=InstructionControls.importer(this,words,()->{if(!busy)picker.launch(new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});});
        instructionScroll=new ScrollView(this);instructionScroll.setTag("work-instructions-scroll");instructionScroll.setFillViewport(!imported);instructionScroll.setPadding(0,dp(imported?76:0),0,0);instructionScroll.setClipToPadding(false);grid=new LinearLayout(this);grid.setOrientation(LinearLayout.VERTICAL);grid.setGravity(imported?Gravity.TOP:Gravity.CENTER);instructionScroll.addView(grid);results.addView(instructionScroll,new FrameLayout.LayoutParams(-1,-1));
        tiles.clear();if(imported){for(String id:MENU_IDS)tiles.put(id,tile(id));for(String id:GROUP_IDS)tiles.put(id,tile(id));}renderTiles();
        InstructionControls.SearchBar search=new InstructionControls.SearchBar(this,words);search.input.setText(query);search.setHasQuery(!query.isEmpty());FrameLayout.LayoutParams searchSpace=new FrameLayout.LayoutParams(-1,dp(52),Gravity.TOP);searchSpace.topMargin=dp(12);results.addView(search,searchSpace);
        search.setVisibility(imported?View.VISIBLE:View.GONE);
        search.input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();search.setHasQuery(!query.isEmpty());renderTiles();instructionScroll.scrollTo(0,0);listY=0;}public void afterTextChanged(Editable s){}});
        instructionScroll.post(()->instructionScroll.scrollTo(0,listY));
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){grid.setAlpha(0);grid.setTranslationY(dp(12));grid.animate().alpha(1).translationY(0).setDuration(650).start();}
    }
    static String normalized(String value){return Normalizer.normalize(value,Normalizer.Form.NFKD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace('\u0131','i').trim();}
    private void renderTiles(){
        // Reuse decoded artwork and tile views while filtering; keep keyboard focus in the overlay.
        for(View tile:tiles.values())if(tile.getParent() instanceof ViewGroup)((ViewGroup)tile.getParent()).removeView(tile);
        if(importer.getParent() instanceof ViewGroup)((ViewGroup)importer.getParent()).removeView(importer);
        grid.removeAllViews();List<String> matching=new ArrayList<>();String clean=normalized(query);
        if(!imported){TextView empty=label(words.s("wi_empty_import"));empty.setTag("work-instructions-import-empty");empty.setTextSize(17);empty.setPadding(dp(20),dp(20),dp(20),dp(20));grid.addView(empty,new LinearLayout.LayoutParams(-1,-2));grid.addView(importer,new LinearLayout.LayoutParams(-1,-2));return;}
        for(String id:menuIds()){String haystack=normalized(title(id)+" "+id+((id.startsWith("outlook")||id.contains("email"))?" Outlook mail":""));boolean match=true;for(String token:clean.split("\\s+"))if(!haystack.contains(token)){match=false;break;}if(match)matching.add(id);}
        if(matching.isEmpty()){TextView empty=label(words.s("wi_no_results"));empty.setTag("work-instructions-empty");empty.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);empty.setPadding(dp(12),dp(32),dp(12),dp(32));grid.addView(empty,new LinearLayout.LayoutParams(-1,-2));}
        for(int i=0;i<matching.size();i+=2){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);for(int j=0;j<2;j++){LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(180),1);if(j==0)cell.setMarginEnd(dp(12));row.addView(i+j<matching.size()?tiles.get(matching.get(i+j)):new View(this),cell);}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);grid.addView(row,p);}
        LinearLayout.LayoutParams importSpace=new LinearLayout.LayoutParams(-1,-2);importSpace.topMargin=dp(12);importSpace.bottomMargin=dp(12);grid.addView(importer,importSpace);
        UiArt.Brand brand=new UiArt.Brand(this);LinearLayout.LayoutParams footer=new LinearLayout.LayoutParams(dp(220),dp(68));footer.gravity=Gravity.CENTER;footer.topMargin=dp(12);footer.bottomMargin=dp(20);grid.addView(brand,footer);
    }
    static String groupTitle(String id){return id.equals("fedex")?"FedEx":id.equals("dhl")?"DHL":id.equals("ups")?"UPS":"Outlook";}
    static boolean belongsTo(String id,String group){return group.equals("outlook")?id.startsWith("outlook-")||id.endsWith("-email"):id.startsWith(group+"-");}
    private List<String> menuIds(){
        if(group.isEmpty()&&normalized(query).isEmpty())return Arrays.asList("cartons","packing","group-fedex","group-dhl","group-ups","group-outlook");
        List<String> ids=new ArrayList<>();for(String id:MENU_IDS)if(group.isEmpty()||belongsTo(id,group))ids.add(id);return ids;
    }
    private void openGroup(String selected){parentQuery=query;parentY=instructionScroll.getScrollY();group=selected;query="";listY=0;instructionScroll=null;show();}
    private void navigateBack(){if(group.isEmpty()){finish();return;}group="";query=parentQuery;listY=parentY;instructionScroll=null;show();}
    @Override public void onBackPressed(){if(!group.isEmpty())navigateBack();else super.onBackPressed();}
    String title(String id){
        if(id.startsWith("group-"))return groupTitle(id.substring(6));
        if(id.equals("cartons"))return words.s("wi_boxes_menu");
        if(id.startsWith("ups-")||id.startsWith("dhl-")||id.startsWith("fedex-")){String carrier=id.startsWith("ups")?"UPS":id.startsWith("dhl")?"DHL":"FedEx";String action=id.substring(id.indexOf('-')+1);return carrier+" · "+words.s(action.equals("address")?"wi_address_book":action.equals("return")?"wi_return":action.equals("cancel")?"wi_cancel":action.equals("invoices")?"wi_save_invoices":action.equals("missing-invoice")?"wi_missing_invoice":"wi_shipment");}
        switch(id){case "packing":return words.s("wi_packing");case "outlook-folders":return words.s("wi_folders");case "shipping-email":return words.s("wi_shipping_email");case "pickup-email":return words.s("wi_pickup_email");default:return words.s("wi_signature");}
    }
    private View tile(String id){
        String styleId=id.startsWith("group-")?id.substring(6)+"-":id;
        int top=0xffbf55ee,bottom=0xff320263,edge=0xffe6a3ff;
        if(id.equals("cartons")){top=0xffff6b75;bottom=0xff6d061b;edge=0xffffb0b8;}else if(id.equals("packing")){top=0xff58e19b;bottom=0xff004a2f;edge=0xff8affc5;}else if(styleId.startsWith("ups")){top=0xffffb44c;bottom=0xff6a220b;edge=0xffffc985;}else if(styleId.startsWith("dhl")){top=0xffffd66b;bottom=0xff7c4c0a;edge=0xffffe3a0;}else if(styleId.startsWith("outlook")||id.contains("email")){top=0xff5eb5ff;bottom=0xff062065;edge=0xff8eeaff;}
        LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);tile.setPadding(dp(8),dp(12),dp(8),dp(12));tile.setBackground(ReferenceArt.homeTile(top,bottom,edge,dp(22)));tile.setTag("instruction-"+id);tile.setContentDescription(title(id));tile.setClickable(true);tile.setFocusable(true);
        int artwork=id.equals("cartons")?R.drawable.wi_carton_orbit:id.equals("packing")?R.drawable.wi_packing_orbit:styleId.startsWith("fedex-")?R.drawable.wi_fedex_orbit:styleId.startsWith("dhl-")?R.drawable.wi_dhl_orbit:styleId.startsWith("ups-")?R.drawable.wi_ups_orbit:R.drawable.wi_outlook_orbit;
        View icon=new OrbitalArtwork.Artwork(this,artwork,top);tile.addView(icon,new LinearLayout.LayoutParams(dp(82),dp(82)));
        TextView text=label(title(id));text.setTextColor(android.graphics.Color.WHITE);text.setMaxLines(3);text.setAutoSizeTextTypeUniformWithConfiguration(10,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);tile.addView(text,new LinearLayout.LayoutParams(-1,0,1));
        tile.setOnClickListener(v->{if(busy)return;if(android.animation.ValueAnimator.areAnimatorsEnabled()){tile.setScaleX(.97f);tile.setScaleY(.97f);tile.animate().scaleX(1).scaleY(1).setDuration(650).start();}if(id.startsWith("group-")){openGroup(id.substring(6));return;}if(id.equals("cartons"))startActivity(new Intent(this,CartonReferenceActivity.class).putExtra("language",language));else open(id);});return tile;
    }
    private void open(String id){busy=true;worker.execute(()->{File copy=null;boolean absent=false;try{File original=new WorkInstructionStore(this).document(id);File dir=new File(getCacheDir(),"exports/instructions");dir.mkdirs();String suffix=original.getName().endsWith(".pdf")?".pdf":".png";copy=new File(dir,UUID.randomUUID()+suffix);try(InputStream in=new FileInputStream(original);OutputStream out=new FileOutputStream(copy)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}catch(Exception missing){absent=true;}File file=copy;boolean missing=absent;runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;if(missing){toast("wi_missing_pack");picker.launch(new String[]{"application/zip","application/octet-stream"});return;}android.net.Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",file);Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,file.getName().endsWith(".pdf")?"application/pdf":"image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);view.setClipData(ClipData.newRawUri("instruction",uri));try{startActivity(view);}catch(ActivityNotFoundException noViewer){toast("wi_no_viewer");}});});}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
