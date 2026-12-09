package com.bmd.scanner;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Runs the actual bundled page inside the installed Android APK, with networking blocked. */
@RunWith(AndroidJUnit4.class)
public class CustomerPortalTest {
    private android.app.Instrumentation.ActivityMonitor nativeOrders;
    private CustomerRegister register()throws Exception{
        JSONObject maps;
        try(java.io.InputStream input=DeviceSupport.context().getAssets().open("customer-portal/maps.json")){maps=new JSONObject(CustomerRegister.readText(input));}
        return new CustomerRegister(DeviceSupport.context(),maps.getJSONObject("countries"));
    }
    private String fixture(int count)throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=0;i<count;i++)rows.put(new JSONObject().put("id","fixture-"+i).put("name","Synthetic Customer "+i).put("displayName","Demo Client "+i)
            .put("customerId",i<2?"TEST-SHARED":"TEST-"+i).put("email","customer.register@example.invalid").put("country",i%2==0?"NL":"CH").put("shippingGroup",i%2==0?"eu":"non-eu"));
        return new JSONObject().put("schema",1).put("customers",rows).toString();
    }
    @Before public void seedPrivateSyntheticRegister()throws Exception{register().importText(fixture(84));nativeOrders=InstrumentationRegistry.getInstrumentation().addMonitor(OrderWorkflowActivity.class.getName(),null,true);}
    @After public void reset(){if(nativeOrders!=null)InstrumentationRegistry.getInstrumentation().removeMonitor(nativeOrders);new File(DeviceSupport.context().getNoBackupFilesDir(),CustomerRegister.FILE_NAME).delete();new File(DeviceSupport.context().getNoBackupFilesDir(),"order-history.zip").delete();DeviceSupport.clear();}

    private void seedOrderHistory()throws Exception{
        JSONArray customers=register().read();
        JSONArray orders=new JSONArray();
        for(int i=0;i<customers.length();i++){
            String customerId=customers.getJSONObject(i).getString("id");
            orders.put(historyOrder(customerId,"2026-01-03","8] 03.01.2026"));
            orders.put(historyOrder(customerId,"2026-01-02","4] 02.01.2026"));
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(bytes)){
            zip.putNextEntry(new ZipEntry("order-history.json"));
            zip.write(new JSONObject().put("schema",1).put("orders",orders).toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        ArchivedOrderHistory.install(DeviceSupport.context(),new ByteArrayInputStream(bytes.toByteArray()),customers);
    }

    private JSONObject historyOrder(String customerId,String date,String reference)throws Exception{
        return new JSONObject().put("id",UUID.randomUUID().toString()).put("customerId",customerId)
                .put("profileId","").put("date",date).put("reference",reference)
                .put("invoices",new JSONArray()).put("files",new JSONArray());
    }

    private void assertOrderHistorySummary(ActivityScenario<CustomerPortalActivity> scenario)throws Exception{
        assertEquals("The selected tab shows a numbered list in chronological order and a gold total","true",
                js(scenario,"(()=>{const panel=document.querySelector('.cp-detail-panel:not([hidden])'),"
                        +"total=panel.querySelector('.cp-history-count'),list=panel.querySelector('ol.cp-history-list');"
                        +"return total.getClientRects().length>0&&total.textContent.trim()==='2 orders'&&"
                        +"getComputedStyle(total).color==='rgb(255, 209, 102)'&&"
                        +"total.getBoundingClientRect().bottom<=list.getBoundingClientRect().top&&"
                        +"list.start===1&&getComputedStyle(list).listStyleType==='decimal'&&"
                        +"Array.from(list.children,row=>row.textContent).join('|')==='02.01.2026|03.01.2026';})()"));
    }
    @Test public void portalUsesGpuAndReusesCustomerTilesWhenOpeningDetails()throws Exception{
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);
            scenario.onActivity(a->{
                assertTrue("Portal window must support GPU rendering",a.portal.isHardwareAccelerated());
                assertEquals("Portal must not force CPU rasterization",View.LAYER_TYPE_NONE,a.portal.getLayerType());
            });
            assertEquals("true",js(scenario,"window.originalCustomerTile=document.querySelector('.cp-customer');window.originalCustomerTile.click();true"));
            assertEquals("true",js(scenario,"document.querySelector('.cp-customer')===window.originalCustomerTile"));
            assertEquals("true",js(scenario,"window.BmdCustomerPortal.back();document.querySelector('.cp-customer')===window.originalCustomerTile"));
            assertEquals("false",js(scenario,"document.querySelector('.cp-grid').hidden"));
            shot(scenario,"portal-gpu-customer-tiles");
        }
    }
    private ActivityScenario<CustomerPortalActivity> launch(String theme,String language){
        DeviceSupport.context().getSharedPreferences("MainActivity",0).edit().clear().putString("language",language).putString("colourTheme",theme).commit();
        return ActivityScenario.launch(new Intent(DeviceSupport.context(),CustomerPortalActivity.class).putExtra("language",language));
    }
    @Test public void menuTitlesFitTheirMeasuredBoundsInEveryLanguage()throws Exception{
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);
            scenario.onActivity(activity->{
                ThemeSkin original=ThemeSkin.active;
                try{for(String theme:ThemeSkin.IDS){ThemeSkin.active=ThemeSkin.forId(theme);for(String language:MainActivity.LANGS){
                    Configuration config=new Configuration(activity.getResources().getConfiguration());config.setLocale(Locale.forLanguageTag(language));
                    android.content.Context words=activity.createConfigurationContext(config);
                    for(int resource:new int[]{R.string.ui_settings,R.string.ui_scan,R.string.ui_portal,R.string.ui_work_instructions})for(int widthDp:new int[]{320,360,448}){
                        MenuHeader header=new MenuHeader(words,"portal",words.getString(resource),words.getString(R.string.ui_back),()->{});
                        int width=Math.round(widthDp*activity.getResources().getDisplayMetrics().density);
                        header.setPadding(32,16,32,0);header.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));header.layout(0,0,width,header.getMeasuredHeight());
                        View back=header.findViewWithTag("menu-back"),icon=header.findViewWithTag("menu-header-icon-portal");
                        int expectedGap=Math.round(24*activity.getResources().getDisplayMetrics().density);
                        assertEquals("Every submenu keeps the Settings gap",expectedGap,icon.getLeft()-back.getRight());
                        assertTrue("Title follows the icon",header.title.getLeft()>=icon.getRight());
                        assertTrue("Title stays inside header",header.title.getRight()<=header.getWidth()-header.getPaddingRight());
                        assertEquals("Menu title is centred in the space after the longer back button",(back.getRight()+expectedGap+header.getWidth()-header.getPaddingRight())/2f,(header.title.getLeft()+header.title.getRight())/2f,1f);
                        assertEquals("Menu back button uses the translated caption width",((BackButton)back).preferredWidth(),back.getWidth());
                        assertBackCaptionMatchesDutch(words,(BackButton)back);
                        assertEquals("Portal header has no small tile icon",View.GONE,icon.getVisibility());
                        android.text.Layout layout=header.title.getLayout();assertNotNull(layout);
                        assertFalse("Helder menu headers stay upright in "+language,header.title.getTypeface().isItalic());
                        assertEquals("Every title character is laid out in "+language,header.title.length(),layout.getLineEnd(layout.getLineCount()-1));
                        assertTrue("Title height must include all text lines in "+language,layout.getHeight()<=header.title.getHeight());
                        for(int line=0;line<layout.getLineCount();line++)assertTrue("Title width must include all text in "+language+" caption="+header.title.getText()+" viewport="+widthDp+" line="+layout.getLineWidth(line)+" available="+(header.title.getWidth()-header.title.getPaddingLeft()-header.title.getPaddingRight()),layout.getLineWidth(line)<=header.title.getWidth()-header.title.getPaddingLeft()-header.title.getPaddingRight()+1);
                    }
                }}}finally{ThemeSkin.active=original;}
            });
        }
    }
    private String js(ActivityScenario<CustomerPortalActivity> scenario,String code)throws Exception{
        AtomicReference<String> result=new AtomicReference<>();CountDownLatch latch=new CountDownLatch(1);
        scenario.onActivity(a->a.portal.evaluateJavascript(code,v->{result.set(v);latch.countDown();}));
        assertTrue("Android WebView responds",latch.await(8,TimeUnit.SECONDS));return result.get();
    }
    private void ready(ActivityScenario<CustomerPortalActivity> scenario)throws Exception{
        long end=SystemClock.elapsedRealtime()+30000;
        while(SystemClock.elapsedRealtime()<end){if("true".equals(js(scenario,"Boolean(window.BmdCustomerPortal&&window.BmdCustomerPortal.ready)")))return;SystemClock.sleep(100);}
        fail("The offline customer portal did not finish loading");
    }
    private String brand(String language){Configuration c=new Configuration(DeviceSupport.context().getResources().getConfiguration());c.setLocale(Locale.forLanguageTag(language));return DeviceSupport.context().createConfigurationContext(c).getString(R.string.ui_short_name);}
    private void shot(ActivityScenario<CustomerPortalActivity> scenario,String name)throws Exception{
        CountDownLatch rendered=new CountDownLatch(1);
        scenario.onActivity(a->a.portal.postVisualStateCallback(SystemClock.uptimeMillis(),new android.webkit.WebView.VisualStateCallback(){@Override public void onComplete(long id){rendered.countDown();}}));
        assertTrue("Web content must be ready before taking a screenshot",rendered.await(15,TimeUnit.SECONDS));
        DeviceSupport.shot(scenario,name);
    }
    @Test public void all84OfflineCustomersRemainSeparateAndCorrect()throws Exception{
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);scenario.onActivity(a->{assertTrue(a.portal.getSettings().getBlockNetworkLoads());assertFalse(a.portal.getSettings().getAllowFileAccess());assertFalse(a.portal.getSettings().getAllowContentAccess());});
            Set<String> ids=new HashSet<>();int pages=0,shared=0;
            while(true){
                JSONArray rows=new JSONArray(js(scenario,"Array.from(document.querySelectorAll('.cp-customer'),b=>({id:b.dataset.customer,full:b.getAttribute('aria-label')}))"));
                for(int i=0;i<rows.length();i++){
                    JSONObject row=rows.getJSONObject(i);assertTrue("Stable separate customer identity",ids.add(row.getString("id")));
                    assertTrue(row.getString("full").startsWith("Synthetic Customer "));
                    if(row.getString("id").equals("fixture-0")||row.getString("id").equals("fixture-1")){
                        js(scenario,"document.querySelector('[data-customer=\""+row.getString("id")+"\"]').click();true");
                        assertEquals("true",js(scenario,"document.querySelector('.cp-customer-details').textContent.includes('TEST-SHARED')"));shared++;
                        js(scenario,"window.BmdCustomerPortal.back()");
                    }
                }
                pages++;break;
            }
            assertEquals(84,ids.size());assertEquals(1,pages);assertEquals(2,shared);
            assertEquals("Paging buttons are removed","0",js(scenario,"document.querySelectorAll('.cp-paging,.cp-previous,.cp-next').length"));
            assertEquals("The first row and all tile gaps have equal spacing","true",js(scenario,"(()=>{const s=document.querySelector('.cp-search').getBoundingClientRect(),g=document.querySelector('.cp-grid'),a=g.children[0].getBoundingClientRect(),b=g.children[1].getBoundingClientRect(),c=g.children[2].getBoundingClientRect(),gap=parseFloat(getComputedStyle(g).rowGap);window.bmdSearchTop=s.top;return Math.abs(a.top-s.bottom-gap)<.5&&Math.abs(b.left-a.right-gap)<.5&&Math.abs(c.top-a.bottom-gap)<.5;})()"));
            js(scenario,"window.continuousFirstTile=document.querySelector('.cp-customer');document.querySelector('.cp-customer:last-child').scrollIntoView({block:'end',behavior:'instant'});true");SystemClock.sleep(300);
            assertEquals("true",js(scenario,"document.querySelectorAll('.cp-customer').length===84&&document.querySelector('.cp-customer')===window.continuousFirstTile"));
            assertEquals("The final customer remains reachable by continuous scrolling","true",js(scenario,"(()=>{const r=document.querySelector('.cp-customer:last-child').getBoundingClientRect();return r.top>=0&&r.bottom<=innerHeight+1;})()"));
            assertEquals("Search stays in place above the scrolling tiles","true",js(scenario,"(()=>{const s=document.querySelector('.cp-search'),r=s.getBoundingClientRect();return Math.abs(r.top-window.bmdSearchTop)<.5&&document.elementFromPoint(r.left+r.width/2,r.top+r.height/2).closest('.cp-search')===s;})()"));
            long imagesEnd=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<imagesEnd&&!"true".equals(js(scenario,"Array.from(document.images).every(i=>i.complete&&i.naturalWidth>0)")))SystemClock.sleep(100);
            assertEquals("true",js(scenario,"Array.from(document.images).every(i=>i.complete&&i.naturalWidth>0)"));
            shot(scenario,"portal-continuous-list");
        }
        JSONObject kg=new JSONObject(fixture(1));kg.getJSONArray("customers").getJSONObject(0).put("country","KG").put("shippingGroup","world");register().importText(kg.toString());
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);
            assertEquals("true",js(scenario,"document.querySelector('.cp-country-label').textContent==='Kirgizië'&&document.querySelector('.cp-national-map path').getAttribute('d').length>0"));
            long end=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<end&&!"true".equals(js(scenario,"Array.from(document.images).every(i=>i.complete&&i.naturalWidth>0)")))SystemClock.sleep(100);
            assertEquals("true",js(scenario,"document.querySelector('.cp-flag').src.endsWith('art-flags-kg.webp')&&Array.from(document.images).every(i=>i.complete&&i.naturalWidth>0)"));
            js(scenario,"document.querySelector('.cp-customer').click();true");
            assertEquals("true",js(scenario,"document.querySelector('.cp-detail-country').textContent.includes('Kirgizië')&&document.querySelector('.cp-customer-details').textContent.includes('TEST-SHARED')"));
            shot(scenario,"portal-kyrgyzstan");
        }
    }
    private static void assertBackCaptionMatchesDutch(android.content.Context words,BackButton back){
        Configuration nl=new Configuration(words.getResources().getConfiguration());nl.setLocale(Locale.forLanguageTag("nl"));
        BackButton reference=new BackButton(words,words.createConfigurationContext(nl).getString(R.string.ui_back));
        int height=Math.round(48*words.getResources().getDisplayMetrics().density);
        reference.measure(View.MeasureSpec.makeMeasureSpec(reference.preferredWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));reference.layout(0,0,reference.getMeasuredWidth(),height);
        android.widget.TextView caption=(android.widget.TextView)back.findViewWithTag("back-caption"),dutch=(android.widget.TextView)reference.findViewWithTag("back-caption");
        assertEquals("Every translated caption remains visible",View.VISIBLE,caption.getVisibility());
        assertEquals("Translations keep the Dutch font size",dutch.getTextSize(),caption.getTextSize(),.01f);
        assertNotNull(caption.getLayout());assertEquals("Back caption stays on one line",1,caption.getLayout().getLineCount());
        assertEquals("Every back-caption character fits",caption.length(),caption.getLayout().getLineEnd(0));assertEquals(0,caption.getLayout().getEllipsisCount(0));
        float ink=android.text.Layout.getDesiredWidth(caption.getText(),caption.getPaint()),nlInk=android.text.Layout.getDesiredWidth(dutch.getText(),dutch.getPaint());
        assertTrue("Back text is never squeezed or clipped",ink<=caption.getWidth());
        assertEquals("Every language keeps the same free space as Dutch",dutch.getWidth()-nlInk,caption.getWidth()-ink,2f);
    }
    // Keep all 120 combinations; one WebView round trip per combination avoids
    // spending the test budget on repeated instrumentation handshakes.
    @Test(timeout=600000) public void allSixThemesAndTenLanguagesFitTheRealPhoneViewport()throws Exception{
        for(String theme:ThemeSkin.IDS){
            try(ActivityScenario<CustomerPortalActivity> scenario=launch(theme,"nl")){
                ready(scenario);
                assertEquals("No paging controls in any theme","0",js(scenario,"document.querySelectorAll('.cp-paging,.cp-previous,.cp-next').length"));
                for(String language:MainActivity.LANGS){
                    String result=js(scenario,"(()=>{if(!window.BmdCustomerPortal.applyAppearance('"+theme+"','"+language+"',"+JSONObject.quote(brand(language))+"))return 'appearance update failed';const screen=document.querySelector('.cp-screen');if(screen.dataset.theme!=='"+theme+"')return 'theme mismatch';if(screen.lang!=='"+language+"')return 'language mismatch';if(!Array.from(document.querySelectorAll('.cp-name,.cp-shipping-group,.cp-country,.cp-title,.cp-nav,.cp-appbar'),e=>!e.getClientRects().length||e.scrollWidth<=e.clientWidth+2).every(Boolean))return 'text overflow';if(!Array.from(document.querySelectorAll('.cp-customer'),c=>c.querySelector('.cp-country').getBoundingClientRect().bottom<=c.querySelector('.cp-name').getBoundingClientRect().top+1&&c.querySelector('.cp-name').getBoundingClientRect().bottom<=c.querySelector('.cp-shipping-group').getBoundingClientRect().top+1).every(Boolean))return 'caption overlap';if(!Array.from(document.querySelectorAll('.cp-customer'),c=>{const b=c.getBoundingClientRect();return Array.from(c.querySelectorAll('.cp-name,.cp-country,.cp-shipping-group'),e=>{const r=e.getBoundingClientRect();return r.left>=b.left-1&&r.right<=b.right+1&&r.top>=b.top-1&&r.bottom<=b.bottom+1;}).every(Boolean);}).every(Boolean))return 'caption outside tile';return true;})()");
                    assertEquals("Viewport in "+theme+" / "+language,"true",result);
                }
                js(scenario,"window.BmdCustomerPortal.applyAppearance('"+theme+"','nl','ScanTovenaar')");
                shot(scenario,"portal-theme-"+theme);
            }
        }
    }
    // All 8 themes x 15 languages x 6 shipping cases run here; each WebView reply
    // still has its own 8-second limit. Allow the complete matrix to finish.
    @Test(timeout=900000) public void shippingTermsAndProviderStayInSeparateColumnsAcrossThemesAndLanguages()throws Exception{
        JSONObject data=new JSONObject(fixture(8));JSONArray rows=data.getJSONArray("customers");
        rows.getJSONObject(0).put("shipping",new JSONArray().put("EX-WORKS").put("Customer arranges Pick-UP - Forwarder"));
        rows.getJSONObject(1).put("shipping",new JSONArray().put("EX-WORKS").put("Customer arranges Pick-UP - DHL"));
        rows.getJSONObject(2).put("shipping",new JSONArray().put("Delivered Duty Paid").put("Use Blue Medical account"));
        rows.getJSONObject(3).put("shipping",new JSONArray().put("EX-WORKS").put("FedEx").put("999000111"));
        rows.getJSONObject(4).put("shipping",new JSONArray().put("EX-WORKS").put("Customer arranges Pick-UP - Forwarder/UPS"));
        rows.getJSONObject(5).put("shipping",new JSONArray().put("EX-WORKS").put("Customer arranges Pick-UP - Forwarder/DHL"));
        rows.getJSONObject(6).put("deliveryTerm","CPT").put("shipping",new JSONArray().put("EX-WORKS").put("FedEx"));
        rows.getJSONObject(7).put("deliveryTerm","DAP").put("shipping",new JSONArray().put("DAP").put("DHL"));
        register().importText(data.toString());
        for(String theme:ThemeSkin.IDS){
            try(ActivityScenario<CustomerPortalActivity> scenario=launch(theme,"nl")){
                ready(scenario);
                for(String language:MainActivity.LANGS){
                    js(scenario,"window.BmdCustomerPortal.applyAppearance('"+theme+"','"+language+"',"+JSONObject.quote(brand(language))+")");
                    String result=js(scenario,"(()=>{for(let mode=0;mode<8;mode++){document.querySelector('[data-customer=\"fixture-'+mode+'\"]').click();const card=document.querySelector('.cp-shipping-summary'),term=card.querySelector('.cp-shipping-terms'),main=card.querySelector('.cp-shipping-route-main'),detail=card.querySelector('.cp-shipping-route-detail'),routes=card.querySelector('.cp-shipping-routes');if(!term||!main)return 'missing shipping fields '+mode;const t=term.getBoundingClientRect(),r=routes.getBoundingClientRect(),c=card.getBoundingClientRect();if(t.right>r.left+1||r.right>c.right+1||card.scrollWidth>card.clientWidth+1)return 'shipping columns overflow '+mode;if(main.scrollWidth>main.clientWidth+1||detail&&detail.scrollWidth>detail.clientWidth+1)return 'shipping text overflow '+mode;if(detail){const m=main.getBoundingClientRect(),d=detail.getBoundingClientRect();if(d.top<m.bottom-1||Math.abs(d.right-m.right)>1)return 'provider is not below and right aligned '+mode;}if(mode===0&&(!detail||!detail.textContent.trim()))return 'forwarder missing';if(mode===1&&(!detail||detail.textContent!=='DHL'||card.textContent.includes('UPS')))return 'pickup carrier changed';if(mode===2&&(term.textContent!=='Delivered Duty Paid'||card.textContent.includes('EX-WORKS')||card.textContent.includes('UPS')||detail))return 'DDP account has invented carrier';if(mode===3&&(!detail||!detail.textContent.includes('999000111')))return 'account number missing';if(mode>=4&&mode<=5&&(!detail||!detail.textContent.endsWith(mode===4?'/UPS':'/DHL')||!['nl','en'].includes(document.querySelector('.cp-screen').lang)&&detail.textContent.includes('Forwarder')))return 'compound pickup provider is not localized '+mode;if(mode>=6&&term.textContent!==(mode===6?'CPT':'DAP'))return 'explicit term lost '+mode;window.BmdCustomerPortal.back();}return true;})()");
                    assertEquals("Shipping row in "+theme+" / "+language,"true",result);
                }
                js(scenario,"window.BmdCustomerPortal.applyAppearance('"+theme+"','nl','ScanTovenaar');document.querySelector('[data-customer=\"fixture-0\"]').click();true");
                shot(scenario,"portal-shipping-layout-"+theme);
            }
        }
    }
    @Test public void shippingDocumentsKeepTheirOrderPouchesAndSignatureRequirements()throws Exception{
        JSONObject data=new JSONObject(fixture(1));JSONObject row=data.getJSONArray("customers").getJSONObject(0);row.put("country","CH");
        row.put("shipping",new JSONArray().put("CoO (Certificate of Origin)").put("EUR.1").put("Shipmentlist").put("Costumer Invoice").put("Invoice NEFEZA in Excel format").put("HAWB (House Air Way Bill)").put("CoA (Certificate of Analysis)"));
        row.put("extraShipping",new JSONArray().put("EX-WORKS").put("* Customer arranges Pick-UP").put("Documents directly to costumer in DHL envelope:").put("Shipmentlist (Signature + Stamp)").put("Invoice (Signature + Stamp)").put("Original CoO (Signature + Stamp)").put("Original CoA (Signature + Stamp)").put("Copy EUR.1 (Signature + Stamp)"));
        row.put("documents",new JSONArray().put("Documents on top of Box").put("3x Shipmentlist (Signature+Stamp)").put("3x Invoice (Signature+Stamp)").put("Original EUR.1 (Signature + Stamp)").put("No Documents in box!"));
        register().importText(data.toString());
        seedOrderHistory();
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);js(scenario,"document.querySelector('.cp-customer').click();document.querySelector('[data-shipping-tab=\"2\"]').click();true");
            assertEquals(JSONObject.quote("Documenten in doos"),js(scenario,"document.querySelector('[data-shipping-tab=\"2\"]').textContent.replace(/\\u00ad/g,'').trim()"));
            assertEquals("true",js(scenario,"/Geen documenten in de doos/i.test(document.querySelector('.cp-shipping-panel:not([hidden])').textContent)"));
            js(scenario,"document.querySelector('[data-shipping-tab=\"3\"]').click();true");
            assertEquals("true",js(scenario,"Array.from(document.querySelectorAll('.cp-pouch-item>span'),e=>e.textContent).join('|')==='3 × Invoice|3 × Shipmentlist|Originele EUR.1'"));
            assertEquals("true",js(scenario,"document.querySelectorAll('.cp-pouch-item small').length===3&&Array.from(document.querySelectorAll('.cp-pouch-item small'),e=>e.textContent==='Handtekening + stempel').every(Boolean)"));
            shot(scenario,"portal-document-pouches");
            js(scenario,"document.querySelector('[data-shipping-tab=\"4\"]').click();true");
            assertEquals("true",js(scenario,"document.querySelectorAll('.cp-requirement-item small').length===5&&Array.from(document.querySelectorAll('.cp-requirement-item small'),e=>parseFloat(getComputedStyle(e).fontSize)<parseFloat(getComputedStyle(e.parentElement.querySelector('span')).fontSize)).every(Boolean)"));
            shot(scenario,"portal-extra-info");
            js(scenario,"document.querySelector('[data-detail-tab=\"1\"]').click();true");
            assertOrderHistorySummary(scenario);
        }
    }
    @Test public void detailNamesBackAndRecreationPreserveTheSelectedCustomer()throws Exception{
        seedOrderHistory();
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("translumina","en")){
            ready(scenario);js(scenario,"document.querySelector('[data-list-index=\"8\"]').scrollIntoView({block:'start',behavior:'instant'});true");SystemClock.sleep(800);
            js(scenario,"document.querySelector('[data-list-index=\"8\"]').click();true");
            String savedScroll=js(scenario,"window.BmdCustomerPortal.snapshot().listScroll");assertTrue(Double.parseDouble(savedScroll)>0);
            String title=js(scenario,"document.querySelector('#cp-detail-title').textContent");
            assertEquals("true",js(scenario,"document.querySelector('.cp-grid').hidden"));
            assertEquals("true",js(scenario,"window.BmdCustomerPortal.snapshot().selected!==null"));
            assertEquals("true",js(scenario,"(()=>{const email=document.querySelector('.cp-email-text');return email.textContent==='customer.register@example.invalid'&&getComputedStyle(email).whiteSpace==='nowrap'&&email.scrollWidth<=email.clientWidth+2;})()"));
            assertEquals("2",js(scenario,"document.querySelectorAll('.cp-detail-tab').length"));
            assertEquals("Five shipping sections","5",js(scenario,"document.querySelectorAll('[data-shipping-tab]').length"));
            assertEquals("Each order has a direct link","2",js(scenario,"document.querySelectorAll('.cp-history-list button[data-archive-order]').length"));
            assertEquals("The order list has no duplicate history button","0",js(scenario,"document.querySelectorAll('[data-order-history]').length"));
            js(scenario,"document.querySelector('[data-shipping-tab=\"4\"]').click();true");
            assertEquals("4",js(scenario,"window.BmdCustomerPortal.snapshot().shippingTab"));
            SystemClock.sleep(200);scenario.recreate();ready(scenario);
            assertEquals(title,js(scenario,"document.querySelector('#cp-detail-title').textContent"));
            assertEquals("true",js(scenario,"document.querySelector('.cp-grid').hidden"));
            assertEquals("4",js(scenario,"window.BmdCustomerPortal.snapshot().shippingTab"));
            assertEquals("1",js(scenario,"document.querySelectorAll('.cp-detail-panel:not([hidden])').length"));
            js(scenario,"document.querySelector('[data-detail-tab=\"1\"]').click();true");
            assertEquals("true",js(scenario,"document.querySelector('.cp-customer-details').getClientRects().length===0"));
            SystemClock.sleep(200);scenario.recreate();ready(scenario);
            assertEquals("1",js(scenario,"window.BmdCustomerPortal.snapshot().detailTab"));
            assertOrderHistorySummary(scenario);
            scenario.onActivity(a->{View back=DeviceSupport.tag(a.getWindow().getDecorView(),"customer-portal-back");assertNotNull(back);back.performClick();});
            long end=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<end&&"true".equals(js(scenario,"document.querySelector('.cp-grid').hidden")))SystemClock.sleep(100);
            assertEquals("false",js(scenario,"document.querySelector('.cp-grid').hidden"));
            String restored="(()=>{const app=document.querySelector('.cp-screen'),scroller=/auto|scroll/.test(getComputedStyle(app).overflowY)?app:document.scrollingElement;return Math.abs(scroller.scrollTop-"+savedScroll+")<=2;})()";
            long restoreEnd=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<restoreEnd&&!"true".equals(js(scenario,restored)))SystemClock.sleep(100);
            assertEquals("Returning from a customer restores the actual list scroll position","true",js(scenario,restored));
            shot(scenario,"portal-return-to-list");
        }
    }
    @Test public void emptyRegisterImportCancellationAndTranslations()throws Exception{
        new File(DeviceSupport.context().getNoBackupFilesDir(),CustomerRegister.FILE_NAME).delete();
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);
            assertEquals("0",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            assertEquals("true",js(scenario,"document.querySelector('.cp-paging')===null"));
            for(String language:MainActivity.LANGS){
                js(scenario,"window.BmdCustomerPortal.applyAppearance('bmd','"+language+"',"+JSONObject.quote(brand(language))+")");
                assertEquals("true",js(scenario,"document.querySelector('.cp-import-button').textContent.length>5"));
                assertEquals("true",js(scenario,"document.querySelector('.cp-import-button').scrollWidth<=document.querySelector('.cp-import-button').clientWidth+2"));
                assertEquals("true",js(scenario,"document.querySelector('.cp-screen').dataset.empty==='true'&&Math.abs((document.querySelector('.cp-import').getBoundingClientRect().top+document.querySelector('.cp-import').getBoundingClientRect().bottom)/2-innerHeight/2)<innerHeight*.15"));
            }
            js(scenario,"document.querySelector('.cp-import-button').click();true");
            UiDevice device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());device.waitForIdle();SystemClock.sleep(500);device.pressBack();ready(scenario);
            assertEquals("0",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            shot(scenario,"portal-private-import");
        }
    }
    @Test public void validDocumentImportPersistsAndInvalidImportKeepsPriorData()throws Exception{
        File input=new File(DeviceSupport.context().getCacheDir(),"synthetic-register.json");
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);Files.write(input.toPath(),fixture(1).getBytes(StandardCharsets.UTF_8));
            scenario.onActivity(a->a.importCustomers(Uri.fromFile(input)));
            long end=SystemClock.elapsedRealtime()+15000;
            while(SystemClock.elapsedRealtime()<end&&!"1".equals(js(scenario,"document.querySelectorAll('.cp-customer').length")))SystemClock.sleep(100);
            assertEquals("1",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            Files.write(input.toPath(),"{\"schema\":99}".getBytes(StandardCharsets.UTF_8));
            scenario.onActivity(a->a.importCustomers(Uri.fromFile(input)));
            end=SystemClock.elapsedRealtime()+10000;
            while(SystemClock.elapsedRealtime()<end&&!"false".equals(js(scenario,"document.querySelector('.cp-import-error').hidden")))SystemClock.sleep(100);
            assertEquals("false",js(scenario,"document.querySelector('.cp-import-error').hidden"));
            assertEquals(1,register().read().length());scenario.recreate();ready(scenario);
            assertEquals("1",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            for(String invalid:new String[]{fixture(1).replace("fixture-0","bad'id"),fixture(1).replace("NL","ZZ"),fixture(1).replace("eu","unknown"),fixture(1).replace("\"Demo Client 0\"","{}")}){
                try{register().importText(invalid);fail("Invalid document accepted");}catch(IllegalArgumentException expected){}
                assertEquals(1,register().read().length());
            }
            try{CustomerRegister.readText(new java.io.ByteArrayInputStream(new byte[CustomerRegister.MAX_BYTES+1]));fail("Oversized input accepted");}catch(IllegalArgumentException expected){}
        }finally{input.delete();}
    }
    private void search(ActivityScenario<CustomerPortalActivity> scenario,String value)throws Exception{
        js(scenario,"(()=>{const input=document.querySelector('.cp-search-input');input.value="+JSONObject.quote(value)+";input.dispatchEvent(new Event('input',{bubbles:true}));return true;})()");
    }
    @Test public void searchFindsNamesCountriesAndLinkedNumbersAndSurvivesRecreation()throws Exception{
        try(ActivityScenario<CustomerPortalActivity> scenario=launch("bmd","nl")){
            ready(scenario);
            assertEquals("0",js(scenario,"document.querySelectorAll('.cp-wordmark').length"));
            assertEquals(JSONObject.quote("Klantenportaal"),js(scenario,"document.querySelector('.cp-title').textContent.trim()"));
            search(scenario,"Demo Client 83");
            assertEquals("1",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            js(scenario,"document.querySelector('.cp-customer').click();true");
            assertEquals(JSONObject.quote("Synthetic Customer 83"),js(scenario,"document.querySelector('#cp-detail-title').textContent"));
            js(scenario,"window.BmdCustomerPortal.back()");
            assertEquals(JSONObject.quote("Demo Client 83"),js(scenario,"document.querySelector('.cp-search-input').value"));
            search(scenario,"TEST-SHARED");
            assertEquals("2",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            SystemClock.sleep(150);scenario.recreate();ready(scenario);
            assertEquals("2",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            assertEquals(JSONObject.quote("TEST-SHARED"),js(scenario,"document.querySelector('.cp-search-input').value"));
            search(scenario,"Zwitserland");
            assertEquals("true",js(scenario,"document.querySelector('.cp-total').textContent.startsWith('42 ')"));
            search(scenario,"__no_customer_matches__");
            assertEquals("0",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            assertEquals("false",js(scenario,"document.querySelector('.cp-no-results').hidden"));
            assertEquals("true",js(scenario,"document.querySelector('.cp-paging')===null"));
            search(scenario,"");
            assertEquals("Clearing search restores the complete continuous customer list","84",js(scenario,"document.querySelectorAll('.cp-customer').length"));
            assertEquals("true",js(scenario,"document.querySelector('.cp-next')===null"));
        }
    }
    @Test public void homeTileOpensThePortalInsteadOfWorkInProgress()throws Exception{
        DeviceSupport.clear();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(a->{View tile=DeviceSupport.tag(a.getWindow().getDecorView(),"photo");assertNotNull(tile);tile.performClick();});
            UiDevice device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
            assertTrue("Home customer tile opens the real portal",device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.desc("Terug")),15000));
            device.pressBack();
        }
    }
}
