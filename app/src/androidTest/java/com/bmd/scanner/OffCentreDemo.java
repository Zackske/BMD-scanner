package com.bmd.scanner;
import android.content.Intent;
import android.graphics.*;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.ImageInfo;
import androidx.test.core.app.ActivityScenario;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class OffCentreDemo {
    static LinearGradient shade(float l,float t,float r,float b,int... colors){
        return new LinearGradient(l,t,r,b,colors,null,Shader.TileMode.CLAMP);
    }
    static Bitmap scene() throws Exception{return scene(300,445,-1.6f);}
    static Bitmap scene(float dx,float dy,float angle) throws Exception{
        return scene(dx,dy,angle,null);
    }
    static Bitmap scene(float dx,float dy,float angle,StressTest s) throws Exception{
        return scene(dx,dy,angle,s,false);
    }
    static Bitmap scene(float dx,float dy,float angle,StressTest s,boolean uncompressed) throws Exception{
        // Pinhole model: 30 cm, 40 cm vertical field (67.38 deg), 100 px/cm.
        boolean half=s!=null&&!uncompressed;
        Bitmap frame=Bitmap.createBitmap(half?900:1800,half?2000:4000,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(frame);
        if(half)c.scale(.5f,.5f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(shade(0,0,1800,4000,0xffaf7952,0xffebc79a,0xffbd8655));
        c.drawPaint(p);p.setShader(null);
        Random random=new Random(76);
        for(int i=0;i<3200;i++){
            int y=random.nextInt(4000);
            p.setColor(random.nextBoolean()?0x0fa65520:0x13fff2cf);
            p.setStrokeWidth(1+random.nextInt(6));
            c.drawLine(0,y,1800,y-90+random.nextInt(30),p);
        }
        c.translate(dx,dy);c.rotate(angle,650,1440);
        for(int i=0;i<9;i++){
            c.save();c.translate(0,i*320);
            if(s!=null)s.pose(c,i);
            int lot=i<4?2610143:i<7?2610134:2610152;
            p.setColor(0x600f0805);c.drawRoundRect(20,25,1330,338,15,15,p);
            p.setShader(shade(0,0,0,316,0xff61131d,0xffb3454d,0xff891c2b,0xff6a111f,0xff380813));
            c.drawRoundRect(0,0,1300,316,14,14,p);
            p.setShader(shade(0,0,0,316,0xffae9d95,0xfff8f6f1,0xffd0cfc8,0xff928881));
            c.drawRoundRect(1180,0,1300,316,8,8,p);
            p.setShader(null);p.setColor(0xfffaf8ef);
            c.drawRoundRect(50,53,823,259,7,7,p);
            p.setColor(0xff78212d);c.drawRect(57,60,225,252,p);
            c.drawRect(52,151,823,161,p);
            p.setColor(Color.WHITE);p.setTextSize(55);p.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText("REF",85,127,p);c.drawText("LOT",85,230,p);
            p.setColor(0xff18202b);p.setTextSize(75);
            c.drawText("PRO2520",260,134,p);c.drawText(""+lot,260,235,p);
            p.setTextSize(38);p.setColor(0xfffdfbf4);c.drawText("PROTEGE",904,62,p);
            c.drawRect(918,85,1078,245,p);
            String raw="01087206342000661728041810"+lot;
            BitMatrix m=new MultiFormatWriter().encode(raw,BarcodeFormat.DATA_MATRIX,0,0);
            p.setColor(0xff121215);
            for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)if(m.get(x,y))
                c.drawRect(948+100*x/m.getWidth(),115+100*y/m.getHeight(),948+100*(x+1)/m.getWidth(),115+100*(y+1)/m.getHeight(),p);
            if(s!=null)s.light(c,i);
            c.restore();
        }
        if(uncompressed)return frame;
        ByteArrayOutputStream stream=new ByteArrayOutputStream();
        frame.compress(Bitmap.CompressFormat.JPEG,s==null?93:s.quality,stream);
        byte[] raw=stream.toByteArray();frame.recycle();
        return BitmapFactory.decodeByteArray(raw,0,raw.length);
    }
    @Test public void demo()throws Exception{
        android.os.Bundle args=androidx.test.platform.app.InstrumentationRegistry.getArguments();
        String id=args.getString("sceneId");
        Bitmap frame;
        if(args.containsKey("pitchId")){
            int pitchId=Integer.parseInt(args.getString("pitchId"));
            PitchTest projection=new PitchTest();
            projection.scale=Integer.parseInt(args.getString("scale","2"));
            projection.diagnostic=true;
            projection.stack.omit=args.getString("omit","");
            projection.stack.prepare(pitchId/10);
            Bitmap sheet=scene(250,560,0,projection.stack,true);
            try{frame=projection.render(sheet,pitchId);}
            finally{sheet.recycle();}
            if(!projection.digest.equals(args.getString("digest",projection.digest)))throw new AssertionError("JPEG mismatch");
        }
        else if(id==null)frame=scene();
        else{
            StressTest stress=new StressTest();
            stress.setup(Integer.parseInt(id));
            frame=scene(stress.dx,stress.dy,stress.angle,stress);
        }
        ClassLoader loader=getClass().getClassLoader();
        ImageInfo info=(ImageInfo)Proxy.newProxyInstance(loader,new Class[]{ImageInfo.class},(p,m,a)->0);
        ImageProxy input=(ImageProxy)Proxy.newProxyInstance(loader,new Class[]{ImageProxy.class},(p,m,a)->{
            switch(m.getName()){
                case "toBitmap":return frame;
                case "getCropRect":return new Rect(0,0,frame.getWidth(),frame.getHeight());
                case "getImageInfo":return info;
                case "close":return null;
                default:throw new UnsupportedOperationException(m.getName());
            }
        });
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class).putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            Thread.sleep(2600);
            if("true".equals(args.getString("exerciseReview"))){
                Thread.sleep(3700);
                android.app.Instrumentation test=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
                Bitmap screen=test.getUiAutomation().takeScreenshot();
                try(java.io.FileOutputStream file=test.getTargetContext().openFileOutput("ready11.png",0)){
                    assertTrue(screen.compress(Bitmap.CompressFormat.PNG,100,file));
                }finally{screen.recycle();}
            }
            OneShot job=new OneShot();
            GenericScanActivity[] activity=new GenericScanActivity[1];
            scenario.onActivity(a->{
                activity[0]=a;
                assertFalse(((android.view.View)DeviceSupport.get(a,"hint")).isShown());
                DeviceSupport.set(a,"pending",job);
            });
            DeviceSupport.call(activity[0],"captureShot",new Class<?>[]{OneShot.class,ImageProxy.class,boolean.class},job,input,true);
            Thread.sleep(900);
            scenario.onActivity(a->{
                StockLedger result=(StockLedger)DeviceSupport.get(a,"staged");
                assertNotNull(result);
                for(StockLedger.Row r:result.rows.values())android.util.Log.i("DemoLots",r.lot+" x "+r.quantity);
                android.util.Log.i("DemoLots","Total "+result.total);
                if(args.containsKey("expected"))assertEquals(Integer.parseInt(args.getString("expected")),result.total);
                assertEquals(0,((StockLedger)DeviceSupport.get(a,"ledger")).total);
            });
            if(id!=null||args.containsKey("pitchId")){
                android.app.Instrumentation test=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
                test.waitForIdleSync();
                Bitmap shot=test.getUiAutomation().takeScreenshot();
                String sample=args.containsKey("pitchId")?"pitch-review":("example"+Integer.parseInt(id));
                try(java.io.FileOutputStream file=test.getTargetContext().openFileOutput(sample+".png",0)){
                    assertTrue(shot.compress(Bitmap.CompressFormat.PNG,100,file));
                }finally{shot.recycle();}
            }
            if("true".equals(args.getString("exerciseReview")))ReviewGestures.verify(scenario);
            if ("true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("hold")))
                for(int i=0;i<600&&DeviceSupport.get(activity[0],"staged")!=null&&!activity[0].isDestroyed();i++)Thread.sleep(1000);
        }
    }
}


