package com.bmd.scanner;
import android.graphics.*;
import java.util.*;
import java.io.*;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;

public class StressTest {
    Random r;
    float dx,dy,angle;
    int group,quality,dark,white,glint;
    String omit="";
    float[][] targets=new float[9][2];
    float rand(float a,float b){return a+(b-a)*r.nextFloat();}
    void setup(int id){
        group=id%10;
        r=new Random(987654321L+id*12671L);
        dx=rand(140,310);dy=rand(360,720);angle=rand(-3,3);
        dark=white=glint=0;
        quality=r.nextInt(19)+76;
        switch(group){
            case 0: white=(int)rand(30,111);break;
            case 1: dark=(int)rand(125,215);break;
            case 2: glint=(int)rand(140,234);break;
            case 3: dx=rand(-520,-180);break;
            case 4: dx=rand(430,610);break;
            case 5: dy=rand(-52,180);break;
            case 6: dy=rand(910,1160);break;
            case 7: angle=rand(5,12)*(r.nextBoolean()?1:-1);break;
            case 9: dark=(int)rand(50,165);glint=(int)rand(90,200);angle=rand(-7,7);break;
        }
    }
    void pose(Canvas c,int i){
        if(group>=8){
            float x=rand(-150,150),y=rand(-17,17),a=rand(-6,6);
            if(!omit.equals("skew")){
                c.translate(x,y);
                c.rotate(a,650,160);
            }
        }
        float[] t=targets[i];t[0]=998;t[1]=165;
        c.getMatrix().mapPoints(t);
        if(t[0]<30||t[0]>870||t[1]<30||t[1]>1970)throw new AssertionError(Arrays.toString(t));
    }
    void light(Canvas c,int i){
        Paint p=new Paint();
        p.setColor(Color.argb(white+dark,white>0?255:0,white>0?255:0,white>0?255:0));
        if(!omit.equals("dark"))c.drawRect(0,0,1300,316,p);
        if(glint>0){
            float x=rand(935,1060);
            p.setShader(new LinearGradient(x,165,x+rand(20,88),rand(140,190),
                new int[]{0xffffff,(glint<<24)|0xffffff,0xffffff},null,Shader.TileMode.CLAMP));
            if(!omit.equals("reflection"))c.drawRect(0,0,1300,316,p);
        }
    }
    @Test public void runScenes()throws Exception{
        android.os.Bundle args=InstrumentationRegistry.getArguments();
        int start=Integer.parseInt(args.getString("start","0"));
        int end=Integer.parseInt(args.getString("end","1"));
        String ids=args.getString("ids","");
        omit=args.getString("omit","");
        int failures=0,scenes=0;
        try(PrintWriter out=new PrintWriter(new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(),args.getString("runName","stress")+".csv"))){
            out.println("id,group,x,y,angle,jpeg,dark,white,reflection,correct,extra,missed,ms");
            for(int id=start;id<end;id++){
                if(!ids.isEmpty()&&!ids.contains("_"+id+"_"))continue;
                setup(id);
                Bitmap frame=OffCentreDemo.scene(dx,dy,angle,this);
                long t=android.os.SystemClock.elapsedRealtime();
                List<ScanTracker.Detection> found=OneShot.scan(frame);
                long ms=android.os.SystemClock.elapsedRealtime()-t;
                frame.recycle();
                int ok=0;String missed="";
                for(int i=0;i<9;i++){
                    String raw="01087206342000661728041810"+(i<4?2610143:i<7?2610134:2610152);
                    boolean hit=false;
                    for(ScanTracker.Detection d:found)
                        if(Math.hypot(d.x()-targets[i][0],d.y()-targets[i][1])<10&&raw.equals(d.value))hit=true;
                    if(hit)ok++;else missed+=(i+1);
                }
                out.println(id+","+group+","+dx+","+dy+","+angle+","+quality+","+dark+","+white+","+glint+","+ok+","+(found.size()-ok)+","+missed+","+ms);
                scenes++;
                if(ok!=9||found.size()!=9)failures++;
                out.flush();
            }
            if(out.checkError())throw new IOException("Unable to write stress results");
        }
        org.junit.Assert.assertTrue(scenes>0);
        org.junit.Assert.assertEquals("Incomplete or incorrect scans",0,failures);
    }
}
