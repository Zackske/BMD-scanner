package com.bmd.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

/** The home tile palette, artwork proportions and label layout, also used in Product Control. */
final class HomeTile extends View {
    static final int BLUE=0, GREEN=1, PURPLE=2, YELLOW=3, ARCHIVE=4, AUBERGINE=5;
    private static final int[][] PALETTE={
        {0xff31bdff,0xff071bc0,0xff73edff},{0xff39f997,0xff006b2b,0xff8affb3},
        {0xffd34cff,0xff460096,0xfff1a2ff},{0xffffed2c,0xffb67d00,0xfffff585},
        {0xffc48a51,0xff54270f,0xffffd599},{0xffc239b5,0xff59004e,0xffffa7ee}
    };
    private final int colour, artwork;
    private final String label;
    private final GradientDrawable mask=new GradientDrawable();

    HomeTile(Context context,int colour,int artwork,String label){
        super(context);
        this.colour=colour;this.artwork=artwork;this.label=label;
        setContentDescription(label);
        setFocusable(true);
        setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        mask.setColor(Color.WHITE);
        setForeground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),null,mask));
    }

    @Override public CharSequence getAccessibilityClassName(){return android.widget.Button.class.getName();}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width,resolveSize(Math.round(width*422f/392f),heightSpec));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);mask.setCornerRadius(w*.14f);
    }
    @Override protected void onDraw(Canvas canvas){
        drawTile(canvas,getContext(),new RectF(0,0,getWidth(),getHeight()),colour,artwork,label);
    }

    static void drawTile(Canvas canvas,Context context,RectF r,int colour,int artwork,String label){
        if(r.isEmpty())return;
        int[] c=PALETTE[colour];
        Drawable face=ReferenceArt.homeTile(c[0],c[1],c[2],r.width()*.14f);
        face.setBounds(Math.round(r.left),Math.round(r.top),Math.round(r.right),Math.round(r.bottom));
        face.draw(canvas);
        RectF frame=iconBounds(r);
        int ring=OrbitalArtwork.surfaceInk(c[0]);
        if(artwork==OrderFolder.ARTWORK)OrderFolder.YELLOW.draw(canvas,context,frame,0xffffec00);
        else OrbitalArtwork.draw(canvas,context,artwork,frame,ring);
        drawLabel(canvas,context,r,label);
    }
    static RectF iconBounds(RectF r){
        int size=Math.round(Math.min(r.width(),r.height())*.69f);
        float x=r.centerX()-size/2f,y=r.top+r.height()*.385f-size/2f;
        return new RectF(x,y,x+size,y+size);
    }
    static void drawLabel(Canvas canvas,Context context,RectF r,String label){
        int x=Math.round(r.left+r.width()*.06f),top=Math.round(r.top+r.height()*.59f);
        int width=Math.round(r.right-r.width()*.06f)-x,height=Math.round(r.bottom-r.height()*.1f)-top;
        if(width<=0||height<=0)return;
        TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(ThemeSkin.active.text);p.setTypeface(ReferenceArt.face(context,false,850));
        int lines=label.contains(" ")||label.contains("/")?2:1;
        StaticLayout layout=null;
        for(int size=Math.max(24,Math.round(width*.14f));size>=14;size--){
            p.setTextSize(size);
            layout=StaticLayout.Builder.obtain(label,0,label.length(),p,width)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
            if(layout.getHeight()<=height-8&&layout.getLineCount()<=lines)break;
        }
        canvas.save();canvas.translate(x,top+(height-layout.getHeight())/2f);
        layout.draw(canvas);canvas.restore();
    }
}
