package com.bmd.scanner;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class StockButtons extends View {
    enum Type { COUNT, SHUTTER, FINISH }
    private final Type type;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int number;
    StockButtons(Context context,Type type){
        super(context);
        this.type=type;
        // Cache each small control separately so camera frames never redraw its gradients.
        setLayerType(LAYER_TYPE_SOFTWARE,null);
        pen.setDither(true);
        pen.setSubpixelText(true);
        setFocusable(true);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(ReferenceArt.face(context,false,850));
    }
    void number(int n){if(number!=n){number=n;invalidate();}}
    private ValueAnimator pulse;
    private float intensity;
    private float live;
    private ValueAnimator transition;
    @Override public void setSelected(boolean selected){
        boolean changed=selected!=isSelected();
        super.setSelected(selected);
        if(changed && type==Type.SHUTTER){
            if(transition!=null)transition.cancel();
            float target=selected?1f:0f;
            if(isShown() && isLaidOut() && ValueAnimator.areAnimatorsEnabled()){
                transition=ValueAnimator.ofFloat(live,target);
                transition.setDuration(Math.round(460*Math.abs(target-live)));
                transition.addUpdateListener(a->{live=(float)a.getAnimatedValue();invalidate();});
                transition.start();
            }else live=target;
        }
        updatePulse();
        invalidate();
    }
    @Override public void onVisibilityAggregated(boolean visible){
        super.onVisibilityAggregated(visible);
        if(visible)updatePulse();else stopPulse();
    }
    @Override protected void onDetachedFromWindow(){
        if(transition!=null)transition.end();
        stopPulse();
        super.onDetachedFromWindow();
    }
    private void stopPulse(){
        if(pulse!=null) pulse.cancel();
        pulse=null;
        intensity=0;
    }
    private void updatePulse(){
        if(type!=Type.SHUTTER || !isSelected() || !isShown()
                || getWindowVisibility()!=VISIBLE || !ValueAnimator.areAnimatorsEnabled()){
            stopPulse();
            return;
        }
        if(pulse!=null)return;
        pulse=ValueAnimator.ofFloat(0,1);
        pulse.setDuration(900);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(a->{intensity=a.getAnimatedFraction();invalidate();});
        pulse.start();
    }
    private void glass(Canvas c,float x,float top,float bottom,float radius,int... colors){
        pen.setStyle(Paint.Style.FILL);
        pen.setShader(new LinearGradient(0,top,0,bottom,colors,null,Shader.TileMode.CLAMP));
        c.drawRoundRect(-x,top,x,bottom,radius,radius,pen);
        pen.setShader(null);
    }
    private void tile(Canvas c){
        glass(c,29,-29,29,11,0xffd5ffff,0xff02eaff,0xff006086,0xff00d9ff);
        glass(c,27.5f,-27.5f,27.5f,10,0xff004b69,0xff001223,0xff0089af);
        glass(c,26.8f,-26.8f,26.8f,9.5f,0xff1389ae,0xff003551,0xff00182e,0xff002639);
        pen.setShader(new LinearGradient(-12,-27,-9,-9,0x88ffffff,0x00ffffff,Shader.TileMode.CLAMP));
        c.drawRoundRect(-26,-26,26,-6,9,9,pen);
        pen.setShader(null);
    }
    private void finishDocument(Canvas c){
        Path page=new Path();
        page.moveTo(-14,-17);page.quadTo(-14,-20,-11,-20);
        page.lineTo(5,-20);page.lineTo(14,-11);page.lineTo(14,17);
        page.quadTo(14,20,11,20);page.lineTo(-11,20);
        page.quadTo(-14,20,-14,17);page.close();
        page.moveTo(5,-20);page.lineTo(5,-11);page.lineTo(14,-11);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(3.6f);
        pen.setShadowLayer(1.3f,0,1,0x9900091c);
        pen.setShader(new LinearGradient(0,-20,0,20,new int[]{
            0xffffffff,0xffc7dae7,0xffffffff,0xffa5bccb,0xffeefaff
        },null,Shader.TileMode.CLAMP));
        c.drawPath(page,pen);
        Path tick=new Path();
        tick.moveTo(-8,5);tick.lineTo(-3,10);tick.lineTo(8,-1);
        pen.setStrokeWidth(4.6f);
        pen.setShader(new LinearGradient(0,-2,0,12,0xff9affd9,0xff17ef9e,Shader.TileMode.CLAMP));
        c.drawPath(tick,pen);
        pen.clearShadowLayer();
        pen.setShader(null);
    }
    private void checklist(Canvas c){
        glass(c,24,-26,-8,9,0xffcaffee,0xff69ffca,0xff33eaa7,0xff16bb89);
        String digits=String.valueOf(number);
        pen.setColor(0xff001a32);
        pen.setTextSize(16);
        if(pen.measureText(digits)>40)pen.setTextSize(16*40/pen.measureText(digits));
        Rect bounds=new Rect();
        pen.getTextBounds(digits,0,digits.length(),bounds);
        c.drawText(digits,0,-17-bounds.exactCenterY(),pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(3.2f);
        Path tick=new Path();
        for(int y=-1;y<=19;y+=10){
            tick.rewind();
            tick.moveTo(-19,y);tick.lineTo(-16,y+2.6f);tick.lineTo(-10,y-3);
            pen.setShader(new LinearGradient(0,y-3,0,y+3,0xffa0ffdf,0xff1af2a8,Shader.TileMode.CLAMP));
            c.drawPath(tick,pen);
            pen.setShader(new LinearGradient(0,y-1.6f,0,y+1.6f,Color.WHITE,0xffc6dce7,Shader.TileMode.CLAMP));
            c.drawLine(-4,y,18,y,pen);
            pen.setShader(null);
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float scale=Math.min(getWidth(),getHeight())/60f;
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(scale,scale);
        if(type!=Type.SHUTTER){
            if(isPressed())c.scale(.94f,.94f);
            tile(c);
            if(type==Type.COUNT)checklist(c);
            else finishDocument(c);
            return;
        }
        shutter(c);
    }
    private final SweepGradient silver=new SweepGradient(0,0,new int[]{
        0xff687685,0xffffffff,0xff778796,0xffeef7ff,0xff556679,0xffffffff,
        0xff8795a7,0xffffffff,0xff687685},null);
    private final RadialGradient lens=new RadialGradient(0,2,26,new int[]{
        0xff00566c,0xff002536,0xff001425,0xff16435a,0xff000b19},
        new float[]{0,.53f,.84f,.96f,1},Shader.TileMode.CLAMP);
    private final LinearGradient sheen=new LinearGradient(-6,-26,0,-6,
        0x9fe0f7ff,0x00ffffff,Shader.TileMode.CLAMP);
    private final RadialGradient liveLens=new RadialGradient(0,-3,29,new int[]{
        0xffff3846,0xffe10b26,0xff8a0017,0xff400010},
        new float[]{0,.58f,.87f,1},Shader.TileMode.CLAMP);
    private final Path aperture=makeAperture();
    private static Path makeAperture(){
        Path p=new Path();
        p.addCircle(0,0,13,Path.Direction.CW);
        for(int i=0;i<6;i++){
            p.moveTo(-2.9f,-5);p.lineTo(12,-5);
            Matrix turn=new Matrix();turn.setRotate(60);p.transform(turn);
        }
        return p;
    }
    private void shutter(Canvas c){
        if(isPressed())c.scale(.95f,.95f);
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(0xff001525);
        c.drawCircle(0,0,29.8f,pen);
        pen.setShader(silver);
        c.drawCircle(0,0,29.4f,pen);
        pen.setShader(null);
        pen.setColor(0xff00111d);
        c.drawCircle(0,0,26.5f,pen);
        pen.setShader(lens);
        c.drawCircle(0,0,26,pen);
        if(live>0){
            pen.setShader(liveLens);
            pen.setAlpha(Math.round(255*live));
            c.drawCircle(0,0,26,pen);
            pen.setAlpha(255);
        }
        pen.setShader(sheen);
        c.drawOval(-22,-24,18,-6,pen);
        pen.setShader(null);
        if(live>.4f){
            float t=(live-.4f)/.6f;
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1.1f+intensity*.55f);
            pen.setARGB(Math.round(t*(90+155*intensity)),255,182,174);
            c.drawCircle(0,0,19+4.8f*intensity,pen);
            pen.setColor(Color.WHITE);
            pen.setAlpha(Math.round(255*t));
            pen.setStrokeWidth(2.2f);
            float edge=6+6*t;
            c.save();
            for(int i=0;i<4;i++){
                c.drawLine(-edge,-edge,-edge+5,-edge,pen);
                c.drawLine(-edge,-edge,-edge,-edge+5,pen);
                c.rotate(90);
            }
            c.restore();
            c.drawLine(-13*t,0,13*t,0,pen);
        }
        if(live<.6f){
            float t=live/.6f;
            c.save();
            c.rotate(45*t);
            c.scale(1-.55f*t,1-.55f*t);
            pen.setStyle(Paint.Style.STROKE);
            pen.setShadowLayer(3.5f,0,0,0xaa00dfff);
            pen.setStrokeWidth(1.9f);
            pen.setColor(0xff00f5ff);
            pen.setAlpha(Math.round(255*(1-t)));
            c.drawPath(aperture,pen);
            pen.clearShadowLayer();
            c.restore();
        }
    }
}
