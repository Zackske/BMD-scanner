package com.bmd.scanner;
import android.graphics.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class NineBoxTest {
    @Test public void nineBoxes() throws Exception {
        for(float[] setup:new float[][]{{300,445,-1.6f},{250,560,0},{100,475,3},{380,650,-3},{200,220,4},{320,390,1.6f}}){
            Bitmap frame=OffCentreDemo.scene(setup[0],setup[1],setup[2]);
            List<ScanTracker.Detection> found=OneShot.scan(frame);
            frame.recycle();
            String label=Arrays.toString(setup);
            android.util.Log.i("NineBoxTest",label+" read "+found.size());
            assertEquals(label,9,found.size());
            Matrix pose=new Matrix();
            pose.setRotate(setup[2],650,1440);
            pose.postTranslate(setup[0],setup[1]);
            for(int i=0;i<9;i++){
                float[] target={998,165+i*320};
                pose.mapPoints(target);
                int hits=0;
                for(ScanTracker.Detection d:found){
                    if(Math.hypot(d.x()-target[0],d.y()-target[1])>15)continue;
                    hits++;
                    String lot=i<4?"2610143":i<7?"2610134":"2610152";
                    assertEquals(label+" box "+(i+1),"01087206342000661728041810"+lot,d.value);
                }
                assertEquals(label+" box "+(i+1),1,hits);
            }
        }
    }
}
