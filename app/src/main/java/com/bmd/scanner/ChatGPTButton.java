package com.bmd.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.content.ContextCompat;

/** Raised themed surround; the official white ChatGPT symbol stays unchanged. */
final class ChatGPTButton extends AppCompatImageButton {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Drawable logo;private float visualLimit=Float.MAX_VALUE;
    ChatGPTButton(Context context){super(context);logo=ContextCompat.getDrawable(context,R.drawable.chatgpt_logo_white).mutate();setPadding(0,0,0,0);setLayerType(LAYER_TYPE_SOFTWARE,null);GradientDrawable mask=new GradientDrawable();mask.setShape(GradientDrawable.OVAL);mask.setColor(Color.WHITE);setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,mask));}
    void fitVisualHeight(float limit){visualLimit=limit;invalidate();}
    @Override protected void onDraw(Canvas c){
        float dp=getResources().getDisplayMetrics().density,s=Math.max(1,Math.min(Math.min(getWidth(),getHeight()),visualLimit)-5*dp),x=getWidth()/2f,y=getHeight()/2f,r=s/2;ThemeSkin skin=ThemeSkin.active;
        ink.setShader(null);ink.setColor(0x99000000);ink.setShadowLayer(3*dp,0,2*dp,0x99000000);c.drawCircle(x,y+dp,r,ink);ink.clearShadowLayer();
        ink.setShader(new LinearGradient(x-r,y-r,x+r,y+r,new int[]{0xfffaffff,0xffa4b9c9,0xfff4faff,0xff536c80,0xffdce9f3},null,Shader.TileMode.CLAMP));c.drawCircle(x,y,r,ink);
        ink.setShader(new LinearGradient(x,y-r,x,y+r,new int[]{skin.halo,skin.top,skin.bottom},null,Shader.TileMode.CLAMP));c.drawCircle(x,y,r-2.2f*dp,ink);
        ink.setShader(null);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(dp);ink.setColor(skin.accent);c.drawCircle(x,y,r-3.5f*dp,ink);ink.setStyle(Paint.Style.FILL);
        c.save();Path clip=new Path();clip.addCircle(x,y,r-4*dp,Path.Direction.CW);c.clipPath(clip);ink.setShader(new LinearGradient(0,y-r,0,y,new int[]{0x55ffffff,0x00ffffff},null,Shader.TileMode.CLAMP));c.drawOval(x-r,y-r,x+r,y+r*.1f,ink);ink.setShader(null);
        // The source vector includes generous transparent margins; enlarge its unchanged path.
        float extent=s*.78f;logo.setBounds(Math.round(x-extent),Math.round(y-extent),Math.round(x+extent),Math.round(y+extent));logo.draw(c);c.restore();
    }
}

