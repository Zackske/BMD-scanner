package com.bmd.scanner;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

final class WorkflowText {
    final Context words;final String language;
    WorkflowText(Context c,String language){this.language=language;Configuration cfg=new Configuration(c.getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(language));words=c.createConfigurationContext(cfg);}
    String s(String key,Object...args){int id=words.getResources().getIdentifier("ui_"+key,"string",words.getPackageName());if(id==0)throw new IllegalArgumentException("Untranslated workflow label: "+key);return args.length==0?words.getString(id):words.getString(id,args);}
}
