package com.bmd.scanner;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PickTableTest {
    private static final String HEADER="Part ID Part Description Units to Pick Lot Number Check WareH";
    private PicklistData read(String... lines) {
        return PicklistData.parse(Collections.singletonList(
            new PicklistData.Page(Arrays.asList(lines),"sample")));
    }
    @Test public void actualPickingColumnsAllowAnAbsentDateAndIgnoreBoxCount(){
        PicklistData p=read(HEADER,"PRO1212 3 0000123","PRO1212 13 0000124",
            "Total 16 Packed in Shipment Boxes: 1");
        assertTrue(p.consistent());
        assertEquals(2,p.rows.size());
        assertEquals("PRO1212|0000123|",p.rows.get(0).key());
        assertEquals(16,p.declared);
    }
    @Test public void unreadableRowOrWrongTotalIsNotConsistent(){
        assertFalse(read(HEADER,"PRO1212 3 0000123","PRO1212 ?","Total 3").consistent());
        assertFalse(read(HEADER,"PRO1212 3 0000123","Total 4").consistent());
        assertFalse(read(HEADER,"PRO1212 3 0000123","PRO? ?").consistent());
    }
    @Test public void damagedOrMissingDateInShipmentIsNotAnUndatedPicklist(){
        assertFalse(read("Shipment list 12345678","PRO1212 3 0000123").consistent());
        assertFalse(read(HEADER+" Exp Date","PRO1212 3 0000123").consistent());
        assertFalse(read("PRO1212 3 0000123 2030-13-19").consistent());
    }
    @Test public void allowActualScanDatesOnlyForMatchingUndatedArticleAndLot(){
        PicklistData form=read(HEADER,"PRO1212 3 0000123");
        Map<String,Integer> expected=PicklistData.expected(form.rows);
        Map<String,Integer> actual=new LinkedHashMap<>();
        actual.put("PRO1212|0000123|2030-10-12",3);
        assertEquals(expected,PicklistData.forComparison(expected,actual));
        assertTrue(PicklistData.within(form.rows,actual));
        assertFalse(PicklistData.within(form.rows,Collections.singletonMap("PRO1212|0000125|2030-10-12",3)));
        assertFalse(PicklistData.within(form.rows,Collections.singletonMap("PRO1213|0000123|2030-10-12",3)));
        actual.put("PRO1212|0000123|2030-10-12",2);
        actual.put("PRO1212|0000123|2030-10-13",1);
        assertFalse(PicklistData.within(form.rows,actual));
        assertNotEquals(expected,PicklistData.forComparison(expected,actual));
    }
}
