package com.bmd.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.content.ContextCompat;

/** Floating silver emblem; the official white ChatGPT symbol stays unchanged. */
final class ChatGPTButton extends AppCompatImageButton {
    private static final float GLOW_DP=24,DEPTH_DP=8;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Drawable logo;private float visualLimit=Float.MAX_VALUE;
    ChatGPTButton(Context context){super(context);logo=ContextCompat.getDrawable(context,R.drawable.chatgpt_logo_white).mutate();setPadding(0,0,0,0);setLayerType(LAYER_TYPE_SOFTWARE,null);GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(24*getResources().getDisplayMetrics().density);setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,mask));}
    void fitVisualHeight(float limit){visualLimit=limit;invalidate();}
    private float visualSize(){return Math.max(1,Math.min(Math.min(getWidth(),getHeight()),visualLimit)-5*getResources().getDisplayMetrics().density);}
    float visualBottom(){return getTop()+getHeight()/2f+visualSize()/2;}
    @Override protected void onDraw(Canvas c){
        float dp=getResources().getDisplayMetrics().density,s=visualSize(),x=getWidth()/2f,y=getHeight()/2f,r=s/2;ThemeSkin skin=ThemeSkin.active;
        float corner=s*.26f;RectF outer=new RectF(x-r,y-r,x+r,y+r),face=new RectF(outer);face.inset(2*dp,2*dp);
        ink.setShader(null);ink.setColor(0x99000000);ink.setShadowLayer(10*dp,0,DEPTH_DP*dp,0x99000000);c.drawRoundRect(outer,corner,corner,ink);ink.clearShadowLayer();
        ink.setShadowLayer(GLOW_DP*dp,0,0,0x44000000|(skin.accent&0xffffff));ink.setShader(new LinearGradient(x-r,y-r,x+r,y+r,new int[]{0xfffaffff,0xffa4b9c9,0xfff4faff,0xff536c80,0xffdce9f3},null,Shader.TileMode.CLAMP));c.drawRoundRect(outer,corner,corner,ink);ink.clearShadowLayer();
        ink.setShader(new LinearGradient(x,y-r,x,y+r,new int[]{skin.halo,skin.top,skin.bottom},new float[]{0,.35f,1},Shader.TileMode.CLAMP));c.drawRoundRect(face,Math.max(1,corner-2*dp),Math.max(1,corner-2*dp),ink);
        ink.setShader(null);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(dp);ink.setColor(0x66000000|(skin.accent&0xffffff));c.drawRoundRect(face,Math.max(1,corner-2*dp),Math.max(1,corner-2*dp),ink);ink.setStyle(Paint.Style.FILL);
        c.save();Path clip=new Path();clip.addRoundRect(face,Math.max(1,corner-2*dp),Math.max(1,corner-2*dp),Path.Direction.CW);c.clipPath(clip);
        // The source vector includes generous transparent margins; enlarge its unchanged path.
        float extent=s*.70f;logo.setBounds(Math.round(x-extent),Math.round(y-extent),Math.round(x+extent),Math.round(y+extent));logo.draw(c);c.restore();
    }
}
