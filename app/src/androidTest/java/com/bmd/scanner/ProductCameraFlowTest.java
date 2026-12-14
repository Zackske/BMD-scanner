package com.bmd.scanner;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.View;
import android.widget.TextView;
import androidx.camera.core.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.google.zxing.BarcodeFormat;
import java.io.*;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise the actual child camera, file hand-off, review and order gates. */
public class ProductCameraFlowTest {
    private final Instrumentation test=InstrumentationRegistry.getInstrumentation();
    private final Context context=DeviceSupport.context();

    private Activity current(){
        for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))return a;
        return null;
    }
    private void waitFor(String message,BooleanSupplier condition)throws Exception{
        for(int i=0;i<200;i++){
            boolean[] done={false};
            test.runOnMainSync(()->done[0]=condition.getAsBoolean());
            if(done[0])return;
            Thread.sleep(100);
        }
        fail(message);
    }
    private <T extends Activity> T active(Class<T> type)throws Exception{
        AtomicReference<T> result=new AtomicReference<>();
        waitFor(type.getName(),()->{
            Activity a=current();
            if(!type.isInstance(a))return false;
            result.set(type.cast(a));
            return true;
        });
        return result.get();
    }
    private View button(Activity a,String tag){
        return DeviceSupport.tag(a.getWindow().getDecorView(),tag);
    }
    private void shot(String name)throws Exception{
        Thread.sleep(500);
        Bitmap image=test.getUiAutomation().takeScreenshot();
        try(FileOutputStream file=context.openFileOutput(name+".png",0)){
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,file));
        }finally{image.recycle();}
    }

    private GenericScanActivity open(OrderDossier order,String phase,String mode)throws Exception{
        Intent intent=new Intent(context,BoxScanActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("language","nl").putExtra("orderDossierId",order.data.getString("id"))
            .putExtra("orderPhaseId",phase).putExtra("flowMode",mode).putExtra("expected",9);
        context.startActivity(intent);
        GenericScanActivity a=active(GenericScanActivity.class);
        waitFor("camera",()->DeviceSupport.get(a,"camera")!=null);
        test.runOnMainSync(()->{
            assertTrue(button(a,"mode-one-shot").isSelected());
            assertTrue(button(a,"mode-live").isShown());
            assertTrue(button(a,"picklist-scan-step").isShown());
            assertFalse(((View)DeviceSupport.get(a,"hint")).isShown());
            assertFalse(button(a,"generic-save").isShown());
        });
        return a;
    }

    private void expose(GenericScanActivity a,Bitmap frame)throws Exception{
        ClassLoader loader=getClass().getClassLoader();
        ImageInfo info=(ImageInfo)Proxy.newProxyInstance(loader,new Class[]{ImageInfo.class},(p,m,args)->0);
        ImageProxy input=(ImageProxy)Proxy.newProxyInstance(loader,new Class[]{ImageProxy.class},(p,m,args)->{
            switch(m.getName()){
                case "toBitmap":return frame;
                case "getCropRect":return new Rect(0,0,frame.getWidth(),frame.getHeight());
                case "getImageInfo":return info;
                case "close":return null;
                default:throw new UnsupportedOperationException(m.getName());
            }
        });
        OneShot job=new OneShot();
        test.runOnMainSync(()->DeviceSupport.set(a,"pending",job));
        DeviceSupport.call(a,"captureShot",new Class<?>[]{OneShot.class,ImageProxy.class,boolean.class},job,input,true);
        waitFor("No review",()->button(a,"shot-add").isShown());
        test.runOnMainSync(()->{
            assertEquals(9,((StockLedger)DeviceSupport.get(a,"staged")).total);
            assertTrue(button(a,"shot-zoom").isShown());
            assertFalse(button(a,"picklist-scan-step").isShown());
        });
    }

    private OrderDossier create()throws Exception{
        OrderDossier order=OrderDossier.create(context,"test-camera","","Synthetic","Test-"+UUID.randomUUID(),new JSONArray());
        order.data.put("picklist",new JSONObject()).put("separatePicking",true);
        order.data.getJSONObject("gtinArticles").put("08720634200066","PRO2520");
        JSONArray rows=new JSONArray();
        for(int[] lot:new int[][]{{2610143,4},{2610134,3},{2610152,2}})
            rows.put(new JSONObject().put("article","PRO2520").put("lot",String.valueOf(lot[0])).put("expiry","280418").put("quantity",lot[1]));
        order.data.put("rows",rows);
        order.save(true,true);
        return order;
    }
    @Test public void picklistRetakeThenAcceptAndVerifyLots()throws Exception{
        DeviceSupport.permission();
        OrderDossier order=create();
        String id=order.data.getString("id"),phase=order.newPhase("stack");
        GenericScanActivity camera=open(order,phase,"stack");
        Thread.sleep(4100);
        shot("bmd-pick-camera");
        expose(camera,OffCentreDemo.scene());
        test.runOnMainSync(()->button(camera,"shot-retry").performClick());
        assertEquals(0,OrderDossier.load(context,id).pickingCounts().count());
        File folder=new File(OrderDossier.load(context,id).phase(phase).getString("draft"));
        assertEquals(0,folder.listFiles(f->f.getName().endsWith(".jpg")).length);
        expose(camera,OffCentreDemo.scene());
        shot("bmd-pick-result");
        test.runOnMainSync(()->button(camera,"shot-zoom").performClick());
        shot("bmd-pick-zoom");
        test.runOnMainSync(()->button(camera,"shot-add").performClick());
        BoxScanActivity parent=active(BoxScanActivity.class);
        waitFor("no hand-off",()->parent.session.shots.size()==1);
        assertEquals(9,parent.session.tracker.items().size());
        assertFalse(parent.session.reviewed);
        assertEquals(0,OrderDossier.load(context,id).pickingCounts().count());
        assertEquals(1,folder.listFiles(f->f.getName().endsWith(".jpg")).length);
        test.runOnMainSync(()->{
            parent.session.reviewed=true;
            DeviceSupport.call(parent,"persist",new Class<?>[]{});
            parent.finish();
        });
        test.waitForIdleSync();
        order=OrderDossier.load(context,id);
        order.confirmPhase(phase,folder,"Synthetic reviewer");
        order=OrderDossier.load(context,id);
        assertEquals(9,order.pickingCounts().count());
        assertEquals(0,order.counts().count());
        assertTrue(order.pickingCounts().matches(PicklistData.expected(order.rows())));
        assertFalse(order.canConfirmCount());
    }
    @Test public void picklistLiveUsesOnlyReviewedPhotoAndNeverOpensLinks()throws Exception{
        DeviceSupport.permission();
        OrderDossier order=create();
        String phase=order.newPhase("stack");
        GenericScanActivity a=open(order,phase,"stack");
        test.runOnMainSync(()->button(a,"mode-live").performClick());
        waitFor("Live streaming",()->DeviceSupport.get(a,"analysis")!=null&&
            ((androidx.camera.view.PreviewView)DeviceSupport.get(a,"preview")).getPreviewStreamState().getValue()
            ==androidx.camera.view.PreviewView.StreamState.STREAMING);
        test.runOnMainSync(()->{
            assertTrue((boolean)DeviceSupport.get(a,"scanning"));
            assertFalse((boolean)DeviceSupport.get(a,"single"));
            a.observeStock(Collections.singletonList(new GenericCode("https://example.org","QR")),10);
            assertNull(DeviceSupport.get(a,"resultDialog"));
            assertTrue(button(a,"generic-save").isShown());
            button(a,"generic-save").performClick();
        });
        waitFor("Live review",()->button(a,"shot-retry").isShown());
        test.runOnMainSync(()->{
            if(((StockLedger)DeviceSupport.get(a,"staged")).total==0)assertFalse(button(a,"shot-add").isEnabled());
            button(a,"shot-retry").performClick();
            assertTrue((boolean)DeviceSupport.get(a,"scanning"));
            a.finish();
        });
        BoxScanActivity parent=active(BoxScanActivity.class);
        assertTrue(parent.session.shots.isEmpty());
        assertEquals(0,OrderDossier.load(context,order.data.getString("id")).pickingCounts().count());
        test.runOnMainSync(parent::finish);
    }

    @Test public void boxMarkersAndDetailsRemainMandatory()throws Exception{
        DeviceSupport.permission();
        OrderDossier order=create();
        String id=order.data.getString("id"),phase=order.newPhase("box");
        GenericScanActivity camera=open(order,phase,"box");
        waitFor("marker help",()->DeviceSupport.get(camera,"markerHelp")!=null);
        test.runOnMainSync(()->((MarkerHelpPopup)DeviceSupport.get(camera,"markerHelp")).close());
        waitFor("marker acknowledgement",()->(boolean)DeviceSupport.get(camera,"markerAcknowledged"));
        Bitmap sample=OffCentreDemo.scene();
        Bitmap overview=sample.copy(Bitmap.Config.ARGB_8888,true);
        sample.recycle();
        Canvas canvas=new Canvas(overview);
        for(int i=0;i<4;i++){
            Bitmap code=GenericReaderDeviceTest.symbol("BMD-BOX-"+(char)('A'+i),BarcodeFormat.QR_CODE,244,244);
            canvas.drawBitmap(code,i%2==0?30:1510,i<2?32:3700,null);
            code.recycle();
        }
        expose(camera,overview);
        test.runOnMainSync(()->button(camera,"shot-add").performClick());
        waitFor("no detail camera",()->current() instanceof GenericScanActivity&&current()!=camera);
        GenericScanActivity detail=active(GenericScanActivity.class);
        assertFalse(detail.getIntent().getBooleanExtra(PicklistCapture.OVERVIEW,false));
        test.runOnMainSync(detail::finish);
        BoxScanActivity parent=active(BoxScanActivity.class);
        assertTrue((boolean)DeviceSupport.get(parent,"markerAcknowledged"));
        assertNotNull(DeviceSupport.get(parent,"overview"));
        assertFalse(parent.session.hasRequiredPhotos());
        assertFalse(OrderDossier.load(context,id).canConfirmCount());
        test.runOnMainSync(parent::finish);
    }
}
