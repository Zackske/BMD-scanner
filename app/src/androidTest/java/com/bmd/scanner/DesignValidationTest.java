package com.bmd.scanner;
import android.view.*;
import android.widget.Spinner;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DesignValidationTest {
    @Before public void before()throws Exception{DeviceSupport.clear();DeviceSupport.permission();}
    @Test public void nativeHomeLabelsAndInstalledNameWorkInEveryLanguage()throws Exception{
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            for(String lang:MainActivity.LANGS){
                DeviceSupport.context().getSharedPreferences("MainActivity",0).edit().putString("language",lang).commit();scenario.recreate();
                scenario.onActivity(a->{a.showHome();assertEquals("BMD Scan",a.getApplicationInfo().loadLabel(a.getPackageManager()).toString());for(String key:new String[]{"camera_mode","save_scan"}){assertNotEquals(key,a.s(key));assertFalse(a.s(key).isEmpty());}View home=DeviceSupport.tag(a.getWindow().getDecorView(),"reference-home");assertNotNull(home);for(String tag:new String[]{"qr","photo","list","settings","home-chatgpt"})assertTrue(DeviceSupport.tag(home,tag).isClickable());assertEquals(a.s("open_chatgpt"),DeviceSupport.tag(home,"home-chatgpt").getContentDescription());});
                if(lang.equals("nl"))scenario.onActivity(a->{android.content.Intent tab=ChatGPTWindow.create(a).intent;assertEquals(Math.round(a.getResources().getDisplayMetrics().heightPixels*.84f),tab.getIntExtra("androidx.browser.customtabs.extra.INITIAL_ACTIVITY_HEIGHT_PX",0));assertEquals(16,tab.getIntExtra("androidx.browser.customtabs.extra.TOOLBAR_CORNER_RADIUS_DP",0));assertTrue(DeviceSupport.tag(a.getWindow().getDecorView(),"home-chatgpt") instanceof ChatGPTButton);assertNull(tab.getClipData());assertNull(tab.getParcelableExtra(android.content.Intent.EXTRA_STREAM));});
                if(lang.equals("nl")||lang.equals("it"))DeviceSupport.shot(scenario,"build3-home-"+lang);
            }
        }
    }
    @Test public void scannerModesSettingsAndRaisedSaveControlAreReal()throws Exception{
        DeviceSupport.context().getSharedPreferences("MainActivity",0).edit().putString("language","en").putString("codeMode","qr").commit();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(MainActivity::showScanner);DeviceSupport.await(scenario,a->Boolean.TRUE.equals(DeviceSupport.get(a,"cameraReady")),35);
            scenario.onActivity(a->{View root=a.getWindow().getDecorView();assertNull(DeviceSupport.tag(root,"gallery-scan"));assertNull(DeviceSupport.tag(root,"list-button"));assertNull(DeviceSupport.tag(root,"reset-button"));assertNull(DeviceSupport.tag(root,"code-filter"));assertEquals("Save scan",DeviceSupport.tag(root,"photo-shutter").getContentDescription().toString());
                View mode=DeviceSupport.tag(root,"camera-mode");assertNotNull(mode);assertEquals("qr",DeviceSupport.get(a,"codeMode"));mode.performClick();assertEquals("bar",DeviceSupport.get(a,"codeMode"));mode.performClick();assertEquals("both",DeviceSupport.get(a,"codeMode"));mode.performClick();assertEquals("qr",DeviceSupport.get(a,"codeMode"));
                View viewport=DeviceSupport.tag(root,"camera-viewport"),zoom=DeviceSupport.tag(root,"vertical-zoom"),counter=DeviceSupport.tag(root,"scan-counter");assertEquals(viewport.getHeight()/2f,(zoom.getTop()+zoom.getBottom())/2f,2f);assertEquals(viewport.getWidth()/2f,(counter.getLeft()+counter.getRight())/2f,2f);
            });DeviceSupport.shot(scenario,"build3-scanner-en");
            scenario.onActivity(MainActivity::cameraSettings);scenario.onActivity(a->{android.app.Dialog d=(android.app.Dialog)DeviceSupport.get(a,"dialog");Spinner format=(Spinner)DeviceSupport.tag(d.getWindow().getDecorView(),"scan-format-choice");assertNotNull(format);assertEquals(3,format.getCount());assertEquals("2D (QR / Data Matrix)",format.getItemAtPosition(0));assertEquals("Barcode",format.getItemAtPosition(1));assertEquals("2D + barcode",format.getItemAtPosition(2));});DeviceSupport.shot(scenario,"build3-scanner-settings");scenario.onActivity(a->((android.app.Dialog)DeviceSupport.get(a,"dialog")).dismiss());
        }
    }
    @Test public void homeOpensFinalControlDirectlyWithoutRetiredScannerTiles()throws Exception{
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(a->{View root=a.getWindow().getDecorView();View home=DeviceSupport.tag(root,"reference-home");assertEquals(a.s("bmd_control"),DeviceSupport.tag(home,"qr").getContentDescription());assertEquals(a.s("portal"),DeviceSupport.tag(home,"photo").getContentDescription());DeviceSupport.tag(home,"qr").performClick();assertNull(a.scanWizard);View routes=((android.app.Dialog)DeviceSupport.get(a,"dialog")).getWindow().getDecorView();assertNotNull(DeviceSupport.tag(routes,"scan-picklist"));assertNotNull(DeviceSupport.tag(routes,"scan-stock"));});
            DeviceSupport.shot(scenario,"control-home-scan-routes");
            scenario.onActivity(a->{
                View routes=((android.app.Dialog)DeviceSupport.get(a,"dialog")).getWindow().getDecorView();
                View title=DeviceSupport.tag(routes,"sheet-title");
                assertTrue(title instanceof HeaderWordmark);
                android.view.ViewGroup heading=(android.view.ViewGroup)title.getParent();
                assertEquals(2,heading.getChildCount());
                assertEquals(heading.getWidth()/2f,(title.getLeft()+title.getRight())/2f,1f);
            });
        }
    }

    @Test public void productControlShowsTwoEquallySizedAccessibleHomeTiles()throws Exception{
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            DeviceSupport.await(scenario,a->{
                View root=a.getWindow().getDecorView();
                return DeviceSupport.tag(root,"product-orders").getWidth()>0;
            },10);
            scenario.onActivity(a->{
                View root=a.getWindow().getDecorView();
                View scan=DeviceSupport.tag(root,"qr"),orders=DeviceSupport.tag(root,"product-orders");
                assertTrue(scan instanceof HomeTile && orders instanceof HomeTile);
                assertTrue(scan.isClickable() && orders.isClickable() && scan.isFocusable() && orders.isFocusable());
                assertEquals(a.s("bmd_control"),scan.getContentDescription());
                assertEquals(a.s("active_orders"),orders.getContentDescription());
                assertSame(scan.getParent(),orders.getParent());
                assertEquals(scan.getTop(),orders.getTop());
                assertEquals(scan.getWidth(),orders.getWidth(),1);
                assertEquals(scan.getHeight(),orders.getHeight(),2);
                assertTrue(scan.getHeight()>=scan.getWidth());
                assertTrue(scan.getRight()<orders.getLeft() || orders.getRight()<scan.getLeft());
                assertSame(DeviceSupport.tag(root,"reference-home"),orders.getParent());
                orders.performClick();
            });
            DeviceSupport.await(scenario,a->{
                View menu=DeviceSupport.tag(((android.app.Dialog)DeviceSupport.get(a,"dialog")).getWindow().getDecorView(),"orders-menu");
                return menu!=null && menu.getWidth()>0;
            },10);
            scenario.onActivity(a->{
                android.app.Dialog chooser=(android.app.Dialog)DeviceSupport.get(a,"dialog");
                assertTrue(chooser.isShowing());
                View root=chooser.getWindow().getDecorView();
                assertTrue(DeviceSupport.tag(root,"sheet-title") instanceof HeaderWordmark);
                View active=DeviceSupport.tag(root,"orders-active"),history=DeviceSupport.tag(root,"orders-history");
                assertTrue(active instanceof HomeTile && history instanceof HomeTile);
                assertEquals(a.s("historical_orders"),history.getContentDescription());
                assertEquals(active.getWidth(),history.getWidth(),1);
                assertSame(active.getParent(),history.getParent());
                chooser.dismiss();
                View page=a.getWindow().getDecorView();
                assertNotNull(DeviceSupport.tag(page,"product-orders"));
                assertFalse(chooser.isShowing());
                assertNotNull(DeviceSupport.tag(page,"reference-home"));
            });
        }
    }

}

