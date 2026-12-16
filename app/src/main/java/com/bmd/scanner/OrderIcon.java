package com.bmd.scanner;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import androidx.core.graphics.PathParser;

/** Order checklist artwork in a common 24-unit coordinate system. */
final class OrderIcon extends Drawable {
    enum Shape {
        SCAN("M3 8V5Q3 3 5 3H8M16 3H19Q21 3 21 5V8M21 16V19Q21 21 19 21H16M8 21H5Q3 21 3 19V16M7 12H17"),
        FILES("M9 15V4Q9 2 11 2H16L21 7V15Q21 17 19 17H11Q9 17 9 15ZM16 2V7H21M5 7Q3 7 3 9V20Q3 22 5 22H14Q16 22 16 20"),
        BOX("M12 22L3 17V7L12 2L21 7V12M3 7L12 12L21 7M7.5 4.5L16.5 9.5M12 12V22M16 18L18 20L22 16"),
        LABEL("M3 3H12L21 12Q22 13 21 14L14 21Q13 22 12 21L3 12ZM8 8H8.2"),
        CLIPBOARD("M8 4H6Q4 4 4 6V20Q4 22 6 22H18Q20 22 20 20V6Q20 4 18 4H16M8 2H16V6H8ZM8 11H8.1M12 11H16M8 16H8.1M12 16H16"),
        RESULT("M8 4H6Q4 4 4 6V20Q4 22 6 22H18Q20 22 20 20V6Q20 4 18 4H16M8 2H16V6H8ZM8.5 13L11 15.5L15.5 11"),
        SHIELD("M12 2Q16 4.8 20 5V12Q20 19 12 22Q4 19 4 12V5Q8 4.8 12 2ZM8.5 12L11 14.5L15.5 10"),
        CUSTOMER("M6 21V4Q6 2 8 2H16Q18 2 18 4V21M6 9H4Q2 9 2 11V19Q2 21 4 21H20Q22 21 22 19V11Q22 9 20 9H18M10 7H14M10 11H14M10 21V16H14V21"),
        SAVE("M3 6Q3 4 5 4H9L11 7H19Q21 7 21 9V19Q21 21 19 21H5Q3 21 3 19ZM12 10V17M9 14L12 17L15 14"),
        HISTORY("M3 4V9H8M3 9A9 9 0 1 1 3 15M12 7V12L15 14"),
        NEXT("M9 6L15 12L9 18"),
        REVIEWER("M12 3A4 4 0 1 1 12 11A4 4 0 1 1 12 3M4 21C4 12.4 20 12.4 20 21"),
        CHECK("M4 12L9.4 17.4L20 6.6"),
        DONE("M9 12L11 14L15 10"),
        OPEN("");

        final String path;
        Shape(String path){this.path=path;}
    }

    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path;

    OrderIcon(Shape shape,int color){
        path=shape==Shape.OPEN?new Path():PathParser.createPathFromPathData(shape.path);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setColor(color);
        stroke.setStrokeWidth(shape==Shape.CHECK?2.6f:1.7f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        if(shape==Shape.DONE||shape==Shape.OPEN)path.addCircle(12,12,10,Path.Direction.CW);
        if(shape==Shape.OPEN)stroke.setPathEffect(new DashPathEffect(new float[]{3.1f,3.18f},0));
    }

    @Override public void draw(Canvas canvas){
        float scale=Math.min(getBounds().width(),getBounds().height())/24f;
        canvas.save();
        canvas.translate(getBounds().exactCenterX()-12*scale,getBounds().exactCenterY()-12*scale);
        canvas.scale(scale,scale);
        canvas.drawPath(path,stroke);
        canvas.restore();
    }
    @Override public void setAlpha(int alpha){stroke.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){stroke.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
