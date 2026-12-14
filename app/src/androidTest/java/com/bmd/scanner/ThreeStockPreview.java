package com.bmd.scanner;

import android.content.Intent;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Optional interactive demonstration for the portrait bmd-producten.jpg emulator fixture. */
public class ThreeStockPreview {
    @Test public void demo() throws Exception {
        boolean interactive=InstrumentationRegistry.getArguments().getBoolean("stockDemo",false)
                ||"true".equals(InstrumentationRegistry.getArguments().getString("stockDemo"));
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class)
                .putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            List<GenericCode> seen=new ArrayList<>();
            for(String lot:new String[]{"2610143","2610143","2610134"}){
                android.graphics.Bitmap data=GenericReaderDeviceTest.symbol("01087206342000661728041810"+lot,com.google.zxing.BarcodeFormat.DATA_MATRIX,400,400);
                seen.addAll(GenericCodeReader.read(data));
                data.recycle();
            }
            assertEquals(3,seen.size());
            scenario.onActivity(a->a.observeStock(seen,android.os.SystemClock.elapsedRealtime()));
            if(!interactive)return;
            android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
            scenario.onActivity(a->{
                ScanOverlay overlay=(ScanOverlay)DeviceSupport.get(a,"marks");
                int count=Integer.parseInt(InstrumentationRegistry.getArguments().getString("previewCount","0"));
                if(count>0)((StockButtons)DeviceSupport.get(a,"sheetButton")).number(count);
                if("true".equals(InstrumentationRegistry.getArguments().getString("simulateTorch"))){
                    ScannerControls.Torch lamp=(ScannerControls.Torch)DeviceSupport.get(a,"torch");
                    lamp.available(true);
                    lamp.setOnClickListener(v->lamp.state(!lamp.lit(),true));
                }
                ScanTracker visible=new ScanTracker();
                int[] x={457,458,462},y={620,739,857};
                for(int i=2;i>=0;i--){
                    GenericCode code=seen.get(i);
                    visible.importCode(new ScanTracker.Detection(code.value,code.format,
                        (x[i]-26)/720f,(y[i]-48-23)/1456f,(x[i]+26)/720f,(y[i]-48+23)/1456f),0);
                }
                handler.post(new Runnable(){
                    public void run(){
                        if(a.isDestroyed()||a.isFinishing())return;
                        androidx.camera.core.ImageAnalysis analyzer=(androidx.camera.core.ImageAnalysis)DeviceSupport.get(a,"analysis");
                        if(analyzer!=null)analyzer.clearAnalyzer();
                        if((boolean)DeviceSupport.get(a,"scanning"))overlay.update(visible.items());
                        handler.postDelayed(this,300);
                    }
                });
            });
            while(scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED)Thread.sleep(1000);
        }
    }
}
