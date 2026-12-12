package com.bmd.scanner;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class HeaderWordmarkTest {
    @Test public void rulesFollowAdjacentLines() {
        android.app.Instrumentation app=InstrumentationRegistry.getInstrumentation();
        app.runOnMainSync(()->{
            HeaderWordmark title=new HeaderWordmark(app.getTargetContext());
            title.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1,-2));
            title.setGravity(Gravity.CENTER);
            title.useHomeRules();
            float density=title.getResources().getDisplayMetrics().density;
            int pad=Math.round(10*density);
            title.setPadding(pad,pad,pad,pad);
            title.setTextSize(18);
            for(String text:new String[]{"BMD\nScanTovenaar","ScanTovenaar\nBMD","BMD\nProductcontrole\nOrders","Scannen"}){
                title.setText(text);
                title.measure(View.MeasureSpec.makeMeasureSpec(36*pad,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                title.layout(0,0,title.getMeasuredWidth(),title.getMeasuredHeight());
                Bitmap image=Bitmap.createBitmap(title.getWidth(),title.getHeight(),Bitmap.Config.ARGB_8888);
                title.draw(new Canvas(image));
                String[] lines=text.split("\n");
                int edge=Math.round(2*density);
                checkWidth(image,edge,title.getPaint().measureText(lines[0]),density);
                checkWidth(image,image.getHeight()-edge-1,title.getPaint().measureText(lines[lines.length-1]),density);
            }
        });
    }

    private void checkWidth(Bitmap image,int y,float expected,float density){
        int width=0;
        for(int x=0;x<image.getWidth();x++)if(Color.alpha(image.getPixel(x,y))>0)width++;
        assertEquals(expected,width,density+2);
    }
}
