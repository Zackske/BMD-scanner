package com.bmd.scanner;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PicklistFlowTest {
    @Before public void before()throws Exception{DeviceSupport.clear();DeviceSupport.permission();}
    private static final String[] ARTICLES={"PRO2020","PRO2030","PRO2520","PRO2530","PRO3030","PRO3520","PRO3530"};
    private static final String[] LOTS={"2610129","2610092","2610139","2610151","2610103","2610112","2610136"};
    private static final String[] DATES={"2028-04-15","2028-04-08","2028-04-18","2028-04-19","2028-04-11","2028-04-13","2028-04-15"};
    private static final int[] COUNTS={4,3,7,8,2,2,2};
    static File fixture()throws Exception{
        File file=new File(DeviceSupport.context().getCacheDir(),"anonymous-shipment-columns.pdf");PdfDocument pdf=new PdfDocument();PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(595,842,1).create());Canvas c=page.getCanvas();c.drawColor(Color.WHITE);Paint p=new Paint(3);p.setColor(Color.BLACK);p.setTextSize(17);c.drawText("Picklist - test fixture",40,65,p);p.setTextSize(12);c.drawText("Order 20260488",40,95,p);p.setTextSize(10);c.drawText("Part ID",40,260,p);c.drawText("Description",112,260,p);c.drawText("Backorder",305,260,p);c.drawText("Enclosed",371,260,p);c.drawText("Lot Number",423,260,p);c.drawText("Exp Date",510,260,p);
        for(int n=0;n<7;n++){int y=282+n*22;c.drawText(ARTICLES[n],40,y,p);c.drawText("Protege DEB PTCA Cath.",112,y,p);c.drawText("0",335,y,p);c.drawText(Integer.toString(COUNTS[n]),393,y,p);c.drawText(LOTS[n],423,y,p);c.drawText(DATES[n],510,y,p);}c.drawText("Total",305,480,p);c.drawText("0",335,480,p);c.drawText("28",393,480,p);c.drawText("Page 1 of 1",490,805,p);pdf.finishPage(page);try(OutputStream out=new FileOutputStream(file)){pdf.writeTo(out);}pdf.close();return file;
    }
    @Test public void cameraOnlyShutterFitsOverPreviewAndCapturesAnotherPage()throws Exception{
        Context context=DeviceSupport.context();
        PicklistJob job=PicklistJob.create(context);
        job.save();
        Intent launch=new Intent(context,PicklistActivity.class).putExtra("language","nl")
            .putExtra("picklistJob",job.directory.getPath());
        try(ActivityScenario<PicklistActivity> scene=ActivityScenario.launch(launch)){
            waitForPage(scene,a->DeviceSupport.get(a,"camera")!=null);
            scene.onActivity(a->{
                checkFinder(a);
                // Supply a distinct first page since the emulator camera is static.
                a.data=PicklistData.parse(Collections.singletonList(new PicklistData.Page(
                    Arrays.asList("Order 12345678","Page 1 of 2"),"first-page")));
                a.reviewPage();
                assertTrue(DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-add-page").performClick());
            });
            waitForPage(scene,a->DeviceSupport.get(a,"camera")!=null&&
                ((androidx.camera.view.PreviewView)DeviceSupport.get(a,"preview")).getPreviewStreamState().getValue()
                    ==androidx.camera.view.PreviewView.StreamState.STREAMING);
            scene.onActivity(a->{
                checkFinder(a);
                assertTrue(DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-photo").performClick());
            });
            waitForPage(scene,a->DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-review")!=null);
            scene.onActivity(a->{
                assertEquals(2,a.data.pages.size());
                assertEquals("first-page",a.data.pages.get(0).digest);
                assertFalse(a.job.confirmed);
                assertEquals(1,a.job.directory.listFiles(f->f.getName().endsWith(".jpg")&&f.length()>0).length);
            });
        }
    }

    private static void waitForPage(ActivityScenario<PicklistActivity> scene,
                                    java.util.function.Predicate<PicklistActivity> condition)throws Exception{
        boolean[] ready={false};
        for(int i=0;i<450;i++){
            scene.onActivity(a->ready[0]=condition.test(a));
            if(ready[0])return;
            Thread.sleep(100);
        }
        fail("Picklist page did not reach expected state");
    }

    private static void checkFinder(PicklistActivity a){
        android.view.View root=a.getWindow().getDecorView();
        assertNull(DeviceSupport.tag(root,"picklist-import"));
        android.view.View button=DeviceSupport.tag(root,"picklist-photo");
        android.view.View preview=DeviceSupport.tag(root,"picklist-preview");
        assertEquals(a.s("pl_photo"),button.getContentDescription());
        assertTrue(button.isClickable());
        Rect photo=new Rect(),camera=new Rect();
        assertTrue(button.getGlobalVisibleRect(photo));
        assertTrue(preview.getGlobalVisibleRect(camera));
        assertEquals(button.getHeight(),photo.height());
        assertEquals(button.getWidth(),photo.width());
        assertTrue(camera.contains(photo));
        assertTrue(camera.height()>root.getHeight()*.6);
    }

    private static void verifiedShot(ActivityScenario<PicklistActivity> scene,String name)throws Exception{
        for(int attempt=0;attempt<3;attempt++){
            DeviceSupport.shot(scene,name);File file=new File(DeviceSupport.context().getExternalFilesDir(null),"screenshots/"+name+".png");Bitmap image=BitmapFactory.decodeFile(file.getPath());Set<Integer> colours=new HashSet<>();for(int y=image.getHeight()/5;y<image.getHeight()*4/5;y+=8)for(int x=image.getWidth()/10;x<image.getWidth()*9/10;x+=8)colours.add(image.getPixel(x,y));image.recycle();if(colours.size()>20)return;scene.onActivity(a->a.getWindow().getDecorView().invalidate());Thread.sleep(600);
        }throw new AssertionError("Native screenshot contains no rendered app content: "+name);
    }
    @Test public void realPdfOcrRecognizesSevenLotsAndRequiresHumanConfirmation()throws Exception{
        PicklistData data=PicklistData.parse(PicklistReader.read(DeviceSupport.context(),fixture(),"application/pdf"));assertEquals("OCR must preserve all table rows",7,data.rows.size());assertEquals(28,data.total());assertTrue(data.consistent());for(int n=0;n<7;n++){assertEquals(ARTICLES[n],data.rows.get(n).article);assertEquals(LOTS[n],data.rows.get(n).lot);assertEquals(COUNTS[n],data.rows.get(n).quantity);}
        PicklistJob job=PicklistJob.create(DeviceSupport.context());job.save();File source=new File(job.directory,"test-source.pdf");java.nio.file.Files.copy(fixture().toPath(),source.toPath());
        try(ActivityScenario<PicklistActivity> scene=ActivityScenario.launch(new Intent(DeviceSupport.context(),PicklistActivity.class).putExtra("language","nl").putExtra("picklistJob",job.directory.getPath()))){scene.onActivity(a->a.readPage(source,"application/pdf"));long deadline=android.os.SystemClock.elapsedRealtime()+90000;java.util.concurrent.atomic.AtomicBoolean loaded=new java.util.concurrent.atomic.AtomicBoolean();while(android.os.SystemClock.elapsedRealtime()<deadline){scene.onActivity(a->loaded.set(a.data.rows.size()==7&&DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-review")!=null));if(loaded.get())break;Thread.sleep(200);}assertTrue("OCR fixture must reach native review",loaded.get());verifiedShot(scene,"build46-picklist-review-nl");scene.onActivity(a->{assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-review"));DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-next").performClick();assertNull(DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-total"));((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-ack")).setChecked(true);DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-next").performClick();assertEquals("28",((TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-total")).getText().toString());});verifiedShot(scene,"build46-picklist-count-28");android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();android.app.Instrumentation.ActivityMonitor monitor=inst.addMonitor(BoxScanActivity.class.getName(),null,false);android.app.Activity child=null;
            android.app.Instrumentation.ActivityMonitor products=inst.addMonitor(GenericScanActivity.class.getName(),null,false);
            GenericScanActivity[] scanner={null};
            PicklistActivity[] parent={null};
            try{scene.onActivity(a->{parent[0]=a;DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-next").performClick();});DeviceSupport.dismissLauncherAnr();androidx.test.uiautomator.UiObject2 packing=androidx.test.uiautomator.UiDevice.getInstance(inst).wait(androidx.test.uiautomator.Until.findObject(androidx.test.uiautomator.By.desc("In de doos")),10000);assertNotNull("The packing popup must be visible before choosing a carton",packing);packing.click();child=monitor.waitForActivityWithTimeout(20000);assertNotNull("Confirmed picklist must start the first carton",child);BoxScanActivity box=(BoxScanActivity)child;
                scanner[0]=(GenericScanActivity)products.waitForActivityWithTimeout(20000);
                assertNotNull("Carton must open integrated scanner",scanner[0]);
                java.util.concurrent.atomic.AtomicBoolean bound=new java.util.concurrent.atomic.AtomicBoolean();long end=android.os.SystemClock.elapsedRealtime()+30000;while(android.os.SystemClock.elapsedRealtime()<end){inst.runOnMainSync(()->bound.set(productStreamReady(scanner[0])));if(bound.get())break;Thread.sleep(150);}assertTrue("Product camera must bind",bound.get());inst.runOnMainSync(parent[0]::finish);inst.waitForIdleSync();inst.runOnMainSync(()->{assertEquals(28,box.session.expected);try{assertNotNull("Parent lifecycle must not overwrite the new carton link",PicklistJob.load(DeviceSupport.context(),job.directory.getPath()).cartons.get(0));}catch(Exception error){throw new AssertionError(error);}assertTrue("Closing document camera must not unbind product camera",productStreamReady(scanner[0]));});DeviceSupport.shot(null,"build46-first-carton-markers");}finally{
                if(scanner[0]!=null)inst.runOnMainSync(scanner[0]::finish);
                if(child!=null){android.app.Activity close=child;inst.runOnMainSync(close::finish);}
                inst.removeMonitor(products);
                inst.removeMonitor(monitor);
            }
        }
    }

    private static boolean productStreamReady(GenericScanActivity a){
        androidx.camera.lifecycle.ProcessCameraProvider provider=(androidx.camera.lifecycle.ProcessCameraProvider)DeviceSupport.get(a,"provider");
        androidx.camera.core.UseCase capture=(androidx.camera.core.UseCase)DeviceSupport.get(a,"photoCapture");
        if(capture==null)capture=(androidx.camera.core.UseCase)DeviceSupport.get(a,"analysis");
        androidx.camera.view.PreviewView preview=(androidx.camera.view.PreviewView)DeviceSupport.get(a,"preview");
        return provider!=null&&capture!=null&&provider.isBound(capture)&&
                preview.getPreviewStreamState().getValue()==androidx.camera.view.PreviewView.StreamState.STREAMING;
    }
    private void reviewAndCapacityForTheme(String theme)throws Exception{
        for(String language:MainActivity.LANGS){DeviceSupport.context().getSharedPreferences("MainActivity",0).edit().putString("colourTheme",theme).commit();PicklistJob job=PicklistJob.create(DeviceSupport.context());job.rows.add(new PicklistData.Row("PRO2020","2610129","2028-04-15",556,false));job.save();
            try(ActivityScenario<PicklistActivity> scene=ActivityScenario.launch(new Intent(DeviceSupport.context(),PicklistActivity.class).putExtra("language",language).putExtra("picklistJob",job.directory.getPath()))){scene.onActivity(a->{assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-review"));a.data.rows.set(0,new PicklistData.Row("PRO2020","2610139","2028-04-15",556,true));a.reviewPage();assertEquals("A corrected first lot must match the product-camera palette",ThemeSkin.active==ThemeSkin.LIGHT?ThemeSkin.active.text:0xff32ef6d,((TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-lot-0")).getCurrentTextColor());a.data.rows.set(0,new PicklistData.Row("PRO2020","2610129","2028-04-15",556,false));a.reviewPage();((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-ack")).setChecked(true);DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-next").performClick();TextView total=(TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-total"),boxes=(TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-boxes");assertEquals("556",total.getText().toString());assertNotNull(boxes);assertEquals(5,a.job.plan().boxes);assertArrayEquals(new int[]{112,111,111,111,111},a.job.plan().quantities);assertTrue("Box statistic is green",Color.green(boxes.getCurrentTextColor())>Color.red(boxes.getCurrentTextColor()));});java.util.concurrent.atomic.AtomicBoolean laidOut=new java.util.concurrent.atomic.AtomicBoolean();long layoutDeadline=android.os.SystemClock.elapsedRealtime()+5000;while(android.os.SystemClock.elapsedRealtime()<layoutDeadline){scene.onActivity(a->{TextView label=(TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-progress-3");laidOut.set(label!=null&&label.getLayout()!=null&&label.getWidth()>0);});if(laidOut.get())break;Thread.sleep(50);}assertTrue("Wizard must finish layout",laidOut.get());scene.onActivity(a->{for(int n=0;n<4;n++){TextView label=(TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-progress-"+n);assertNotNull(label.getLayout());assertTrue("Progress words must fit: "+theme+"/"+language,label.getLayout().getLineCount()<=2);assertTrue("Progress text must fit vertically",label.getLayout().getHeight()<=label.getHeight()-label.getPaddingTop()-label.getPaddingBottom());}});if(language.equals("nl")||theme.equals("bmd")&&Arrays.asList("en","uk","de","hi").contains(language))verifiedShot(scene,"build46-capacity-"+theme+"-"+language);}
        }
    }
    @Test public void reviewAndCapacityBlueMedicalSupportsAllTenLanguages()throws Exception{reviewAndCapacityForTheme("bmd");}
    @Test public void reviewAndCapacityTransluminaSupportsAllTenLanguages()throws Exception{reviewAndCapacityForTheme("translumina");}
    @Test public void reviewAndCapacityGreenSupportsAllTenLanguages()throws Exception{reviewAndCapacityForTheme("lime");}
    @Test public void reviewAndCapacityPurpleSupportsAllTenLanguages()throws Exception{reviewAndCapacityForTheme("violet");}
    @Test public void reviewAndCapacityLightSupportsAllTenLanguages()throws Exception{reviewAndCapacityForTheme("light");}
    @Test public void reviewAndCapacityDarkSupportsAllTenLanguages()throws Exception{reviewAndCapacityForTheme("dark");}
    @Test public void allNewStringsAreLocalizedAndMarkerGeometryAllowsInsetPositions()throws Exception{
        for(String language:MainActivity.LANGS){Configuration cfg=new Configuration(DeviceSupport.context().getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(language));Context c=DeviceSupport.context().createConfigurationContext(cfg);for(String key:new String[]{"pl_capture","pl_review","pl_pending","pl_control","pl_mapping","pl_mismatch","pl_products"}){int id=c.getResources().getIdentifier("ui_"+key,"string",c.getPackageName());assertTrue(id!=0);assertFalse(c.getString(id).isEmpty());}}
        List<ScanTracker.Detection> markers=new ArrayList<>();for(int n=0;n<4;n++){float x=n%2==0?.30f:.70f,y=n/2==0?.30f:.70f;markers.add(new ScanTracker.Detection("BMD-BOX-"+(char)('A'+n),"QR",x-.02f,y-.02f,x+.02f,y+.02f));}BoxRegistration.Result result=BoxRegistration.markers(markers,markers);assertNotNull(result);assertTrue(BoxRegistration.valid(result.map));
    }
    @Test public void cartonComparisonNeedsExplicitIdentityAndDetectsChangedExpiry()throws Exception{
        PicklistJob job=PicklistJob.create(DeviceSupport.context());job.rows.add(new PicklistData.Row("PRO2020","2610129","2028-04-15",4,false));job.confirmed=true;
        File folder=new File(new File(DeviceSupport.context().getFilesDir(),"boxes"),"fixture-"+UUID.randomUUID());assertTrue(folder.mkdirs());job.cartons.put(0,folder.getPath());job.save();
        org.json.JSONObject session=new org.json.JSONObject().put("picklistJob",job.directory.getPath()).put("cartonIndex",0).put("complete",true).put("reviewed",true).put("expected",4);org.json.JSONArray products=new org.json.JSONArray(),items=new org.json.JSONArray();for(int n=1;n<=4;n++){products.put(new org.json.JSONObject().put("lot","2610129").put("conflict",false).put("ids",new org.json.JSONArray().put(n)));items.put(new org.json.JSONObject().put("id",n).put("value","(01)08720634200066(17)280415(10)2610129").put("deleted",false));}session.put("products",products).put("items",items);File report=new File(folder,"session.json");java.nio.file.Files.write(report.toPath(),session.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertNull("Lot equality cannot invent a part number",job.observed(0));assertFalse(job.complete());job.gtinArticles.put("08720634200066","PRO2020");job.save();assertTrue(job.complete());
        items.getJSONObject(0).put("value","(01)08720634200066(17)280416(10)2610129");java.nio.file.Files.write(report.toPath(),session.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));assertFalse("Same total with a different expiry must fail",job.complete());assertFalse(PicklistData.within(job.rows,job.totals()));
        PicklistJob batch=PicklistJob.create(DeviceSupport.context());batch.rows.add(new PicklistData.Row("PRO2020","2610129","2028-04-15",556,false));batch.confirmed=true;batch.gtinArticles.put("08720634200066","PRO2020");CartonPlan plan=batch.plan();
        for(int box=0;box<plan.boxes;box++){
            File dir=new File(new File(DeviceSupport.context().getFilesDir(),"boxes"),"batch-fixture-"+UUID.randomUUID());assertTrue(dir.mkdirs());batch.cartons.put(box,dir.getPath());org.json.JSONArray ps=new org.json.JSONArray(),codes=new org.json.JSONArray();
            for(int id=1;id<=plan.quantities[box];id++){ps.put(new org.json.JSONObject().put("lot","2610129").put("ids",new org.json.JSONArray().put(id)));codes.put(new org.json.JSONObject().put("id",id).put("value","(01)08720634200066(17)280415(10)2610129"));}
            org.json.JSONObject evidence=new org.json.JSONObject().put("picklistJob",batch.directory.getPath()).put("cartonIndex",box).put("complete",true).put("reviewed",true).put("expected",plan.quantities[box]).put("products",ps).put("items",codes);java.nio.file.Files.write(new File(dir,"session.json").toPath(),evidence.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        batch.save();PicklistJob restored=PicklistJob.load(DeviceSupport.context(),batch.directory.getPath());assertTrue("All five independent cartons must sum to the reference: "+restored.directory+" original "+batch.directory+" totals "+restored.totals(),restored.complete());assertEquals(Integer.valueOf(556),restored.totals().get("PRO2020|2610129|2028-04-15"));
        restored.cartons.put(4,restored.cartons.get(0));restored.save();try{PicklistJob.load(DeviceSupport.context(),restored.directory.getPath());fail("A carton session cannot be reused under another index");}catch(IOException expected){}
    }
    @Test public void changedCartonAmountsSurviveRecreationAndWrongSumCannotStartCapture()throws Exception{
        PicklistJob job=PicklistJob.create(DeviceSupport.context());job.rows.add(new PicklistData.Row("PRO2020","2610129","2028-04-15",556,false));job.save();
        try(ActivityScenario<PicklistActivity> scene=ActivityScenario.launch(new Intent(DeviceSupport.context(),PicklistActivity.class).putExtra("language","nl").putExtra("picklistJob",job.directory.getPath()))){
            scene.onActivity(a->{((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-ack")).setChecked(true);DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-next").performClick();a.job.allocation[0]=113;a.countPage();DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-next").performClick();assertFalse(a.job.confirmed);assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-count"));});
            scene.recreate();scene.onActivity(a->{assertEquals(113,a.job.allocation[0]);assertFalse(a.job.confirmed);assertEquals("556",((TextView)DeviceSupport.tag(a.getWindow().getDecorView(),"picklist-total")).getText().toString());a.job.allocation=new int[]{113,113,113,113,104};assertEquals(556,a.job.plan().total);});
        }
    }
}

