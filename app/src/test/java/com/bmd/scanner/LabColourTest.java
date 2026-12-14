package com.bmd.scanner;
import org.junit.Test;
import static org.junit.Assert.*;
public class LabColourTest {
    @Test public void stableWhenLabelsChangeOrder(){
        ProductCatalog palette=new ProductCatalog();
        String a=StockLedger.identify("(01)08720634200066(17)280418(10)2610143").lot;
        String b=StockLedger.identify("(01)08720634200066(17)280418(10)2610134").lot;
        assertEquals(0xffabb8c4,palette.colour(""));
        assertEquals(0xff32ef6d,palette.colour(a));
        assertEquals(0xffffc333,palette.colour(b));
        assertEquals(0xffbc69ff,palette.colour("C"));
        assertEquals(0xffffc333,palette.colour(b));
        assertEquals(0xff32ef6d,palette.colour(a));
    }
}
