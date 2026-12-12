package com.bmd.scanner;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Explicit physical inspections, bound to the accepted inputs they actually reviewed. */
final class GuidedChecks {
    static final String[] KEYS={"product_labels","document_order","signature_stamp","shipping_label","pouches","pallet_wrap","pallet_outside","pallet_stack"};
    static String stage(String key){
        if(key.equals("product_labels"))return "labels";
        if(key.equals("shipping_label")||key.equals("pouches")||key.startsWith("pallet_"))return "box";
        return "documents";
    }
    static String label(OrderDossier order,WorkflowText words,String key){
        if(key.equals("shipping_label"))return words.s("pack_labels");
        if(key.equals("pouches")){
            boolean eur=OrderRequirements.requiredTypes(order.data.optJSONArray("required")).contains("eur1");
            return words.s("pack_pouch")+(eur?"\n• "+words.s("pack_a4"):"");
        }
        return words.s("gc_check_"+key);
    }
    static String basis(OrderDossier order,String key)throws Exception{
        JSONObject basis=new JSONObject().put("customer",order.data.optString("customerId"));String stage=stage(key);
        {JSONArray accepted=new JSONArray(),phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);accepted.put(new JSONObject().put("id",p.optString("id")).put("accepted",p.has("accepted")?p.getJSONObject("accepted").optString("folder"):"").put("draft",p.has("draft")));}basis.put("phases",accepted).put("rows",order.data.getJSONArray("rows"));}
        if(!stage.equals("labels")){JSONArray evidence=new JSONArray(),items=order.data.getJSONArray("evidence");for(int i=0;i<items.length();i++){JSONObject item=items.getJSONObject(i);if(stage.equals("documents")&&OrderRequirements.photoEvidence(item.optString("type")))continue;evidence.put(new JSONObject().put("id",item.optString("id")).put("type",item.optString("type")).put("accepted",item.optJSONObject("accepted")).put("markConfirmed",key.equals("signature_stamp")?item.opt("markConfirmed"):null).put("drafts",item.optJSONArray("drafts")).put("pending",item.optJSONArray("pending")).put("na",item.optBoolean("notApplicable")));}basis.put("evidence",evidence).put("required",order.data.getJSONArray("required")).put("invoice",order.data.optString("invoiceNumber"));}
        if(stage.equals("box"))basis.put("packageCount",PackingPhotos.count(order.data))
                .put("pallet",order.data.optBoolean("pallet")).put("packingChecks",4);
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(basis.toString().getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b));return out.toString();
    }
    static boolean current(OrderDossier order,String key)throws Exception{JSONObject all=order.data.optJSONObject("guidedChecks"),check=all==null?null:all.optJSONObject(key);return check!=null&&check.optString("basis").equals(basis(order,key))&&!check.optString("reviewer").isEmpty();}
    private static boolean documentMarksReady(OrderDossier order)throws Exception{
        JSONObject customer=OrderRequirements.customerFor(CustomerIdentity.register(order.context),order.data);
        return OrderRequirements.marksReady(order.data,customer);
    }
    static void confirm(OrderDossier order,List<String> keys,String reviewer)throws Exception{
        if(keys.contains("signature_stamp")&&!documentMarksReady(order))throw new IllegalArgumentException("Missing document checks");
        if(reviewer.trim().isEmpty())throw new IllegalArgumentException("Reviewer");JSONObject all=order.data.optJSONObject("guidedChecks");if(all==null)all=new JSONObject();for(String key:keys){if(!Arrays.asList(KEYS).contains(key))throw new IllegalArgumentException("Check");all.put(key,new JSONObject().put("basis",basis(order,key)).put("reviewer",reviewer.trim()).put("time",System.currentTimeMillis()));}order.data.put("guidedChecks",all).put("operator",reviewer.trim());order.save(true,false);
    }
    static List<String> required(OrderDossier order){
        if(order.data.optBoolean("countOnly"))return Collections.singletonList("product_labels");
        List<String> keys=new ArrayList<>(Arrays.asList("document_order","signature_stamp"));
        if(order.data.optBoolean("pallet"))Collections.addAll(keys,"pallet_wrap","pallet_outside","pallet_stack","pouches");
        else Collections.addAll(keys,"shipping_label","pouches");
        return keys;
    }
    static boolean complete(OrderDossier order)throws Exception{for(String key:required(order))if(!current(order,key))return false;return order.data.optBoolean("countOnly")||documentMarksReady(order);}
    static String title(OrderDossier order,WorkflowText words){String date;if(order.displayDate().isEmpty())date=words.s("order_in_progress");else try{date=java.time.LocalDate.parse(order.displayDate()).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(Locale.forLanguageTag(words.language)));}catch(Exception legacy){date=java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT,Locale.forLanguageTag(words.language)).format(new Date(order.data.optLong("created")));}String invoice=order.data.optString("invoiceNumber");return date+" · "+(invoice.isEmpty()?words.s("gc_invoice_missing"):"Invoice "+invoice);}
    static void invoice(OrderDossier order,String number,String customerId,boolean replace,String reviewer,String evidenceId)throws Exception{
        String checked=DocumentIdentity.checkedNumber(number),old=order.data.optString("invoiceNumber");if(reviewer.trim().isEmpty()||!order.data.optString("customerId").equals(customerId)||(!old.isEmpty()&&!old.equals(checked)&&!replace))throw new IllegalArgumentException("Invoice ownership or replacement");
        JSONObject evidence=order.evidence(evidenceId);if(!"invoice".equals(evidence.optString("type"))||!evidence.has("accepted"))throw new IllegalArgumentException("Invoice original");
        JSONArray history=order.data.optJSONArray("invoiceHistory");if(history==null)history=new JSONArray();if(!old.isEmpty()&&!old.equals(checked))history.put(new JSONObject().put("number",old).put("evidenceId",order.data.optString("invoiceEvidenceId")).put("time",System.currentTimeMillis()));
        order.data.put("invoiceNumber",checked).put("invoiceEvidenceId",evidenceId).put("invoiceHistory",history).put("operator",reviewer.trim());order.save(true,false);
    }
}
