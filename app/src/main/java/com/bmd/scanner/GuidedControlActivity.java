package com.bmd.scanner;

import com.bmd.scanner.OrderIcon.Shape;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Friendly front door for the real durable order and camera workflow. No sample counts or records. */
public class GuidedControlActivity extends AppCompatActivity {
    String language="nl",orderId="",page="start",pickChoice="later";OrderDossier order;WorkflowText words;JSONArray customers=new JSONArray();
    private LinearLayout root,body;private boolean launching;private final Map<String,Boolean> pendingChecks=new HashMap<>();
    private final ActivityResultLauncher<Intent> child=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->childReturned());
    private PackingCamera packingCamera;
    void savingPhoto(boolean saving){
        launching=saving;
        if(saving)getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    }
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);packingCamera=new PackingCamera(this,state);language=getIntent().getStringExtra("language");if(language==null)language="nl";words=new WorkflowText(this,language);LocaleUi.apply(this,language);ThemeSkin.window(this);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        if(state!=null){orderId=state.getString("orderId","");page=state.getString("page","start");pickChoice=state.getString("pickChoice","later");}else{String id=getIntent().getStringExtra("orderId");if(id!=null){orderId=id;page=getIntent().getBooleanExtra("showChecklist",false)?"result":"products";}}
        boolean openPicklist=state==null&&orderId.isEmpty()&&getIntent().getBooleanExtra("picklistControl",false);
        try(InputStream in=getAssets().open("customer-portal/maps.json")){customers=new CustomerRegister(this,new JSONObject(new String(OrderDossier.read(in,2_000_000),StandardCharsets.UTF_8)).getJSONObject("countries")).read();}catch(Exception e){error(e);}
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){public void handleOnBackPressed(){if(launching)return;if(page.equals("start"))finish();else if(orderId.isEmpty()){page="start";refresh();}else if(page.equals("products"))finish();else{page="products";refresh();}}});
        if(openPicklist){
            pickChoice="now";
            selectCustomer(null);
        }else refresh();
    }
    void childReturned(){launching=false;pendingChecks.clear();reloadCustomers();refresh();}
    void reloadCustomers(){try(InputStream in=getAssets().open("customer-portal/maps.json")){customers=new CustomerRegister(this,new JSONObject(new String(OrderDossier.read(in,2_000_000),StandardCharsets.UTF_8)).getJSONObject("countries")).read();}catch(Exception e){error(e);}}
    String s(String key){return words.s(key);}int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    TextView text(String value,int size,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size>18?19:Math.min(size,15));v.setTextColor(ThemeSkin.active.text);v.setTypeface(ReferenceArt.face(this,false,bold?850:550));v.setIncludeFontPadding(false);v.setPadding(dp(6),dp(6),dp(6),dp(6));v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);return v;}
    void gap(LinearLayout v){v.addView(new View(this),new LinearLayout.LayoutParams(1,dp(12)));}
    TextView button(String title,String tag,Runnable action){TextView v=text(title,17,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(54));v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setMinHeight(dp(46));
        if("guided-add-documents".equals(tag)||"guided-confirm-step".equals(tag)||"review-continue".equals(tag)||"guided-save-share".equals(tag)||"guided-confirm-count".equals(tag)){
            android.graphics.drawable.GradientDrawable primary=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xffadfaff,0xff38cee8});
            primary.setCornerRadius(dp(12));
            primary.setStroke(dp(1),0xffb7f9ff);
            v.setBackground(primary);
            v.setTextColor(0xff062031);
        }else v.setBackground(panel(false,false));
        if("guided-save-share".equals(tag))prefix(v,Shape.SAVE,v.getCurrentTextColor());
        if("guided-history".equals(tag))prefix(v,Shape.HISTORY,v.getCurrentTextColor());
        v.setTag(tag);v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->{if(launching)return;try{action.run();}catch(Exception e){error(e);}});return v;}
    void action(String label,String tag,Runnable run){body.addView(button(label,tag,run),new LinearLayout.LayoutParams(-1,-2));gap(body);}
    void base(String title){root=column();root.setPadding(dp(14),0,dp(14),dp(12));FrameLayout shell=new FrameLayout(this);shell.setBackgroundColor(ThemeSkin.active.background);shell.addView(new UiArt.Backdrop(this).withoutBottomRibbon(),new FrameLayout.LayoutParams(-1,-1));shell.addView(root);ViewCompat.setOnApplyWindowInsetsListener(shell,(v,i)->{androidx.core.graphics.Insets in=i.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);MenuHeader header=new MenuHeader(this,title,s("back"),()->getOnBackPressedDispatcher().onBackPressed());if(order!=null)header.setSubtitle(order.data.optString("customerName").isEmpty()?s("wf_standalone"):order.data.optString("customerName"));root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        if(order!=null)navigation();body=column();body.setTag("guided-"+page);ScrollView scroll=new ScrollView(this);boolean packingPage=page.equals("box")&&order!=null&&!order.data.optBoolean("countOnly");scroll.setFillViewport(page.equals("documents")||packingPage||page.equals("result"));scroll.addView(body);if(order!=null&&!page.equals("documents"))orderSummary(packingPage||page.equals("result"));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));if(android.animation.ValueAnimator.areAnimatorsEnabled()){body.setTranslationY(dp(18));body.setAlpha(0);body.animate().translationY(0).alpha(1).setDuration(650).start();}}
    private ImageView symbol(Shape shape,int color){
        ImageView view=new ImageView(this);
        view.setImageDrawable(new OrderIcon(shape,color));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private void prefix(TextView label,Shape shape,int color){
        OrderIcon icon=new OrderIcon(shape,color);
        icon.setBounds(0,0,dp(19),dp(19));
        label.setCompoundDrawablePadding(dp(9));
        label.setCompoundDrawablesRelative(icon,null,null,null);
    }

    void orderSummary(boolean compact){
        LinearLayout card=column();
        card.setBackground(panel(false,false));
        card.setPadding(dp(8),dp(4),dp(8),dp(4));
        TextView customer=text(order.data.optString("customerName")+"  ·  "+order.data.optString("reference"),14,true);
        prefix(customer,Shape.CUSTOMER,0xffa4edff);
        int total=0;
        JSONArray rows=order.data.optJSONArray("rows");
        if(rows!=null)for(int i=0;i<rows.length();i++)total+=rows.optJSONObject(i).optInt("quantity");
        TextView pick=text(total>0?"Picklist  ·  "+total+" "+s("pl_products"):s("wf_add_picklist"),12,false);
        pick.setTextColor(ThemeSkin.active.accent);
        pick.setOnClickListener(v->{if(order.data.has("picklist"))advanced("count");else picklist();});
        prefix(pick,Shape.CLIPBOARD,ThemeSkin.active.accent);
        if(compact){
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(6),0,dp(6),0);
            customer.setText(s("wf_order")+" · "+order.data.optString("reference"));
            customer.setCompoundDrawablesRelative(null,null,null,null);
            customer.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            customer.setPadding(dp(3),0,dp(3),0);
            customer.setMaxLines(1);
            customer.setEllipsize(TextUtils.TruncateAt.END);
            customer.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            card.addView(customer,new LinearLayout.LayoutParams(0,dp(34),1));
            if(total>0)pick.setText(total+" "+s("pl_products"));
            pick.setMaxLines(1);
            pick.setEllipsize(TextUtils.TruncateAt.END);
            pick.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
            pick.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            pick.setPadding(dp(4),0,dp(3),0);
            card.addView(pick,new LinearLayout.LayoutParams(-2,dp(34)));
            body.addView(card);
            return;
        }
        card.addView(customer);
        card.addView(pick);
        body.addView(card);
        if(page.equals("documents"))body.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(6)));
        else gap(body);
    }



    String stepTitle(String step){
        switch(step){
            case "products": return s("scan");
            case "box": return s("final_inspection");
            default: return s("gc_"+step);
        }
    }

    boolean belongsToStep(String key,String step){
        if(key.equals("product_labels"))return step.equals("box");
        return GuidedChecks.stage(key).equals(step);
    }

    android.graphics.drawable.Drawable panel(boolean done,boolean selected){
        int fill=selected?0xff0c5065:done?0xff08463e:0xff0b3045;
        int edge=selected?0xff21849b:done?0xff298972:0xff25536a;
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
        surface.setCornerRadius(dp(10));
        surface.setColor(fill);
        if(!selected&&!done)surface.setStroke(dp(1),edge);
        return surface;
    }

    void row(Shape icon,String title,String detail,String link,boolean done,Runnable onClick){
        row(icon,title,detail,link,done,onClick,null,DocumentMarks.NONE);
    }

    void row(Shape icon,String title,String detail,String link,boolean done,Runnable onClick,
             JSONObject document,DocumentMarks required){
        LinearLayout line=new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        boolean pallet=page.equals("box")&&order.data.optBoolean("pallet");
        int inset=dp(pallet?1:page.equals("box")||document!=null?3:6);
        line.setPadding(dp(4),inset,0,inset);
        line.setMinimumHeight(dp(pallet?40:page.equals("box")?44:document!=null?48:page.equals("documents")?52:60));
        int ink=done?0xff66eac1:icon==Shape.OPEN?0xffffc963:ThemeSkin.active.text;
        ImageView progress=symbol(done?Shape.DONE:icon,ink);
        line.addView(progress,new LinearLayout.LayoutParams(dp(21),dp(21)));
        LinearLayout labels=column();
        TextView name=text(title,14,true);
        name.setPadding(dp(10),0,dp(4),0);
        labels.addView(name);
        if(!detail.isEmpty()){
            TextView subtitle=text(detail,11,false);
            subtitle.setPadding(dp(10),dp(3),dp(4),0);
            subtitle.setTextColor(ThemeSkin.active.secondary);
            labels.addView(subtitle);
        }
        line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        line.setFocusable(true);
        line.setOnClickListener(v->{if(!launching)onClick.run();});
        if(page.equals("box"))line.setTag("pack-row-"+title);
        if(document!=null)line.setTag("guided-title-"+document.optString("type"));
        body.addView(line);
        if(link.isEmpty()){
            ImageView arrow=symbol(Shape.NEXT,done?ink:ThemeSkin.active.secondary);
            arrow.setScaleX(getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-1:1);
            line.addView(arrow,new LinearLayout.LayoutParams(dp(24),dp(20)));
        }else{
            TextView badge=text(link,12,false);
            badge.setGravity(Gravity.CENTER);
            badge.setMinHeight(dp(36));
            badge.setMinWidth(dp(38));
            badge.setTextColor(done?ink:ThemeSkin.active.accent);
            badge.setBackground(panel(done,false));
            line.addView(badge);
            if(document!=null&&required!=DocumentMarks.NONE){
                DocumentMarks checked=DocumentMarks.read(document.optString("markConfirmed"));
                Runnable update=()->{
                    boolean complete=DocumentMarks.read(document.optString("markConfirmed")).covers(required);
                    progress.setImageDrawable(new OrderIcon(complete?Shape.DONE:Shape.OPEN,complete?0xff66eac1:0xffffc963));
                    badge.setTextColor(complete?0xff66eac1:ThemeSkin.active.accent);
                    badge.setBackground(panel(complete,false));
                    populateNavigation(root.findViewWithTag("guided-navigation"));
                };
                if(required.stamp)addMark(document,true,checked.stamp,update);
                if(required.signature)addMark(document,false,checked.signature,update);
            }
        }
        View divider=new View(this);
        divider.setBackgroundColor(0x4470bad1);
        body.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }

    private void addMark(JSONObject item,boolean stamp,boolean checked,Runnable update){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.setMarginStart(dp(29));
        body.addView(markBox(item,stamp,checked,update,words.type(item.optString("type")),false),params);
    }

    private CheckBox markBox(JSONObject item,boolean stamp,boolean checked,Runnable update,String title,boolean compact){
        CheckBox mark=new CheckBox(this);
        String type=item.optString("type"),key=stamp?"upload_stamp":"upload_signature";
        mark.setTag("guided-"+type+"-"+key);
        if(!compact)mark.setText(s(key));
        mark.setContentDescription(title+" · "+s(key));
        mark.setTypeface(ReferenceArt.face(this,false,600));
        mark.setTextSize(13);
        mark.setMinHeight(dp(40));
        mark.setButtonTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}},new int[]{0xff66eac1,ThemeSkin.active.accent}));
        mark.setTextColor(ThemeSkin.active.text);
        mark.setChecked(checked);
        mark.setOnClickListener(v->{
            DocumentMarks previous=DocumentMarks.read(item.optString("markConfirmed"));
            DocumentMarks next=stamp?DocumentMarks.of(mark.isChecked(),previous.signature)
                    :DocumentMarks.of(previous.stamp,mark.isChecked());
            try{
                item.put("markConfirmed",next.key);
                order.save(true,false);
                update.run();
            }catch(Exception e){error(e);refresh();}
        });
        return mark;
    }

    boolean finished(String target)throws Exception{
        boolean counted=order.data.optBoolean("countConfirmed")&&order.canConfirmCount();
        if(target.equals("products"))return counted;
        if(target.equals("result"))return counted&&order.evidenceComplete()&&GuidedChecks.complete(order);
        if(target.equals("documents")&&(order.data.optBoolean("countOnly")||!documentsReady()))return false;
        if(target.equals("box")&&(!counted||!order.evidenceComplete()))return false;
        for(String key:GuidedChecks.required(order)){
            if(belongsToStep(key,target)&&!GuidedChecks.current(order,key))return false;
        }
        return true;
    }

    void navigation(){
        LinearLayout nav=new LinearLayout(this);
        nav.setTag("guided-navigation");
        populateNavigation(nav);
        root.addView(nav);gap(root);
    }
    private void populateNavigation(LinearLayout nav){
        nav.removeAllViews();
        String[] pages={"products","documents","box","result"};
        Shape[] icons={Shape.SCAN,Shape.FILES,Shape.BOX,Shape.RESULT};
        for(int n=0;n<pages.length;n++){
            String target=pages[n];
            boolean selected=target.equals(page)||(target.equals("products")&&page.equals("packing"));
            LinearLayout cell=column();
            cell.setGravity(Gravity.CENTER);
            boolean done=false;
            try{done=finished(target);}catch(Exception e){error(e);}
            cell.setBackground(panel(done,selected));
            int color=selected?0xffabf4ff:done?0xff85f6d2:0xffb7d5e5;
            ImageView icon=symbol(done?Shape.DONE:icons[n],color);
            cell.addView(icon,new LinearLayout.LayoutParams(dp(23),dp(23)));
            TextView label=text(stepTitle(target),12,selected);
            label.setTextColor(color);label.setGravity(Gravity.CENTER);
            label.setPadding(dp(2),0,dp(2),0);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            cell.addView(label,new LinearLayout.LayoutParams(-1,dp(28)));
            cell.setContentDescription(stepTitle(target));
            cell.setTag("guided-nav-"+target);
            cell.setSelected(selected);
            cell.setFocusable(true);
            cell.setOnClickListener(v->{page=target;pendingChecks.clear();refresh();});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(56),1);
            if(n>0)params.setMarginStart(dp(3));
            nav.addView(cell,params);
        }
    }
    void refresh(){if(isFinishing()||isDestroyed())return;try{if(!orderId.isEmpty())order=OrderDossier.load(this,orderId);if(page.equals("customers")){customerPage();return;}if(page.equals("packing")){packing();return;}if(page.equals("start")){start();return;}if(order==null){page="start";start();return;}switch(page){case "products":products();break;case "labels":page="box";inspection("box");break;case "documents":inspection("documents");break;case "box":inspection("box");break;default:result();}}catch(Exception e){error(e);}}
    void choice(String title,String hint,String value){boolean selected=pickChoice.equals(value);LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(16),dp(14),dp(16),dp(14));row.setMinimumHeight(dp(98));row.setBackground(UiArt.card(ThemeSkin.active.top,ThemeSkin.active.bottom,selected?ThemeSkin.active.accent:ThemeSkin.active.edge,dp(20)));UiArt.Icon icon=new UiArt.Icon(this,value.equals("now")?"document":value.equals("later")?"reset":"qr",ThemeSkin.active.accent).tileIcon();LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(34),dp(34));ip.setMarginEnd(dp(14));row.addView(icon,ip);LinearLayout labels=column();TextView heading=text(title,17,true),detail=text(hint,14,false);detail.setTextColor(ThemeSkin.active.secondary);labels.addView(heading);labels.addView(detail);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));if(selected){TextView dot=text("●",18,true);dot.setTextColor(ThemeSkin.active.accent);row.addView(dot);}row.setTag("guided-choice-"+value);row.setSelected(selected);row.setContentDescription(title+". "+hint);row.setClickable(true);row.setFocusable(true);row.setOnClickListener(v->{if(!launching){pickChoice=value;refresh();}});body.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(body);}
    void start(){base(s("gc_together"));body.addView(text(s("gc_start_help"),18,true));gap(body);if(order==null){choice(s("gc_with_list"),s("gc_with_list_help"),"now");choice(s("gc_later"),s("gc_later_help"),"later");choice(s("gc_without"),s("gc_without_help"),"none");action(s("gc_begin"),"guided-begin",()->{page="customers";refresh();});}else{body.addView(text(GuidedChecks.title(order,words),20,true));action(s("wf_add_picklist"),"guided-picklist",this::picklist);action(s("wf_link_order"),"guided-change-customer",()->{page="customers";refresh();});action(s("wf_resume"),"guided-resume",()->{page="products";refresh();});}body.addView(text(s("gc_no_auto_approval"),14,false));}
    void customerPage(){base(s("gc_choose_customer"));EditText search=new EditText(this);search.setSingleLine();search.setHint(s("gc_search_customer"));search.setTextColor(ThemeSkin.active.text);search.setHintTextColor(ThemeSkin.active.secondary);search.setTag("guided-customer-search");root.addView(search,root.getChildCount()-1,new LinearLayout.LayoutParams(-1,dp(52)));LinearLayout rows=column();body.addView(rows);Runnable render=()->{rows.removeAllViews();String q=DocumentIdentity.normalized(search.getText().toString());for(int i=0;i<customers.length();i++){JSONObject c=customers.optJSONObject(i);String country=new Locale("",c.optString("country")).getDisplayCountry(Locale.forLanguageTag(language));String label=c.optString("name")+"\n"+country;if(!(CustomerIdentity.searchText(c)+" "+DocumentIdentity.normalized(label)).contains(q))continue;rows.addView(button(label,"guided-customer-"+c.optString("id"),()->CustomerChooser.delivery(this,c,words,this::selectCustomer)));gap(rows);}};search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render.run();}public void afterTextChanged(Editable e){}});render.run();
        if(customers.length()==0)action(s("gc_import_customers"),"guided-import-customers",()->child.launch(new Intent(this,CustomerPortalActivity.class).putExtra("language",language)));
        if(pickChoice.equals("now")&&order==null)action(s("gc_recognize_customer"),"guided-recognize-customer",()->selectCustomer(null));
        if(order==null)action(s("wf_standalone"),"guided-no-customer",()->selectCustomer(null));
    }
    void selectCustomer(JSONObject customer){try{if(order==null){order=OrderDossier.create(this,customer==null?"":customer.optString("id"),customer==null?"":customer.optString("customerId"),customer==null?"":customer.optString("name"),"",OrderRequirements.forCustomer(customer));CustomerIdentity.stamp(order.data,customer);order.data.put("guided",true).put("separatePicking",getIntent().getBooleanExtra("picklistControl",false)).put("picklistChoice",pickChoice).put("countOnly",pickChoice.equals("none")).put("customerRequired",OrderRequirements.forCustomer(customer));if(pickChoice.equals("none"))order.data.put("required",new JSONArray());order.save(true,false);orderId=order.data.getString("id");}else{String id=customer==null?"":customer.optString("id");if(!CustomerIdentity.owns(customer,order.data.optString("customerId"))&&(order.data.has("picklist")||order.data.getJSONArray("phases").length()>0||order.data.getJSONArray("evidence").length()>0)){throw new IllegalArgumentException("Existing order ownership");}order.data.put("customerId",id).put("customerCode",customer==null?"":customer.optString("customerId")).put("customerName",customer==null?"":customer.optString("name")).put("required",OrderRequirements.forCustomer(customer));CustomerIdentity.stamp(order.data,customer);order.save(true,false);}page="products";if(pickChoice.equals("now")&&!order.data.has("picklist"))picklist();else refresh();}catch(Exception e){error(e);}}
    void picklist(){launching=true;child.launch(new Intent(this,PicklistActivity.class).putExtra("language",language).putExtra("orderDossierId",orderId).putExtra("newControl",true));}
    private void scanSuccess(int scanned,int expected){
        body.removeAllViews();
        ((ScrollView)body.getParent()).setFillViewport(true);
        body.setGravity(Gravity.CENTER);
        body.setPadding(dp(10),dp(24),dp(10),dp(44));

        int green=0xff4ce6a0;
        UiArt.Icon check=new UiArt.Icon(this,"check",green);
        android.graphics.drawable.GradientDrawable circle=new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(0xff08463e);
        circle.setStroke(dp(2),green);
        check.setBackground(circle);
        check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(check,new LinearLayout.LayoutParams(dp(96),dp(96)));
        gap(body);

        TextView total=text(scanned+"/"+expected,36,true);
        total.setTextSize(36);
        total.setTextColor(green);
        total.setGravity(Gravity.CENTER);
        body.addView(total);
        TextView message=text(s(scanned==1?"scan_success_one":"scan_success_many"),18,true);
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        body.addView(message);
        gap(body);
        gap(body);
        action(s("add_documents"),"guided-add-documents",()->{
            page="documents";
            pendingChecks.clear();
            refresh();
        });
    }

    void products()throws Exception{
        base(stepTitle("products"));
        WorkflowCounts count=order.counts();
        int expected=order.rows().stream().mapToInt(r->r.quantity).sum();
        if(expected>0 && !order.data.optBoolean("countOnly") && finished("products")){
            scanSuccess(count.count(),expected);
            return;
        }
        body.addView(text(s("gc_products_help"),17,true));
        if(expected==0)body.addView(text(s("gc_later_help"),14,false));
        body.addView(text(count.count()+ (expected>0?" / "+expected:"")+" · "+s("pl_products"),28,true));if(order.data.optBoolean("separatePicking"))body.addView(text(s("wf_before_packing")+" · "+order.pickingCounts().count()+(expected>0?" / "+expected:""),17,true));if(count.unknown()>0)body.addView(text(s("wf_unassigned")+" · "+count.unknown(),15,true));if(expected>0){CartonPlan plan=new CartonPlan(expected,order.data.optInt("cartonCapacity",113));body.addView(text((plan.boxes==1?s("pl_box_one"):words.s("pl_boxes",plan.boxes))+" · "+plan.dimensions()+"\n"+words.s("pl_average",String.format(Locale.forLanguageTag(language),"%.1f",plan.average())),14,false));action(s("pl_proposal"),"guided-capacity",()->new android.app.AlertDialog.Builder(this).setTitle(s("pl_proposal")).setSingleChoiceItems(new String[]{s("pl_standard")+" · 70 × 50 × 30 cm · 113",s("pl_large")+" · 80 × 50 × 30 cm · 125"},order.data.optInt("cartonCapacity",113)==113?0:1,(d,n)->{try{order.data.put("cartonCapacity",n==0?113:125);order.save(true,false);d.dismiss();refresh();}catch(Exception e){error(e);}}).show());}action(s("wf_new_phase"),"guided-new-phase",()->{page="packing";refresh();});JSONArray phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);String id=p.getString("id");String caption=s("wf_phase")+" "+(i+1)+" · "+s(p.optString("mode").equals("box")?"wf_in_box":"wf_before_packing");if(p.has("accepted"))caption+="\n"+p.getJSONObject("accepted").getInt("count")+" · "+s("saved");if(p.has("draft"))caption+="\n"+s("wf_previous_kept");final String mode=p.optString("mode"),draft=p.optString("draft");final int target=p.optInt("expected",0);action(caption,"guided-phase-"+id,()->{if(!draft.isEmpty())openPhase(id,mode,draft,target);else new android.app.AlertDialog.Builder(this).setMessage(s("wf_previous_kept")).setPositiveButton(s("wf_recapture"),(d,n)->openPhase(id,mode,"",target)).setNegativeButton(s("back"),null).show();});}
        action(s("wf_add_picklist"),"guided-picklist",this::picklist);action(s("gc_compare_lines"),"guided-compare",()->advanced("count"));TextView finish=button(s("wf_close_count"),"guided-confirm-count",()->reviewer(who->{try{order=OrderDossier.load(this,orderId);order.confirmCount(who);page=order.data.optBoolean("countOnly")?"box":order.rows().isEmpty()?"documents":"products";refresh();}catch(Exception e){error(e);}}));finish.setEnabled(order.canConfirmCount());finish.setAlpha(finish.isEnabled()?1:.45f);body.addView(finish);}
    void packing(){base(s("gc_how"));body.addView(text(s("gc_route_help"),17,false));body.addView(text(s("gc_phase_count"),15,true));EditText count=new EditText(this);count.setTag("guided-phase-count");count.setSingleLine();count.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);count.setTextColor(ThemeSkin.active.text);count.setHint("—");count.setTextSize(30);try{int expected=order.rows().stream().mapToInt(r->r.quantity).sum();int remaining=Math.max(0,expected-order.counts().count());if(remaining>0)count.setText(Integer.toString(Math.min(order.data.optInt("cartonCapacity",113),remaining)));}catch(Exception e){error(e);}body.addView(count);gap(body);action(s("wf_in_box")+"\n"+s("gc_marker_help"),"guided-in-box",()->phase("box"));action(s("wf_before_packing")+"\n"+s("gc_stack_help"),"guided-before-packing",()->phase("stack"));}
    void phase(String mode){try{EditText input=body.findViewWithTag("guided-phase-count");String value=input.getText().toString().trim();int expected=value.isEmpty()?0:Integer.parseInt(value);if(expected<0||expected>10000){input.setError(s("count_invalid"));return;}String id=order.newPhase(mode);order.phase(id).put("expected",expected);order.save(true,false);page="products";openPhase(id,mode,"",expected);}catch(Exception e){error(e);}}
    void openPhase(String id,String mode,String draft,int expected){launching=true;Intent i=new Intent(this,BoxScanActivity.class).putExtra("language",language).putExtra("orderDossierId",orderId).putExtra("orderPhaseId",id).putExtra("flowMode",mode).putExtra("expected",expected);if(!draft.isEmpty())i.putExtra("cartonFolder",draft);child.launch(i);}
    final DocumentReview documentReview=new DocumentReview(this);
    @Override protected void onDestroy(){
        documentReview.close();
        super.onDestroy();
    }
    void openDocument(String type){
        if(OrderRequirements.photoEvidence(type)&&!order.data.optBoolean("countOnly")){
            try{
                if(!finished("documents")){
                    page="documents";
                    pendingChecks.clear();
                    refresh();
                    documentReview.show();
                    return;
                }
            }catch(Exception e){error(e);return;}
        }
        if(PackingPhotos.isPhoto(type)){packingCamera.take(type);return;}
        Intent intent=new Intent(this,type.equals("invoice")?InvoiceIntakeActivity.class:OrderWorkflowActivity.class);
        launching=true;
        child.launch(intent.putExtra("language",language).putExtra("orderId",orderId)
                .putExtra("returnToGuided",true).putExtra("uploadType",type));
    }

    // Keep the headers and controls aligned, including on narrower phones.
    private static final float DOC_NAME=40, DOC_STAMP=16, DOC_SIGN=22, DOC_FILE=22;
    private TextView cellText(String value,int size,boolean bold){
        TextView label=text(value,size,bold);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(1),0,dp(1),0);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setAutoSizeTextTypeUniformWithConfiguration(9,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        return label;
    }

    private void documentColumns(){
        LinearLayout headings=new LinearLayout(this);
        String[] keys={"gc_documents","doc_column_stamp","doc_column_signature","doc_column_file"};
        float[] weights={DOC_NAME,DOC_STAMP,DOC_SIGN,DOC_FILE};
        for(int i=0;i<keys.length;i++){
            TextView label=cellText(s(keys[i]),11,true);
            label.setTextColor(ThemeSkin.active.secondary);
            if(i==0){
                label.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
                label.setPaddingRelative(dp(5),0,0,0);
            }
            headings.addView(label,new LinearLayout.LayoutParams(0,dp(24),weights[i]));
        }
        body.addView(headings);
    }

    private void compactDocument(String type,String title,JSONObject item,boolean uploaded,DocumentMarks required){
        LinearLayout line=new LinearLayout(this);
        line.setTag("guided-document-"+type);
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout document=new LinearLayout(this);
        document.setGravity(Gravity.CENTER_VERTICAL);
        document.setPaddingRelative(dp(3),0,dp(2),0);
        ImageView progress=symbol(Shape.OPEN,0xffffc963);
        document.addView(progress,new LinearLayout.LayoutParams(dp(19),dp(19)));
        LinearLayout labels=column();
        TextView name=cellText(title,13,true);
        name.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        labels.addView(name,new LinearLayout.LayoutParams(-1,dp(20)));
        if(type.equals("invoice")&&order.data.has("invoiceNumber")){
            TextView number=cellText(order.data.optString("invoiceNumber"),11,false);
            number.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            number.setTextColor(ThemeSkin.active.secondary);
            labels.addView(number,new LinearLayout.LayoutParams(-1,dp(15)));
        }
        LinearLayout.LayoutParams labelSize=new LinearLayout.LayoutParams(0,-2,1);
        labelSize.setMarginStart(dp(6));
        document.addView(labels,labelSize);
        line.addView(document,new LinearLayout.LayoutParams(0,dp(48),DOC_NAME));
        TextView action=cellText(s(uploaded?"saved":"upload_file"),12,false);
        FrameLayout file=new FrameLayout(this);
        file.addView(action,new FrameLayout.LayoutParams(-1,dp(34),Gravity.CENTER));
        file.setContentDescription(title+" · "+(uploaded?s("doc_preview"):action.getText()));
        file.setTag("guided-file-"+type);
        file.setOnClickListener(v->{if(!launching)documentReview.previewOrUpload(type,item);});
        file.setFocusable(true);
        document.setTag("guided-title-"+type);
        document.setFocusable(true);
        document.setOnClickListener(v->file.performClick());
        Runnable update=()->{
            boolean complete=uploaded&&DocumentMarks.read(item.optString("markConfirmed")).covers(required);
            progress.setImageDrawable(new OrderIcon(complete?Shape.DONE:Shape.OPEN,complete?0xff66eac1:0xffffc963));
            action.setTextColor(complete?0xff66eac1:ThemeSkin.active.accent);
            action.setBackground(panel(complete,false));
        };
        update.run();
        Runnable changed=()->{
            update.run();
            populateNavigation(root.findViewWithTag("guided-navigation"));
        };
        DocumentMarks checked=uploaded?DocumentMarks.read(item.optString("markConfirmed")):DocumentMarks.NONE;
        for(boolean stamp:new boolean[]{true,false}){
            FrameLayout cell=new FrameLayout(this);
            if(stamp?required.stamp:required.signature){
                CheckBox mark=markBox(item,stamp,stamp?checked.stamp:checked.signature,changed,title,true);
                cell.addView(mark,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
                cell.setOnClickListener(v->mark.performClick());
                cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            }else if(uploaded){
                TextView dash=cellText("—",13,false);
                dash.setTextColor(0xff7094aa);
                dash.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(dash,new FrameLayout.LayoutParams(-1,-1));
            }
            line.addView(cell,new LinearLayout.LayoutParams(0,dp(48),stamp?DOC_STAMP:DOC_SIGN));
        }
        line.addView(file,new LinearLayout.LayoutParams(0,dp(48),DOC_FILE));
        body.addView(line);
        View divider=new View(this);
        divider.setBackgroundColor(0x4470bad1);
        body.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }

    boolean documentRows()throws Exception{
        Set<String> types=OrderRequirements.checklist(order.data);
        Set<String> mandatory=OrderRequirements.requiredTypes(order.data.getJSONArray("required"));
        Map<String,JSONObject> documents=OrderRequirements.documents(order.data);
        JSONObject customer=OrderRequirements.customerFor(customers,order.data);
        boolean compact=types.size()>=4;
        orderSummary(compact);
        if(compact)documentColumns();
        else if(documents.isEmpty()){
            TextView intro=text(s("upload_intro"),13,false);
            intro.setTextColor(ThemeSkin.active.secondary);
            body.addView(intro);
        }
        for(String type:types){
            JSONObject item=documents.get(type);
            boolean uploaded=item!=null&&hasEvidence(type);
            DocumentMarks marks=uploaded&&!item.optBoolean("notApplicable")
                    ? OrderRequirements.marks(customer,type) : DocumentMarks.NONE;
            String title=OrderRequirements.documentName(words,type);
            if(compact){
                compactDocument(type,title,item,uploaded,marks);
                continue;
            }
            boolean done=uploaded&&DocumentMarks.read(item.optString("markConfirmed")).covers(marks);
            String detail=!uploaded&&mandatory.contains(type)?s("wf_required"):"";
            if(type.equals("invoice")&&order.data.has("invoiceNumber"))title+=" · "+order.data.optString("invoiceNumber");
            row(Shape.OPEN,title,detail,uploaded?s("saved"):s("upload_file"),done,
                ()->documentReview.previewOrUpload(type,item),item,marks);
        }
        body.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(compact?6:8)));
        return compact;
    }

    private void changePackages(int value){
        try{
            PackingPhotos.setCount(order,value);
            pendingChecks.clear();
            refresh();
        }catch(Exception e){error(e);}
    }

    private void packingRows()throws Exception{
        int count=PackingPhotos.count(order.data);
        LinearLayout counter=new LinearLayout(this);
        counter.setGravity(Gravity.CENTER_VERTICAL);
        for(boolean pallet:new boolean[]{false,true}){
            boolean selected=order.data.optBoolean("pallet")==pallet;
            TextView choice=button(s(pallet?"pack_pallet":"gc_box"),pallet?"package-pallet":"package-box",()->{
                if(selected)return;
                try{
                    order.data.put("pallet",pallet);
                    JSONObject checks=order.data.optJSONObject("guidedChecks");
                    if(checks!=null)for(String key:GuidedChecks.KEYS)
                        if(GuidedChecks.stage(key).equals("box"))checks.remove(key);
                    order.save(true,false);
                    pendingChecks.clear();
                    refresh();
                }catch(Exception e){error(e);refresh();}
            });
            choice.setSelected(selected);
            choice.setPadding(dp(3),0,dp(3),0);
            choice.setBackground(panel(false,selected));
            choice.setTextColor(selected?0xffabf6ff:ThemeSkin.active.secondary);
            choice.setMaxLines(1);
            choice.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(38),1);
            size.setMarginEnd(dp(pallet?14:4));
            counter.addView(choice,size);
        }
        for(int delta:new int[]{-1,1}){
            if(delta==1){
                TextView n=cellText(Integer.toString(count),15,true);
                n.setTag("package-count");
                counter.addView(n,new LinearLayout.LayoutParams(dp(40),dp(44)));
            }
            TextView control=button(delta<0?"\u2212":"+","package-"+(delta<0?"less":"more"),()->changePackages(count+delta));
            control.setPadding(0,0,0,0);
            control.setTextSize(21);
            control.setTextColor(ThemeSkin.active.accent);
            boolean enabled=delta<0?count>1&&!PackingPhotos.captured(PackingPhotos.find(order.data,"pack_extra_"+count)):count<999;
            control.setEnabled(enabled);
            control.setAlpha(enabled?1:.4f);
            counter.addView(control,new LinearLayout.LayoutParams(dp(44),dp(38)));
        }
        body.addView(counter,new LinearLayout.LayoutParams(-1,dp(50)));
        List<String> slots=PackingPhotos.slots(order.data);
        int done=0;
        for(String type:slots)if(PackingPhotos.captured(PackingPhotos.find(order.data,type)))done++;
        LinearLayout heading=new LinearLayout(this);
        TextView title=text(s("pack_proof"),12,true);
        title.setTextColor(ThemeSkin.active.secondary);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView progress=text(done+" / "+slots.size(),13,true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(6),0,dp(6),0);
        progress.setPadding(dp(6),0,dp(6),0);
        progress.setTag("pack-progress");
        progress.setTextColor(done==slots.size()?0xff66eac1:0xffffc963);
        heading.addView(progress);
        body.addView(heading,new LinearLayout.LayoutParams(-1,dp(22)));
        for(String type:slots){
            JSONObject item=PackingPhotos.find(order.data,type);
            boolean captured=PackingPhotos.captured(item);
            row(Shape.OPEN,words.type(type),"",s(captured?"doc_preview":"pl_photo"),captured,
                ()->documentReview.previewOrUpload(type,item));
        }
        body.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(4)));
    }

    void inspection(String stage)throws Exception{
        base(stepTitle(stage));
        boolean countOnly=order.data.optBoolean("countOnly");
        if(countOnly&&stage.equals("documents")){body.addView(text(s("wf_standalone"),14,true));return;}
        boolean compact=false;
        if(stage.equals("documents")){
            compact=documentRows();
        }else if(!countOnly){
            compact=true;
            packingRows();
        }else body.addView(text(s("gc_labels_help"),14,false));
        List<String> keys=new ArrayList<>();
        List<CheckBox> checks=new ArrayList<>();
        for(String key:GuidedChecks.required(order)){
            if(stage.equals("documents")||!belongsToStep(key,stage))continue;
            keys.add(key);
            CheckBox check=new CheckBox(this);
            checks.add(check);
            check.setText(GuidedChecks.label(order,words,key));
            check.setTextSize(key.equals("pouches")?10.5f:compact?12:13);
            if(compact)check.setIncludeFontPadding(false);
            check.setTextColor(ThemeSkin.active.text);
            boolean pallet=compact&&order.data.optBoolean("pallet");
            int inset=dp(pallet?1:compact?3:10);
            check.setPadding(dp(6),inset,dp(8),inset);
            check.setMinHeight(dp(pallet?32:compact?36:48));
            check.setButtonTintList(android.content.res.ColorStateList.valueOf(ThemeSkin.active.accent));
            check.setChecked(pendingChecks.getOrDefault(key,GuidedChecks.current(order,key)));
            check.setBackground(panel(check.isChecked(),false));
            check.setTag("guided-check-"+key);
            check.setOnCheckedChangeListener((v,on)->{
                pendingChecks.put(key,on);
                v.setBackground(panel(on,false));
            });
            body.addView(check);
            if(compact)body.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(pallet?2:4)));else gap(body);
        }
        boolean documents=stage.equals("documents");
        if(documents||compact)body.addView(new Space(this),new LinearLayout.LayoutParams(-1,0,1));
        TextView confirm=button(s(documents?"doc_review":compact?"pack_result":"gc_confirm_step"),"guided-confirm-step",()->{
            try{
                if(documents){
                    documentReview.show();
                    return;
                }
                boolean ready=order.data.optBoolean("countConfirmed")
                        &&(countOnly||finished("documents")&&order.evidenceComplete());
                if(!ready||checks.stream().anyMatch(check->!check.isChecked())){
                    Toast.makeText(this,s("wf_missing"),Toast.LENGTH_LONG).show();
                    return;
                }
            }catch(Exception e){error(e);return;}
            reviewer(who->{
                try{
                    GuidedChecks.confirm(OrderDossier.load(this,orderId),keys,who);
                    pendingChecks.clear();
                    page="result";
                    refresh();
                }catch(Exception e){error(e);}
            });
        });
        TextView later=button(s("gc_later"),"guided-skip-step",()->{
            pendingChecks.clear();
            page="result";
            refresh();
        });
        if(documents||compact){
            confirm.setMinHeight(dp(48));
            confirm.setPadding(dp(6),0,dp(6),0);
            confirm.setMaxLines(1);
            confirm.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            later.setMinHeight(dp(48));
        }
        if(compact){
            LinearLayout actions=new LinearLayout(this);
            later.setText(s("doc_column_later"));
            later.setContentDescription(s("gc_later"));
            actions.addView(later,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams primary=new LinearLayout.LayoutParams(0,dp(48),2);
            primary.setMarginStart(dp(8));
            actions.addView(confirm,primary);
            body.addView(actions);
            return;
        }
        body.addView(confirm);
        if(documents)body.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(8)));
        else gap(body);
        body.addView(later);
        if(!documents)gap(body);
    }
    boolean documentsReady()throws Exception{
        JSONArray evidence=order.data.getJSONArray("evidence");
        for(int i=0;i<evidence.length();i++){
            JSONObject item=evidence.getJSONObject(i);
            if(OrderRequirements.photoEvidence(item.optString("type")))continue;
            if(item.getJSONArray("drafts").length()>0||item.optJSONArray("pending")!=null&&item.optJSONArray("pending").length()>0)return false;
        }
        for(String type:OrderRequirements.requiredTypes(order.data.getJSONArray("required"))){
            if(!OrderRequirements.photoEvidence(type)&&!hasEvidence(type))return false;
        }
        return OrderRequirements.marksReady(order.data,OrderRequirements.customerFor(customers,order.data));
    }
    boolean hasEvidence(String type)throws Exception{JSONArray all=order.data.getJSONArray("evidence");for(int i=0;i<all.length();i++){JSONObject e=all.getJSONObject(i);if(type.equals(e.optString("type"))&&e.optJSONArray("drafts").length()==0&&(e.optJSONArray("pending")==null||e.optJSONArray("pending").length()==0)&&(e.has("accepted")||e.optBoolean("notApplicable")))return true;}return false;}
    void result()throws Exception{
        base(s("gc_result"));
        LinearLayout status=new LinearLayout(this);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(dp(4),dp(12),dp(4),dp(10));
        boolean complete=finished("result");
        ImageView emblem=symbol(complete?Shape.SHIELD:Shape.CLIPBOARD,complete?0xff4ce6a0:0xffffc963);
        android.graphics.drawable.GradientDrawable halo=new android.graphics.drawable.GradientDrawable();
        halo.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        halo.setColor(0x440c4654);
        halo.setStroke(dp(1),0xff599eae);
        emblem.setBackground(halo);
        emblem.setPadding(dp(10),dp(10),dp(10),dp(10));
        status.addView(emblem,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout details=column();
        details.setPaddingRelative(dp(6),0,0,0);
        details.addView(text(s(complete?"gc_ready":"gc_open_help"),20,true));
        TextView invoice=text(GuidedChecks.title(order,words),13,false);
        invoice.setTextColor(ThemeSkin.active.secondary);
        invoice.setPadding(dp(6),0,dp(6),dp(6));
        details.addView(invoice);
        status.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(status);
        for(String target:new String[]{"products","documents","box"}){
            if(order.data.optBoolean("countOnly")&&target.equals("documents"))continue;
            boolean done=finished(target);
            String detail=target.equals("products")?order.counts().count()+" · "+s("pl_products"):s(done?"saved":"wf_open");
            row(Shape.OPEN,stepTitle(target),detail,"",done,()->{page=target;refresh();});
        }
        body.addView(new Space(this),new LinearLayout.LayoutParams(1,0,1));
        gap(body);
        if(order.rows().isEmpty())action(s("wf_add_picklist"),"guided-result-picklist",this::picklist);
        action(s("gc_save_share"),"guided-save-share",()->advanced("transfer"));
        body.addView(button(s("wf_orders"),"guided-history",()->{launching=true;child.launch(new Intent(this,OrderWorkflowActivity.class).putExtra("language",language).putExtra("customerId",order.data.optString("customerId")));}));}
    void advanced(String tab){launching=true;child.launch(new Intent(this,OrderWorkflowActivity.class).putExtra("language",language).putExtra("orderId",orderId).putExtra("openTab",tab).putExtra("returnToGuided",true));}
    interface Reviewed {void accept(String who);}void reviewer(Reviewed run){EditText input=new EditText(this);input.setSingleLine();input.setText(order.data.optString("operator"));input.setTextColor(ThemeSkin.active.text);input.setHint(s("wf_reviewer"));android.app.AlertDialog d=new android.app.AlertDialog.Builder(this).setTitle(s("wf_reviewer")).setView(input).setPositiveButton(s("done"),null).setNegativeButton(s("back"),null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(w->{String name=input.getText().toString().trim();if(name.isEmpty()){input.setError(s("wf_reviewer"));return;}d.dismiss();run.accept(name);}));d.show();}
    void error(Exception e){android.util.Log.e("BMD-guided","Control operation",e);if(!isFinishing())Toast.makeText(this,words==null?"BMD":s("wf_error"),Toast.LENGTH_LONG).show();}
    @Override protected void onSaveInstanceState(Bundle out){packingCamera.save(out);out.putString("orderId",orderId);out.putString("page",page);out.putString("pickChoice",pickChoice);super.onSaveInstanceState(out);}
}
