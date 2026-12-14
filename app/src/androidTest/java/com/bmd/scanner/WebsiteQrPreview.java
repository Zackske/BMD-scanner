package com.bmd.scanner;

import android.content.Intent;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class WebsiteQrPreview {
    @Test public void demo() throws Exception {
        boolean interactive="true".equals(InstrumentationRegistry.getArguments().getString("websiteDemo"));
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class)
                .putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            android.graphics.Bitmap qr=GenericReaderDeviceTest.symbol("https://example.org/",com.google.zxing.BarcodeFormat.QR_CODE,400,400);
            java.util.List<GenericCode> seen=GenericCodeReader.read(qr);
            assertEquals("https://example.org/",seen.get(0).webLink());
            scenario.onActivity(a->{
                android.widget.ImageView card=new android.widget.ImageView(a);
                card.setImageBitmap(qr);
                android.view.View preview=(android.view.View)DeviceSupport.get(a,"preview");
                android.widget.FrameLayout host=(android.widget.FrameLayout)preview.getParent();
                int size=(int)(128*a.getResources().getDisplayMetrics().density);
                android.widget.FrameLayout.LayoutParams lp=new android.widget.FrameLayout.LayoutParams(size,size,android.view.Gravity.TOP|android.view.Gravity.CENTER_HORIZONTAL);
                lp.topMargin=(int)(68*a.getResources().getDisplayMetrics().density);
                host.addView(card,host.indexOfChild(preview)+1,lp);
                a.observeStock(seen,android.os.SystemClock.elapsedRealtime());
                android.app.Dialog popup=(android.app.Dialog)DeviceSupport.get(a,"resultDialog");
                android.view.View root=popup.getWindow().getDecorView();
                assertNotNull(DeviceSupport.tag(root,"generic-link-preview"));
                if(interactive)DeviceSupport.tag(root,"generic-preview-load").performClick();
                card.postDelayed(new Runnable(){public void run(){
                    if(!popup.isShowing())host.removeView(card);else card.postDelayed(this,300);
                }},300);
            });
            while(interactive&&scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED)Thread.sleep(1000);
        }
    }
}
