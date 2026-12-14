package com.bmd.scanner;
import android.content.Intent;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class BatchReviewTest {
    private void stage(GenericScanActivity a,int n){
        List<GenericCode> seen=Collections.nCopies(n,new GenericCode("010872063420006617280418102610143","DATA MATRIX"));
        DeviceSupport.call(a,"reviewShot",new Class<?>[]{List.class,int.class,int.class},seen,4000,3000);
    }
    private void click(GenericScanActivity a,String tag){
        View b=DeviceSupport.tag(a.getWindow().getDecorView(),tag);
        assertTrue(b.isShown());b.performClick();
    }
    @Test public void review(){
        Intent intent=new Intent(DeviceSupport.context(),GenericScanActivity.class).putExtra("stockControl",true).putExtra("language","nl");
        try(ActivityScenario<GenericScanActivity> scenario=ActivityScenario.launch(intent)){
            scenario.onActivity(a->{
                StockLedger ledger=(StockLedger)DeviceSupport.get(a,"ledger");
                stage(a,9);assertEquals(0,ledger.total);
                click(a,"shot-add");assertEquals(9,ledger.total);
                stage(a,7);click(a,"shot-retry");assertEquals(9,ledger.total);
                stage(a,9);click(a,"shot-add");assertEquals(18,ledger.total);
                assertEquals(18,ledger.csv().split("\r\n").length);
                stage(a,0);assertFalse(DeviceSupport.tag(a.getWindow().getDecorView(),"shot-add").isEnabled());
                click(a,"shot-retry");assertEquals(18,ledger.total);
            });
        }
    }
}
