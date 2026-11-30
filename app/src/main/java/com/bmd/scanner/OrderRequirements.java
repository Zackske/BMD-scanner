package com.bmd.scanner;

import org.json.*;
import java.util.*;

final class OrderRequirements {
    private static final Set<String> EU=new HashSet<>(Arrays.asList("AT BE BG HR CY CZ DK EE FI FR DE GR HU IE IT LV LT LU MT NL PL PT RO SK SI ES SE".split(" ")));
    static boolean isEu(JSONObject customer){return customer!=null&&EU.contains(customer.optString("country"));}
    static JSONObject copiesFor(JSONObject customer){
        JSONObject copies=new JSONObject();if(customer==null)return copies;
        try{copies.put("shipment",isEu(customer)?1:3);if(!isEu(customer))copies.put("invoice",3);}catch(JSONException impossible){throw new IllegalArgumentException(impossible);}return copies;
    }
    static JSONArray forCustomer(JSONObject customer){
        LinkedHashSet<String> types=new LinkedHashSet<>();
        if(customer!=null){
            if(!isEu(customer))types.add("invoice");types.add("shipment");
            if(!isEu(customer))for(String field:new String[]{"shipping","documents","extraShipping"}){
                JSONArray rows=customer.optJSONArray(field);if(rows==null)continue;
                for(int n=0;n<rows.length();n++){String raw=rows.optString(n).toLowerCase(Locale.ROOT);
                    if(raw.contains("coo"))types.add("coo");if(raw.contains("eur"))types.add("eur1");
                    if(raw.contains("coa")||raw.contains("coc"))types.add("coc");if(raw.contains("awb"))types.add("awb");
                    if(raw.contains("nefeza"))types.add("nefeza");if(raw.contains("customer invoice")||raw.contains("costumer invoice"))types.add("customer_invoice");
                }
            }
        }
        types.add("closed_box");types.add("shipping_label");return new JSONArray(types);
    }
}
