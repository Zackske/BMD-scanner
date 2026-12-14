package com.bmd.scanner;

import android.content.Intent;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class BarcodePreview {
    @Test public void demo() throws Exception {
        boolean interactive="true".equals(InstrumentationRegistry.getArguments().getString("barcodeDemo"));
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class)
                .putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            android.graphics.Bitmap barcode=GenericReaderDeviceTest.symbol("4006381333931",com.google.zxing.BarcodeFormat.EAN_13,600,220);
            java.util.List<GenericCode> seen=GenericCodeReader.read(barcode);
            assertEquals("4006381333931",seen.get(0).value);
            scenario.onActivity(a->{
                android.widget.ImageView card=new android.widget.ImageView(a);
                card.setImageBitmap(barcode);card.setBackgroundColor(android.graphics.Color.WHITE);
                android.view.View preview=(android.view.View)DeviceSupport.get(a,"preview");
                android.widget.FrameLayout host=(android.widget.FrameLayout)preview.getParent();
                int size=(int)(118*a.getResources().getDisplayMetrics().density);
                android.widget.FrameLayout.LayoutParams lp=new android.widget.FrameLayout.LayoutParams(-1,size,android.view.Gravity.TOP|android.view.Gravity.CENTER_HORIZONTAL);
                lp.topMargin=(int)(94*a.getResources().getDisplayMetrics().density);
                host.addView(card,host.indexOfChild(preview)+1,lp);
                a.observeStock(seen,android.os.SystemClock.elapsedRealtime());
                android.app.Dialog popup=(android.app.Dialog)DeviceSupport.get(a,"resultDialog");
                android.view.View root=popup.getWindow().getDecorView();
                assertNull(DeviceSupport.tag(root,"generic-link-preview"));
                assertEquals(0,((StockLedger)DeviceSupport.get(a,"ledger")).total);assertNotNull(DeviceSupport.tag(root,"generic-copy"));
                card.postDelayed(new Runnable(){public void run(){
                    if(!popup.isShowing())host.removeView(card);else card.postDelayed(this,300);
                }},300);
            });
            while(interactive&&scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED)Thread.sleep(1000);
        }
    }
}

