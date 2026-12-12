package com.bmd.scanner;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

final class WorkflowText {
    final Context words;final String language;
    WorkflowText(Context c,String language){this.language=language;Configuration cfg=new Configuration(c.getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(language));words=c.createConfigurationContext(cfg);}
    String time(long value){return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT,Locale.forLanguageTag(language)).format(new java.util.Date(value))+" · "+java.util.TimeZone.getDefault().getID();}
    String type(String type){
        if(type.startsWith("pack_extra_"))return s("pack_extra")+" "+type.substring("pack_extra_".length());
        if(type.startsWith("pack_side_"))return s("pack_side")+" "+type.substring("pack_side_".length());
        if(PackingPhotos.BASE.contains(type))return s(type);
        switch(type){case "invoice":return "Invoice";case "shipment":return "Shipmentlist";case "customer_invoice":return s("wf_customer_invoice");case "coo":return "CoO";case "eur1":return "EUR.1";case "coc":return "CoC";case "awb":return "(H)AWB";case "nefeza":return s("wf_nefeza");case "closed_box":return s("wf_closed_box");case "shipping_label":return s("wf_shipping_label");case "damage":return s("wf_damage");default:return s("wf_other");}}
    String s(String key,Object...args){int id=words.getResources().getIdentifier("ui_"+key,"string",words.getPackageName());if(id==0)throw new IllegalArgumentException("Untranslated workflow label: "+key);return args.length==0?words.getString(id):words.getString(id,args);}
}
