package com.bmd.scanner;

import android.app.*;
import android.graphics.Color;
import android.text.*;
import android.widget.*;
import org.json.*;
import java.util.*;

final class CustomerChooser {
    interface Chosen {void choose(JSONObject customer);}
    static void delivery(Activity a,JSONObject owner,WorkflowText words,Chosen chosen){
        if(owner==null){chosen.choose(null);return;}
        List<JSONObject> profiles=CustomerIdentity.profiles(owner);
        if(profiles.size()==1){chosen.choose(profiles.get(0));return;}
        LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,12,20,16);panel.setBackgroundColor(ThemeSkin.active.background);
        TextView hint=new TextView(a);hint.setText(words.s("wf_delivery_profile_help"));hint.setTextColor(ThemeSkin.active.secondary);hint.setTextSize(15);hint.setPadding(0,0,0,18);panel.addView(hint);
        ListView list=new ListView(a);list.setTag("customer-delivery-profiles");panel.addView(list,new LinearLayout.LayoutParams(-1,Math.round(a.getResources().getDisplayMetrics().heightPixels*.43f)));
        List<String> labels=new ArrayList<>();for(JSONObject profile:profiles){JSONObject address=profile.optJSONObject("address");labels.add(profile.optString("deliveryProfileName")+"\n"+profile.optString("customerId")+" · "+new Locale("",profile.optString("country")).getDisplayCountry(Locale.forLanguageTag(words.language))+(address==null?"":"\n"+address.optString("street1")+" "+address.optString("city")));}
        list.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,labels){@Override public android.view.View getView(int p,android.view.View v,android.view.ViewGroup parent){TextView t=(TextView)super.getView(p,v,parent);t.setTextColor(ThemeSkin.active.text);t.setTextSize(16);t.setSingleLine(false);t.setPadding(t.getPaddingLeft(),18,t.getPaddingRight(),18);return t;}});
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(words.s("wf_delivery_profile")).setView(panel).setNegativeButton(words.s("back"),null).create();list.setOnItemClickListener((parent,view,position,id)->{dialog.dismiss();chosen.choose(profiles.get(position));});dialog.show();
    }
    static void show(Activity a,JSONArray customers,WorkflowText words,Chosen chosen){
        LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,12,20,16);panel.setBackgroundColor(ThemeSkin.active.background);
        EditText search=new EditText(a);search.setSingleLine();search.setHint(words.s("gc_search_customer"));search.setTextColor(ThemeSkin.active.text);search.setHintTextColor(ThemeSkin.active.secondary);panel.addView(search);
        ListView list=new ListView(a);panel.addView(list,new LinearLayout.LayoutParams(-1,Math.round(a.getResources().getDisplayMetrics().heightPixels*.48f)));List<JSONObject> filtered=new ArrayList<>();List<String> labels=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,labels){@Override public android.view.View getView(int p,android.view.View v,android.view.ViewGroup parent){TextView t=(TextView)super.getView(p,v,parent);t.setTextColor(ThemeSkin.active.text);t.setTextSize(16);t.setSingleLine(false);return t;}};list.setAdapter(adapter);
        Runnable render=()->{filtered.clear();labels.clear();String q=DocumentIdentity.normalized(search.getText().toString());for(int i=0;i<customers.length();i++){JSONObject c=customers.optJSONObject(i);String label=c.optString("name")+" · "+new Locale("",c.optString("country")).getDisplayCountry(Locale.forLanguageTag(words.language));if((CustomerIdentity.searchText(c)+" "+DocumentIdentity.normalized(label)).contains(q)){filtered.add(c);labels.add(label);}}adapter.notifyDataSetChanged();};
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(words.s("gc_choose_customer")).setView(panel).setNegativeButton(words.s("back"),null).create();list.setOnItemClickListener((p,v,n,id)->{JSONObject c=filtered.get(n);dialog.dismiss();delivery(a,c,words,chosen);});search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render.run();}public void afterTextChanged(Editable e){}});render.run();dialog.show();
    }
}
