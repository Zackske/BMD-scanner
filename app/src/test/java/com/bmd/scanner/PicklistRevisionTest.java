package com.bmd.scanner;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class PicklistRevisionTest {
    private static PicklistData.Page page(String digest,int count,String lot){return new PicklistData.Page(Arrays.asList("PRO2520 Product "+count+" "+lot+" 2028-04-18"),digest);}
    @Test public void replacingPageDoesNotAppendItsQuantity(){PicklistData old=PicklistData.parse(Arrays.asList(page("a",5,"ONE"),page("b",3,"TWO")));PicklistData next=PicklistRevision.apply(old,Arrays.asList(page("c",2,"THREE")),0);assertEquals(2,next.pages.size());assertEquals(5,next.total());assertEquals(8,old.total());assertTrue(next.rows.stream().anyMatch(r->r.lot.equals("TWO")));assertFalse(next.rows.stream().anyMatch(r->r.lot.equals("ONE")));}
    @Test public void otherPagesKeepManualCorrections(){PicklistData old=PicklistData.parse(Arrays.asList(page("a",5,"ONE"),page("b",3,"TWO")));PicklistData.Row corrected=new PicklistData.Row("PRO2530","CORRECTED","2028-04-18",7,true);corrected.sourcePage=1;old.rows.set(1,corrected);PicklistData next=PicklistRevision.apply(old,Arrays.asList(page("c",2,"THREE")),0);assertTrue(next.rows.contains(corrected));assertEquals(9,next.total());}
    @Test public void addingPagePreservesExistingManualRows(){PicklistData old=PicklistData.parse(Arrays.asList(page("a",5,"ONE")));PicklistData.Row corrected=new PicklistData.Row("PRO2520","CORRECTED","2028-04-18",4,true);corrected.sourcePage=0;old.rows.set(0,corrected);PicklistData next=PicklistRevision.apply(old,Arrays.asList(page("b",3,"TWO")),-1);assertEquals(7,next.total());assertSame(corrected,next.rows.get(0));}
    @Test(expected=IllegalArgumentException.class) public void duplicatePageCannotInflateCount(){PicklistData old=PicklistData.parse(Arrays.asList(page("a",5,"ONE")));PicklistRevision.apply(old,Arrays.asList(page("a",5,"ONE")),-1);}
    @Test(expected=IllegalArgumentException.class) public void multiPageImportCannotSilentlyReplaceOnePage(){PicklistData old=PicklistData.parse(Arrays.asList(page("a",5,"ONE")));PicklistRevision.apply(old,Arrays.asList(page("b",3,"TWO"),page("c",2,"THREE")),0);}
}
