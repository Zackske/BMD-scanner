package com.bmd.scanner;

import android.content.Context;
import android.content.Intent;
import android.graphics.pdf.PdfDocument;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DocumentMarksTest {
    @Test public void stampInstructionFollowsAppLanguage(){
        String[][] translations={
            {"nl","gestempeld"},{"en","stamped"},{"de","gestempelt"},{"fr","tamponnée"},
            {"it","timbrata"},{"pt","carimbada"},{"es","sellada"},{"ro","ștampilată"},
            {"uk","з печаткою"},{"el","με σφραγίδα"},{"tr","kaşeli"},{"pl","z pieczątką"},
            {"hi","मुहर लगी"},{"zh","已盖章"},{"ar","مختومة"}
        };
        for(String[] row:translations){
            String text=new WorkflowText(DeviceSupport.context(),row[0]).s("pack_pouch");
            assertTrue(row[0]+" "+text,text.contains("Invoice ("+row[1]+")"));
        }
    }
    @Test public void defaultsAndDeliveryInstructions() throws Exception {
        assertEquals(DocumentMarks.STAMP,OrderRequirements.marks(null,"invoice"));
        assertEquals(DocumentMarks.BOTH,OrderRequirements.marks(null,"eur1"));
        assertEquals(DocumentMarks.NONE,OrderRequirements.marks(null,"shipment"));
        JSONObject customer=new JSONObject().put("country","EG")
                .put("documents",new JSONArray().put("* 3x Invoice").put("EUR. 1"))
                .put("extraShipping",new JSONArray().put("* Invoice (Signature + Stamp)")
                        .put("* Shipmentlist (Signature + Stamp)"));
        assertTrue(OrderRequirements.forCustomer(customer).toString().contains("eur1"));
        assertEquals(DocumentMarks.BOTH,OrderRequirements.marks(customer,"invoice"));
        assertEquals(DocumentMarks.BOTH,OrderRequirements.marks(customer,"shipment"));
        JSONObject delivery=new JSONObject().put("id","branch")
                .put("documents",new JSONArray().put("Invoice zonder stempel en handtekening")
                        .put("EUR.1 (stamp only)").put("Shipmentlist: alleen handtekening"));
        customer.put("deliveryAddresses",new JSONArray().put(delivery));
        JSONObject profile=CustomerIdentity.forOrder(customer,new JSONObject().put("deliveryProfileId","branch"));
        assertEquals(DocumentMarks.NONE,OrderRequirements.marks(profile,"invoice"));
        assertEquals(DocumentMarks.STAMP,OrderRequirements.marks(profile,"eur1"));
        assertEquals(DocumentMarks.SIGNATURE,OrderRequirements.marks(profile,"shipment"));
        assertEquals(DocumentMarks.STAMP,DocumentMarks.BOTH.apply("eur1","EUR1 geen handtekening"));
        assertEquals(DocumentMarks.STAMP,DocumentMarks.BOTH.apply("eur1","Original EUR.1 (Stamp)"));
        assertEquals(DocumentMarks.NONE,DocumentMarks.STAMP.apply("invoice","Invoice: stamp not required"));
        assertEquals(DocumentMarks.STAMP,DocumentMarks.STAMP.apply("invoice","Customer Invoice (Signature + Stamp)"));
    }

    private String attach(OrderDossier order,String type) throws Exception {
        String id=order.newEvidence(type,"");
        if(type.equals("nefeza")){
            byte[] sheet=DocumentData.office(java.util.Collections.emptyList(),new String[]{"Nafeza Invoice","00005678","TEST"},true);
            order.addEvidenceFile(id,new ByteArrayInputStream(sheet),".xlsx",DocumentExporter.MIME[1]);
            order.confirmEvidence(id,"Test");
            return id;
        }
        PdfDocument pdf=new PdfDocument();
        try{
            PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(250,300,1).create());
            android.graphics.Canvas canvas=page.getCanvas();
            android.graphics.Paint ink=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            ink.setColor(0xff133550);
            canvas.drawRect(0,0,250,42,ink);
            ink.setColor(0xffffffff);
            ink.setTextSize(10);
            canvas.drawText("TESTDOCUMENT",18,26,ink);
            ink.setTextSize(17);
            ink.setColor(0xff143653);
            canvas.drawText(type.equals("invoice")?"Invoice 00005678":type,18,78,ink);
            ink.setTextSize(11);
            canvas.drawText(order.data.optString("customerName"),18,102,ink);
            canvas.drawText("Order  "+order.data.optString("reference"),18,120,ink);
            ink.setColor(0xffd5eff6);
            canvas.drawRect(18,146,232,169,ink);
            ink.setColor(0xff143653);
            ink.setTextSize(9);
            canvas.drawText("Artikel                  Lot                     Aantal",24,161,ink);
            canvas.drawText("PRO2520              2610143                6",24,187,ink);
            canvas.drawText("Simulatie  /  Geen geldige factuur",18,275,ink);
            pdf.finishPage(page);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            pdf.writeTo(out);
            order.addEvidenceFile(id,new ByteArrayInputStream(out.toByteArray()),".pdf","application/pdf");
        } finally { pdf.close(); }
        order.confirmEvidence(id,"Test");
        return id;
    }

    @Test public void olderOrdersKeepTheSameOrderWhenOptionalFilesAreAdded()throws Exception{
        JSONObject data=new JSONObject().put("required",new JSONArray().put("awb").put("eur1")
                .put("closed_box").put("invoice").put("coo").put("shipment").put("shipping_label"))
                .put("evidence",new JSONArray().put(new JSONObject().put("type","coc"))
                        .put(new JSONObject().put("type","nefeza")));
        assertEquals(Arrays.asList("shipment","invoice","coo","eur1","nefeza","coc","awb"),
                new java.util.ArrayList<>(OrderRequirements.checklist(data)));
        assertEquals(Arrays.asList("shipment","invoice","coo","eur1","awb","closed_box","shipping_label"),
                new java.util.ArrayList<>(OrderRequirements.requiredTypes(data.getJSONArray("required"))));
    }

    @Test public void textPreviewsKeepNumbersForAllThreeUploadFormats()throws Exception{
        for(int i=0;i<3;i++){
            java.io.File file=java.io.File.createTempFile("excerpt","."+DocumentExporter.EXT[i],DeviceSupport.context().getCacheDir());
            try{
                byte[] original=DocumentExporter.build(i,java.util.Collections.emptyList(),new String[]{"Invoice","00012345","A & B"});
                Files.write(file.toPath(),original);
                String preview=OfficeExcerpt.read(file,DocumentExporter.MIME[i]);
                assertTrue(preview,preview.contains("00012345"));
                assertTrue(preview,preview.contains("A & B"));
            }finally{Files.deleteIfExists(file.toPath());}
        }
    }

    private static CheckBox mark(GuidedControlActivity a,String type,String key) {
        return (CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"guided-"+type+"-upload_"+key);
    }

    private static void verifyRows(GuidedControlActivity a){
        View body=DeviceSupport.tag(a.getWindow().getDecorView(),"guided-documents");
        ScrollView scroll=(ScrollView)body.getParent();
        int bottom=0;
        for(String type:new String[]{"shipment","invoice","coo","eur1","nefeza","coc","awb"}){
            View row=DeviceSupport.tag(body,"guided-document-"+type);
            assertNotNull(type,row);
            assertTrue(row.getTop()>=bottom);
            bottom=row.getBottom();
            assertTrue(DeviceSupport.tag(row,"guided-file-"+type).isClickable());
        }
        assertNull(DeviceSupport.tag(body,"guided-document-customer_invoice"));
        assertNull(DeviceSupport.tag(body,"guided-document-shipping_label"));
        assertTrue(DeviceSupport.hasText(body,"Nafeza Invoice"));
        assertTrue(DeviceSupport.hasText(body,"Verzendlabel"));
        assertTrue(DeviceSupport.hasText(body,"Documenten controleren"));
        if(InstrumentationRegistry.getArguments().containsKey("demoName")
                || scroll.getHeight()/a.getResources().getDisplayMetrics().density>=512
                && a.getResources().getConfiguration().screenWidthDp>=360
                && a.getResources().getConfiguration().fontScale<=1){
            assertFalse("Document controls must fit on one screen",scroll.canScrollVertically(1));
        }
    }

    @Test public void sevenCargoDocumentsFitWithChecksAndUploads() throws Exception {
        Context context=DeviceSupport.context();
        String customerName=InstrumentationRegistry.getArguments().getString("demoName","Testklant").replace('_',' ');
        JSONObject profile=new JSONObject().put("id","test-cargox").put("country","EG").put("name",customerName)
                .put("shipping",new JSONArray().put("CoO").put("EUR.1").put("Shipmentlist").put("Costumer Invoice")
                        .put("Invoice NEFEZA in Excel format").put("HAWB").put("CoA"))
                .put("extraShipping",new JSONArray().put("Shipmentlist (Signature + Stamp)")
                        .put("Invoice (Signature + Stamp)").put("Original CoO (Signature + Stamp)")
                        .put("Original CoA (Signature + Stamp)").put("Copy EUR.1 (Signature + Stamp)"))
                .put("cargoXEnvelope",new JSONArray().put(new JSONObject().put("document","(H)AWB - Stamped NL Customs")));
        JSONArray required=OrderRequirements.forCustomer(profile);
        assertEquals(new JSONArray(Arrays.asList("shipment","invoice","coo","eur1","nefeza","coc","awb",
                "pack_inside","pack_top","pack_side_1","pack_side_2")).toString(),required.toString());
        required.put("customer_invoice"); // Previously stored duplicate, before the compact layout.
        OrderDossier order=OrderDossier.create(context,"test-cargox","DEMO",customerName,"00001234",required);
        String id=order.data.getString("id");
        try{
            order.data.put("guided",true).put("simulation",true);
            order.save(true,false);
            order=OrderWorkflowTest.add(order,6,"stack","2610143");
            order.data.getJSONArray("rows").put(new JSONObject().put("article","PRO2520")
                    .put("lot","2610143").put("expiry","2028-04-18").put("quantity",6));
            order.confirmCount("Test");
            Intent intent=new Intent(context,GuidedControlActivity.class).putExtra("orderId",id).putExtra("language","nl");
            try(ActivityScenario<GuidedControlActivity> scenario=ActivityScenario.launch(intent)){
                scenario.onActivity(a->{
                    a.customers=new JSONArray().put(profile);
                    a.page="documents";
                    a.refresh();
                    assertNull(mark(a,"invoice","stamp"));
                });
                DeviceSupport.shot(scenario,"cargo-documents-before");
                scenario.onActivity(DocumentMarksTest::verifyRows);
                attach(order,"customer_invoice"); // An old copy must not add another row or block validation.
                for(String type:OrderRequirements.DOCUMENT_ORDER){
                    String evidence=attach(order,type);
                    if(type.equals("invoice"))GuidedChecks.invoice(order,"00005678","test-cargox",false,"Test",evidence);
                }
                scenario.onActivity(a->{
                    a.refresh();
                    for(String type:OrderRequirements.DOCUMENT_ORDER){
                        assertNotNull(type,mark(a,type,"stamp"));
                        if(type.equals("awb")||type.equals("nefeza"))assertNull(mark(a,type,"signature"));
                        else assertNotNull(type,mark(a,type,"signature"));
                    }
                });
                DeviceSupport.shot(scenario,"cargo-documents-uploads");
                scenario.onActivity(a->{
                    verifyRows(a);
                    assertTrue(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-confirm-step").performClick());
                    View review=a.documentReview.review.getWindow().getDecorView();
                    assertFalse(DeviceSupport.tag(review,"guided-check-document_order").isEnabled());
                    assertFalse(DeviceSupport.tag(review,"review-continue").isEnabled());
                });
                DeviceSupport.shot(null,"cargo-documents-incomplete");
                scenario.onActivity(a->{
                    View review=a.documentReview.review.getWindow().getDecorView();
                    DeviceSupport.tag(review,"review-back").performClick();
                    for(String type:OrderRequirements.DOCUMENT_ORDER){
                        mark(a,type,"stamp").performClick();
                        CheckBox signature=mark(a,type,"signature");
                        if(signature!=null)signature.performClick();
                    }
                    try{assertTrue(a.documentsReady());}catch(Exception e){throw new AssertionError(e);}
                });
                DeviceSupport.shot(scenario,"cargo-documents-checked");
                scenario.onActivity(DocumentMarksTest::verifyRows);
                scenario.onActivity(a->{
                    DeviceSupport.tag(a.getWindow().getDecorView(),"guided-title-invoice").performClick();
                    assertTrue(a.documentReview.preview.isShowing());
                });
                DeviceSupport.shot(null,"cargo-documents-preview");
                scenario.onActivity(a->{
                    View popup=a.documentReview.preview.getWindow().getDecorView();
                    assertTrue(DeviceSupport.hasText(popup,"Invoice  00005678"));
                    View image=DeviceSupport.tag(popup,"preview-image");
                    assertNotNull(image);
                    assertTrue(image.getHeight()>0);
                    assertTrue("The whole page must fit before zooming",image.getHeight()<popup.getHeight());
                    assertTrue("The whole page must fit before zooming",image.getWidth()<popup.getWidth());
                    assertTrue(image.performClick());
                });
                DeviceSupport.shot(null,"cargo-documents-zoom");
                scenario.onActivity(a->{
                    View popup=a.documentReview.preview.getWindow().getDecorView();
                    View image=DeviceSupport.tag(popup,"preview-image");
                    assertTrue("Tap to enlarge the page",image.getWidth()>popup.getWidth());
                    DeviceSupport.tag(popup,"preview-close").performClick();
                    assertEquals("documents",a.page);
                    DeviceSupport.tag(a.getWindow().getDecorView(),"guided-confirm-step").performClick();
                });
                scenario.onActivity(a->{
                    View review=a.documentReview.review.getWindow().getDecorView();
                    assertTrue(DeviceSupport.hasText(review,"7 / 7  ·  Documenten"));
                    int bottom=0;
                    for(String type:OrderRequirements.DOCUMENT_ORDER){
                        View row=DeviceSupport.tag(review,"review-"+type);
                        assertTrue(row.getTop()>=bottom);
                        bottom=row.getBottom();
                    }
                    DeviceSupport.tag(review,"review-nefeza").performClick();
                    assertTrue(a.documentReview.preview.isShowing());
                });
                DeviceSupport.shot(null,"cargo-documents-excel");
                scenario.onActivity(a->{
                    View review=a.documentReview.review.getWindow().getDecorView();
                    View popup=a.documentReview.preview.getWindow().getDecorView();
                    assertTrue(DeviceSupport.hasText(popup,"Nafeza Invoice"));
                    android.widget.TextView sheet=(android.widget.TextView)DeviceSupport.tag(popup,"preview-text");
                    assertNotNull(sheet);
                    assertTrue(sheet.getText().toString().contains("00005678"));
                    a.documentReview.preview.dismiss();
                    assertFalse(DeviceSupport.tag(review,"review-continue").isEnabled());
                    DeviceSupport.tag(review,"guided-check-document_order").performClick();
                });
                DeviceSupport.shot(null,"cargo-documents-review");
                scenario.onActivity(a->{
                    View review=a.documentReview.review.getWindow().getDecorView();
                    View next=DeviceSupport.tag(review,"review-continue");
                    assertTrue(next.isEnabled());
                    assertTrue(next.performClick());
                    assertEquals("box",a.page);
                    try{assertTrue(a.finished("documents"));}catch(Exception e){throw new AssertionError(e);}
                });
                DeviceSupport.shot(scenario,"cargo-eindcontrole");
                scenario.onActivity(a->{
                    View root=a.getWindow().getDecorView();
                    assertNull(DeviceSupport.tag(root,"guided-check-product_labels"));
                    assertNull(DeviceSupport.tag(root,"guided-check-pallet_stack"));
                    assertTrue(DeviceSupport.hasText(root,"Documenten aanwezig?\n• Label pouch: Verzendlabel (2x totaal)\n• Document pouch: 3x Shipmentlist, 3x Invoice (gestempeld)\n• A4 Pouch: EUR.1 Document"));
                    DeviceSupport.tag(root,"guided-check-shipping_label").performClick();
                    DeviceSupport.tag(root,"package-pallet").performClick();
                });
                DeviceSupport.shot(scenario,"cargo-eindcontrole-pallet");
                scenario.onActivity(a->{
                    assertTrue(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-nav-result").performClick());
                    assertEquals("result",a.page);
                    assertTrue(DeviceSupport.hasText(a.getWindow().getDecorView(),a.s("gc_open_help")));
                });
                DeviceSupport.shot(scenario,"cargo-resultaat-pallet");
                scenario.onActivity(a->{
                    View body=DeviceSupport.tag(a.getWindow().getDecorView(),"guided-result");
                    ScrollView viewport=(ScrollView)body.getParent();
                    if(viewport.getHeight()/a.getResources().getDisplayMetrics().density>=510
                            && a.getResources().getConfiguration().screenWidthDp>=360
                            && a.getResources().getConfiguration().fontScale<=1){
                        assertFalse("Resultaat must fit without scrolling",viewport.canScrollVertically(1));
                        for(String tag:new String[]{"guided-save-share","guided-history"}){
                            View action=DeviceSupport.tag(body,tag);
                            assertTrue(action.isShown()&&action.getBottom()<=viewport.getHeight());
                        }
                    }
                });
                scenario.onActivity(a->DeviceSupport.tag(a.getWindow().getDecorView(),"guided-nav-box").performClick());
                scenario.onActivity(a->{
                    View root=a.getWindow().getDecorView();
                    assertNull(DeviceSupport.tag(root,"guided-check-shipping_label"));
                    assertFalse(GuidedChecks.required(a.order).contains("shipping_label"));
                    assertTrue(DeviceSupport.hasText(root,"Labels en documenten op de buitenkant van de folie"));
                    int previousTop=-1;
                    for(String key:new String[]{"pallet_wrap","pallet_outside","pallet_stack","pouches"}){
                        assertTrue(GuidedChecks.required(a.order).contains(key));
                        View check=DeviceSupport.tag(root,"guided-check-"+key);
                        assertNotNull(check);
                        assertTrue(key,check.getTop()>previousTop);
                        previousTop=check.getTop();
                    }
                    DeviceSupport.tag(root,"package-box").performClick();
                    assertFalse(((CheckBox)DeviceSupport.tag(a.getWindow().getDecorView(),"guided-check-shipping_label")).isChecked());
                    assertFalse(GuidedChecks.required(a.order).contains("pallet_stack"));
                });
                scenario.onActivity(a->{
                    View root=a.getWindow().getDecorView();
                    assertTrue(DeviceSupport.hasText(root,"0 / 4"));
                    assertTrue(DeviceSupport.tag(root,"package-more").performClick());
                    assertTrue(DeviceSupport.hasText(a.getWindow().getDecorView(),"0 / 5"));
                });
                DeviceSupport.shot(scenario,"cargo-eindcontrole-extra");
                scenario.onActivity(a->{
                    DeviceSupport.tag(a.getWindow().getDecorView(),"package-less").performClick();
                    assertTrue(DeviceSupport.hasText(a.getWindow().getDecorView(),"0 / 4"));
                });
                order=OrderDossier.load(context,id);
                assertTrue(OrderRequirements.marksReady(order.data,profile));
                assertEquals(7,OrderRequirements.documents(order.data).size());
                assertFalse("Uploads do not replace packaging photos",order.evidenceComplete());
                android.graphics.Bitmap picture=android.graphics.Bitmap.createBitmap(100,100,android.graphics.Bitmap.Config.ARGB_8888);
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                picture.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,bytes);
                picture.recycle();
                for(String slot:PackingPhotos.BASE){
                    assertFalse(order.evidenceComplete());
                    assertFalse(order.data.has("packingDate"));
                    PackingCamera.store(order,slot,new ByteArrayInputStream(bytes.toByteArray()));
                }
                assertTrue(order.evidenceComplete());
                assertEquals(java.time.LocalDate.now().toString(),order.data.getString("packingDate"));
                PackingPhotos.setCount(order,3);
                assertFalse(order.evidenceComplete());
                PackingCamera.store(order,"pack_extra_2",new ByteArrayInputStream(bytes.toByteArray()));
                assertFalse(order.evidenceComplete());
                PackingCamera.store(order,"pack_extra_3",new ByteArrayInputStream(bytes.toByteArray()));
                order=OrderDossier.load(context,id);
                assertTrue(order.evidenceComplete());
                assertTrue(GuidedChecks.current(order,"document_order"));
                assertTrue(GuidedChecks.current(order,"signature_stamp"));
                order.data.put("pallet",true);
                GuidedChecks.confirm(order,Arrays.asList("pouches","pallet_wrap","pallet_outside"),"Test");
                assertFalse(GuidedChecks.complete(order));
                GuidedChecks.confirm(order,Arrays.asList("pallet_stack"),"Test");
                assertTrue(GuidedChecks.complete(order));
                OrderDossier withoutEur=OrderDossier.load(context,id);
                withoutEur.data.put("required",new JSONArray().put("shipment").put("invoice"));
                assertEquals("Documenten aanwezig?\n• Label pouch: Verzendlabel (2x totaal)\n• Document pouch: 3x Shipmentlist, 3x Invoice (gestempeld)",
                        GuidedChecks.label(withoutEur,new WorkflowText(context,"nl"),"pouches"));
                scenario.onActivity(a->{
                    a.refresh();
                    assertTrue(DeviceSupport.hasText(a.getWindow().getDecorView(),"6 / 6"));
                });
            }
        }finally{
            try(java.util.stream.Stream<java.nio.file.Path> files=Files.walk(order.directory.toPath())){
                files.sorted(Comparator.reverseOrder()).forEach(path->path.toFile().delete());
            }
        }
    }

    @Test public void checksAppearOnlyAfterUploadAndAreBoundToThatCopy() throws Exception {
        Context context=DeviceSupport.context();
        OrderDossier order=OrderDossier.create(context,"marks-demo","TEST","Testklant","00001234",
                new JSONArray().put("shipment").put("invoice").put("eur1"));
        String id=order.data.getString("id");
        try {
            order.data.put("guided",true).put("simulation",true);
            order.save(true,false);
            order=OrderWorkflowTest.add(order,6,"stack","2610143");
            order.data.getJSONArray("rows").put(new JSONObject().put("article","PRO2520")
                    .put("lot","2610143").put("expiry","2028-04-18").put("quantity",6));
            order.confirmCount("Test");
            Intent intent=new Intent(context,GuidedControlActivity.class).putExtra("orderId",id).putExtra("language","nl");
            try(ActivityScenario<GuidedControlActivity> scenario=ActivityScenario.launch(intent)){
                scenario.onActivity(a->{
                    a.page="documents";
                    a.refresh();
                    assertNull(mark(a,"invoice","stamp"));
                    assertNull(mark(a,"eur1","signature"));
                    assertFalse(DeviceSupport.hasText(a.getWindow().getDecorView(),"+  "+a.s("wf_other")));
                });
                attach(order,"shipment");
                String invoice=attach(order,"invoice");
                GuidedChecks.invoice(order,"00005678","marks-demo",false,"Test",invoice);
                String eur=attach(order,"eur1");
                scenario.onActivity(a->{
                    a.childReturned();
                    assertNull(mark(a,"shipment","stamp"));
                    assertNull(mark(a,"invoice","signature"));
                    assertFalse(mark(a,"invoice","stamp").isChecked());
                    assertFalse(mark(a,"eur1","stamp").isChecked());
                    assertFalse(mark(a,"eur1","signature").isChecked());
                    assertNull(DeviceSupport.tag(a.getWindow().getDecorView(),"guided-check-signature_stamp"));
                    DeviceSupport.tag(a.getWindow().getDecorView(),"guided-title-shipment").performClick();
                    assertTrue(a.documentReview.preview.isShowing());
                    assertTrue(DeviceSupport.hasText(a.documentReview.preview.getWindow().getDecorView(),"Shipmentlist"));
                    a.documentReview.preview.dismiss();
                    a.page="box";
                    a.refresh();
                    a.openDocument("closed_box");
                    assertEquals("documents",a.page);
                    assertTrue(a.documentReview.review.isShowing());
                    assertFalse(DeviceSupport.tag(a.documentReview.review.getWindow().getDecorView(),"review-continue").isEnabled());
                    a.documentReview.review.dismiss();
                });
                DeviceSupport.shot(scenario,"document-marks-open");
                scenario.onActivity(a->{
                    mark(a,"invoice","stamp").performClick();
                    mark(a,"eur1","stamp").performClick();
                });
                scenario.recreate();
                order=OrderDossier.load(context,id);
                assertFalse(OrderRequirements.marksReady(order.data,null));
                try {
                    GuidedChecks.confirm(order,Arrays.asList("document_order","signature_stamp"),"Test");
                    fail("Missing signature must block confirmation");
                } catch(IllegalArgumentException expected) { assertEquals("Missing document checks",expected.getMessage()); }
                scenario.onActivity(a->{
                    assertTrue(mark(a,"invoice","stamp").isChecked());
                    assertTrue(mark(a,"eur1","stamp").isChecked());
                    assertFalse(mark(a,"eur1","signature").isChecked());
                    mark(a,"eur1","signature").performClick();
                });
                DeviceSupport.shot(scenario,"document-marks-complete");
                order=OrderDossier.load(context,id);
                assertTrue(OrderRequirements.marksReady(order.data,null));
                GuidedChecks.confirm(order,Arrays.asList("document_order","signature_stamp"),"Test");
                assertTrue(GuidedChecks.current(order,"signature_stamp"));
                order.startEvidenceRevision(eur);
                order.confirmEvidence(eur,"Test");
                assertFalse(OrderRequirements.marksReady(order.data,null));
                assertFalse(GuidedChecks.current(order,"signature_stamp"));
            }
        } finally {
            try(java.util.stream.Stream<java.nio.file.Path> files=Files.walk(order.directory.toPath())){
                files.sorted(Comparator.reverseOrder()).forEach(path->path.toFile().delete());
            }
        }
    }
}
