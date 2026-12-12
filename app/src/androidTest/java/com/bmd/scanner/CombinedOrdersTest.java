package com.bmd.scanner;

import android.content.Context;
import android.content.Intent;
import android.widget.ListView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class CombinedOrdersTest {
    @Test public void countersRespectFolderNumbersAndSeparateDeliveryProfiles() throws Exception {
        java.util.List<org.json.JSONObject> rows=new java.util.ArrayList<>();
        for(String[] row:new String[][]{{"a","","folder/6] 09.12.2026"},{"a","","folder/1] 01.01.2026"},
                {"b","","OG-99 - 10.12.2026"},{"a","second","2] 02.02.2026"}})
            rows.add(new org.json.JSONObject().put("customerId",row[0]).put("profileId",row[1]).put("reference",row[2]));
        java.util.Map<String,Integer> counters=OrderWorkflowActivity.historyCounters(rows);
        assertEquals(7,counters.merge("a/",1,Integer::sum).intValue());
        assertEquals(2,counters.merge("b/",1,Integer::sum).intValue());
        assertEquals(3,counters.merge("a/second",1,Integer::sum).intValue());
        assertEquals(8,counters.merge("a/",1,Integer::sum).intValue());
    }

    @Test public void allSourcesNewestFirst() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        int expected=ArchivedOrderHistory.list(c).size();
        for(OrderDossier item:OrderDossier.list(c,null)){
            if(!item.data.has("mergedInto")&&(item.inHistory()||
                    (item.data.has("picklist")&&item.data.optBoolean("countConfirmed"))))expected++;
        }
        final int count=expected;
        Intent intent=new Intent(c,OrderWorkflowActivity.class).putExtra("allOrderHistory",true);
        try(ActivityScenario<OrderWorkflowActivity> screen=ActivityScenario.launch(intent)){
            java.util.concurrent.atomic.AtomicBoolean loaded=new java.util.concurrent.atomic.AtomicBoolean();
            for(int i=0;i<100&&!loaded.get();i++){
                Thread.sleep(100);
                screen.onActivity(a->{
                    android.view.View root=a.getWindow().getDecorView();
                    ListView list=root.findViewWithTag("all-order-history");
                    if(list==null){
                        if(count==0&&DeviceSupport.tag(root,"history-empty")!=null)loaded.set(true);
                        return;
                    }
                    assertEquals(count,list.getCount());
                    String previous="9999-12-31";
                    for(int j=0;j<count;j++){
                        String date=((OrderWorkflowActivity.HistoryRow)list.getItemAtPosition(j)).date;
                        assertTrue(previous.compareTo(date)>=0);
                        previous=date;
                    }
                    android.util.Log.i("CombinedOrdersTest","Verified "+count+" orders");
                    loaded.set(true);
                });
            }
            assertTrue(loaded.get());
        }
    }
}
