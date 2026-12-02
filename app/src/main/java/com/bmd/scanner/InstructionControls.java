package com.bmd.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

/** Compact private-package import and fixed search overlay, using the portal's control styling. */
final class InstructionControls {
    private static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    private static GradientDrawable surface(Context c,int alpha,float radius){
        ThemeSkin skin=ThemeSkin.active;GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{skin.top,skin.bottom});
        d.setCornerRadius(dp(c,radius));d.setStroke(dp(c,1),(alpha<<24)|(skin.accent&0xffffff));return d;
    }
    private static TextView text(Context c,String value,int size,int weight,int colour){
        TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(colour);t.setTypeface(ReferenceArt.face(c,false,weight));t.setIncludeFontPadding(false);return t;
    }
    static View importer(Context c,WorkflowText words,Runnable action){
        ThemeSkin skin=ThemeSkin.active;LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(c,68));row.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,10));row.setBackground(surface(c,150,16));
        GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(dp(c,16));row.setForeground(new RippleDrawable(ColorStateList.valueOf(0x24ffffff),null,mask));
        row.setTag("instructions-import");row.setClickable(true);row.setFocusable(true);row.setContentDescription(words.s("wi_import_pack"));row.setOnClickListener(v->action.run());
        row.addView(new UiArt.Icon(c,"folder-archive",0xffd8eaf5),new LinearLayout.LayoutParams(dp(c,28),dp(c,28)));
        LinearLayout captions=new LinearLayout(c);captions.setOrientation(LinearLayout.VERTICAL);TextView title=text(c,words.s("work_instructions"),16,900,skin.text);title.setMaxLines(1);title.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);captions.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView subtitle=text(c,words.s("wi_import_pack"),12,700,skin.secondary);subtitle.setMaxLines(2);subtitle.setAutoSizeTextTypeUniformWithConfiguration(11,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);LinearLayout.LayoutParams sub=new LinearLayout.LayoutParams(-1,-2);sub.topMargin=dp(c,3);captions.addView(subtitle,sub);
        LinearLayout.LayoutParams copy=new LinearLayout.LayoutParams(0,-2,1);copy.setMarginStart(dp(c,10));copy.setMarginEnd(dp(c,10));row.addView(captions,copy);
        FrameLayout circle=new FrameLayout(c);circle.setBackground(surface(c,255,22));circle.addView(new UiArt.Icon(c,"upload",skin.accent,true),new FrameLayout.LayoutParams(dp(c,22),dp(c,22),Gravity.CENTER));circle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(circle,new LinearLayout.LayoutParams(dp(c,42),dp(c,42)));return row;
    }
    static final class SearchBar extends LinearLayout {
        final EditText input;private final FrameLayout clear;
        SearchBar(Context c,WorkflowText words){
            super(c);ThemeSkin skin=ThemeSkin.active;setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(c,14),0,dp(c,4),0);setBackground(surface(c,220,25));setElevation(dp(c,5));setTag("instruction-search-overlay");
            addView(new UiArt.Icon(c,"search",skin.accent,true),new LinearLayout.LayoutParams(dp(c,21),dp(c,21)));
            input=new EditText(c);input.setTag("instruction-search-input");input.setSingleLine(true);input.setTextSize(16);input.setTextColor(skin.text);input.setHintTextColor(skin.secondary);input.setTypeface(ReferenceArt.face(c,false,700));input.setBackground(null);input.setPadding(dp(c,10),0,dp(c,4),0);input.setHint(words.s("wi_search"));input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);addView(input,new LinearLayout.LayoutParams(0,-1,1));
            clear=new FrameLayout(c);clear.setTag("instruction-search-clear");clear.setContentDescription(words.s("wi_clear_search"));clear.setClickable(true);clear.setFocusable(true);clear.addView(new UiArt.Icon(c,"close",skin.secondary,true),new FrameLayout.LayoutParams(dp(c,16),dp(c,16),Gravity.CENTER));clear.setOnClickListener(v->input.setText(""));addView(clear,new LinearLayout.LayoutParams(dp(c,44),dp(c,48)));setHasQuery(false);
        }
        void setHasQuery(boolean value){clear.setVisibility(value?View.VISIBLE:View.INVISIBLE);}
    }
}
