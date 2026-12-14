package com.bmd.scanner;

import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/** Drive the frozen capture, leaving live camera zoom and the real list unchanged. */
final class ReviewGestures {
    private static void send(View view,long start,int millis,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(start,start+millis,action,x,y,0);
        try{assertTrue(view.dispatchTouchEvent(e));}finally{e.recycle();}
    }

    static void verify(ActivityScenario<GenericScanActivity> scenario)throws Exception{
        float[] cameraZoom=new float[1];
        RectF initial=new RectF();
        scenario.onActivity(a->{
            View root=a.getWindow().getDecorView();
            ShotReview photo=(ShotReview)DeviceSupport.tag(root,"shot-review");
            View button=DeviceSupport.tag(root,"shot-zoom");
            assertTrue(photo.isShown() && button.isShown());
            assertFalse(((View)DeviceSupport.get(a,"torch")).isShown());
            assertTrue(photo.getBottom()<=((View)DeviceSupport.get(a,"hint")).getTop());
            assertTrue(photo.getTop()>=DeviceSupport.tag(root,"generic-toolbar").getBottom());
            cameraZoom[0]=(float)DeviceSupport.get(a,"zoomRatio");
            initial.set((RectF)DeviceSupport.get(photo,"photo"));
            assertTrue(initial.width()>0);
            assertTrue(button.performClick());
            assertEquals(3f,(float)DeviceSupport.get(photo,"zoom"),.001f);
            assertEquals(initial.width()*3,((RectF)DeviceSupport.get(photo,"photo")).width(),.01f);
        });
        Thread.sleep(1800);
        android.app.Instrumentation test=InstrumentationRegistry.getInstrumentation();
        test.waitForIdleSync();
        Bitmap screenshot=test.getUiAutomation().takeScreenshot();
        try(FileOutputStream file=test.getTargetContext().openFileOutput("review-zoom.png",0)){
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG,100,file));
        }finally{screenshot.recycle();}
        scenario.onActivity(a->{
            View root=a.getWindow().getDecorView();
            ShotReview photo=(ShotReview)DeviceSupport.tag(root,"shot-review");
            View button=DeviceSupport.tag(root,"shot-zoom");
            RectF box=(RectF)DeviceSupport.get(photo,"photo");
            float w=photo.getWidth(),h=photo.getHeight(),top=box.top;
            long now=SystemClock.uptimeMillis();
            send(photo,now,0,MotionEvent.ACTION_DOWN,w/2,h/2);
            send(photo,now,40,MotionEvent.ACTION_MOVE,w/2,h/4);
            send(photo,now,80,MotionEvent.ACTION_UP,w/2,h/4);
            assertEquals(top-h/4,box.top,1);
            assertTrue(button.performClick());
            assertEquals(initial,box);
            PinchCameraZoomTest.gesture(photo,120,590);
            assertTrue("Pinch did not zoom",(float)DeviceSupport.get(photo,"zoom")>1.3f);
            assertTrue(box.width()>initial.width());
            assertTrue(button.performClick());
            assertEquals(initial,box);
            now+=900;
            for(int i=0;i<2;i++){
                long down=now+i*110;
                send(photo,down,0,MotionEvent.ACTION_DOWN,w*.6f,h*.43f);
                send(photo,down,30,MotionEvent.ACTION_UP,w*.6f,h*.43f);
            }
            assertEquals(3f,(float)DeviceSupport.get(photo,"zoom"),.001f);
            assertEquals(cameraZoom[0],(float)DeviceSupport.get(a,"zoomRatio"),0);
            assertEquals(0,((StockLedger)DeviceSupport.get(a,"ledger")).total);
            int expected=((StockLedger)DeviceSupport.get(a,"staged")).total;
            assertEquals(9,expected);
            assertTrue(DeviceSupport.tag(root,"shot-add").performClick());
            assertEquals(expected,((StockLedger)DeviceSupport.get(a,"ledger")).total);
            assertFalse(button.isShown() || photo.isShown());
            assertTrue(((View)DeviceSupport.get(a,"torch")).isShown());
            assertNull(DeviceSupport.get(photo,"frame"));
            assertEquals(1f,(float)DeviceSupport.get(photo,"zoom"),0);
            assertFalse(((View)DeviceSupport.get(a,"hint")).isShown());
        });
    }
}
