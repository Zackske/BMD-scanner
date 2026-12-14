package com.bmd.scanner;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;
import org.opencv.android.OpenCVLoader;
import org.opencv.android.Utils;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import com.bmd.scanner.ScanTracker.Detection;

/** Undo foreshortening of isolated, light label patches. A quadrilateral
 * only proposes a warp. A valid barcode must still be decoded from it. */
final class LabelPerspective {
    private static final int SIZE=112;
    private static final float[] SQUARE={0,0,SIZE,0,SIZE,SIZE,0,SIZE};
    private static final class NativeCV {
        static final boolean ready=OpenCVLoader.initLocal();
    }
    static void recover(Bitmap frame,List<Detection> found){
        if(!NativeCV.ready)return;
        int w=frame.getWidth(),h=frame.getHeight();
        float s=Math.min(1f,2000f/Math.max(w,h));
        Bitmap proxy=s==1?frame:Bitmap.createScaledBitmap(frame,Math.max(1,Math.round(w*s)),Math.max(1,Math.round(h*s)),true);
        Mat rgba=new Mat(),gray=new Mat(),mask=new Mat(),hierarchy=new Mat();
        MatOfPoint2f curve=new MatOfPoint2f(),approx=new MatOfPoint2f();
        Mat kernel=Imgproc.getStructuringElement(Imgproc.MORPH_RECT,new Size(3,3));
        Bitmap patch=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(patch);
        Paint filter=new Paint(Paint.FILTER_BITMAP_FLAG);
        int remaining=96;
        try{
            Utils.bitmapToMat(proxy,rgba);
            Imgproc.cvtColor(rgba,gray,Imgproc.COLOR_RGBA2GRAY);
            rgba.release();
            for(int threshold:new int[]{160,78,33}){
                Imgproc.threshold(gray,mask,threshold,255,Imgproc.THRESH_BINARY);
                Imgproc.morphologyEx(mask,mask,Imgproc.MORPH_OPEN,kernel);
                List<MatOfPoint> contours=new ArrayList<>();
                try{
                    Imgproc.findContours(mask,contours,hierarchy,Imgproc.RETR_LIST,Imgproc.CHAIN_APPROX_SIMPLE);
                    for(MatOfPoint contour:contours){
                        double area=Imgproc.contourArea(contour,true);
                        if(area>-360||area< -90000)continue;
                        Rect bounds=Imgproc.boundingRect(contour);
                        if(bounds.width<17||bounds.height<17||bounds.x==0||bounds.y==0||
                           bounds.x+bounds.width>=gray.cols()||bounds.y+bounds.height>=gray.rows())continue;
                        if(-area<.48*bounds.width*bounds.height||Math.max(bounds.width,bounds.height)>3*Math.min(bounds.width,bounds.height))continue;
                        float x=(bounds.x+bounds.width*.5f)/s,y=(bounds.y+bounds.height*.5f)/s;
                        boolean seen=false;
                        for(Detection d:found)if(Math.abs(d.x()-x)<.27*bounds.width/s&&Math.abs(d.y()-y)<.27*bounds.height/s){seen=true;break;}
                        if(seen)continue;
                        contour.convertTo(curve,CvType.CV_32F);
                        Imgproc.approxPolyDP(curve,approx,.045*Math.sqrt(-area),true);
                        if(approx.total()!=4)continue;
                        Point[] corners=approx.toArray();
                        float[] quad=new float[8];
                        // Reverse contour order so the code isn't mirrored.
                        boolean convex=true;
                        for(int i=0;i<4;i++){
                            Point p=corners[3-i],q=corners[(4-i)%4],r=corners[(5-i)%4];
                            if((q.x-p.x)*(r.y-q.y)-(q.y-p.y)*(r.x-q.x)>area*.35)convex=false;
                            quad[2*i]=(float)((p.x+.5)/s);quad[2*i+1]=(float)((p.y+.5)/s);
                        }
                        if(!convex)continue;
                        Matrix m=new Matrix(),back=new Matrix();
                        if(!m.setPolyToPoly(quad,0,SQUARE,0,4)||!m.invert(back))continue;
                        if(remaining--==0)return;
                        patch.eraseColor(0xffffffff);
                        canvas.drawBitmap(frame,m,filter);
                        List<Detection> codes=OneShot.readPatch(patch);
                        for(Detection d:codes){
                            RectF rect=new RectF(d.left,d.top,d.right,d.bottom);
                            back.mapRect(rect);
                            OneShot.merge(found,new Detection(d.value,d.kind,rect.left,rect.top,rect.right,rect.bottom));
                        }
                    }
                }finally{for(Mat m:contours)m.release();}
            }
        }finally{
            if(proxy!=frame)proxy.recycle();
            patch.recycle();
            for(Mat m:new Mat[]{rgba,gray,mask,hierarchy,curve,approx,kernel})m.release();
        }
    }
}
