package com.bmd.scanner;

import android.app.Dialog;
import android.content.Intent;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class RestartTest {
    @Test public void single(){verify(false);}
    @Test public void live(){verify(true);}
    private void verify(boolean live){
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class)
            .putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            scenario.onActivity(a->{
                if(live)((View)DeviceSupport.get(a,"mode")).performClick();
                GenericCode code=new GenericCode("010872063420006617280418102610143","DATA MATRIX");
                a.observeStock(Collections.singletonList(code),1);
                View count=DeviceSupport.tag(a.getWindow().getDecorView(),"generic-history");
                count.performClick();
                Dialog sheet=(Dialog)DeviceSupport.get(a,"resultDialog");
                View root=sheet.getWindow().getDecorView();
                View restart=DeviceSupport.tag(root,"stock-restart");
                restart.performClick();
                DeviceSupport.tag(root,"stock-restart-cancel").performClick();
                assertEquals(1,((StockLedger)DeviceSupport.get(a,"ledger")).total);
                restart.performClick();
                DeviceSupport.tag(root,"stock-restart-confirm").performClick();
                StockLedger ledger=(StockLedger)DeviceSupport.get(a,"ledger");
                assertTrue(ledger.csv().isEmpty());
                assertEquals(0,ledger.total);
                assertFalse(sheet.isShowing());
                assertFalse(count.isShown());
                assertFalse((boolean)DeviceSupport.get(a,"scanning"));
                assertEquals(!live,DeviceSupport.get(a,"single"));
                a.observeStock(Collections.singletonList(code),2);
                assertEquals(1,ledger.total);
            });
        }
    }
}
