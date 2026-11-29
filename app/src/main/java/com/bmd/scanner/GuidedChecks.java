package com.bmd.scanner;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Explicit physical inspections, bound to the accepted inputs they actually reviewed. */
final class GuidedChecks {
    static final String[] KEYS={"product_labels","document_order","signature_stamp","shipping_label","pouches"};
    static String stage(String key){if(key.equals("product_labels"))return "labels";if(key.equals("shipping_label")||key.equals("pouches"))return "box";return "documents";}
    static String basis(OrderDossier order,String key)throws Exception{
        JSONObject basis=new JSONObject().put("customer",order.data.optString("customerId"));String stage=stage(key);
        {JSONArray accepted=new JSONArray(),phases=order.data.getJSONArray("phases");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);accepted.put(new JSONObject().put("id",p.optString("id")).put("accepted",p.has("accepted")?p.getJSONObject("accepted").optString("folder"):"").put("draft",p.has("draft")));}basis.put("phases",accepted).put("rows",order.data.getJSONArray("rows"));}
        if(!stage.equals("labels")){JSONArray evidence=new JSONArray(),items=order.data.getJSONArray("evidence");for(int i=0;i<items.length();i++){JSONObject item=items.getJSONObject(i);if(stage.equals("documents")&&(item.optString("type").equals("closed_box")||item.optString("type").equals("shipping_label")))continue;evidence.put(new JSONObject().put("id",item.optString("id")).put("type",item.optString("type")).put("accepted",item.optJSONObject("accepted")).put("drafts",item.optJSONArray("drafts")).put("pending",item.optJSONArray("pending")).put("na",item.optBoolean("notApplicable")));}basis.put("evidence",evidence).put("required",order.data.getJSONArray("required")).put("invoice",order.data.optString("invoiceNumber"));}
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(basis.toString().getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b));return out.toString();
    }
    static boolean current(OrderDossier order,String key)throws Exception{JSONObject all=order.data.optJSONObject("guidedChecks"),check=all==null?null:all.optJSONObject(key);return check!=null&&check.optString("basis").equals(basis(order,key))&&!check.optString("reviewer").isEmpty();}
    static void confirm(OrderDossier order,List<String> keys,String reviewer)throws Exception{
        if(reviewer.trim().isEmpty())throw new IllegalArgumentException("Reviewer");JSONObject all=order.data.optJSONObject("guidedChecks");if(all==null)all=new JSONObject();for(String key:keys){if(!Arrays.asList(KEYS).contains(key))throw new IllegalArgumentException("Check");all.put(key,new JSONObject().put("basis",basis(order,key)).put("reviewer",reviewer.trim()).put("time",System.currentTimeMillis()));}order.data.put("guidedChecks",all).put("operator",reviewer.trim());order.save(true,false);
    }
    static List<String> required(OrderDossier order){return order.data.optBoolean("countOnly")?Collections.singletonList("product_labels"):Arrays.asList(KEYS);}
    static boolean complete(OrderDossier order)throws Exception{for(String key:required(order))if(!current(order,key))return false;return true;}
    static String title(OrderDossier order,WorkflowText words){String date;try{date=java.time.LocalDate.parse(order.data.getString("createdDate")).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(Locale.forLanguageTag(words.language)));}catch(Exception legacy){date=java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT,Locale.forLanguageTag(words.language)).format(new Date(order.data.optLong("created")));}String invoice=order.data.optString("invoiceNumber");return date+" · "+(invoice.isEmpty()?words.s("gc_invoice_missing"):"Invoice "+invoice);}
    static void invoice(OrderDossier order,String number,String customerId,boolean replace,String reviewer,String evidenceId)throws Exception{
        String checked=DocumentIdentity.checkedNumber(number),old=order.data.optString("invoiceNumber");if(reviewer.trim().isEmpty()||!order.data.optString("customerId").equals(customerId)||(!old.isEmpty()&&!old.equals(checked)&&!replace))throw new IllegalArgumentException("Invoice ownership or replacement");
        JSONObject evidence=order.evidence(evidenceId);if(!"invoice".equals(evidence.optString("type"))||!evidence.has("accepted"))throw new IllegalArgumentException("Invoice original");
        JSONArray history=order.data.optJSONArray("invoiceHistory");if(history==null)history=new JSONArray();if(!old.isEmpty()&&!old.equals(checked))history.put(new JSONObject().put("number",old).put("evidenceId",order.data.optString("invoiceEvidenceId")).put("time",System.currentTimeMillis()));
        order.data.put("invoiceNumber",checked).put("invoiceEvidenceId",evidenceId).put("invoiceHistory",history).put("operator",reviewer.trim());order.save(true,false);
    }
}
