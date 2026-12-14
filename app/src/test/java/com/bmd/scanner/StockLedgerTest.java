package com.bmd.scanner;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class StockLedgerTest {
    private static final GenericCode BOX=new GenericCode("(01)08720634200066(17)280418(10)2610143","DATA MATRIX");
    @Test public void visibleCopiesCountOnceAndRearmAfterRemoval(){
        StockLedger l=new StockLedger();
        l.observe(Arrays.asList(BOX,BOX),0);
        l.observe(Collections.singletonList(BOX),300);
        l.observe(Arrays.asList(BOX,BOX),600);
        assertEquals(2,l.total);
        l.observe(Collections.emptyList(),1000);
        l.observe(Collections.emptyList(),2300);
        l.observe(Collections.singletonList(BOX),2600);
        assertEquals(3,l.total);
        assertEquals("08720634200066\r\n08720634200066\r\n08720634200066\r\n",l.csv());
    }
    @Test public void exportOnlyGtinsAcrossLots(){
        StockLedger l=new StockLedger();
        l.observe(Collections.singletonList(new GenericCode("PRO2520","QR")),0);
        assertEquals("",l.csv());
        l.observe(Arrays.asList(BOX,BOX,new GenericCode(BOX.value.replace("2610143","2610134"),"DATA MATRIX")),300);
        assertEquals("08720634200066\r\n08720634200066\r\n08720634200066\r\n",l.csv());
    }
    @Test public void serializedProductsAreUnique(){
        StockLedger l=new StockLedger();
        GenericCode item=new GenericCode(BOX.value+"(21)ABC","QR");
        l.observe(Arrays.asList(item,item,new GenericCode(BOX.value+"(21)XYZ","QR")),0);
        l.observe(Collections.emptyList(),400);
        l.observe(Collections.emptyList(),2000);
        l.observe(Collections.singletonList(item),2400);
        assertEquals(2,l.total);
    }
    @Test public void onlyKnownProductPatternsEnterCsv(){
        assertNotNull(StockLedger.identify("8720634200066"));
        assertNotNull(StockLedger.identify("]d201087206342000661728041810ABC"));
        assertEquals("2610143",StockLedger.identify("PRO2520 LOT 2610143").lot);
        StockLedger l=new StockLedger();
        for(String text:new String[]{"https://example.org/PRO2520","01234567890128","08720634200067","hello","(01)09506000134352(10)ABC"}){
            GenericCode code=new GenericCode(text,"QR");
            assertSame(code,l.observe(Collections.singletonList(code),0));
            assertNull(l.observe(Collections.singletonList(code),1000));
        }
        assertEquals(0,l.total);
    }
    @Test public void webAndArbitraryIntentsStayInPreview(){
        assertEquals("com.android.calendar",StockLedger.appPackage("content://com.android.calendar/time/1797163200000"));
        assertNull(StockLedger.appPackage("content://com.android.calendar/events/1"));
        assertNull(StockLedger.appPackage("https://example.org/"));
        assertNull(StockLedger.appPackage("intent://x#Intent;action=send;end"));
        assertNull(StockLedger.appPackage("tel:1234"));
        assertEquals("com.android.vending",StockLedger.appPackage("market://details?id=com.example.app"));
    }
}
