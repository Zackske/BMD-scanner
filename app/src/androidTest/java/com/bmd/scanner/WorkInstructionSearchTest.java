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
            scenario.onActivity(a->{View decor=a.getWindow().getDecorView();assertNotNull(DeviceSupport.tag(decor,"instruction-cartons"));assertNotNull(DeviceSupport.tag(decor,"instruction-fedex-shipment"));assertEquals(View.VISIBLE,DeviceSupport.tag(decor,"instruction-search-overlay").getVisibility());android.view.ViewGroup grid=(android.view.ViewGroup)DeviceSupport.tag(decor,"instructions-import").getParent();assertEquals(DeviceSupport.tag(decor,"instructions-import"),grid.getChildAt(grid.getChildCount()-2));assertEquals(DeviceSupport.tag(decor,"work-instructions-scroll"),grid.getParent());});
        }
    }
    @Test public void searchFiltersCarriersAndMailAndSurvivesRecreation(){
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
