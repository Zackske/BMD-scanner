package com.bmd.scanner;
import android.view.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class HomeReferenceTest {
    @Before public void before(){DeviceSupport.clear();}
    @Test public void homeBackgroundSpansFullHeightAndControlsStayVisible()throws Exception{
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            Thread.sleep(800);scenario.onActivity(a->{View home=DeviceSupport.tag(a.getWindow().getDecorView(),"reference-home");assertNotNull(home);
                HomeGeometry g=new HomeGeometry(home.getWidth(),home.getHeight());assertEquals(0,g.y(0),.01f);assertEquals(home.getHeight(),g.y(1812),.01f);
                for(String tag:new String[]{"qr","product-orders","photo","list","settings","home-chatgpt","home-identity","home-brand"}){View v=DeviceSupport.tag(home,tag);assertTrue(v.getLeft()>=0&&v.getTop()>=0&&v.getRight()<=home.getWidth()&&v.getBottom()<=home.getHeight());}
            });
        }
    }
    @Test public void translatedButtonsRemainAccessibleAndOpenTheirRealPages(){
        android.content.SharedPreferences prefs=DeviceSupport.context().getSharedPreferences("MainActivity",0);
        String original=prefs.getString("language",null);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            String[] tags={"qr","product-orders","photo","list","settings","home-chatgpt"};
            String[] keys={"bmd_control","active_orders","portal","work_instructions","settings","open_chatgpt"};
            for(String lang:MainActivity.LANGS){
                prefs.edit().putString("language",lang).commit();
                scenario.recreate();
                scenario.onActivity(a->{
                    View root=a.getWindow().getDecorView();
                    for(int i=0;i<tags.length;i++){
                        View button=DeviceSupport.tag(root,tags[i]);
                        assertTrue(button.isClickable());
                        assertEquals(lang+" "+tags[i],a.s(keys[i]),button.getContentDescription().toString());
                    }
                    checkMenu(a,"qr","scan-picklist","scan-stock");
                    checkMenu(a,"product-orders","orders-active","orders-history");
                    DeviceSupport.tag(root,"settings").performClick();
                    assertNotNull(DeviceSupport.tag(root,"language"));
                    a.showHome();
                });
            }
        }finally{
            prefs.edit().putString("language",original).commit();
        }
    }

    private static void checkMenu(MainActivity activity,String button,String first,String second){
        DeviceSupport.tag(activity.getWindow().getDecorView(),button).performClick();
        android.app.Dialog dialog=(android.app.Dialog)DeviceSupport.get(activity,"dialog");
        assertTrue(dialog.isShowing());
        View root=dialog.getWindow().getDecorView();
        assertTrue(DeviceSupport.tag(root,first).isClickable());
        assertTrue(DeviceSupport.tag(root,second).isClickable());
        dialog.dismiss();
    }
}

