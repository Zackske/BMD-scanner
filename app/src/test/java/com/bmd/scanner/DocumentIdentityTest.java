package com.bmd.scanner;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class DocumentIdentityTest {
    @Test public void numberIsTakenOnlyFromAnInvoiceLabel(){assertEquals(Arrays.asList("00012345"),DocumentIdentity.invoiceNumbers("Customer 100001\nPicklist No. 789\nInvoice No. 00012345\nTotal 100.00"));assertTrue(DocumentIdentity.invoiceNumbers("Shipmentlist 00012345\nOrder 987654\n2026-11-29\n100.00").isEmpty());}
    @Test public void ambiguousNumbersRemainSeparate(){assertEquals(2,DocumentIdentity.invoiceNumbers("Invoice No. 00123\nInvoice No. 00456").size());assertEquals(1,DocumentIdentity.invoiceNumbers("Invoice No. 00123\nInvoice No. 00123").size());}
    @Test public void leadingZerosAndLettersRemainIntact(){assertEquals("000A-123/26",DocumentIdentity.checkedNumber(" 000A-123/26 "));assertEquals(Arrays.asList("INV-000123"),DocumentIdentity.invoiceNumbers("Invoice number INV-000123"));}
    @Test public void datesAmountsAndUnlabelledReferencesAreNotInvoices(){assertTrue(DocumentIdentity.invoiceNumbers("Invoice 2026-11-29\nInvoice 12.34\n00012345").isEmpty());}
    @Test public void customerCodeRequiresALabel(){assertFalse(DocumentIdentity.mentions("Article 100001", "Example Customer", "100001"));assertTrue(DocumentIdentity.mentions("Customer No. 100001", "Example Customer", "100001"));assertFalse(DocumentIdentity.mentions("Customer No. 1000012", "Example Customer", "100001"));assertTrue(DocumentIdentity.mentions("Ship to: Example Customer", "Example Customer", "100001"));}
    @Test(expected=IllegalArgumentException.class) public void emptyNumberIsRejected(){DocumentIdentity.checkedNumber(" ");}
    @Test(expected=IllegalArgumentException.class) public void hiddenControlsAreRejected(){DocumentIdentity.checkedNumber("001\n234");}
}
