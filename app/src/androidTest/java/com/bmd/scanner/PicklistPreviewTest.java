package com.bmd.scanner;

import android.content.Intent;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.widget.CheckBox;
import androidx.test.core.app.ActivityScenario;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PicklistPreviewTest {
    private static void writePhoto(File dir,String name,int colour)throws Exception{
        Bitmap image=Bitmap.createBitmap(480,640,Bitmap.Config.ARGB_8888);
        image.eraseColor(colour);
        try(OutputStream out=new FileOutputStream(new File(dir,name))){
            assertTrue(image.compress(Bitmap.CompressFormat.JPEG,95,out));
        }finally{image.recycle();}
    }

    private static PicklistPreview viewer(PicklistActivity a){
        return (PicklistPreview)DeviceSupport.get(a,"sourcePreview");
    }
    private static View find(PicklistActivity a,String tag){
        return DeviceSupport.tag(viewer(a).getWindow().getDecorView(),"picklist-source-"+tag);
    }
    private static void waitForPhoto(ActivityScenario<PicklistActivity> scene,int colour){
        AtomicBoolean ready=new AtomicBoolean();
        long deadline=SystemClock.elapsedRealtime()+8000;
        while(!ready.get()&&SystemClock.elapsedRealtime()<deadline){
            scene.onActivity(a->{
                View photo=find(a,"photo");
                Bitmap shown=(Bitmap)DeviceSupport.get(photo,"frame");
                if(shown==null||!photo.isShown()||photo.getWidth()==0)return;
                int actual=shown.getPixel(100,100);
                assertEquals(Color.red(colour),Color.red(actual),5);
                assertEquals(Color.blue(colour),Color.blue(actual),5);
                ready.set(true);
            });
            if(!ready.get())SystemClock.sleep(60);
        }
        assertTrue("Source did not open",ready.get());
    }

    @Test public void opensLatestAcceptedRetakeAndZoomsWithoutChangingDraft()throws Exception{
        PicklistJob job=PicklistJob.create(DeviceSupport.context());
        job.rows.add(new PicklistData.Row("PRO1234","1234567","2031-02-02",2,false));
        job.save();
        writePhoto(job.directory,"page-old.jpg",Color.GREEN);
        writePhoto(job.directory,"page-two.jpg",Color.BLUE);
        writePhoto(job.directory,"page-replacement.jpg",Color.RED);
        // The last file on disk was rejected. The first page is the accepted retake.
        writePhoto(job.directory,"page-rejected.jpg",Color.BLACK);
        JSONArray pages=new JSONArray();
        for(String name:new String[]{"page-replacement.jpg","page-two.jpg"})
            pages.put(new JSONObject().put("source",name).put("digest",name)
                .put("lines",new JSONArray().put("Pick list 00123456")));
        JSONObject draft=new JSONObject().put("pages",pages).put("latestPage",0);
        try(Writer out=new FileWriter(new File(job.directory,"draft.json"))){out.write(draft.toString());}
        try(ActivityScenario<PicklistActivity> scene=ActivityScenario.launch(
                new Intent(DeviceSupport.context(),PicklistActivity.class)
                    .putExtra("picklistJob",job.directory.getPath()).putExtra("language","nl"))){
            scene.onActivity(a->{
                View root=a.getWindow().getDecorView();
                assertTrue(DeviceSupport.tag(root,"picklist-source").performClick());
                assertTrue(viewer(a).isShowing());
            });
            waitForPhoto(scene,Color.RED);
            scene.onActivity(a->{
                View photo=find(a,"photo");
                assertEquals(viewer(a).getWindow().getDecorView().getHeight(),photo.getHeight());
                PinchCameraZoomTest.gesture(photo,120,590);
                assertTrue((float)DeviceSupport.get(photo,"zoom")>1.3f);
                assertTrue(find(a,"zoom").performClick());
                assertEquals(1f,(float)DeviceSupport.get(photo,"zoom"),.01f);
                assertTrue(find(a,"next").performClick());
            });
            waitForPhoto(scene,Color.BLUE);
            scene.onActivity(a->assertTrue(find(a,"prev").performClick()));
            waitForPhoto(scene,Color.RED);
            scene.onActivity(a->{
                PicklistPreview preview=viewer(a);
                assertTrue(find(a,"close").performClick());
                assertFalse(preview.isShowing());
                assertEquals(2,a.data.total());
                assertFalse(a.job.confirmed);
                assertFalse(((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-ack")).isChecked());
            });
        }
    }
}
