package com.bmd.scanner;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;
import java.util.regex.*;

/** Match only against the private portal. Tolerate OCR confusions in the
 * CustomerID label, never in the number or in an unlabelled table value. */
final class PicklistCustomer {
    private static final Pattern CODE=Pattern.compile(
        "(?i)^(?:cus[ti]omer\\s*[il1]\\s*d|(?:customer|klant|debtor|debiteur|account)"+
        "(?:\\s*(?:no\\.?|number|nummer|nr\\.?|code|id))?)\\s*[:#]?\\s*(\\d{4,20})$");

    static boolean isCode(String text){return CODE.matcher(text.trim()).matches();}

    static JSONObject suggest(JSONArray register,List<PicklistData.Page> pages) throws Exception {
        StringBuilder text=new StringBuilder();
        Set<String> numbers=new HashSet<>();
        for(PicklistData.Page page:pages)for(String line:page.lines) {
            Matcher m=CODE.matcher(line.replace('\u00a0',' ').trim());
            if(m.matches()) {
                numbers.add(m.group(1));
                text.append("CustomerID ").append(m.group(1));
            } else text.append(line);
            text.append('\n');
        }
        if(numbers.size()>1)return null;
        String document=text.toString();
        JSONObject candidate=null;
        for(int i=0;i<register.length();i++) {
            JSONObject customer=register.getJSONObject(i);
            if(!CustomerIdentity.mentions(document,customer))continue;
            if(candidate!=null)return null;
            candidate=customer;
        }
        if(candidate==null)return null;
        if(!numbers.isEmpty()&&!hasNumber(candidate,numbers.iterator().next()))return null;
        JSONObject profile=CustomerIdentity.suggestedProfile(candidate,document);
        if(profile!=null)return profile;
        return CustomerIdentity.profile(candidate,"").put("deliveryProfileUnresolved",true);
    }

    private static boolean hasNumber(JSONObject customer,String number) {
        if(CustomerIdentity.codes(customer).contains(number))return true;
        JSONArray addresses=customer.optJSONArray("deliveryAddresses");
        if(addresses!=null)for(int i=0;i<addresses.length();i++) {
            JSONObject address=addresses.optJSONObject(i);
            if(address!=null&&CustomerIdentity.codes(address).contains(number))return true;
        }
        return false;
    }
}
