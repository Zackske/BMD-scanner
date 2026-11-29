package com.bmd.scanner;

import org.json.*;
import java.util.*;

final class OrderRequirements {
    static JSONArray forCustomer(JSONObject customer){LinkedHashSet<String> types=new LinkedHashSet<>();if(customer!=null){types.add("invoice");types.add("shipment");for(String field:new String[]{"shipping","documents","extraShipping"}){JSONArray rows=customer.optJSONArray(field);if(rows==null)continue;for(int n=0;n<rows.length();n++){String raw=rows.optString(n).toLowerCase(Locale.ROOT);if(raw.contains("coo"))types.add("coo");if(raw.contains("eur"))types.add("eur1");if(raw.contains("coa")||raw.contains("coc"))types.add("coc");if(raw.contains("awb"))types.add("awb");if(raw.contains("nefeza"))types.add("nefeza");if(raw.contains("customer invoice")||raw.contains("costumer invoice"))types.add("customer_invoice");}}}types.add("closed_box");types.add("shipping_label");return new JSONArray(types);}
}
