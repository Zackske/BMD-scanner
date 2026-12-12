package com.bmd.scanner;

import org.json.*;
import java.util.*;

final class OrderRequirements {
    private static final Set<String> EU=new HashSet<>(Arrays.asList("AT BE BG HR CY CZ DK EE FI FR DE GR HU IE IT LV LT LU MT NL PL PT RO SK SI ES SE".split(" ")));
    static boolean photoEvidence(String type){
        return PackingPhotos.isPhoto(type) || type.equals("closed_box") || type.equals("shipping_label") || type.equals("damage");
    }

    static JSONObject customerFor(JSONArray register,JSONObject order){
        JSONObject owner=CustomerIdentity.owner(register,order.optString("customerId"));
        return CustomerIdentity.forOrder(owner,order);
    }

    static DocumentMarks marks(JSONObject customer,String type){
        if(photoEvidence(type))return DocumentMarks.NONE;
        DocumentMarks result=DocumentMarks.defaults(type);
        if(customer==null)return result;
        JSONArray envelope=customer.optJSONArray("cargoXEnvelope");
        if(envelope!=null)for(int i=0;i<envelope.length();i++){
            JSONObject row=envelope.optJSONObject(i);
            if(row!=null)result=result.apply(type,row.optString("document"));
        }
        for(String field:new String[]{"shipping","extraShipping","insideBoxDocuments","documents"}){
            JSONArray rules=customer.optJSONArray(field);
            if(rules==null)continue;
            for(int i=0;i<rules.length();i++)result=result.apply(type,rules.optString(i));
        }
        return result;
    }

    static String confirmation(android.content.Context context,JSONObject order,String type){
        if(photoEvidence(type))return "";
        JSONObject customer;
        try{
            customer=customerFor(CustomerIdentity.register(context),order);
        }catch(Exception unavailable){
            return DocumentMarks.defaults(type).key;
        }
        return marks(customer,type).key;
    }

    // Only the active invoice and the latest accepted copy of each other original are shown.
    static Map<String,JSONObject> documents(JSONObject order)throws JSONException{
        Map<String,JSONObject> result=new LinkedHashMap<>();
        JSONArray evidence=order.getJSONArray("evidence");
        Set<String> required=requiredTypes(order.optJSONArray("required"));
        String active=order.optString("invoiceEvidenceId");
        for(int i=0;i<evidence.length();i++){
            JSONObject item=evidence.getJSONObject(i);
            String type=item.getString("type");
            if(photoEvidence(type)||invoiceAlias(type,required))continue;
            if(type.equals("invoice")&&!active.isEmpty()&&!active.equals(item.optString("id")))continue;
            if(item.has("accepted")||item.optBoolean("notApplicable"))result.put(type,item);
        }
        return result;
    }

    static boolean marksReady(JSONObject order,JSONObject customer)throws JSONException{
        for(JSONObject item:documents(order).values()){
            if(item.optBoolean("notApplicable"))continue;
            if(!DocumentMarks.read(item.optString("markConfirmed")).covers(marks(customer,item.getString("type"))))return false;
        }
        return true;
    }

    static boolean isEu(JSONObject customer){return customer!=null&&EU.contains(customer.optString("country"));}
    static final List<String> DOCUMENT_ORDER=Collections.unmodifiableList(Arrays.asList("shipment","invoice","coo","eur1","nefeza","coc","awb"));

    static boolean invoiceAlias(String type,Set<String> required){
        return "customer_invoice".equals(type)&&required.contains("nefeza")&&required.contains("invoice")&&required.contains("awb");
    }

    // Older orders can contain both the commercial invoice and its CargoX alias.
    // Keep originals and the separate final packaging photos intact.
    static LinkedHashSet<String> requiredTypes(JSONArray required){
        LinkedHashSet<String> types=new LinkedHashSet<>();
        if(required==null)return types;
        for(int i=0;i<required.length();i++)types.add(required.optString(i));
        if(invoiceAlias("customer_invoice",types))types.remove("customer_invoice");
        return orderedTypes(types);
    }

    private static LinkedHashSet<String> orderedTypes(Set<String> types){
        LinkedHashSet<String> ordered=new LinkedHashSet<>(DOCUMENT_ORDER);
        ordered.retainAll(types);
        ordered.addAll(types);
        return ordered;
    }

    // Merge existing originals and drafts before sorting, also for orders created with an older app.
    static Set<String> checklist(JSONObject order)throws JSONException{
        Set<String> required=requiredTypes(order.getJSONArray("required"));
        Set<String> types=new LinkedHashSet<>(Arrays.asList("shipment","invoice"));
        for(String type:required)if(!photoEvidence(type))types.add(type);
        JSONArray evidence=order.getJSONArray("evidence");
        for(int i=0;i<evidence.length();i++){
            JSONObject item=evidence.getJSONObject(i);
            String type=item.getString("type");
            if(photoEvidence(type)||invoiceAlias(type,required))continue;
            if(!type.equals("other")||item.has("accepted")||item.getJSONArray("drafts").length()>0)types.add(type);
        }
        return orderedTypes(types);
    }

    static String documentName(WorkflowText words,String type){
        if(type.equals("awb"))return words.s("wf_shipping_label");
        if(type.equals("nefeza"))return "Nafeza Invoice";
        return words.type(type);
    }
    static JSONObject copiesFor(JSONObject customer){
        JSONObject copies=new JSONObject();if(customer==null)return copies;
        try{copies.put("shipment",isEu(customer)?1:3);if(!isEu(customer))copies.put("invoice",3);}catch(JSONException impossible){throw new IllegalArgumentException(impossible);}return copies;
    }
    static JSONArray forCustomer(JSONObject customer){
        LinkedHashSet<String> types=new LinkedHashSet<>();
        if(customer!=null){
            if(!isEu(customer))types.add("invoice");types.add("shipment");
            if(!isEu(customer))for(String field:new String[]{"shipping","documents","extraShipping","insideBoxDocuments"}){
                JSONArray rows=customer.optJSONArray(field);if(rows==null)continue;
                for(int n=0;n<rows.length();n++){String raw=rows.optString(n).toLowerCase(Locale.ROOT);
                    if(raw.contains("coo"))types.add("coo");if(DocumentMarks.EUR1.matcher(raw).find())types.add("eur1");
                    if(raw.contains("coa")||raw.contains("coc"))types.add("coc");if(raw.contains("awb"))types.add("awb");
                    if(raw.contains("nefeza")||raw.contains("nafeza"))types.add("nefeza");if(raw.contains("customer invoice")||raw.contains("costumer invoice"))types.add("customer_invoice");
                }
            }
        }
        if(invoiceAlias("customer_invoice",types))types.remove("customer_invoice");
        types.addAll(PackingPhotos.BASE);return new JSONArray(orderedTypes(types));
    }
}
