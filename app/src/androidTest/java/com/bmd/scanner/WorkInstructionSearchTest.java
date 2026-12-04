package com.bmd.scanner;

import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.ScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.Before;
import org.junit.After;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class WorkInstructionSearchTest {
    private InstructionTestPackage installed;
    @Before public void importSyntheticPackage()throws Exception{installed=new InstructionTestPackage();}
    @After public void restorePreviousPackage()throws Exception{if(installed!=null)installed.close();}
    @Test public void freshInstallHasNoTilesAndImportMovesBelowImportedInstructions()throws Exception{
        installed.store.index.delete();assertFalse(installed.store.hasImportedPackage());
        // A rejected import must not unlock instruction tiles.
        try{installed.store.importZip(new java.io.ByteArrayInputStream(new byte[]{1,2,3}));fail("Invalid package accepted");}catch(Exception expected){}
        try(ActivityScenario<WorkInstructionsActivity> scenario=ActivityScenario.launch(new Intent(DeviceSupport.context(),WorkInstructionsActivity.class).putExtra("language","nl"))){
            scenario.onActivity(a->{View decor=a.getWindow().getDecorView();assertNull(DeviceSupport.tag(decor,"instruction-cartons"));assertNull(DeviceSupport.tag(decor,"instruction-fedex-shipment"));assertNotNull(DeviceSupport.tag(decor,"work-instructions-import-empty"));assertEquals(View.GONE,DeviceSupport.tag(decor,"instruction-search-overlay").getVisibility());android.widget.LinearLayout grid=(android.widget.LinearLayout)DeviceSupport.tag(decor,"instructions-import").getParent();assertEquals(android.view.Gravity.CENTER,grid.getGravity());assertEquals(DeviceSupport.tag(decor,"instructions-import"),grid.getChildAt(grid.getChildCount()-1));});
            installed.store.importZip(new java.io.ByteArrayInputStream(GuidedControlTest.instructionPackage(false,false,false)));scenario.recreate();
            scenario.onActivity(a->{View decor=a.getWindow().getDecorView();assertNotNull(DeviceSupport.tag(decor,"instruction-cartons"));assertNotNull(DeviceSupport.tag(decor,"instruction-group-fedex"));assertNull(DeviceSupport.tag(decor,"instruction-fedex-shipment"));assertEquals(View.VISIBLE,DeviceSupport.tag(decor,"instruction-search-overlay").getVisibility());android.view.ViewGroup grid=(android.view.ViewGroup)DeviceSupport.tag(decor,"instructions-import").getParent();assertEquals(DeviceSupport.tag(decor,"instructions-import"),grid.getChildAt(grid.getChildCount()-2));assertEquals(DeviceSupport.tag(decor,"work-instructions-scroll"),grid.getParent());});
            DeviceSupport.shot(scenario,"menus-instructions-live-window");
            android.graphics.Bitmap captured=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();assertNotNull(captured);
            try{scenario.onActivity(a->{View decor=a.getWindow().getDecorView(),back=DeviceSupport.tag(decor,"menu-back"),header=DeviceSupport.tag(decor,"menu-header"),search=DeviceSupport.tag(decor,"instruction-search-overlay");assertNotNull(back);assertTrue(back.isShown());int[] xy=new int[2];back.getLocationOnScreen(xy);int bright=0;for(int y=Math.max(0,xy[1]);y<Math.min(captured.getHeight(),xy[1]+back.getHeight());y++)for(int x=Math.max(0,xy[0]);x<Math.min(captured.getWidth(),xy[0]+back.getWidth());x++){int pixel=captured.getPixel(x,y);if(android.graphics.Color.red(pixel)>150&&android.graphics.Color.green(pixel)>150&&android.graphics.Color.blue(pixel)>150)bright++;}assertTrue("Silver back button must be visible in the actual Android frame",bright>40);int textPixels=0;for(int y=xy[1]+back.getHeight()/3;y<xy[1]+back.getHeight()*2/3;y++)for(int x=xy[0]+back.getWidth()/2;x<xy[0]+back.getWidth()*9/10;x++){int pixel=captured.getPixel(x,y);if(android.graphics.Color.red(pixel)>150&&android.graphics.Color.green(pixel)>150&&android.graphics.Color.blue(pixel)>150)textPixels++;}assertTrue("Caption must be readable inside the silver capsule",textPixels>15);int[] headingXY=new int[2],searchXY=new int[2];header.getLocationOnScreen(headingXY);search.getLocationOnScreen(searchXY);assertTrue("Instruction search starts below complete header",searchXY[1]>=headingXY[1]+header.getHeight());});}finally{captured.recycle();}
        }
    }
    private void carrierGroupsOpenTheirOwnInstructionsAndBackRestoresTheMenu(){
        try(ActivityScenario<WorkInstructionsActivity> scenario=ActivityScenario.launch(new Intent(DeviceSupport.context(),WorkInstructionsActivity.class).putExtra("language","nl"))){
            for(String group:new String[]{"fedex","dhl","ups","outlook"}){
                scenario.onActivity(a->{View root=a.getWindow().getDecorView();for(String key:new String[]{"fedex","dhl","ups","outlook"})assertNotNull(DeviceSupport.tag(root,"instruction-group-"+key));DeviceSupport.tag(root,"instruction-group-"+group).performClick();});
                scenario.onActivity(a->{View root=a.getWindow().getDecorView();String expected=group.equals("outlook")?"outlook-folders":group+"-shipment";assertNotNull(DeviceSupport.tag(root,"instruction-"+expected));assertNull(DeviceSupport.tag(root,"instruction-cartons"));assertNull(DeviceSupport.tag(root,"instruction-group-fedex"));});
                scenario.recreate();scenario.onActivity(a->{View root=a.getWindow().getDecorView();String expected=group.equals("outlook")?"shipping-email":group+"-invoices";assertNotNull(DeviceSupport.tag(root,"instruction-"+expected));DeviceSupport.tag(root,"menu-back").performClick();});
            }
        }
    }
    @Test public void searchFiltersCarriersAndMailAndSurvivesRecreation(){
        carrierGroupsOpenTheirOwnInstructionsAndBackRestoresTheMenu();
        try(ActivityScenario<WorkInstructionsActivity> scenario=ActivityScenario.launch(new Intent(DeviceSupport.context(),WorkInstructionsActivity.class).putExtra("language","nl"))){
            scenario.onActivity(a->{
                View decor=a.getWindow().getDecorView();EditText input=(EditText)DeviceSupport.tag(decor,"instruction-search-input");assertNotNull(DeviceSupport.tag(decor,"instructions-import"));
                input.setText("FedEx");assertNotNull(DeviceSupport.tag(decor,"instruction-fedex-cancel"));assertNull(DeviceSupport.tag(decor,"instruction-dhl-shipment"));
                input.setText("Outlook");for(String id:new String[]{"outlook-folders","outlook-signature","pickup-email","shipping-email"})assertNotNull(DeviceSupport.tag(decor,"instruction-"+id));assertNull(DeviceSupport.tag(decor,"instruction-cartons"));
                input.setText("geen-gevonden-xyz");assertNotNull(DeviceSupport.tag(decor,"work-instructions-empty"));DeviceSupport.tag(decor,"instruction-search-clear").performClick();assertNotNull(DeviceSupport.tag(decor,"instruction-cartons"));
                input.setText("DHL");
            });
            scenario.recreate();scenario.onActivity(a->{View decor=a.getWindow().getDecorView();assertEquals("DHL",((EditText)DeviceSupport.tag(decor,"instruction-search-input")).getText().toString());assertNotNull(DeviceSupport.tag(decor,"instruction-dhl-return"));assertNull(DeviceSupport.tag(decor,"instruction-fedex-return"));});
        }
    }
    @Test public void searchIsOutsideScrollingContentAndLocalized(){
        for(String language:MainActivity.LANGS)try(ActivityScenario<WorkInstructionsActivity> scenario=ActivityScenario.launch(new Intent(DeviceSupport.context(),WorkInstructionsActivity.class).putExtra("language",language))){scenario.onActivity(a->{
            View decor=a.getWindow().getDecorView();View search=DeviceSupport.tag(decor,"instruction-search-overlay");ScrollView scroll=(ScrollView)DeviceSupport.tag(decor,"work-instructions-scroll");assertEquals(search.getParent(),scroll.getParent());
            EditText input=(EditText)DeviceSupport.tag(decor,"instruction-search-input");assertEquals(a.words.s("wi_search"),input.getHint().toString());assertFalse(input.getHint().toString().contains("wi_search"));
        });}
        assertEquals("instructii i",WorkInstructionsActivity.normalized("Instrucții İ"));
    }
}
