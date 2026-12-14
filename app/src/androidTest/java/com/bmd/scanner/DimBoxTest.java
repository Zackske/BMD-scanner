package com.bmd.scanner;
import android.content.Intent;
import android.graphics.*;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DimBoxTest {
    @Test public void dimSmall95()throws Exception{
        Bitmap box=Bitmap.createBitmap(1900,600,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(box);
        canvas.drawColor(Color.rgb(53,53,53));
        Paint ink=new Paint();ink.setColor(Color.rgb(37,37,37));
        for(int i=0;i<95;i++){
            String raw="01087206342000661728041810"+(2610140+i%3);
            BitMatrix m=new MultiFormatWriter().encode(raw,BarcodeFormat.DATA_MATRIX,36,36);
            for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)if(m.get(x,y)){
                int l=14+100*(i%19)+x,t=24+120*(i/19)+y;
                canvas.drawRect(l,t,l+1,t+1,ink);
            }
        }
        List<ScanTracker.Detection> codes=OneShot.scan(box);
        assertEquals(95,codes.size());
        Map<String,Integer> lots=new HashMap<>();
        for(ScanTracker.Detection d:codes)lots.merge(StockLedger.identify(d.value).lot,1,Integer::sum);
        assertEquals(3,lots.size());
        assertEquals(Integer.valueOf(32),lots.get("2610140"));
        assertEquals(Integer.valueOf(32),lots.get("2610141"));
        assertEquals(Integer.valueOf(31),lots.get("2610142"));
    }
    }
