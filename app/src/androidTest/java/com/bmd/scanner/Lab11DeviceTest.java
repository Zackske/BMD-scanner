package com.bmd.scanner;

import android.content.Intent;
import android.graphics.*;
import androidx.camera.core.*;
import androidx.concurrent.futures.CallbackToFutureAdapter;
import androidx.test.core.app.ActivityScenario;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class Lab11DeviceTest {
    @Test public void liveCountsRepeatedLotsInOneFrameWithoutRecounting() throws Exception {
        int width=720,height=1280;
        java.nio.ByteBuffer y=java.nio.ByteBuffer.allocateDirect(width*height);
        while(y.hasRemaining())y.put((byte)240);
        y.rewind();
        for(int i=0;i<9;i++){
            String lot=i<4?"2610143":i<7?"2610134":"2610152";
            BitMatrix code=new MultiFormatWriter().encode("01087206342000661728041810"+lot,BarcodeFormat.DATA_MATRIX,108,108);
            int left=110+192*(i%3),top=266+320*(i/3);
            for(int row=0;row<code.getHeight();row++)for(int x=0;x<code.getWidth();x++)
                if(code.get(x,row))y.put((row+top)*width+left+x,(byte)16);
        }
        ClassLoader loader=getClass().getClassLoader();
        ImageProxy.PlaneProxy plane=new ImageProxy.PlaneProxy(){
            public int getRowStride(){return width;}
            public int getPixelStride(){return 1;}
            public java.nio.ByteBuffer getBuffer(){return y.duplicate();}
        };
        ImageInfo info=(ImageInfo)Proxy.newProxyInstance(loader,new Class[]{ImageInfo.class},(p,m,a)->0);
        ImageProxy frame=(ImageProxy)Proxy.newProxyInstance(loader,new Class[]{ImageProxy.class},(p,m,a)->{
            switch(m.getName()){
                case "getFormat":return ImageFormat.YUV_420_888;
                case "getPlanes":return new ImageProxy.PlaneProxy[]{plane};
                case "getWidth":return width;
                case "getHeight":return height;
                case "getCropRect":return new Rect(0,0,width,height);
                case "getImageInfo":return info;
                default:throw new UnsupportedOperationException(m.getName());
            }
        });
        DetailReader reader=new DetailReader();
        BoxFusion fusion=new BoxFusion();
        StockLedger counts=new StockLedger(true);
        try{
            for(int i=0;i<4;i++){
                long now=android.os.SystemClock.elapsedRealtime();
                counts.observe(fusion.collect(reader.read(frame,0).locations,now),now);
                assertEquals(9,counts.total);
                for(StockLedger.Row row:counts.rows.values())
                    assertEquals(row.lot.equals("2610143")?4:row.lot.equals("2610134")?3:2,row.quantity);
            }
        }finally{reader.close();}
    }

    @Test public void twoScalesPreserveRepeatedCodesOnOddSizedPhoto() throws Exception {
        Bitmap frame=Bitmap.createBitmap(2799,1323,Bitmap.Config.ARGB_8888);
        try {
            frame.eraseColor(Color.WHITE);
            Canvas canvas=new Canvas(frame);
            Paint ink=new Paint();
            ink.setColor(Color.BLACK);
            String payload="010872063420006617280418102610143";
            BitMatrix code=new MultiFormatWriter().encode(payload,BarcodeFormat.DATA_MATRIX,96,96);
            for(int i=0;i<95;i++){
                int left=28+(i%19)*145,top=82+(i/19)*245;
                for(int y=0;y<code.getHeight();y++)for(int x=0;x<code.getWidth();x++)
                    if(code.get(x,y))canvas.drawRect(left+x,top+y,left+x+1,top+y+1,ink);
            }
            List<ScanTracker.Detection> found=OneShot.scan(frame);
            assertEquals(95,found.size());
            for(int i=0;i<95;i++){
                int n=0;
                for(ScanTracker.Detection d:found)
                    if(payload.equals(d.value)&&Math.hypot(d.x()-76-(i%19)*145,d.y()-130-(i/19)*245)<5)n++;
                assertEquals("Box "+i,1,n);
            }
        }finally{frame.recycle();}
    }

    @Test public void unrecognisedCodesAreNeverCountedAtEitherScale() throws Exception {
        Bitmap frame=Bitmap.createBitmap(1281,2277,Bitmap.Config.ARGB_8888);
        try{
            frame.eraseColor(Color.WHITE);
            Canvas canvas=new Canvas(frame);
            Paint p=new Paint();
            for(int i=0;i<5;i++){
                String raw=i%2==0?"random-code":"010872063420006717280418102610143";
                BitMatrix matrix=new MultiFormatWriter().encode(raw,i%2==0?BarcodeFormat.QR_CODE:BarcodeFormat.DATA_MATRIX,300,300);
                for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<matrix.getWidth();x++)
                    if(matrix.get(x,y))canvas.drawRect(420+x,80+y+400*i,421+x,81+y+400*i,p);
            }
            assertTrue(OneShot.scan(frame).isEmpty());
        }finally{frame.recycle();}
    }

    // Controlled CameraX results exercise the actual retry logic, not the optics.
    private static void focus(ActivityScenario<GenericScanActivity> scenario,boolean supportsAf,
                              int successAt,boolean cancel,int attempts) throws Exception {
        AtomicInteger calls=new AtomicInteger();
        AtomicInteger triggered=new AtomicInteger();
        CountDownLatch ready=new CountDownLatch(1);
        ClassLoader loader=Lab11DeviceTest.class.getClassLoader();
        CameraInfo info=(CameraInfo)Proxy.newProxyInstance(loader,new Class<?>[]{CameraInfo.class},(p,m,a)->{
            if(m.getName().equals("isFocusMeteringSupported"))
                return supportsAf||!((FocusMeteringAction)a[0]).getMeteringPointsAe().isEmpty();
            throw new AssertionError(m.getName());
        });
        CameraControl control=(CameraControl)Proxy.newProxyInstance(loader,new Class<?>[]{CameraControl.class},(p,m,a)->{
            if(m.getName().equals("startFocusAndMetering")){
                boolean success=calls.incrementAndGet()==successAt;
                return CallbackToFutureAdapter.<FocusMeteringResult>getFuture(completer->{
                    completer.set(FocusMeteringResult.create(success));return "test focus";
                });
            }
            throw new AssertionError(m.getName());
        });
        androidx.camera.core.Camera simulated=(androidx.camera.core.Camera)Proxy.newProxyInstance(loader,
            new Class<?>[]{androidx.camera.core.Camera.class},(p,m,a)->{
                if(m.getName().equals("getCameraInfo"))return info;
                if(m.getName().equals("getCameraControl"))return control;
                throw new AssertionError(m.getName());
            });
        Object[] original=new Object[1];
        scenario.onActivity(a->{
            original[0]=DeviceSupport.get(a,"camera");
            OneShot job=new OneShot();
            DeviceSupport.set(a,"camera",simulated);
            DeviceSupport.set(a,"pending",job);
            MeteringPoint point=new SurfaceOrientedMeteringPointFactory(1,1).createPoint(.5f,.5f);
            Runnable capture=()->{triggered.incrementAndGet();ready.countDown();};
            DeviceSupport.call(a,"meterShot",new Class<?>[]{OneShot.class,MeteringPoint.class,Runnable.class,boolean.class},
                job,point,capture,true);
            if(cancel)DeviceSupport.set(a,"pending",null);
        });
        try{
            assertEquals(!cancel,ready.await(cancel?500:5000,TimeUnit.MILLISECONDS));
            assertEquals(attempts,calls.get());
            assertEquals(cancel?0:1,triggered.get());
        }finally{
            scenario.onActivity(a->{DeviceSupport.set(a,"pending",null);DeviceSupport.set(a,"camera",original[0]);});
        }
    }
    @Test public void focusResultRetryAndCancellation() throws Exception {
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class).putExtra("stockControl",true);
        try(ActivityScenario<GenericScanActivity> s=ActivityScenario.launch(intent)){
            Thread.sleep(2600);
            focus(s,true,1,false,1);
            focus(s,true,2,false,2);
            focus(s,true,0,false,2);
            focus(s,false,0,false,1);
            focus(s,true,0,true,1);
        }
    }
}
