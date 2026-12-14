package com.bmd.scanner;

import android.graphics.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PerspectiveChecks {
    static Bitmap label(String value)throws Exception{
        BitMatrix m=new MultiFormatWriter().encode(value,BarcodeFormat.DATA_MATRIX,0,0);
        Bitmap b=Bitmap.createBitmap(112,112,Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.WHITE);
        for(int y=0;y<72;y++)for(int x=0;x<72;x++)
            if(m.get(x*m.getWidth()/72,y*m.getHeight()/72))b.setPixel(x+20,y+20,Color.BLACK);
        return b;
    }
    @Test public void rotateAndValidate()throws Exception{
        String payload="010872063420006617280418102610147";
        Bitmap b=label(payload);
        for(int turn=0;turn<4;turn++){
            Matrix rot=new Matrix();rot.setRotate(turn*90);
            Bitmap view=Bitmap.createBitmap(b,0,0,112,112,rot,false);
            ScanTracker.Detection d=MatrixSampling.read(view);
            assertNotNull("turn "+turn,d);
            assertEquals(payload,d.value);
            if(b!=view)view.recycle();
        }
        b.recycle();
        Bitmap invalid=label("010872063420006717280418102610147");
        assertNull(MatrixSampling.read(invalid));
        invalid.recycle();
    }
    @Test public void unreadableDoesNotCount()throws Exception{
        Bitmap frame=Bitmap.createBitmap(720,1000,Bitmap.Config.ARGB_8888);
        frame.eraseColor(Color.DKGRAY);
        Canvas c=new Canvas(frame);
        Paint p=new Paint();
        Random rng=new Random(84699);
        for(int i=0;i<24;i++){
            int l=24+176*(i%4),t=42+156*(i/4);
            c.save();c.translate(l,t);c.skew(.15f,.03f);c.scale(1,.58f);
            p.setColor(Color.WHITE);c.drawRect(0,0,112,112,p);
            p.setColor(Color.BLACK);
            for(int y=0;y<18;y++)for(int x=0;x<18;x++)
                if(x==0||y==17||(y==0?x%2==0:x==17?y%2==1:rng.nextBoolean()))
                    c.drawRect(20+x*4,20+y*4,24+x*4,24+y*4,p);
            c.restore();
        }
        assertTrue(OneShot.scan(frame).isEmpty());
        frame.recycle();
    }
}
