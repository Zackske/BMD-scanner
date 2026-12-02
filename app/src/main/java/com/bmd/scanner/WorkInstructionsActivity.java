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

/** Individual offline instruction destinations; original documents stay in private storage. */
public class WorkInstructionsActivity extends AppCompatActivity {
    WorkflowText words;private String language;private LinearLayout root,grid;private boolean busy;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> picker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri==null)return;busy=true;toast("wi_importing");worker.execute(()->{boolean success=false;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();new WorkInstructionStore(this).importZip(in);success=true;}catch(Exception invalid){/* A rejected package never replaces the previous package. */}boolean ok=success;runOnUiThread(()->{busy=false;if(!isFinishing()&&!isDestroyed()){if(!ok)toast("wi_pack_error");else show();}});});});
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);language=getIntent().getStringExtra("language");if(!Arrays.asList(MainActivity.LANGS).contains(language))language="nl";words=new WorkflowText(this,language);LocaleUi.apply(this,language);ThemeSkin.window(this);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);show();}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void toast(String key){Toast.makeText(this,words.s(key),Toast.LENGTH_LONG).show();}
    private TextView label(String value){TextView v=new TextView(this);v.setText(value);v.setTextColor(ThemeSkin.active.text);v.setTypeface(ReferenceArt.face(this,false,850));v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);v.setPadding(dp(7),dp(5),dp(7),dp(5));return v;}
    private void show(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(14),0,dp(14),dp(12));FrameLayout shell=new FrameLayout(this);shell.addView(new UiArt.Backdrop(this),new FrameLayout.LayoutParams(-1,-1));shell.addView(root,new FrameLayout.LayoutParams(-1,-1));ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);
        root.addView(new MenuHeader(this,"book",words.s("work_instructions"),words.s("back"),this::finish),new LinearLayout.LayoutParams(-1,-2));
        TextView importer=label(words.s("wi_import_pack"));importer.setTextSize(14);importer.setTag("instructions-import");importer.setMinHeight(dp(44));importer.setClickable(true);importer.setFocusable(true);importer.setOnClickListener(v->{if(!busy)picker.launch(new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});});root.addView(importer,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);scroll.setTag("work-instructions-scroll");grid=new LinearLayout(this);grid.setOrientation(LinearLayout.VERTICAL);scroll.addView(grid);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        String[] ids={"cartons","packing","fedex-shipment","fedex-return","fedex-address","fedex-cancel","dhl-shipment","dhl-return","dhl-address","dhl-cancel","ups-shipment","ups-return","ups-address","ups-cancel","outlook-folders","shipping-email","pickup-email","outlook-signature"};
        for(int i=0;i<ids.length;i+=2){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);for(int j=0;j<2;j++){if(i+j>=ids.length){row.addView(new View(this),new LinearLayout.LayoutParams(0,dp(180),1));break;}String id=ids[i+j];LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(180),1);if(j==0)cell.setMarginEnd(dp(10));row.addView(tile(id),cell);}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);grid.addView(row,p);}
        UiArt.Brand brand=new UiArt.Brand(this);LinearLayout.LayoutParams footer=new LinearLayout.LayoutParams(dp(220),dp(68));footer.gravity=Gravity.CENTER;footer.topMargin=dp(12);footer.bottomMargin=dp(20);grid.addView(brand,footer);
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){grid.setAlpha(0);grid.setTranslationY(dp(12));grid.animate().alpha(1).translationY(0).setDuration(650).start();}
    }
    String title(String id){
        if(id.equals("cartons"))return words.s("wi_boxes_menu");
        if(id.startsWith("ups-")||id.startsWith("dhl-")||id.startsWith("fedex-")){String carrier=id.startsWith("ups")?"UPS":id.startsWith("dhl")?"DHL":"FedEx";String action=id.substring(id.indexOf('-')+1);return carrier+" · "+words.s(action.equals("address")?"wi_address_book":action.equals("return")?"wi_return":action.equals("cancel")?"wi_cancel":"wi_shipment");}
        switch(id){case "packing":return words.s("wi_packing");case "outlook-folders":return words.s("wi_folders");case "shipping-email":return words.s("wi_shipping_email");case "pickup-email":return words.s("wi_pickup_email");default:return words.s("wi_signature");}
    }
    private View tile(String id){
        int top=0xffbf55ee,bottom=0xff320263,edge=0xffe6a3ff;
        if(id.equals("cartons")){top=0xffff6b75;bottom=0xff6d061b;edge=0xffffb0b8;}else if(id.equals("packing")){top=0xff58e19b;bottom=0xff004a2f;edge=0xff8affc5;}else if(id.startsWith("ups")){top=0xffffb44c;bottom=0xff6a220b;edge=0xffffc985;}else if(id.startsWith("dhl")){top=0xffffd66b;bottom=0xff7c4c0a;edge=0xffffe3a0;}else if(id.startsWith("outlook")||id.contains("email")){top=0xff5eb5ff;bottom=0xff062065;edge=0xff8eeaff;}
        LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);tile.setPadding(dp(9),dp(12),dp(9),dp(12));tile.setBackground(ReferenceArt.homeTile(top,bottom,edge,dp(22)));tile.setTag("instruction-"+id);tile.setContentDescription(title(id));tile.setClickable(true);tile.setFocusable(true);
        ImageView icon=new ImageView(this);icon.setImageResource(id.equals("cartons")?R.drawable.wi_carton_orbit:id.equals("packing")?R.drawable.wi_packing_orbit:id.startsWith("fedex-")?R.drawable.wi_fedex_orbit:id.startsWith("dhl-")?R.drawable.wi_dhl_orbit:id.startsWith("ups-")?R.drawable.wi_ups_orbit:R.drawable.wi_outlook_orbit);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);tile.addView(icon,new LinearLayout.LayoutParams(dp(82),dp(82)));
        TextView text=label(title(id));text.setTextColor(android.graphics.Color.WHITE);text.setMaxLines(3);text.setAutoSizeTextTypeUniformWithConfiguration(11,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);tile.addView(text,new LinearLayout.LayoutParams(-1,0,1));
        tile.setOnClickListener(v->{if(busy)return;if(android.animation.ValueAnimator.areAnimatorsEnabled()){tile.setScaleX(.97f);tile.setScaleY(.97f);tile.animate().scaleX(1).scaleY(1).setDuration(650).start();}if(id.equals("cartons"))startActivity(new Intent(this,CartonReferenceActivity.class).putExtra("language",language));else open(id);});return tile;
    }
    private void open(String id){busy=true;worker.execute(()->{File copy=null;boolean absent=false;try{File original=new WorkInstructionStore(this).document(id);File dir=new File(getCacheDir(),"exports/instructions");dir.mkdirs();String suffix=original.getName().endsWith(".pdf")?".pdf":".png";copy=new File(dir,UUID.randomUUID()+suffix);try(InputStream in=new FileInputStream(original);OutputStream out=new FileOutputStream(copy)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}catch(Exception missing){absent=true;}File file=copy;boolean missing=absent;runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;if(missing){toast("wi_missing_pack");picker.launch(new String[]{"application/zip","application/octet-stream"});return;}android.net.Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",file);Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,file.getName().endsWith(".pdf")?"application/pdf":"image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);view.setClipData(ClipData.newRawUri("instruction",uri));try{startActivity(view);}catch(ActivityNotFoundException noViewer){toast("wi_no_viewer");}});});}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
