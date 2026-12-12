package com.bmd.scanner;

import android.content.Context;
import android.graphics.*;
import android.text.Layout;
import android.text.TextPaint;
import android.view.Gravity;
import androidx.appcompat.widget.AppCompatTextView;

/** Shaped, translated menu text with the shared silver-rule wordmark treatment. */
final class HeaderWordmark extends AppCompatTextView {
    private static final int[] SILVER={0xffffffff,0xffd7e5ef,0xff9bb0c0,0xfff3f8fc};
    private boolean rulesVisible=true;
    private boolean homeRules;
    private boolean readableText;
    HeaderWordmark(Context context){super(context);}
    void setRulesVisible(boolean visible){rulesVisible=visible;invalidate();}
    void useHomeRules(){homeRules=true;rulesVisible=true;invalidate();}
    void useReadableText(){readableText=true;invalidate();}
    static void rules(Canvas canvas,float left,float right,float top,float bottom,float stroke){
        rule(canvas,left,right,top,stroke);
        rule(canvas,left,right,bottom,stroke);
    }
    static void rule(Canvas canvas,float left,float right,float y,float stroke){
        drawRule(canvas,left,right,y,stroke,ThemeSkin.active.titleGradient());
    }
    private static void drawRule(Canvas canvas,float left,float right,float y,float stroke,int[] colours){
        if(right<=left)return;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStrokeWidth(stroke);p.setStrokeCap(Paint.Cap.ROUND);
        p.setShader(new LinearGradient(left,y,right,y,colours,null,Shader.TileMode.CLAMP));
        canvas.drawLine(left,y,right,y,p);
    }
    @Override protected void onDraw(Canvas canvas){
        Layout layout=getLayout();if(layout==null){super.onDraw(canvas);return;}
        float density=getResources().getDisplayMetrics().density;
        float left=getCompoundPaddingLeft(),top=getExtendedPaddingTop();
        int available=getHeight()-getExtendedPaddingTop()-getExtendedPaddingBottom();
        if((getGravity()&Gravity.VERTICAL_GRAVITY_MASK)==Gravity.CENTER_VERTICAL)top+=Math.max(0,(available-layout.getHeight())/2f);
        TextPaint p=getPaint();int original=p.getColor();Shader shader=p.getShader();Paint.Style style=p.getStyle();float width=p.getStrokeWidth();
        canvas.save();canvas.translate(left,top);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth((readableText?.35f:1.6f)*density);p.setColor(0xff00101f);layout.draw(canvas);
        if(!readableText){p.setStrokeWidth(.65f*density);p.setColor(0xffc7dae8);layout.draw(canvas);}
        p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,0,0,Math.max(1,layout.getHeight()),SILVER,null,Shader.TileMode.CLAMP));layout.draw(canvas);
        canvas.restore();p.setShader(shader);p.setStyle(style);p.setStrokeWidth(width);p.setColor(original);
        if(rulesVisible && layout.getLineCount()>0){
            // Each rule follows its adjacent line after translation and wrapping.
            int last=layout.getLineCount()-1;
            int[] colours=homeRules?ThemeSkin.active.titleGradient():SILVER;
            drawRule(canvas,left+layout.getLineLeft(0),left+layout.getLineRight(0),
                    2*density,density,colours);
            drawRule(canvas,left+layout.getLineLeft(last),left+layout.getLineRight(last),
                    getHeight()-2*density,density,colours);
        }
    }
}
