package com.bmd.scanner;

import java.util.*;
import org.json.*;

/** One photo of the paperwork, three exterior views and one view per additional package. */
final class PackingPhotos {
    static final List<String> BASE=Collections.unmodifiableList(Arrays.asList(
            "pack_inside","pack_top","pack_side_1","pack_side_2"));

    static boolean isPhoto(String type){return BASE.contains(type)||type.startsWith("pack_extra_");}
    static int count(JSONObject data){return Math.max(1,Math.min(999,data.optInt("packageCount",1)));}
    static List<String> slots(JSONObject data){
        List<String> result=new ArrayList<>(BASE);
        for(int i=2;i<=count(data);i++)result.add("pack_extra_"+i);
        return result;
    }

    static Set<String> required(JSONObject data)throws JSONException{
        Set<String> types=OrderRequirements.requiredTypes(data.getJSONArray("required"));
        if(!data.optBoolean("countOnly")&&(data.optBoolean("guided")||types.contains("pack_inside"))){
            types.remove("closed_box");
            types.remove("shipping_label");
            types.removeIf(PackingPhotos::isPhoto);
            types.addAll(slots(data));
        }
        return types;
    }

    static JSONObject find(JSONObject data,String type)throws JSONException{
        JSONArray items=data.getJSONArray("evidence");
        for(int i=items.length()-1;i>=0;i--){
            JSONObject item=items.getJSONObject(i);
            if(type.equals(item.optString("type")))return item;
        }
        return null;
    }

    static boolean captured(JSONObject item){
        if(item==null||item.optBoolean("notApplicable")||!item.has("accepted"))return false;
        JSONArray files=item.optJSONObject("accepted").optJSONArray("files");
        return files!=null&&files.length()>0&&files.optJSONObject(0).optString("mime").startsWith("image/")
                &&item.optJSONArray("drafts").length()==0
                &&(item.optJSONArray("pending")==null||item.optJSONArray("pending").length()==0);
    }

    static void setCount(OrderDossier order,int count)throws Exception{
        if(count<1||count>999)return;
        for(int i=count+1;i<=count(order.data);i++)
            if(captured(find(order.data,"pack_extra_"+i)))throw new IllegalArgumentException("Saved photo");
        order.data.put("packageCount",count);
        order.save(true,false);
    }

    static void updateDate(JSONObject data)throws JSONException{
        if(!data.optString("packingDate").isEmpty())return;
        for(String type:BASE.subList(1,4))if(!captured(find(data,type)))return;
        data.put("packingDate",java.time.LocalDate.now().toString());
    }
}
