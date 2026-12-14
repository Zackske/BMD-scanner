package com.bmd.scanner;

import android.graphics.Bitmap;
import android.graphics.Rect;
import androidx.camera.core.ImageProxy;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import zxingcpp.BarcodeReader;
import static com.bmd.scanner.ScanTracker.Detection;

final class DetailReader {
    private final ExecutorService pool=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,new SynchronousQueue<>());
    private int tile;
    private long nextMatrixPass;
    void close(){pool.shutdown();}
    GenericCodeReader.Frame read(ImageProxy image,int sensitivity){
        Future<List<Detection>> detail=null;
        try{
            Rect crop=image.getCropRect();
            int r=image.getImageInfo().getRotationDegrees();
            int w=r%180==0?crop.width():crop.height(),h=r%180==0?crop.height():crop.width();
            int tw=Math.min(800,w*3/5),th=Math.min(800,h*3/5);
            int nx=(w+tw-1)/tw,ny=(h+th-1)/th;
            int index=tile++%(nx*ny);
            int x0=index%nx*(w-tw)/Math.max(1,nx-1),y0=index/nx*(h-th)/Math.max(1,ny-1);
            ImageProxy.PlaneProxy plane=image.getPlanes()[0];
            ByteBuffer buf=plane.getBuffer().duplicate();
            int stride=plane.getRowStride(),step=plane.getPixelStride();
            byte[] data=new byte[tw*th];
            for(int y=0;y<th;y++){
                int v=y+y0;
                int a=r==90?v:r==180?crop.width()-1-x0:r==270?crop.width()-1-v:x0;
                int b=r==90?crop.height()-1-x0:r==180?crop.height()-1-v:r==270?x0:v;
                int offset=(crop.top+b)*stride+(crop.left+a)*step;
                int inc=r==90?-stride:r==180?-step:r==270?stride:step;
                for(int x=0;x<tw;x++,offset+=inc)data[y*tw+x]=buf.get(offset);
            }
            detail=pool.submit(()->decode(data,tw,th,x0,y0));
        }catch(RuntimeException ignored){ /* Full frame remains available. */ }
        GenericCodeReader.Frame base=GenericCodeReader.readFrame(image,sensitivity);
        if(detail!=null)try{
            for(Detection d:detail.get(35,TimeUnit.MILLISECONDS))merge(base.locations,d);
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(ExecutionException|TimeoutException e){detail.cancel(false);}
        // A rotating tile may see only some copies of a lot at once. Check
        // all Data Matrices together on the same frame, never across captures.
        long now=android.os.SystemClock.elapsedRealtime();
        if(now>=nextMatrixPass){
            nextMatrixPass=now+750;
            for(Detection d:locations(matrixReader().read(image),0,0))merge(base.locations,d);
        }
        return base;
    }
    private static void merge(List<Detection> found,Detection d){
        for(Detection e:found){
            if(Math.hypot(d.x()-e.x(),d.y()-e.y())<.65*Math.max(BoxFusion.size(d),BoxFusion.size(e)))return;
        }
        found.add(d);
    }
    private static BarcodeReader matrixReader(){
        BarcodeReader.Options o=new BarcodeReader.Options();
        o.setFormats(EnumSet.of(BarcodeReader.Format.DATA_MATRIX));
        o.setTryHarder(true);o.setTryRotate(true);o.setTryDownscale(false);o.setMaxNumberOfSymbols(255);
        o.setTextMode(BarcodeReader.TextMode.PLAIN);
        return new BarcodeReader(o);
    }
    private static List<Detection> locations(List<BarcodeReader.Result> results,int left,int top){
        List<Detection> result=new ArrayList<>();
        for(BarcodeReader.Result c:results){
            if(c.getError()!=null||c.getText()==null||StockLedger.identify(c.getText())==null)continue;
            BarcodeReader.Position p=c.getPosition();
            int l=Integer.MAX_VALUE,t=Integer.MAX_VALUE,b=Integer.MIN_VALUE,r=Integer.MIN_VALUE;
            for(android.graphics.Point q:Arrays.asList(p.getTopLeft(),p.getBottomLeft(),p.getTopRight(),p.getBottomRight())){
                l=Math.min(l,q.x);r=Math.max(r,q.x);t=Math.min(t,q.y);b=Math.max(b,q.y);
            }
            result.add(new Detection(c.getText(),"DATA MATRIX",left+l,top+t,left+r,top+b));
        }
        return result;
    }
    private List<Detection> decode(byte[] y,int w,int h,int left,int top){
        int[] pixels=new int[w*h];
        for(int i=0;i<y.length;i++){
            int lum=y[i]&255;
            if(i>=w&&i<y.length-w&&i%w!=0&&i%w!=w-1)
                lum=Math.max(0,Math.min(255,lum+(4*lum-(y[i-1]&255)-(y[i+1]&255)-(y[i-w]&255)-(y[i+w]&255))/3));
            pixels[i]=0xff000000|lum*65793;
        }
        Bitmap bitmap=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        try{
            return locations(matrixReader().read(bitmap,new Rect(),0),left,top);
        }finally{bitmap.recycle();}
    }
}



