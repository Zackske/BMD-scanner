package com.bmd.scanner;
import android.graphics.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.io.ByteArrayOutputStream;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class SmallLabelsTest {
    @Test public void smallNine()throws Exception{
        for(int edge:new int[]{60,48,42,38,34,32,30,28}){
            Bitmap box=Bitmap.createBitmap(1320,990,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(box);
            canvas.drawColor(Color.rgb(108,105,109));
            Paint ink=new Paint(Paint.FILTER_BITMAP_FLAG);
            for(int i=0;i<9;i++){
                String raw="01087206342000661728041810"+(2610140+i%3);
                BitMatrix matrix=new MultiFormatWriter().encode(raw,BarcodeFormat.DATA_MATRIX,0,0);
                int w=matrix.getWidth(),h=matrix.getHeight();
                Bitmap label=Bitmap.createBitmap(w*6,h*6,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(label);c.drawColor(Color.rgb(108,105,109));ink.setColor(Color.rgb(57,55,59));
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(matrix.get(x,y))c.drawRect(6*x,6*y,6*x+6,6*y+6,ink);
                int cx=540+120*(i%3),cy=395+100*(i/3);
                canvas.save();canvas.rotate(3*i-12,cx,cy);
                canvas.drawBitmap(label,null,new Rect(cx-edge/2,cy-edge/2,cx+edge/2,cy+edge/2),ink);canvas.restore();
                label.recycle();
            }
            ByteArrayOutputStream stream=new ByteArrayOutputStream();
            box.compress(Bitmap.CompressFormat.JPEG,93,stream);
            byte[] data=stream.toByteArray();box.recycle();
            Bitmap jpeg=BitmapFactory.decodeByteArray(data,0,data.length);
            List<ScanTracker.Detection> codes=OneShot.scan(jpeg);
            jpeg.recycle();
            assertEquals("edge "+edge,9,codes.size());
            for(int i=0;i<9;i++){
                int count=0;
                for(ScanTracker.Detection d:codes)if(Math.hypot(d.x()-540-120*(i%3),d.y()-395-100*(i/3))<12){
                    count++;assertEquals(""+(2610140+i%3),StockLedger.identify(d.value).lot);
                }
                assertEquals(1,count);
            }
        }
    }
}

