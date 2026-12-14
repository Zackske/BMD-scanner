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

public class OneShotTest {
    @Test public void box95()throws Exception{
        Bitmap box=Bitmap.createBitmap(1900,600,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(box);
        canvas.drawColor(Color.WHITE);
        Paint ink=new Paint();ink.setColor(Color.BLACK);
        for(int i=0;i<95;i++){
            String raw="01087206342000661728041810"+(2610140+i%3);
            BitMatrix m=new MultiFormatWriter().encode(raw,BarcodeFormat.DATA_MATRIX,72,72);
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
    @Test public void shutter()throws Exception{
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class).putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            Thread.sleep(2600);
            scenario.onActivity(a->{
                View shutter=DeviceSupport.tag(a.getWindow().getDecorView(),"stock-shutter");
                android.widget.TextView hint=(android.widget.TextView)DeviceSupport.get(a,"hint");
                assertFalse(hint.isShown());
                assertFalse(shutter.isSelected());
                assertNull(a.getWindow().getDecorView().findViewWithTag("generic-settings"));
                assertTrue(DeviceSupport.tag(a.getWindow().getDecorView(),"mode-one-shot").isSelected());
                assertFalse(DeviceSupport.tag(a.getWindow().getDecorView(),"mode-live").isSelected());
                assertEquals(androidx.camera.view.PreviewView.ScaleType.FILL_CENTER,((androidx.camera.view.PreviewView)DeviceSupport.get(a,"preview")).getScaleType());
                View one=DeviceSupport.tag(a.getWindow().getDecorView(),"mode-one-shot");
                one.performClick();
                assertFalse(one.isSelected());
                assertFalse(shutter.isEnabled());
                assertFalse((boolean)DeviceSupport.get(a,"scanning"));
                one.performClick();
                assertTrue(one.isSelected());
                assertTrue(shutter.isEnabled());
                shutter.performClick();
                assertTrue(shutter.isSelected());
                assertTrue(hint.isShown());
                assertTrue(hint.getText().toString().contains("Houd stil"));
            });
            for(int i=0;i<80;i++){
                Thread.sleep(250);
                boolean[] busy={false};
                scenario.onActivity(a->busy[0]=DeviceSupport.get(a,"pending")!=null);
                if(!busy[0])break;
            }
            scenario.onActivity(a->{
                assertNull(DeviceSupport.get(a,"pending"));
                String message=((android.widget.TextView)DeviceSupport.get(a,"hint")).getText().toString();
                assertTrue(message,message.contains("in lijst"));
                assertNotNull(DeviceSupport.get(a,"photoCapture"));
                assertEquals(0,((StockLedger)DeviceSupport.get(a,"ledger")).total);
                DeviceSupport.tag(a.getWindow().getDecorView(),"shot-retry").performClick();
                assertNull(DeviceSupport.get(a,"staged"));
                assertFalse(((View)DeviceSupport.get(a,"hint")).isShown());
            });
        }
    }
}



