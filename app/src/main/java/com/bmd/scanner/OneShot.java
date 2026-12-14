package com.bmd.scanner;

import android.graphics.*;
import androidx.camera.core.ImageProxy;
import java.util.*;
import java.util.concurrent.*;
import zxingcpp.BarcodeReader;
import static com.bmd.scanner.ScanTracker.Detection;

/** All counts and overlays refer to a single exposure, even if the camera moves. */
final class OneShot {
    private Bitmap best;
    private double score=-1;
    private int frames;
    void still(ImageProxy image){
        Bitmap original=image.toBitmap();
        Matrix m=new Matrix();
        m.postRotate(image.getImageInfo().getRotationDegrees());
        Rect crop=image.getCropRect();
        best=Bitmap.createBitmap(original,crop.left,crop.top,crop.width(),crop.height(),m,false);
        if(best!=original)original.recycle();
    }
    boolean add(ImageProxy image){
        Rect crop=image.getCropRect();
        ImageProxy.PlaneProxy plane=image.getPlanes()[0];
        java.nio.ByteBuffer data=plane.getBuffer().duplicate();
        int stride=plane.getRowStride(),step=plane.getPixelStride();
        double contrast=0;
        for(int y=crop.top+1;y<crop.bottom;y+=4){
            for(int x=crop.left+1;x<crop.right;x+=4){
                int pos=y*stride+x*step;
                int v=data.get(pos)&255;
                int dx=Math.abs(v-(data.get(pos-step)&255));
                int dy=Math.abs(v-(data.get(pos-stride)&255));
                contrast+=Math.max(0,dx-5)+Math.max(0,dy-5);
            }
        }
        if(contrast>score){
            if(best!=null)best.recycle();
            Bitmap original=image.toBitmap();
            Matrix m=new Matrix();
            m.postRotate(image.getImageInfo().getRotationDegrees());
            best=Bitmap.createBitmap(original,crop.left,crop.top,crop.width(),crop.height(),m,false);
            if(best!=original)original.recycle();
            score=contrast;
        }
        return ++frames>=3;
    }
    Bitmap frame(){return best;}
    static List<Detection> scan(Bitmap image) throws Exception {
        List<Detection> all=scanScale(image);
        // A reflection can obscure a different subset of modules at each scale.
        // Keep the original frame for review. Merge in photo coordinates so two
        // adjacent cartons with identical payloads remain two physical items.
        int w=image.getWidth(),h=image.getHeight();
        if(Math.max(w,h)>=1920 && Math.min(w,h)>=480){
            Bitmap half=Bitmap.createScaledBitmap(image,w/2,h/2,true);
            try{
                float sx=w/(float)half.getWidth(),sy=h/(float)half.getHeight();
                for(Detection d:scanScale(half))
                    merge(all,new Detection(d.value,d.kind,d.left*sx,d.top*sy,d.right*sx,d.bottom*sy));
            }finally{half.recycle();}
        }
        all.sort(Comparator.comparingDouble(Detection::y).thenComparingDouble(Detection::x));
        return all;
    }
    private static List<Detection> scanScale(Bitmap image) throws Exception {
        int w=image.getWidth(),h=image.getHeight();
        int nx=Math.max(2,(w+799)/800),ny=Math.max(2,(h+799)/800);
        List<Callable<List<Detection>>> jobs=new ArrayList<>();
        // Retain the fast low-sensitivity pass. Also decode the original pixels
        // thoroughly: contrast clipping plus interpolation can erase individual modules.
        jobs.add(()->read(image,0,0,false,false));
        jobs.add(()->read(image,0,0,false,true));
        for(int y=0;y<ny;y++)for(int x=0;x<nx;x++){
            int left=Math.max(0,w*x/nx-72),top=Math.max(0,h*y/ny-72);
            int right=Math.min(w,w*(x+1)/nx+72),bottom=Math.min(h,h*(y+1)/ny+72);
            jobs.add(()->{
                Bitmap tile=Bitmap.createBitmap(image,left,top,right-left,bottom-top);
                try{
                    List<Detection> found=read(tile,left,top,true,true);
                    for(Rect region:TextureRegions.find(tile,left,top,found)){
                        Bitmap crop=Bitmap.createBitmap(tile,region.left,region.top,region.width(),region.height());
                        try{
                            for(int[] pass:REFLECTION_PASSES){
                                Bitmap corrected=localContrast(crop,pass[0],pass[1],pass[2]);
                                try{found.addAll(read(corrected,left+region.left,top+region.top,false,true,pass[3]));}
                                finally{corrected.recycle();}
                            }
                        }finally{if(crop!=tile)crop.recycle();}
                    }
                    return found;
                }
                finally{if(tile!=image)tile.recycle();}
            });
        }
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(3,Runtime.getRuntime().availableProcessors()));
        List<Detection> all=new ArrayList<>();
        try{
            for(Future<List<Detection>> job:pool.invokeAll(jobs))
                for(Detection d:job.get())merge(all,d);
        }finally{pool.shutdown();}
        LabelPerspective.recover(image,all);
        return all;
    }
    static void merge(List<Detection> all,Detection d){
        for(Detection e:all){
            if(Math.hypot(d.x()-e.x(),d.y()-e.y())<.55*Math.max(BoxFusion.size(d),BoxFusion.size(e))){
                if(!d.value.equals(e.value))throw new IllegalStateException("Conflicting reads");
                return;
            }
        }
        all.add(d);
    }
    static List<Detection> readPatch(Bitmap patch){
        List<Detection> found=read(patch,0,0,false,true);
        if(!found.isEmpty())return found;
        Detection sampled=MatrixSampling.read(patch);
        if(sampled!=null){found.add(sampled);return found;}
        for(int[] window:new int[][]{{7,7},{4,4},{3,11},{11,3}}){
            Bitmap filtered=localContrast(patch,window[0],window[1],153);
            try{
                found=read(filtered,0,0,false,true);
                if(found.isEmpty()&&window[0]+window[1]>=14){
                    sampled=MatrixSampling.read(filtered);
                    if(sampled!=null)found.add(sampled);
                }
            }
            finally{filtered.recycle();}
            if(!found.isEmpty())break;
        }
        return found;
    }
    // Narrow windows follow reflected light across a label. Try both orientations.
    // Each entry is horizontal radius, vertical radius, neutral grey and scale.
    private static final int[][] REFLECTION_PASSES={
        {4,4,155,2},{4,4,136,1},{2,6,180,1},{6,2,180,1},{2,9,155,1},{9,2,155,1}
    };
    // Remove slow changes in illumination before enlargement. A rolling sum keeps
    // memory bounded to one tile and avoids amplifying an entire dark background.
    private static Bitmap localContrast(Bitmap tile){
        return localContrast(tile,14,14,136);
    }
    private static Bitmap localContrast(Bitmap tile,int rx,int ry,int bias){
        int w=tile.getWidth(),h=tile.getHeight();
        int[] pixels=new int[w*h],columns=new int[w];
        byte[] grey=new byte[w*h];
        tile.getPixels(pixels,0,w,0,0,w,h);
        for(int i=0;i<pixels.length;i++){
            int c=pixels[i];
            grey[i]=(byte)((77*((c>>16)&255)+150*((c>>8)&255)+29*(c&255))>>8);
        }
        for(int y=0;y<Math.min(ry,h);y++)
            for(int x=0;x<w;x++)columns[x]+=grey[y*w+x]&255;
        for(int y=0;y<h;y++){
            int in=y+ry,out=y-ry-1;
            for(int x=0;x<w;x++){
                if(in<h)columns[x]+=grey[in*w+x]&255;
                if(out>=0)columns[x]-=grey[out*w+x]&255;
            }
            int rows=Math.min(h,in+1)-Math.max(0,out+1);
            int sum=0;
            for(int x=0;x<Math.min(w,rx);x++)sum+=columns[x];
            for(int x=0;x<w;x++){
                if(x+rx<w)sum+=columns[x+rx];
                if(x>rx)sum-=columns[x-rx-1];
                int n=rows*(Math.min(w,x+rx+1)-Math.max(0,x-rx));
                int i=y*w+x,lum=grey[i]&255,mean=(sum+n/2)/n;
                int v=Math.max(0,Math.min(255,bias+(lum-mean)*5));
                pixels[i]=0xff000000|v*65793;
            }
        }
        return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
    }
    private static List<Detection> read(Bitmap bitmap,int x,int y,boolean detail,boolean thorough){
        return read(bitmap,x,y,detail,thorough,detail?2:1);
    }
    private static List<Detection> read(Bitmap bitmap,int x,int y,boolean detail,boolean thorough,int scale){
        BarcodeReader.Options o=new BarcodeReader.Options();
        o.setFormats(EnumSet.of(BarcodeReader.Format.DATA_MATRIX,BarcodeReader.Format.QR_CODE));
        o.setTryHarder(thorough);o.setTryRotate(true);o.setTryInvert(true);o.setTryDownscale(!detail);
        o.setMaxNumberOfSymbols(255);o.setTextMode(BarcodeReader.TextMode.PLAIN);
        List<Detection> out=new ArrayList<>();
        Bitmap enhanced=detail?localContrast(bitmap):bitmap;
        Bitmap input=scale>1?Bitmap.createScaledBitmap(enhanced,bitmap.getWidth()*scale,bitmap.getHeight()*scale,true):bitmap;
        if(enhanced!=bitmap)enhanced.recycle();
        try{
            for(BarcodeReader.Result c:new BarcodeReader(o).read(input,new Rect(),0)){
                if(c.getError()!=null||c.getText()==null||StockLedger.identify(c.getText())==null)continue;
                BarcodeReader.Position p=c.getPosition();
                int l=input.getWidth(),t=input.getHeight(),r=0,b=0;
                for(Point q:Arrays.asList(p.getTopLeft(),p.getBottomLeft(),p.getTopRight(),p.getBottomRight())){
                    l=Math.min(l,q.x);r=Math.max(r,q.x);t=Math.min(t,q.y);b=Math.max(b,q.y);
                }
                out.add(new Detection(c.getText(),c.getFormat().name().replace('_',' '),x+l/(float)scale,y+t/(float)scale,x+r/(float)scale,y+b/(float)scale));
            }
        }finally{if(input!=bitmap)input.recycle();}
        return out;
    }
}





