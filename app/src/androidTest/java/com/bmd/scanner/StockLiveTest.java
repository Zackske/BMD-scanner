package com.bmd.scanner;

import android.app.Dialog;
import android.content.Intent;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class StockLiveTest {
    private View button(GenericScanActivity a,String tag){return DeviceSupport.tag(a.getWindow().getDecorView(),tag);}
    private Dialog panel(GenericScanActivity a){return (Dialog)DeviceSupport.get(a,"resultDialog");}
    @Test public void liveControlsAndResults()throws Exception{
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class).putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            Thread.sleep(3000);
            android.graphics.Bitmap data=GenericReaderDeviceTest.symbol("010872063420006617280418102610143",com.google.zxing.BarcodeFormat.DATA_MATRIX,400,400);
            android.graphics.Bitmap qr=GenericReaderDeviceTest.symbol("Voorbeeld 123",com.google.zxing.BarcodeFormat.QR_CODE,400,400);
            List<GenericCode> codes=GenericCodeReader.read(data),ordinary=GenericCodeReader.read(qr);
            data.recycle();qr.recycle();
            assertEquals(1,codes.size());
            assertEquals(1,ordinary.size());
            scenario.onActivity(a->{
                if((boolean)DeviceSupport.get(a,"single"))((View)DeviceSupport.get(a,"mode")).performClick();
                assertTrue(button(a,"stock-shutter").isSelected());
                assertFalse(((View)DeviceSupport.get(a,"hint")).isShown());
                assertFalse(button(a,"generic-history").isShown());
                assertFalse(button(a,"generic-save").isShown());
                View live=button(a,"mode-live");
                assertTrue(live.isSelected());
                live.performClick();
                assertFalse(live.isSelected());
                assertFalse((boolean)DeviceSupport.get(a,"scanning"));
                live.performClick();
                assertTrue((boolean)DeviceSupport.get(a,"scanning"));
                a.observeStock(ordinary,0);
                assertNotNull(DeviceSupport.tag(panel(a).getWindow().getDecorView(),"generic-copy"));
                assertFalse(button(a,"generic-save").isShown());
            });
            DeviceSupport.shot(scenario,"stock-other");
            scenario.onActivity(a->{
                panel(a).dismiss();
            });
            Thread.sleep(400);
            scenario.onActivity(a->{
                GenericCode box=codes.get(0);
                a.observeStock(Arrays.asList(box,box,new GenericCode("PRO2520 LOT 2610134","QR")),300);
                assertTrue(button(a,"generic-history").isShown());
                assertTrue(button(a,"generic-save").isShown());
                assertTrue(button(a,"generic-history").getContentDescription().toString().endsWith("3"));
            });
            DeviceSupport.shot(scenario,"stock-live");
            scenario.onActivity(a->button(a,"generic-history").performClick());
            DeviceSupport.shot(scenario,"stock-list");
            scenario.onActivity(a->panel(a).dismiss());
            Thread.sleep(400);
            scenario.onActivity(a->{
                button(a,"generic-save").performClick();
                assertFalse(button(a,"stock-shutter").isSelected());
                assertTrue(panel(a).isShowing());
            });
            DeviceSupport.shot(scenario,"stock-export");
        }
    }
}


