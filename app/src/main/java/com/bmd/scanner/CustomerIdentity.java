package com.bmd.scanner;

import android.content.Context;
import org.json.*;
import java.io.InputStream;
import java.util.*;

/** A delivery destination can have its own code while its orders belong to one parent. */
final class CustomerIdentity {
    private static volatile JSONObject countries;
    static JSONArray register(Context context)throws Exception{
        return new CustomerRegister(context,countryMaps(context)).read();
    }
    static JSONObject countryMaps(Context context)throws Exception{
        JSONObject available=countries;
        if(available==null)synchronized(CustomerIdentity.class){
            available=countries;
            if(available==null)try(InputStream input=context.getAssets().open("customer-portal/maps.json")){
                available=new JSONObject(CustomerRegister.readText(input)).getJSONObject("countries");countries=available;
            }
        }
        return available;
    }
    static Set<String> ids(JSONObject customer){
        LinkedHashSet<String> result=new LinkedHashSet<>();result.add(customer.optString("id"));
        JSONArray legacy=customer.optJSONArray("legacyCustomerIds");
        if(legacy!=null)for(int i=0;i<legacy.length();i++){String id=legacy.optString(i);if(id.matches("[A-Za-z0-9_-]{1,100}"))result.add(id);}
        return result;
    }
    static boolean owns(JSONObject customer,String id){return customer!=null&&id!=null&&ids(customer).contains(id);}
    static JSONObject owner(JSONArray customers,String id){
        if(id==null||id.isEmpty())return null;
        JSONObject found=null;
        for(int i=0;i<customers.length();i++){JSONObject row=customers.optJSONObject(i);if(owns(row,id)){if(found!=null&&!found.optString("id").equals(row.optString("id")))throw new IllegalArgumentException("Ambiguous customer ownership");found=row;}}
        return found;
    }
    static Set<String> historyIds(Context context,String id){
        LinkedHashSet<String> result=new LinkedHashSet<>();result.add(id);
        if(id==null||id.isEmpty())return result;
        try{JSONObject parent=owner(register(context),id);if(parent!=null)result.addAll(ids(parent));}catch(Exception unavailable){/* Exact existing identity remains usable offline. */}
        return result;
    }
    private static void names(JSONObject row,Set<String> names){
        for(String key:new String[]{"name","displayName","company","profileTitle"}){String value=row.optString(key);if(value.matches(".*\\p{L}.*"))names.add(value);}
        JSONArray aliases=row.optJSONArray("aliases");if(aliases!=null)for(int i=0;i<aliases.length();i++){String value=aliases.optString(i);if(value.matches(".*\\p{L}.*"))names.add(value);}
    }
    static Set<String> codes(JSONObject customer){
        LinkedHashSet<String> result=new LinkedHashSet<>();result.add(customer.optString("customerId"));
        JSONArray old=customer.optJSONArray("legacyCustomerNumbers");if(old!=null)for(int i=0;i<old.length();i++)result.add(old.optString(i));
        return result;
    }
    static boolean mentions(String text,JSONObject customer){
        LinkedHashSet<String> names=new LinkedHashSet<>(),codes=new LinkedHashSet<>();names(customer,names);codes.addAll(codes(customer));
        JSONArray deliveries=customer.optJSONArray("deliveryAddresses");
        if(deliveries!=null)for(int i=0;i<deliveries.length();i++){JSONObject delivery=deliveries.optJSONObject(i);if(delivery!=null){names(delivery,names);codes.addAll(codes(delivery));}}
        for(String name:names)if(DocumentIdentity.mentions(text,name,""))return true;
        for(String code:codes)if(!code.isEmpty()&&DocumentIdentity.mentions(text,"",code))return true;
        return false;
    }
    static String searchText(JSONObject customer){
        LinkedHashSet<String> values=new LinkedHashSet<>();names(customer,values);values.addAll(codes(customer));
        JSONArray deliveries=customer.optJSONArray("deliveryAddresses");if(deliveries!=null)for(int i=0;i<deliveries.length();i++){JSONObject row=deliveries.optJSONObject(i);if(row!=null){names(row,values);values.addAll(codes(row));}}
        return DocumentIdentity.normalized(String.join(" ",values));
    }
    private static JSONObject copy(JSONObject value){try{return new JSONObject(value.toString());}catch(JSONException invalid){throw new IllegalArgumentException("Customer data",invalid);}}
    private static JSONObject ownProfile(JSONObject owner){
        JSONObject result=copy(owner);
        try{result.put("deliveryProfileId","").put("deliveryProfileName",owner.optString("displayName",owner.optString("name"))).put("billingCountry",owner.optString("country"));
            if(owner.optJSONObject("registeredAddress")!=null)result.put("address",owner.getJSONObject("registeredAddress"));
        }catch(JSONException invalid){throw new IllegalArgumentException(invalid);}return result;
    }
    static JSONObject profile(JSONObject owner,String deliveryId){
        if(deliveryId==null||deliveryId.isEmpty())return ownProfile(owner);
        JSONArray deliveries=owner.optJSONArray("deliveryAddresses");
        if(deliveries!=null)for(int i=0;i<deliveries.length();i++){
            JSONObject delivery=deliveries.optJSONObject(i);if(delivery==null||!deliveryId.equals(delivery.optString("id")))continue;
            JSONObject result=copy(owner);
            try{
                result.put("deliveryProfileId",deliveryId).put("deliveryProfileName",delivery.optString("displayName",delivery.optString("company")))
                    .put("deliveryProfileCompany",delivery.optString("company")).put("billingCountry",owner.optString("country"));
                for(String key:new String[]{"customerId","country","contact","email","phone","vat","address","shipping","extraShipping","documents","insideBoxDocuments","documentPolicy","deliveryTerm"})if(delivery.has(key))result.put(key,delivery.get(key));
            }catch(JSONException invalid){throw new IllegalArgumentException(invalid);}return result;
        }
        throw new IllegalArgumentException("Unknown delivery profile");
    }
    static List<JSONObject> profiles(JSONObject owner){
        if(owner==null)return Collections.emptyList();
        List<JSONObject> result=new ArrayList<>();JSONArray deliveries=owner.optJSONArray("deliveryAddresses");JSONObject group=owner.optJSONObject("portalGroup");
        if(deliveries==null||deliveries.length()==0||group==null||!group.optBoolean("showDeliveryProfiles")){result.add(ownProfile(owner));return result;}
        boolean billingOnly="Invoice".equals(owner.optJSONObject("identitySource")==null?"":owner.optJSONObject("identitySource").optString("documentType"));
        boolean foreignDelivery=false;for(int i=0;i<deliveries.length();i++)if(!owner.optString("country").equals(deliveries.optJSONObject(i).optString("country")))foreignDelivery=true;
        if(group.optBoolean("showCustomerProfile",true)&&!(billingOnly&&foreignDelivery))result.add(ownProfile(owner));
        for(int i=0;i<deliveries.length();i++)result.add(profile(owner,deliveries.optJSONObject(i).optString("id")));
        return result;
    }
    static String label(JSONObject customer){
        String root=customer.optString("displayName",customer.optString("name")),delivery=customer.optString("deliveryProfileName");
        return delivery.isEmpty()||delivery.equals(root)?root:root+" · "+delivery;
    }
    static JSONObject forOrder(JSONObject owner,JSONObject order){
        if(owner==null)return null;
        if(order.has("deliveryProfileId"))return profile(owner,order.optString("deliveryProfileId"));
        List<JSONObject> options=profiles(owner);if(options.size()==1)return options.get(0);
        JSONArray deliveries=owner.optJSONArray("deliveryAddresses");
        if(deliveries!=null)for(int i=0;i<deliveries.length();i++){JSONObject d=deliveries.optJSONObject(i);String legacy=d.optString("legacyCustomerId");
            if(!legacy.isEmpty()&&!legacy.equals(owner.optString("id"))&&legacy.equals(order.optString("customerId")))return profile(owner,d.optString("id"));}
        List<JSONObject> codeMatches=new ArrayList<>();for(JSONObject p:options)if(p.optString("customerId").equals(order.optString("customerCode")))codeMatches.add(p);
        if(codeMatches.size()==1)return codeMatches.get(0);
        JSONObject result=ownProfile(owner);try{result.put("deliveryProfileUnresolved",true);}catch(JSONException impossible){throw new IllegalArgumentException(impossible);}return result;
    }
    static JSONObject suggestedProfile(JSONObject owner,String document){
        List<JSONObject> options=profiles(owner);if(options.size()==1)return options.get(0);
        List<JSONObject> labels=new ArrayList<>(),numbers=new ArrayList<>();
        for(JSONObject p:options){
            if(DocumentIdentity.mentions(document,p.optString("deliveryProfileName"),""))labels.add(p);
            if(DocumentIdentity.mentions(document,"",p.optString("customerId")))numbers.add(p);
        }
        if(labels.size()==1){if(numbers.size()==1&&!numbers.get(0).optString("deliveryProfileId").equals(labels.get(0).optString("deliveryProfileId")))return null;return labels.get(0);}
        if(labels.size()>1)return null;
        return numbers.size()==1?numbers.get(0):null;
    }
    static void stamp(JSONObject order,JSONObject selected)throws JSONException{
        if(selected==null)return;
        String id=selected.optString("deliveryProfileId");
        if(selected.optBoolean("deliveryProfileUnresolved"))throw new IllegalArgumentException("Select delivery profile");
        if(order.has("deliveryProfileId")&&!id.equals(order.optString("deliveryProfileId")))throw new IllegalArgumentException("Existing delivery profile ownership");
        order.put("deliveryProfileId",id).put("deliveryProfileName",selected.optString("deliveryProfileName"))
            .put("deliveryCountry",selected.optString("country")).put("deliveryTerm",selected.optString("deliveryTerm"))
            .put("deliveryAddress",selected.optJSONObject("address")==null?new JSONObject():copy(selected.optJSONObject("address")))
            .put("requiredCopies",OrderRequirements.copiesFor(selected));
    }
}
