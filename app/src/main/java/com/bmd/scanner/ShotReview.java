package com.bmd.scanner;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.TextView;
import java.util.*;

/** Pan and zoom one immutable capture. No camera commands or recounts during review. */
final class ShotReview extends ScanOverlay {
    private final RectF photo=new RectF();
    private final Paint filter=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final GestureDetector taps;
    private final ScaleGestureDetector pinch;
    private final TextView control;
    private final Context words;
    private Bitmap frame;
    private float zoom=1, lastX,lastY,centreX,centreY;
    private final float density;

    ShotReview(Context context,ProductCatalog colours,TextView button,Context words){
        super(context);
        this.words=words;
        density=getResources().getDisplayMetrics().density;
        stockMode();
        catalog(colours);
        setLayerType(LAYER_TYPE_NONE,null);
        setTag("shot-review");
        setVisibility(GONE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(words.getString(R.string.ui_shot_gestures));
        control=button;
        control.setOnClickListener(v->toggle(photo.left+centreX*photo.width(),photo.top+centreY*photo.height()));
        taps=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                return hasOnClickListeners()&&performClick();
            }
            @Override public boolean onDoubleTap(MotionEvent e){toggle(e.getX(),e.getY());return true;}
        });
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector d){
                lastX=d.getFocusX();lastY=d.getFocusY();
                return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d){
                transform(zoom*d.getScaleFactor(),lastX,lastY,d.getFocusX(),d.getFocusY());
                lastX=d.getFocusX();lastY=d.getFocusY();
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
    }

    void show(Bitmap image,List<ScanTracker.Item> items){
        frame=image;
        // Keep off-centre labels in view on the first button zoom.
        centreX=centreY=.5f;
        if(!items.isEmpty()){
            float x=0,y=0;
            for(ScanTracker.Item item:items){x+=item.x();y+=item.y();}
            centreX=x/items.size();centreY=y/items.size();
        }
        update(items);
        setVisibility(VISIBLE);
        control.setVisibility(VISIBLE);
        resetView();
    }

    void clear(){
        setVisibility(GONE);
        control.setVisibility(GONE);
        frame=null;
        photo.setEmpty();
        zoom=1;
        update(Collections.emptyList());
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        resetView();
    }
    private void resetView(){
        zoom=1;
        if(frame==null||getWidth()==0||getHeight()==0)return;
        float s=Math.min(getWidth()/(float)frame.getWidth(),getHeight()/(float)frame.getHeight());
        float w=frame.getWidth()*s,h=frame.getHeight()*s;
        photo.set(0,0,w,h);
        photo.offset((getWidth()-w)/2,(getHeight()-h)/2);
        updateButton();
        invalidate();
    }
    private void toggle(float x,float y){
        if(zoom>1)resetView();
        else transform(3,x,y,getWidth()/2f,getHeight()/2f);
    }
    private static float bound(float x,float size,float viewport){
        return size<=viewport?(viewport-size)*.5f:Math.max(viewport-size,Math.min(0,x));
    }
    private void transform(float requested,float x,float y,float nextX,float nextY){
        if(frame==null||photo.isEmpty()||!Float.isFinite(requested))return;
        float z=Math.max(1,Math.min(8,requested));
        if(z==1){if(zoom!=1)resetView();return;}
        float scale=z/zoom,w=photo.width()*scale,h=photo.height()*scale;
        float l=bound(nextX+(photo.left-x)*scale,w,getWidth());
        float t=bound(nextY+(photo.top-y)*scale,h,getHeight());
        photo.set(l,t,l+w,t+h);
        if(z!=zoom){zoom=z;updateButton();}
        invalidate();
    }
    private void updateButton(){
        String label=zoom==1?"+  "+words.getString(R.string.ui_shot_zoom):"↺  "+String.format(words.getResources().getConfiguration().getLocales().get(0),"%.1f",zoom)+"×";
        if(!label.contentEquals(control.getText())){
            control.setText(label);
            control.setContentDescription(words.getString(zoom==1?R.string.ui_shot_zoom:R.string.ui_shot_full));
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        taps.onTouchEvent(e);
        pinch.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_POINTER_UP){
            int i=e.getActionIndex()==0?1:0;
            lastX=e.getX(i);lastY=e.getY(i);
        }else if(e.getPointerCount()==1){
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE)
                transform(zoom,lastX,lastY,e.getX(),e.getY());
            lastX=e.getX();lastY=e.getY();
        }
        return true;
    }
    @Override protected void onDraw(Canvas c){
        if(frame==null||photo.isEmpty())return;
        c.drawBitmap(frame,null,photo,filter);
        drawStock(c,density,getWidth(),getHeight(),photo);
    }
}
