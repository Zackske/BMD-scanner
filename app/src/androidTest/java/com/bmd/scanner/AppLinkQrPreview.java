package com.bmd.scanner;

import android.content.Intent;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class AppLinkQrPreview {
    @Test public void demo() throws Exception {
        boolean interactive="true".equals(InstrumentationRegistry.getArguments().getString("appLinkDemo"));
        org.junit.Assume.assumeTrue(interactive); Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class)
                .putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            boolean calendar="calendar".equals(InstrumentationRegistry.getArguments().getString("targetApp"));
            String link=calendar?"content://com.android.calendar/time/1797163200000":"market://details?id=com.google.android.youtube";
            if(calendar)Thread.sleep(3200);
            android.graphics.Bitmap qr=GenericReaderDeviceTest.symbol(link,com.google.zxing.BarcodeFormat.QR_CODE,400,400);
            java.util.List<GenericCode> seen=GenericCodeReader.read(qr);
            assertEquals(link,seen.get(0).value);
            scenario.onActivity(a->{
                android.widget.ImageView card=new android.widget.ImageView(a);
                card.setImageBitmap(qr);
                android.view.View preview=(android.view.View)DeviceSupport.get(a,"preview");
                android.widget.FrameLayout host=(android.widget.FrameLayout)preview.getParent();
                int size=(int)(128*a.getResources().getDisplayMetrics().density);
                android.widget.FrameLayout.LayoutParams lp=new android.widget.FrameLayout.LayoutParams(size,size,android.view.Gravity.TOP|android.view.Gravity.CENTER_HORIZONTAL);
                lp.topMargin=(int)(68*a.getResources().getDisplayMetrics().density);
                host.addView(card,host.indexOfChild(preview)+1,lp);
                if(calendar){
                    card.postDelayed(()->{
                        a.observeStock(seen,android.os.SystemClock.elapsedRealtime());
                        host.removeView(card);
                    },1800);
                    return;
                }
                a.observeStock(seen,android.os.SystemClock.elapsedRealtime());
                android.app.Dialog popup=(android.app.Dialog)DeviceSupport.get(a,"resultDialog");
                if(popup==null)return; android.view.View root=popup.getWindow().getDecorView();
                assertNull(DeviceSupport.tag(root,"generic-link-preview"));
                assertNotNull(DeviceSupport.tag(root,"generic-copy"));
                card.postDelayed(new Runnable(){public void run(){
                    if(!popup.isShowing())host.removeView(card);else card.postDelayed(this,300);
                }},300);
            });
            while(interactive&&scenario.getState()!=androidx.lifecycle.Lifecycle.State.DESTROYED)Thread.sleep(1000);
        }
    }
}

