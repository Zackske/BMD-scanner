package com.bmd.scanner;

import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class GuidedControlTest {
    private Context c(){return DeviceSupport.context();}
    private OrderDossier empty()throws Exception{return OrderDossier.create(c(),"test-guided-customer","TEST-789","Synthetic guided customer","",new JSONArray());}
    @Test public void optionalPicklistChoiceSurvivesRecreationWithoutCreatingOrder()throws Exception{
        verifyPrivateInstructionImport();
        try(ActivityScenario<GuidedControlActivity> scenario=ActivityScenario.launch(new Intent(c(),GuidedControlActivity.class).putExtra("language","nl"))){
            scenario.onActivity(a->{assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-choice-now"));assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-choice-later"));DeviceSupport.tag(a.getWindow().getDecorView(),"guided-choice-none").performClick();assertEquals("none",a.pickChoice);assertTrue(a.orderId.isEmpty());});
            scenario.recreate();scenario.onActivity(a->{assertEquals("none",a.pickChoice);assertTrue(a.orderId.isEmpty());DeviceSupport.tag(a.getWindow().getDecorView(),"guided-begin").performClick();assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-customer-search"));});DeviceSupport.shot(scenario,"build415-customer-choice");
        }
    }
    @Test public void privateCustomerSearchSelectsOwnerWithoutChangingRegister()throws Exception{
        File file=new File(c().getNoBackupFilesDir(),CustomerRegister.FILE_NAME);byte[] previous=file.exists()?Files.readAllBytes(file.toPath()):null;
        JSONObject maps;try(InputStream in=c().getAssets().open("customer-portal/maps.json")){maps=new JSONObject(CustomerRegister.readText(in));}CustomerRegister register=new CustomerRegister(c(),maps.getJSONObject("countries"));
        JSONArray rows=new JSONArray().put(new JSONObject().put("id","guided-alpha").put("name","Synthetic Alpha").put("customerId","TEST-A").put("country","NL").put("shippingGroup","eu")).put(new JSONObject().put("id","guided-beta").put("name","Synthetic Beta").put("customerId","TEST-B").put("country","IT").put("shippingGroup","eu"));register.importText(new JSONObject().put("schema",1).put("customers",rows).toString());byte[] expected=Files.readAllBytes(file.toPath());
        try(ActivityScenario<GuidedControlActivity> scenario=ActivityScenario.launch(new Intent(c(),GuidedControlActivity.class).putExtra("language","nl"))){scenario.onActivity(a->{DeviceSupport.tag(a.getWindow().getDecorView(),"guided-begin").performClick();((EditText)DeviceSupport.tag(a.getWindow().getDecorView(),"guided-customer-search")).setText("Beta");assertNull(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-customer-guided-alpha"));DeviceSupport.tag(a.getWindow().getDecorView(),"guided-customer-guided-beta").performClick();assertEquals("guided-beta",a.order.data.optString("customerId"));assertFalse(a.order.data.has("picklist"));assertEquals(0,a.order.data.optJSONArray("phases").length());});scenario.recreate();scenario.onActivity(a->{assertEquals("guided-beta",a.order.data.optString("customerId"));assertEquals("products",a.page);});assertArrayEquals(expected,Files.readAllBytes(file.toPath()));}
        finally{if(previous==null)file.delete();else Files.write(file.toPath(),previous);}
    }
    @Test public void guidedAndCartonScreens_nl()throws Exception{verifyGuidedLanguage("nl");}
    @Test public void guidedAndCartonScreens_en()throws Exception{verifyGuidedLanguage("en");}
    @Test public void guidedAndCartonScreens_uk()throws Exception{verifyGuidedLanguage("uk");}
    @Test public void guidedAndCartonScreens_tr()throws Exception{verifyGuidedLanguage("tr");}
    @Test public void guidedAndCartonScreens_it()throws Exception{verifyGuidedLanguage("it");}
    @Test public void guidedAndCartonScreens_de()throws Exception{verifyGuidedLanguage("de");}
    @Test public void guidedAndCartonScreens_fr()throws Exception{verifyGuidedLanguage("fr");}
    @Test public void guidedAndCartonScreens_es()throws Exception{verifyGuidedLanguage("es");}
    @Test public void guidedAndCartonScreens_pt()throws Exception{verifyGuidedLanguage("pt");}
    @Test public void guidedAndCartonScreens_el()throws Exception{verifyGuidedLanguage("el");}
    @Test public void guidedAndCartonScreens_pl()throws Exception{verifyGuidedLanguage("pl");}
    @Test public void guidedAndCartonScreens_ro()throws Exception{verifyGuidedLanguage("ro");}
    @Test public void guidedAndCartonScreens_hi()throws Exception{verifyGuidedLanguage("hi");}
    @Test public void guidedAndCartonScreens_ar()throws Exception{verifyGuidedLanguage("ar");}
    @Test public void guidedAndCartonScreens_zh()throws Exception{verifyGuidedLanguage("zh");}
    private byte[] instructionPackage(boolean corrupt,boolean traversal)throws Exception{return instructionPackage(corrupt,traversal,false);}
    static byte[] instructionPackage(boolean corrupt,boolean traversal,boolean legacy)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();JSONArray documents=new JSONArray();Map<String,byte[]> files=new LinkedHashMap<>();
        for(String id:WorkInstructionStore.IDS){if(legacy&&(id.endsWith("-cancel")||id.endsWith("-invoices")||id.endsWith("-missing-invoice")))continue;String path="documents/"+id+".pdf";byte[] data=("%PDF-1.4\nSynthetic instruction "+id).getBytes(java.nio.charset.StandardCharsets.UTF_8);java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");StringBuilder sha=new StringBuilder();for(byte b:md.digest(data))sha.append(String.format(Locale.ROOT,"%02x",b&255));documents.put(new JSONObject().put("id",id).put("path",path).put("bytes",data.length).put("sha256",corrupt?"invalid":sha.toString()));files.put(path,data);}
        try(java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(bytes)){zip.putNextEntry(new java.util.zip.ZipEntry("manifest.json"));zip.write(new JSONObject().put("schema",1).put("documents",documents).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();for(Map.Entry<String,byte[]> file:files.entrySet()){zip.putNextEntry(new java.util.zip.ZipEntry(file.getKey()));zip.write(file.getValue());zip.closeEntry();}if(traversal){zip.putNextEntry(new java.util.zip.ZipEntry("../outside.pdf"));zip.write(1);zip.closeEntry();}}return bytes.toByteArray();
    }
    private void verifyPrivateInstructionImport()throws Exception{
        WorkInstructionStore store=new WorkInstructionStore(c());byte[] previous=null;try(InputStream in=store.index.openRead()){previous=WorkInstructionStore.read(in,100000);}catch(FileNotFoundException absent){}
        try{store.importZip(new ByteArrayInputStream(instructionPackage(false,false,true)));assertTrue(store.document("packing").isFile());try{store.document("fedex-cancel");fail("Legacy package should not invent cancellation documents");}catch(IOException expected){}store.importZip(new ByteArrayInputStream(instructionPackage(false,false)));for(String id:WorkInstructionStore.IDS)assertTrue(store.document(id).isFile());String digest=WorkInstructionStore.sha(store.document("ups-address"));for(byte[] bad:new byte[][]{instructionPackage(true,false),instructionPackage(false,true)}){try{store.importZip(new ByteArrayInputStream(bad));fail("Invalid private instruction package accepted");}catch(IOException expected){}assertEquals(digest,WorkInstructionStore.sha(store.document("ups-address")));}assertFalse(new File(store.root.getParentFile(),"outside.pdf").exists());}
        finally{if(previous==null)store.index.delete();else{FileOutputStream stream=store.index.startWrite();stream.write(previous);store.index.finishWrite(stream);}}
    }
    private void verifyGuidedLanguage(String language)throws Exception{
        try(InstructionTestPackage installed=new InstructionTestPackage()){
        for(String theme:ThemeSkin.IDS){
            c().getSharedPreferences("MainActivity",0).edit().putString("colourTheme",theme).commit();
            try(ActivityScenario<WorkInstructionsActivity> menu=ActivityScenario.launch(new Intent(c(),WorkInstructionsActivity.class).putExtra("language",language))){
                menu.onActivity(a->{View decor=measureInstructions(a);assertNotNull(DeviceSupport.tag(decor,"instructions-import"));for(String id:new String[]{"cartons","packing","group-fedex","group-dhl","group-ups","group-outlook"})verifyInstructionTile(a,decor,id);assertNull(DeviceSupport.tag(decor,"instruction-fedex-shipment"));});
                if(language.equals("nl"))DeviceSupport.shot(menu,"build418-instructions-"+theme);
                for(String group:new String[]{"fedex","dhl","ups","outlook"}){
                    menu.onActivity(a->DeviceSupport.tag(a.getWindow().getDecorView(),"instruction-group-"+group).performClick());
                    menu.onActivity(a->{View decor=measureInstructions(a);int count=0;for(String id:WorkInstructionStore.IDS)if(WorkInstructionsActivity.belongsTo(id,group)){verifyInstructionTile(a,decor,id);count++;}assertEquals(group.equals("outlook")?4:6,count);});
                    menu.onActivity(a->DeviceSupport.tag(a.getWindow().getDecorView(),"menu-back").performClick());
                }
            }
        }

        }
        for(String theme:ThemeSkin.IDS){c().getSharedPreferences("MainActivity",0).edit().putString("colourTheme",theme).putString("language",language).commit();try(ActivityScenario<GuidedControlActivity> scenario=ActivityScenario.launch(new Intent(c(),GuidedControlActivity.class).putExtra("language",language))){scenario.onActivity(a->{assertTrue(DeviceSupport.hasText(a.getWindow().getDecorView(),a.s("gc_together")));assertEquals(ThemeSkin.forId(theme).accent,ThemeSkin.active.accent);assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-begin"));assertEquals("Invoice",a.words.s("wf_invoice"));});if(language.equals("nl"))DeviceSupport.shot(scenario,"build415-guided-start-"+theme);}try(ActivityScenario<CartonReferenceActivity> guide=ActivityScenario.launch(new Intent(c(),CartonReferenceActivity.class).putExtra("language",language))){guide.onActivity(a->{assertTrue(DeviceSupport.hasText(a.getWindow().getDecorView(),a.words.s("wi_cartons")));assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"carton-reference-CAD02A"));assertNotNull(DeviceSupport.tag(a.getWindow().getDecorView(),"carton-reference-CAD38"));});if(language.equals("nl"))DeviceSupport.shot(guide,"build415-carton-reference-"+theme);}}
    }
    private View measureInstructions(WorkInstructionsActivity a){View decor=a.getWindow().getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));decor.layout(0,0,720,1600);return decor;}
    private void verifyInstructionTile(WorkInstructionsActivity a,View decor,String id){View tile=DeviceSupport.tag(decor,"instruction-"+id);assertNotNull(id,tile);assertTrue(tile.isClickable());TextView label=(TextView)((LinearLayout)tile).getChildAt(1);assertEquals(a.title(id),label.getText().toString());assertTrue(label.getLineCount()<=3);assertNotNull(label.getLayout());assertTrue(label.getLayout().getHeight()<=label.getHeight()-label.getPaddingTop()-label.getPaddingBottom());}
    @Test public void physicalChecksStayOpenUntilReviewedAndInvalidateOnRecapture()throws Exception{
        OrderDossier o=OrderWorkflowTest.add(empty(),3,"stack","2610143");o.data.put("guided",true);o.save(true,false);assertFalse(GuidedChecks.complete(o));GuidedChecks.confirm(o,Arrays.asList(GuidedChecks.KEYS),"Synthetic reviewer");assertTrue(GuidedChecks.complete(OrderDossier.load(c(),o.data.getString("id"))));String phase=o.data.getJSONArray("phases").getJSONObject(0).getString("id");OrderWorkflowTest.draft(o,phase,2,"stack","2610143");OrderDossier pending=OrderDossier.load(c(),o.data.getString("id"));assertEquals(3,pending.counts().count());assertFalse(GuidedChecks.current(pending,"product_labels"));assertFalse(pending.canConfirmCount());
        try(ActivityScenario<GuidedControlActivity> scenario=ActivityScenario.launch(new Intent(c(),GuidedControlActivity.class).putExtra("language","nl").putExtra("orderId",o.data.getString("id")))){scenario.onActivity(a->{a.page="labels";((Map<String,Boolean>)DeviceSupport.get(a,"pendingChecks")).put("product_labels",true);a.refresh();assertTrue(((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"guided-check-product_labels")).isChecked());a.childReturned();assertFalse(((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"guided-check-product_labels")).isChecked());});for(String page:new String[]{"products","labels","documents","box","result"}){scenario.onActivity(a->{a.page=page;a.refresh();});DeviceSupport.shot(scenario,"build415-guided-"+page);}}
    }
    @Test public void invoiceNumberRequiresMatchingOwnerAndExplicitReplacement()throws Exception{
        OrderDossier o=empty();String id=o.data.getString("id");long created=o.data.getLong("created");String evidence=o.newEvidence("invoice","");File f=new File(c().getCacheDir(),"guided-invoice.png");Bitmap image=Bitmap.createBitmap(120,100,Bitmap.Config.ARGB_8888);image.eraseColor(Color.WHITE);try(OutputStream out=new FileOutputStream(f)){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();try(InputStream in=new FileInputStream(f)){o.addEvidenceFile(evidence,in,".png","image/png");}o.confirmEvidence(evidence,"Synthetic reviewer");
        try{GuidedChecks.invoice(o,"00012345","wrong-customer",false,"Synthetic reviewer",evidence);fail();}catch(IllegalArgumentException expected){}assertFalse(o.data.has("invoiceNumber"));GuidedChecks.invoice(o,"00012345","test-guided-customer",false,"Synthetic reviewer",evidence);assertEquals("00012345",o.data.getString("invoiceNumber"));try{GuidedChecks.invoice(o,"00067890","test-guided-customer",false,"Synthetic reviewer",evidence);fail();}catch(IllegalArgumentException expected){}assertEquals("00012345",o.data.getString("invoiceNumber"));GuidedChecks.invoice(o,"00067890","test-guided-customer",true,"Synthetic reviewer",evidence);o=OrderDossier.load(c(),id);assertEquals(id,o.data.getString("id"));assertEquals(created,o.data.getLong("created"));assertEquals(1,o.data.getJSONArray("invoiceHistory").length());for(String language:MainActivity.LANGS)assertTrue(GuidedChecks.title(o,new WorkflowText(c(),language)).contains("Invoice 00067890"));
    }
    @Test public void invoiceNumberIsReadFromAnActualImageOnDevice()throws Exception{
        Bitmap image=Bitmap.createBitmap(1500,1000,Bitmap.Config.ARGB_8888);image.eraseColor(Color.WHITE);Canvas canvas=new Canvas(image);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.BLACK);p.setTextSize(65);canvas.drawText("Invoice No. 00012345",90,160,p);canvas.drawText("Customer No. TEST-789",90,280,p);canvas.drawText("Order No. 987654",90,400,p);canvas.drawText("Total EUR 100.00",90,520,p);PicklistData.Page recognized=PicklistReader.recognize(image);image.recycle();assertEquals(Collections.singletonList("00012345"),DocumentIdentity.invoiceNumbers(String.join("\n",recognized.lines)));
    }
    @Test public void standaloneExportNeedsLabelReviewButNoFictitiousShippingChecks()throws Exception{
        OrderDossier o=OrderWorkflowTest.add(empty(),2,"stack","2610143");o.data.put("guided",true).put("countOnly",true);o.save(true,false);o.confirmCount("Synthetic reviewer");try{OrderBundle.prepare(c(),o,new WorkflowText(c(),"nl"));fail();}catch(IOException expected){}GuidedChecks.confirm(o,Collections.singletonList("product_labels"),"Synthetic reviewer");assertTrue(GuidedChecks.complete(o));assertFalse(GuidedChecks.current(o,"shipping_label"));OrderBundle bundle=OrderBundle.prepare(c(),o,new WorkflowText(c(),"nl"));assertTrue(bundle.zip.isFile());String overview=new String(Files.readAllBytes(new File(bundle.directory,"Controle/overzicht.html").toPath()),java.nio.charset.StandardCharsets.UTF_8);assertTrue(overview.contains(new WorkflowText(c(),"nl").s("gc_check_product_labels")));assertFalse(overview.contains(new WorkflowText(c(),"nl").s("gc_check_shipping_label")));
    }
}
