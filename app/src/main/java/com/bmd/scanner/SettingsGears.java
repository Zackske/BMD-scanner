package com.bmd.scanner;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Draw the home shortcut at the actual display size, with open centres. */
final class SettingsGears extends Drawable {
    private static final float[] STOPS={0,.27f,.49f,.65f,.91f,1};
    private static final int[] SILVER={0xffffffff,0xffd5ecff,0xff91abc6,0xffecf8ff,0xffb7d1e8,0xff7992ac};
    private static final int[] GOLD={0xfffff8ba,0xffffda63,0xffed940d,0xffffd964,0xffffb621,0xffba6004};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    // A tooth on the silver wheel faces the gap between two gold teeth.
    private final Gear silver=new Gear(8,SILVER);
    private final Gear gold=new Gear(7,GOLD);

    private static final class Gear {
        final Path outline=new Path();
        final Shader face,bevel;

        Gear(int teeth,int[] metal){
            double pitch=2*Math.PI/teeth, angle=Math.atan2(-37,39);
            float[] positions={-.5f,-.265f,-.17f,.17f,.265f};
            float[] radii={73,75,95,95,75};
            for(int i=0;i<teeth;i++){
                for(int j=0;j<positions.length;j++){
                    double a=angle+(i+positions[j])*pitch;
                    float x=radii[j]*(float)Math.cos(a),y=radii[j]*(float)Math.sin(a);
                    if(i==0 && j==0)outline.moveTo(x,y);
                    else outline.lineTo(x,y);
                }
            }
            outline.close();
            outline.addCircle(0,0,43,Path.Direction.CCW);
            outline.setFillType(Path.FillType.EVEN_ODD);
            face=new LinearGradient(-35,-90,35,90,metal,STOPS,Shader.TileMode.CLAMP);
            bevel=new LinearGradient(-50,-65,45,75,metal[0],metal[5],Shader.TileMode.CLAMP);
        }
    }

    SettingsGears(){
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setPathEffect(new CornerPathEffect(5));
    }

    @Override public void draw(Canvas canvas){
        Rect bounds=getBounds();
        if(bounds.isEmpty())return;
        float scale=Math.min(bounds.width(),bounds.height())/100f;
        canvas.save();
        canvas.translate(bounds.exactCenterX()-50*scale,bounds.exactCenterY()-50*scale);
        canvas.scale(scale,scale);
        drawWheel(canvas,silver,35,63,35);
        drawWheel(canvas,gold,74,26,25);
        canvas.restore();
    }

    private void drawWheel(Canvas canvas,Gear wheel,float x,float y,float radius){
        canvas.save();
        canvas.translate(x,y);
        canvas.scale(radius/100,radius/100);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeWidth(9);
        paint.setShader(wheel.bevel);
        canvas.drawPath(wheel.outline,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(wheel.face);
        canvas.drawPath(wheel.outline,paint);
        canvas.restore();
    }

    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
