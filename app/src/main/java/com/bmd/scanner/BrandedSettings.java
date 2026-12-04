package com.bmd.scanner;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.*;

/** Fixed symmetric ribbons and brand; settings content scrolls above the footer band. */
final class BrandedSettings extends android.view.ViewGroup {
    private final UiArt.Backdrop background;private final ScrollView scroll;private final UiArt.Brand brand;
    BrandedSettings(Context c,LinearLayout content){super(c);setTag("branded-settings");background=new UiArt.Backdrop(c){@Override protected void onDraw(Canvas canvas){ReferenceArt.background(canvas,getWidth(),getHeight(),false);canvas.save();canvas.translate(0,getHeight());canvas.scale(1,-1);ReferenceArt.ribbon(canvas,getWidth(),topRibbonY(getWidth()),ThemeSkin.active,true);canvas.restore();}};scroll=new ScrollView(c);scroll.setFillViewport(false);scroll.setClipToPadding(true);scroll.addView(content);brand=new UiArt.Brand(c,ThemeSkin.active);brand.setTag("theme-brand");addView(background);addView(scroll);addView(brand);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private float topRibbonY(int width){return width*300f/868-24*getResources().getDisplayMetrics().density;}
    private float[] footer(int w,int h){return new HomeGeometry(w,h).brandBelowRibbon(topRibbonY(w)+28*getResources().getDisplayMetrics().density);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){int w=MeasureSpec.getSize(widthSpec),h=MeasureSpec.getSize(heightSpec);setMeasuredDimension(w,h);float[] b=footer(w,h);background.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY));int contentHeight=Math.max(1,(int)Math.floor(h-topRibbonY(w)-w*.04f-dp(12)));scroll.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(contentHeight,MeasureSpec.EXACTLY));brand.measure(MeasureSpec.makeMeasureSpec(Math.round(b[2])-Math.round(b[0]),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.round(b[3])-Math.round(b[1]),MeasureSpec.EXACTLY));}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){int w=r-l,h=b-t;float[] box=footer(w,h);background.layout(0,0,w,h);scroll.layout(0,0,w,scroll.getMeasuredHeight());brand.layout(Math.round(box[0]),Math.round(box[1]),Math.round(box[2]),Math.round(box[3]));}
}

