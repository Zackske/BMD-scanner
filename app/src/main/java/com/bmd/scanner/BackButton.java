package com.bmd.scanner;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

/** Silver outlined capsule, with the same circular arrow in compact camera toolbars. */
final class BackButton extends FrameLayout {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final Path arrow=new Path(),capsule=new Path();
    private final String caption;
    private final boolean camera;
    private final float captionBreathingRoom;
    private final androidx.appcompat.widget.AppCompatTextView captionView;
    private Shader silver;
    BackButton(Context context,String label){this(context,label,false);}
    BackButton(Context context,String label,boolean camera){
        super(context);density=getResources().getDisplayMetrics().density;this.camera=camera;
        setWillNotDraw(false);setContentDescription(label);setClickable(true);setFocusable(true);
        setMinimumWidth(Math.round(44*density));setMinimumHeight(Math.round(44*density));setTag("back-button");
        String text=label==null?"":label.trim();caption=text.length()>14?context.getString(R.string.ui_back):text;
        captionView=new androidx.appcompat.widget.AppCompatTextView(context);
        captionView.setText(caption);captionView.setTypeface(ReferenceArt.face(context,false,900));captionView.setTextColor(0xffd7e5ef);
        captionView.setGravity(android.view.Gravity.CENTER);captionView.setIncludeFontPadding(false);captionView.setPadding(0,0,0,0);captionView.setSingleLine(true);
        captionView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,12);captionView.setTag("back-caption");
        android.content.res.Configuration dutch=new android.content.res.Configuration(getResources().getConfiguration());dutch.setLocale(java.util.Locale.forLanguageTag("nl"));
        Paint reference=new Paint(captionView.getPaint());reference.setTextSize(12*density);
        // Keep the Dutch 108 dp capsule's free space, then size every translation at the same font size.
        captionBreathingRoom=Math.max(12*density,54*density-reference.measureText(context.createConfigurationContext(dutch).getString(R.string.ui_back)));
        captionView.setShadowLayer(.6f*density,0,.7f*density,0xff00101f);captionView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(captionView,new FrameLayout.LayoutParams(-1,-1));
    }
    int preferredWidth(){return camera||caption.isEmpty()?Math.round(44*density):Math.max(Math.round(68*density),(int)Math.ceil(54*density+captionBreathingRoom+android.text.Layout.getDesiredWidth(caption,captionView.getPaint())));}
    private float artworkWidth(int width){return Math.min(width,captionView.getVisibility()==VISIBLE?preferredWidth():44*density);}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        setMeasuredDimension(resolveSize(preferredWidth(),widthSpec),resolveSize(Math.round(48*density),heightSpec));
        boolean show=!camera&&!caption.isEmpty()&&getMeasuredWidth()>=preferredWidth();int visibility=show?VISIBLE:GONE;
        if(captionView.getVisibility()!=visibility)captionView.setVisibility(visibility);
        float width=artworkWidth(getMeasuredWidth());
        if(show)captionView.measure(MeasureSpec.makeMeasureSpec(Math.max(1,Math.round(width-54*density)),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(getMeasuredHeight(),MeasureSpec.EXACTLY));
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        if(captionView.getVisibility()!=VISIBLE)return;
        float width=artworkWidth(getWidth()),offset=(getWidth()-width)/2f;
        boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
        int start=Math.round(offset+(rtl?8:46)*density),end=Math.round(offset+width-(rtl?46:8)*density);
        captionView.layout(start,0,end,getHeight());
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);silver=null;}
    @Override public void setPressed(boolean pressed){
        super.setPressed(pressed);animate().cancel();float scale=pressed?.94f:1;
        if(ValueAnimator.areAnimatorsEnabled())animate().scaleX(scale).scaleY(scale).setDuration(pressed?90:180).start();
        else{setScaleX(scale);setScaleY(scale);}invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float size=Math.max(0,Math.min(40*density,Math.min(getWidth(),getHeight())-4*density));if(size==0)return;
        float visualWidth=artworkWidth(getWidth()),offset=(getWidth()-visualWidth)/2f;
        boolean wide=captionView.getVisibility()==VISIBLE,rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
        float radius=size/2f,x=wide?radius+2*density:visualWidth/2f,y=getHeight()/2f;int alpha=isEnabled()?255:125;
        if(silver==null)silver=new LinearGradient(0,y-radius,visualWidth,y+radius,new int[]{0xffffffff,0xffd7e5ef,0xff8297a9,0xfff3f8fc},null,Shader.TileMode.CLAMP);
        canvas.save();canvas.translate(offset,0);if(rtl){canvas.translate(visualWidth,0);canvas.scale(-1,1);}
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setAlpha(alpha);
        if(wide){
            float top=y-radius*.77f,bottom=y+radius*.77f,right=visualWidth-3*density,curve=radius*.77f;
            capsule.reset();capsule.moveTo(x+radius*.73f,top);capsule.lineTo(right-curve,top);
            capsule.cubicTo(right+curve*.34f,top,right+curve*.34f,bottom,right-curve,bottom);capsule.lineTo(x+radius*.73f,bottom);
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(0xff061d2f);canvas.drawRoundRect(x,top,right,bottom,curve,curve,paint);
            canvas.save();canvas.translate(0,1.8f*density);paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff000911);paint.setStrokeWidth(4*density);canvas.drawPath(capsule,paint);canvas.restore();
            paint.setShader(silver);paint.setStrokeWidth(2.6f*density);canvas.drawPath(capsule,paint);paint.setShader(null);
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xff000911);canvas.drawCircle(x,y+1.5f*density,radius+density,paint);
        paint.setColor(0xff061d2f);canvas.drawCircle(x,y,radius,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.6f*density);paint.setShader(silver);canvas.drawCircle(x,y,radius-.6f*density,paint);
        paint.setStrokeWidth(.65f*density);paint.setShader(null);paint.setColor(0xfff4fbff);paint.setAlpha(alpha*155/255);canvas.drawCircle(x,y,radius-2.2f*density,paint);
        paint.setAlpha(alpha);paint.setShader(silver);paint.setStrokeWidth(2.8f*density);
        RectF iconFrame=new RectF(x-radius*.82f,y-radius*.82f,x+radius*.82f,y+radius*.82f);
        OrbitalArtwork.beginIcon(canvas,getContext(),iconFrame,ThemeSkin.active.accent);
        arrow.reset();arrow.moveTo(x+size*.015f,y-size*.19f);arrow.lineTo(x-size*.19f,y);arrow.lineTo(x+size*.015f,y+size*.19f);
        arrow.moveTo(x-size*.19f,y);arrow.lineTo(x+size*.21f,y);canvas.drawPath(arrow,paint);paint.setShader(null);
        OrbitalArtwork.endIcon(canvas,getContext(),iconFrame,ThemeSkin.active.accent);
        if(isFocused()){paint.setColor(ThemeSkin.active.accent);paint.setStrokeWidth(1.5f*density);canvas.drawCircle(x,y,radius+1.5f*density,paint);}canvas.restore();
        paint.setShader(null);paint.setAlpha(255);paint.setTextAlign(Paint.Align.LEFT);
    }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.setClassName("android.widget.Button");}
    @Override protected void onDetachedFromWindow(){animate().cancel();super.onDetachedFromWindow();}
}
