package com.bmd.scanner;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PicklistCustomerTest {
    private JSONObject customer(String id,String number,String name)throws Exception {
        return new JSONObject().put("id",id).put("customerId",number).put("name",name);
    }
    private JSONObject suggest(JSONArray register,String... lines)throws Exception {
        return PicklistCustomer.suggest(register,Collections.singletonList(
            new PicklistData.Page(Arrays.asList(lines),"sample")));
    }
    @Test public void damagedLabelStillRequiresAnExactNumber()throws Exception {
        JSONArray register=new JSONArray().put(customer("north","001234","Example North"));
        for(String label:new String[]{"CustomerID","CusiomeriD","CustomerlD","Cusiomerl D","Klantnummer:"}) {
            assertEquals("north",suggest(register,label+" 001234").getString("id"));
        }
        assertNull(suggest(register,"Order 001234","PRO1111 3 001234 2031-02-13"));
        assertNull(suggest(register,"CusiomeriD 001235"));
        assertNull(suggest(register,"CusiomeriD 00123A"));
        assertNull(suggest(register,"CustomerID 0012345"));
        assertNull(suggest(register,"CustomerID 001234","CustomerID 001235"));
        assertNull(suggest(register,"Example North","CustomerID 001235"));
    }
    @Test public void conflictingOrSharedIdentityNeverSelectsTheFirstCustomer()throws Exception {
        JSONArray register=new JSONArray().put(customer("north","501234","Example North"))
            .put(customer("south","501235","Example South"));
        assertNull(suggest(register,"SHIP TO","Example South","CustomerID 501234"));
        assertEquals("south",suggest(register,"SHIP TO","Example South").getString("id"));
        register.put(customer("other","501234","Other Example"));
        assertNull(suggest(register,"CusiomeriD 501234"));
        assertNull(suggest(new JSONArray(),"CustomerID 501234"));
    }
    @Test public void deliveryNumberResolvesToItsParentAndProfile()throws Exception {
        JSONObject parent=customer("group","900001","Example Group")
            .put("portalGroup",new JSONObject().put("showDeliveryProfiles",true))
            .put("deliveryAddresses",new JSONArray().put(customer("depot","900002","Example Depot")
                .put("company","Example Depot")));
        JSONObject selected=suggest(new JSONArray().put(parent),"CustomerlD 900002");
        assertEquals("group",selected.getString("id"));
        assertEquals("depot",selected.getString("deliveryProfileId"));
    }
}
