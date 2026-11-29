package com.bmd.scanner;

import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.*;
import java.text.NumberFormat;
import java.util.Locale;

/** Offline reference supplied by Jack, accessible through the Home work-instructions tile. */
public class WorkInstructionsActivity extends AppCompatActivity {
    WorkflowText words;private LinearLayout root,table;private final float[] widths={.23f,.41f,.18f,.18f};
    @Override public void onCreate(Bundle state){ThemeSkin.prepare(this);super.onCreate(state);String language=getIntent().getStringExtra("language");if(language==null)language="nl";words=new WorkflowText(this,language);LocaleUi.apply(this,language);ThemeSkin.window(this);setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(10),0,dp(10),dp(10));FrameLayout shell=new FrameLayout(this);shell.setBackgroundColor(ThemeSkin.active.background);shell.addView(new UiArt.Backdrop(this),new FrameLayout.LayoutParams(-1,-1));shell.addView(root);ViewCompat.setOnApplyWindowInsetsListener(shell,(v,insets)->{androidx.core.graphics.Insets in=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsetsCompat.CONSUMED;});setContentView(shell);ViewCompat.requestApplyInsets(shell);
        root.addView(new MenuHeader(this,"book",words.s("work_instructions"),words.s("back"),this::finish),new LinearLayout.LayoutParams(-1,-2));TextView title=label(words.s("wi_cartons"),22,true);title.setPadding(dp(10),dp(12),dp(10),dp(14));root.addView(title);LinearLayout headings=row(new String[]{words.s("wi_code"),words.s("wi_dimensions"),words.s("wi_products"),words.s("wi_weight")},true);root.addView(headings,new LinearLayout.LayoutParams(-1,dp(52)));
        ScrollView scroll=new ScrollView(this);scroll.setTag("carton-reference-scroll");table=new LinearLayout(this);table.setOrientation(LinearLayout.VERTICAL);scroll.addView(table);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));NumberFormat format=NumberFormat.getNumberInstance(Locale.forLanguageTag(language));format.setMaximumFractionDigits(1);format.setGroupingUsed(false);
        for(CartonCatalog.Box box:CartonCatalog.ALL){LinearLayout item=row(new String[]{box.code,box.dimensions(),format.format(box.products),format.format(box.grams/1000d)+" kg"},false);item.setTag("carton-reference-"+box.code);item.setBackground(UiArt.card(ThemeSkin.active.top,ThemeSkin.active.bottom,ThemeSkin.active.edge,dp(16)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(66));p.bottomMargin=dp(8);table.addView(item,p);}
        if(android.animation.ValueAnimator.areAnimatorsEnabled()){table.setAlpha(0);table.setTranslationY(dp(16));table.animate().alpha(1).translationY(0).setDuration(650).start();}
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String value,int size,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextColor(ThemeSkin.active.text);v.setTextSize(size);v.setTypeface(ReferenceArt.face(this,false,bold?850:550));v.setIncludeFontPadding(false);v.setPadding(dp(6),dp(6),dp(6),dp(6));v.setGravity(Gravity.CENTER_VERTICAL);v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);return v;}
    private LinearLayout row(String[] values,boolean heading){LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);for(int i=0;i<values.length;i++){TextView v=label(values[i],heading?12:14,heading||i==0);v.setTag("carton-cell");v.setMaxLines(heading?3:1);v.setAutoSizeTextTypeUniformWithConfiguration(heading?10:11,heading?12:14,1,android.util.TypedValue.COMPLEX_UNIT_SP);if(heading)v.setTextColor(ThemeSkin.active.secondary);if(i>=2)v.setGravity(Gravity.CENTER);line.addView(v,new LinearLayout.LayoutParams(0,-1,widths[i]));}return line;}
}
