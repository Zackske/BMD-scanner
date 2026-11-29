package com.bmd.scanner;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class WorkflowCountsTest {
    private static final String A="PRO2520|2610143|2028-04-18",B="PRO2520|2610134|2028-04-18";
    private static WorkflowCounts.Phase phase(int count){return new WorkflowCounts.Phase(Collections.singletonMap(A,count),count,0);}
    @Test public void independentCountsAccumulateWithoutPicklist(){WorkflowCounts ledger=new WorkflowCounts();ledger.confirm("stack1",phase(5));ledger.confirm("stack2",phase(3));assertEquals(8,ledger.count());}
    @Test public void threeMixedPhasesAdvanceFiveNineTwelve(){WorkflowCounts ledger=new WorkflowCounts();ledger.confirm("box1",phase(5));assertEquals(5,ledger.count());ledger.confirm("stack2",phase(4));assertEquals(9,ledger.count());ledger.confirm("box3",phase(3));assertEquals(12,ledger.count());assertTrue(ledger.matches(Collections.singletonMap(A,12)));}
    @Test public void recaptureReplacesPhaseRatherThanAppending(){WorkflowCounts ledger=new WorkflowCounts();ledger.confirm("a",phase(5));ledger.confirm("b",phase(4));ledger.confirm("c",phase(3));ledger.confirm("b",phase(2));assertEquals(10,ledger.count());assertEquals(3,ledger.phases.size());assertFalse(ledger.matches(Collections.singletonMap(A,12)));}
    @Test public void equalTotalWithWrongLotDoesNotComplete(){WorkflowCounts ledger=new WorkflowCounts();ledger.confirm("a",phase(10));ledger.confirm("b",new WorkflowCounts.Phase(Collections.singletonMap(B,2),2,0));assertEquals(12,ledger.count());assertFalse(ledger.matches(Collections.singletonMap(A,12)));}
    @Test public void uncertainIdentitiesCannotCompletePicklist(){WorkflowCounts ledger=new WorkflowCounts();ledger.confirm("a",new WorkflowCounts.Phase(Collections.emptyMap(),12,12));assertEquals(12,ledger.count());assertFalse(ledger.matches(Collections.singletonMap(A,12)));}
    @Test public void separatePhysicalPhasesWithIdenticalCodesRemainSeparate(){WorkflowCounts ledger=new WorkflowCounts();ledger.confirm("box1",phase(1));ledger.confirm("box2",phase(1));assertEquals(2,ledger.count());ledger.confirm("box1",phase(1));assertEquals(2,ledger.count());}
    @Test public void invalidCountsAndSpreadsheetFormulasAreRejectedOrEscaped(){try{new WorkflowCounts.Phase(Collections.singletonMap(A,2),1,0);fail();}catch(IllegalArgumentException expected){}assertEquals("\"' =SUM(A1)\"",WorkflowCounts.csv(" =SUM(A1)"));assertEquals("\"a\"\"b\"",WorkflowCounts.csv("a\"b"));}
}
