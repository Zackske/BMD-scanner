package com.bmd.scanner;

import android.graphics.*;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.*;
import org.junit.Test;

/** Photograph the same planar stack from 30 cm to its centre, at two elevations. */
public class PitchTest {
    static final int W=900,H=2000;
    static final double F=1500,D=3000; // 100 scene units/cm, 67.38 deg vertical field
    final float[][] targets=new float[9][2];
    final float[] margins=new float[9], heights=new float[9];
    float roll,lateral;
    double tilt;
    int quality,scale=1;
    String digest;
    boolean diagnostic;
    boolean holdout;
    static final class Stack extends StressTest{
        final Matrix[] poses=new Matrix[9];
        void prepare(int batch){
            setup(25000+batch);
        }
        @Override void pose(Canvas c,int i){
            if(group>=8){
                c.translate(rand(-105,105),rand(-12,12));
                c.rotate(rand(-4,4),650,160);
            }
            poses[i]=c.getMatrix();
        }
    }
    Stack stack=new Stack();
    Bitmap render(Bitmap surface,int id)throws Exception{
        int sign=id<500?1:-1,level=id%10;
        double pitch=Math.toRadians(10*(1+(id%500)/100))*sign;
        Random rng=new Random((holdout?11749343L:784142L)+id*1973);
        roll=rng.nextFloat()*5-2.5f;
        lateral=rng.nextFloat()*300-150;
        quality=82+rng.nextInt(14);
        // Frame the far end at successively smaller margins. Last two aim
        // across the boundary and past it, testing partial and total loss.
        if(stack.group==3)lateral-=280;
        if(stack.group==4)lateral+=100;
        if(stack.group==7)roll*=2.6f;
        float[] far={998,165};
        stack.poses[sign==1?8:0].mapPoints(far);
        double farY=far[1]-2000;
        double a=Math.atan2(farY*Math.cos(pitch),D+farY*Math.sin(pitch));
        double goal=sign*(1000-new int[]{0,0,0,0,0,0,88,45,0,-42}[level]);
        double limit=Math.atan2(goal,F);
        tilt=level<6?(limit-a)*level*.155:limit-a;
        if(level<6)tilt+=Math.toRadians(stack.group==5?-2:stack.group==6?2:0);
        double z0=D*Math.cos(tilt),zy=Math.sin(pitch-tilt);
        double y0=D*Math.sin(tilt),yy=Math.cos(pitch-tilt);
        Matrix projection=new Matrix();
        projection.setValues(new float[]{
                (float)(F/z0),0,0,0,(float)(F*yy/z0),(float)(F*y0/z0),
                0,(float)(zy/z0),1});
        projection.preTranslate(lateral-900,-2000);
        projection.postRotate(roll);
        projection.postTranslate(W/2,H/2);
        projection.postScale(scale,scale);
        Bitmap frame=Bitmap.createBitmap(W*scale,H*scale,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(frame);
        Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setShader(new LinearGradient(0,0,W*scale,H*scale,0xffbd8655,0xffebc79a,Shader.TileMode.CLAMP));
        c.drawPaint(p);p.setShader(null);
        c.drawBitmap(surface,projection,p);
        for(int i=0;i<9;i++){
            float[] corners={948,115,1048,115,1048,215,948,215};
            stack.poses[i].mapPoints(corners);
            projection.mapPoints(corners);
            float margin=Float.MAX_VALUE;
            for(int j=0;j<8;j+=2){
                float x=corners[j],v=corners[j+1];
                margin=Math.min(margin,Math.min(Math.min(x,W*scale-x),Math.min(v,H*scale-v)));
            }
            margins[i]=margin;
            heights[i]=(float)Math.hypot(corners[0]-corners[6],corners[1]-corners[7]);
            targets[i]=new float[]{998,165};
            stack.poses[i].mapPoints(targets[i]);
            projection.mapPoints(targets[i]);
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        frame.compress(Bitmap.CompressFormat.JPEG,quality,bytes);frame.recycle();
        byte[] raw=bytes.toByteArray();
        if(diagnostic)digest=android.util.Base64.encodeToString(
            java.security.MessageDigest.getInstance("SHA-256").digest(raw),android.util.Base64.NO_WRAP);
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inMutable=true;
        return BitmapFactory.decodeByteArray(raw,0,raw.length,opts);
    }
    @Test public void testPitch()throws Exception{
        android.os.Bundle args=InstrumentationRegistry.getArguments();
        // Reproject from the source sheet to simulate a higher resolution exposure.
        scale=Integer.parseInt(args.getString("scale","1"));
        diagnostic="true".equals(args.getString("diagnostic"));
        holdout="true".equals(args.getString("holdout"));
        boolean half="true".equals(args.getString("half"));
        boolean pair="true".equals(args.getString("pair"));
        if(pair&&(half||!diagnostic||scale!=2))throw new IllegalArgumentException("Expected full 2x diagnostic input");
        if(half && (!diagnostic||scale!=2))throw new IllegalArgumentException("Expected 2x diagnostic input");
        String examples=args.getString("examples","");
        String run=args.getString("runName","pitch");
        int stride=Integer.parseInt(args.getString("stride","1"));
        int slot=Integer.parseInt(args.getString("slot","0"));
        if(stride<1||slot<0||slot>=stride)throw new IllegalArgumentException("Invalid test partition");
        stack.omit=args.getString("omit","");
        if(scale!=1&&scale!=2)throw new IllegalArgumentException("Expected 1x or 2x");
        File dir=InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir();
        Bitmap sheet=null;
        try(PrintWriter out=new PrintWriter(new File(dir,args.getString("runName","pitch")+".csv"))){
            out.println("id,view,angle,aim,roll,lateral_mm,jpeg,correct,extra,missed,clipped,visibleMiss,farMargin,farHeight,ms,group,dark,white,reflection"+
                    (diagnostic?",sha256,processMs,scale,version,omit":""));
            int version=InstrumentationRegistry.getInstrumentation().getTargetContext().getPackageManager()
                .getPackageInfo(InstrumentationRegistry.getInstrumentation().getTargetContext().getPackageName(),0).versionCode;
            int batch=-1;
            String ids=args.getString("ids","");
            for(int id=Integer.parseInt(args.getString("start","0"));id<Integer.parseInt(args.getString("end","1000"));id++){
                if(!ids.isEmpty()&&!ids.contains("_"+id+"_"))continue;
                if(id/10%stride!=slot)continue;
                // One additional framing per new stack, fixed before running.
                // Reserve the deliberately clipped cases for the main benchmark.
                if(holdout&&id%10!=(id/10*5+3)%8)continue;
                if(batch!=id/10){
                    batch=id/10;
                    if(sheet!=null)sheet.recycle();
                    stack.prepare(batch+(holdout?10000:0));
                    sheet=OffCentreDemo.scene(250,560,0,stack,true);
                }
                Bitmap frame=render(sheet,id);
                // In the diagnostic replay, resize the very same decoded JPEG.
                // Keep the 2x camera coordinates and scale detections back below.
                if(half){
                    Bitmap small=Bitmap.createScaledBitmap(frame,W,H,true);
                    frame.recycle();
                    frame=small;
                }
                long cpu=android.os.Process.getElapsedCpuTime();
                long t=android.os.SystemClock.elapsedRealtime();
                List<ScanTracker.Detection> found=OneShot.scan(frame);
                // Diagnostic only. Do not supply expected positions, count or values
                // to the scanner. Match using the Lab 10 duplicate check.
                if(pair){
                    Bitmap reduced=Bitmap.createScaledBitmap(frame,W,H,true);
                    try{
                        for(ScanTracker.Detection d:OneShot.scan(reduced)){
                            OneShot.merge(found,new ScanTracker.Detection(d.value,d.kind,
                                2*d.left,2*d.top,2*d.right,2*d.bottom));
                        }
                    }finally{reduced.recycle();}
                }
                long ms=android.os.SystemClock.elapsedRealtime()-t;
                cpu=android.os.Process.getElapsedCpuTime()-cpu;
                int ok=0,far=id<500?8:0;
                String missed="",clipped="",visibleMiss="";
                for(int i=0;i<9;i++){
                    String raw="01087206342000661728041810"+(i<4?2610143:i<7?2610134:2610152);
                    boolean hit=false;
                    for(ScanTracker.Detection d:found)
                        if(Math.hypot(d.x()*(half?2:1)-targets[i][0],d.y()*(half?2:1)-targets[i][1])<10&&raw.equals(d.value))hit=true;
                    if(margins[i]<0)clipped+=i+1;
                    if(hit)ok++;
                    else {missed+=i+1;if(margins[i]>=0)visibleMiss+=i+1;}
                }
                out.printf(Locale.ROOT,"%d,%s,%d,%.2f,%.2f,%.2f,%d,%d,%d,%s,%s,%s,%.2f,%.2f,%d,%d,%d,%d,%d",
                    id,id<500?"boven":"onder",10*(1+(id%500)/100),Math.toDegrees(tilt),roll,lateral/10,quality,
                    ok,found.size()-ok,missed,clipped,visibleMiss,margins[far],heights[far],ms,stack.group,stack.dark,stack.white,stack.glint);
                if(diagnostic)out.printf(Locale.ROOT,",%s,%d,%d,%d,%s",digest,cpu,scale,version,stack.omit);
                out.println();
                out.flush();
                if(!examples.isEmpty()?examples.contains("_"+id+"_"):diagnostic?(id==91||id==93||id==390||id==490||id==991||id==900||id==440||id==247||id==724||id==26):
                        (id%500==287||id%500==489||id%500==400||id%500==490)){
                    Canvas canvas=new Canvas(frame);
                    Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
                    pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(3);
                    for(ScanTracker.Detection d:found){
                        pen.setColor(d.value.endsWith("143")?0xff00f68a:d.value.endsWith("134")?0xffffc107:0xffae63ff);
                        canvas.drawRect(d.left-3,d.top-3,d.right+3,d.bottom+3,pen);
                    }
                    try(FileOutputStream file=new FileOutputStream(new File(dir,(diagnostic?run+"_":"pitch")+id+".jpg"))){
                        frame.compress(Bitmap.CompressFormat.JPEG,92,file);
                    }
                }
                frame.recycle();
            }
            if(out.checkError())throw new IOException("Unable to write measurements");
        }finally{if(sheet!=null)sheet.recycle();}
    }
}
