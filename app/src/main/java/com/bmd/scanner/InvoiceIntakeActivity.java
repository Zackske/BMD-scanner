package com.bmd.scanner;

import android.content.*;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Bundle;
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
import java.util.*;
import java.util.concurrent.*;

/** Imports the actual original and reads it on-device; nothing is committed until reviewed. */
public class InvoiceIntakeActivity extends AppCompatActivity {
    private String language,orderId,mime="image/jpeg",recognized="",source="",draftNumber="";private File original;private OrderDossier order;private WorkflowText words;private LinearLayout root,body;private boolean busy,destroyed;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<String[]> picker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{if(uri!=null)importSource(uri);});
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);language=getIntent().getStringExtra("language");if(language==null)language="nl";words=new WorkflowText(this,language);LocaleUi.apply(this,language);ThemeSkin.window(this);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);orderId=getIntent().getStringExtra("orderId");try{order=OrderDossier.load(this,orderId);if(state!=null){String path=state.getString("original");if(path!=null){File f=new File(path).getCanonicalFile();if(new File(getCacheDir(),"exports").getCanonicalFile().equals(f.getParentFile()))original=f;}mime=state.getString("mime","image/jpeg");source=state.getString("source","");recognized=state.getString("recognized","");draftNumber=state.getString("number","");}render();
        if(state==null)chooseInvoice();
        }catch(Exception e){error(e);finish();}}
    private String s(String key){return words.s(key);}private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(ThemeSkin.active.text);v.setTypeface(ReferenceArt.face(this,false,bold?850:550));v.setPadding(dp(8),dp(10),dp(8),dp(10));return v;}
    private void button(String title,String tag,Runnable run){TextView v=text(title,17,true);v.setTag(tag);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(52));v.setBackground(UiArt.card(ThemeSkin.active.top,ThemeSkin.active.bottom,ThemeSkin.active.accent,dp(10)));v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->{if(!busy)try{run.run();}catch(Exception e){error(e);}});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);body.addView(v,p);}
    private void chooseInvoice(){picker.launch(new String[]{"application/pdf"});}
    private void render(){if(destroyed)return;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(14),0,dp(14),dp(12));FrameLayout shell=new FrameLayout(this);shell.setBackgroundColor(ThemeSkin.active.background);shell.addView(new UiArt.Backdrop(this),new FrameLayout.LayoutParams(-1,-1));shell.addView(root);ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);MenuHeader header=new MenuHeader(this,s("gc_add_invoice"),s("back"),()->{if(!busy)finish();});header.setSubtitle(order.data.optString("customerName"));root.addView(header);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);ScrollView scroll=new ScrollView(this);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body.addView(text(s("upload_intro"),16,false));if(busy){ProgressBar p=new ProgressBar(this);body.addView(p);body.addView(text(s("pl_reading"),16,true));return;}
        if(original==null||!original.isFile()){button(s("upload_file"),"invoice-import",this::chooseInvoice);return;}
        body.addView(text(s("gc_invoice_review"),21,true));button(s("pl_source"),"invoice-source",this::openSource);body.addView(text("Invoice",15,true));EditText number=new EditText(this);number.setSingleLine();number.setTextColor(ThemeSkin.active.text);number.setText(draftNumber);number.setTag("invoice-number");number.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});number.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){draftNumber=s.toString();}public void afterTextChanged(android.text.Editable e){}});body.addView(number);
        if(draftNumber.isEmpty())body.addView(text(s("gc_identity_uncertain"),15,true));String owner=order.data.optString("customerName");body.addView(text(s("wf_customer")+" · "+(owner.isEmpty()?s("wf_standalone"):owner),17,true));
        final boolean mismatch=hasOtherCustomer();if(mismatch)body.addView(text(s("gc_wrong_customer"),16,true));CheckBox checked=new CheckBox(this);checked.setText(s("gc_invoice_ack"));checked.setTextColor(ThemeSkin.active.text);checked.setTag("invoice-ack");body.addView(checked);EditText reviewer=new EditText(this);reviewer.setSingleLine();reviewer.setText(order.data.optString("operator"));reviewer.setHint(s("wf_reviewer"));reviewer.setTextColor(ThemeSkin.active.text);reviewer.setTag("invoice-reviewer");body.addView(reviewer);
        String rule=getIntent().getBooleanExtra("returnToGuided",false)
                ? "" : OrderRequirements.confirmation(this,order.data,"invoice");
        CheckBox mark=new CheckBox(this);
        if(!rule.isEmpty()){
            mark.setText(s(rule));
            mark.setTextColor(ThemeSkin.active.text);
            mark.setTag("invoice-mark");
            body.addView(mark);
        }
        String old=order.data.optString("invoiceNumber");CheckBox replace=new CheckBox(this);replace.setText(s("gc_invoice_replace")+" · "+old);replace.setTextColor(ThemeSkin.active.text);replace.setTag("invoice-replace");if(!old.isEmpty())body.addView(replace);
        button(s("gc_confirm_invoice"),"invoice-confirm",()->{try{String value=DocumentIdentity.checkedNumber(number.getText().toString());String who=reviewer.getText().toString().trim();if(!checked.isChecked()||who.isEmpty()||mismatch){Toast.makeText(this,s("gc_invoice_ack"),Toast.LENGTH_LONG).show();return;}if(!old.isEmpty()&&!old.equals(value)&&!replace.isChecked()){Toast.makeText(this,s("gc_invoice_replace"),Toast.LENGTH_LONG).show();return;}if(!rule.isEmpty()&&!mark.isChecked()){mark.setError(s(rule));return;}
            commit(value,who,replace.isChecked(),rule);}catch(Exception e){number.setError(s("gc_identity_uncertain"));}});button(s("upload_file"),"invoice-retake",()->{original=null;recognized="";draftNumber="";render();chooseInvoice();});if(android.animation.ValueAnimator.areAnimatorsEnabled()){body.setTranslationY(dp(14));body.setAlpha(0);body.animate().translationY(0).alpha(1).setDuration(650).start();}}
    private boolean hasOtherCustomer(){try(InputStream in=getAssets().open("customer-portal/maps.json")){JSONArray rows=new CustomerRegister(this,new JSONObject(new String(OrderDossier.read(in,2_000_000),StandardCharsets.UTF_8)).getJSONObject("countries")).read();boolean current=false,other=false;for(int i=0;i<rows.length();i++){JSONObject c=rows.getJSONObject(i);if(CustomerIdentity.mentions(recognized,c)){if(CustomerIdentity.owns(c,order.data.optString("customerId")))current=true;else other=true;}}return other&&!current;}catch(Exception e){return true;}}
    private void importSource(Uri uri){busy=true;render();worker.execute(()->{try{String type=getContentResolver().getType(uri);if(!"application/pdf".equals(type))throw new IOException("Document type");File dir=new File(getCacheDir(),"exports");dir.mkdirs();File file=new File(dir,"Invoice-"+UUID.randomUUID()+(type.equals("application/pdf")?".pdf":".jpg"));try(InputStream input=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(file)){if(input==null)throw new IOException();byte[] b=new byte[65536];int n;long bytes=0;while((n=input.read(b))!=-1){bytes+=n;if(bytes>100_000_000)throw new IOException("File limit");out.write(b,0,n);}}OrderDossier.validateDocument(file,type);original=file;mime=type;source="folder";readOriginal();}catch(Exception e){runOnUiThread(()->{busy=false;error(e);render();});}});}
    private void readOriginal(){try{List<PicklistData.Page> pages=PicklistReader.read(this,original,mime);StringBuilder value=new StringBuilder();for(PicklistData.Page page:pages)value.append(String.join("\n",page.lines)).append('\n');recognized=value.substring(0,Math.min(value.length(),200000));List<String> values=DocumentIdentity.invoiceNumbers(recognized);draftNumber=values.size()==1?values.get(0):"";runOnUiThread(()->{busy=false;render();});}catch(Exception e){runOnUiThread(()->{busy=false;recognized="";draftNumber="";error(e);render();});}}
    private void commit(String number,String reviewer,boolean replace,String rule){busy=true;render();worker.execute(()->{try{OrderDossier current=OrderDossier.load(this,orderId);String id=current.newEvidence("invoice","");String extension=mime.equals("application/pdf")?".pdf":".jpg";try(InputStream in=new FileInputStream(original)){current.addEvidenceFile(id,in,extension,mime);}current.evidence(id).put("source",source);current.confirmEvidence(id,reviewer,rule);GuidedChecks.invoice(current,number,order.data.optString("customerId"),replace,reviewer,id);runOnUiThread(()->{setResult(RESULT_OK);finish();});}catch(Exception e){runOnUiThread(()->{busy=false;error(e);render();});}});}
    private void openSource(){try{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".provider",original);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){error(e);}}
    private void error(Exception e){android.util.Log.e("BMD-invoice","Invoice intake",e);if(!destroyed)Toast.makeText(this,words==null?"BMD":s("wf_error"),Toast.LENGTH_LONG).show();}
    @Override protected void onSaveInstanceState(Bundle state){if(original!=null)state.putString("original",original.getPath());state.putString("mime",mime);state.putString("source",source);state.putString("recognized",recognized);state.putString("number",draftNumber);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){destroyed=true;worker.shutdown();super.onDestroy();}
}
