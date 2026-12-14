package com.bmd.scanner;

import java.util.*;
import java.util.regex.*;

/** Session counts. Repeated frames are observations, not new units. */
final class StockLedger {
    private final boolean singleBox;
    StockLedger(){this(false);}
    StockLedger(boolean singleBox){this.singleBox=singleBox;}
    private static final Pattern ARTICLE=Pattern.compile("(?i)^(?:BMD[ :_-]+)?(PRO\\d{4})(?:[ \\t;,\\x1d]+(?:LOT[ :=]+)?([\\w./-]{1,20}))?$");
    private static final Pattern SERIAL=Pattern.compile("(?:\\(21\\)|\\x1d21|^01\\d{14}(?:17\\d{6})?21)([^()\\x1d]{1,20})");
    private static final Pattern GTIN=Pattern.compile("\\d87206342\\d{5}");

    static final class Row {
        final String article,gtin,lot,expiry;
        int quantity;
        Row(String a,String g,String l,String e){article=a;gtin=g;lot=l;expiry=e;}
        String label(){return article.isEmpty()?gtin:article;}
        String key(){return String.join("\u001f",article,gtin,lot,expiry);}
    }
    static Row identify(String value){
        String raw=value.trim();
        Matcher article=ARTICLE.matcher(raw);
        if(article.matches())return new Row(article.group(1).toUpperCase(Locale.ROOT),"",
                article.group(2)==null?"":article.group(2),"");
        if(raw.matches("\\d{13,14}"))raw="01"+(raw.length()==13?"0":"")+raw;
        if(!raw.matches("(?s)^(?:\\](?:d2|C1|Q3))?(?:01\\d{14}|\\(01\\)\\d{14}).*"))return null;
        LotData data=LotData.parse(raw);
        if(!GTIN.matcher(data.gtin).matches())return null;
        int sum=0;
        for(int i=0;i<14;i++)sum+=(data.gtin.charAt(i)-'0')*(i%2==0?3:1);
        if(sum%10!=0)return null;
        return new Row(PicklistJob.article(raw),data.gtin,data.lot,data.expiry);
    }
    final Map<String,Row> rows=new LinkedHashMap<>();
    final Set<String> serials=new HashSet<>();
    private final Map<String,Integer> visible=new HashMap<>();
    private final Map<String,Long> absent=new HashMap<>();
    int total;
    // Only re-arm after consecutive empty frames, never because a dialog paused the camera.
    GenericCode observe(List<GenericCode> codes,long now){
        Map<String,Integer> seen=new HashMap<>();
        GenericCode other=null;
        for(GenericCode code:codes){
            Row item=identify(code.value);
            if(item==null){
                String key="other:"+code.value;
                if(other==null&&!visible.containsKey(key))other=code;
                if(code==other||visible.containsKey(key))seen.put(key,1);
                continue;
            }
            String key=item.key();
            Matcher serial=SERIAL.matcher(code.value);
            if(!item.gtin.isEmpty()&&serial.find()){
                if(!serials.add(item.gtin+":"+serial.group(1)))continue;
            }else{
                int copies=seen.getOrDefault(key,0)+1;
                seen.put(key,copies);
                if(copies<=visible.getOrDefault(key,0))continue;
            }
            rows.computeIfAbsent(key,k->item).quantity++;
            total++;
        }
        for(String key:new ArrayList<>(visible.keySet())){
            if(seen.containsKey(key))absent.remove(key);
            else if((!singleBox||key.startsWith("other:"))&&now-absent.computeIfAbsent(key,k->now)>=1250){
                visible.remove(key);
                absent.remove(key);
            }
        }
        for(String key:seen.keySet())visible.put(key,Math.max(visible.getOrDefault(key,0),seen.get(key)));
        return other;
    }
    static String appPackage(String value){
        if(value.matches("content://com[.]android[.]calendar/time/[0-9]{13}"))return "com.android.calendar";
        if(value.matches("spotify:(track|album|artist|playlist):[A-Za-z0-9]{22}|https://open\\.spotify\\.com/(track|album|artist|playlist)/[A-Za-z0-9]{22}"))return "com.spotify.music";
        if(value.matches("market://details\\?id=[a-zA-Z0-9_.]+|https://play\\.google\\.com/store/apps/details\\?id=[a-zA-Z0-9_.]+"))return "com.android.vending";
        if(value.matches("(?:vnd.youtube:|https://(?:www\\.)?youtube\\.com/watch\\?v=|https://youtu\\.be/)[A-Za-z0-9_-]{11}"))return "com.google.android.youtube";
        if(value.matches("geo:-?[0-9.]+,-?[0-9.]+(?:\\?z=[0-9]{1,2})?"))return "com.google.android.apps.maps";
        if(value.matches("https://wa\\.me/[0-9]{6,15}"))return "com.whatsapp";
        if(value.matches("https://t\\.me/[A-Za-z0-9_]{5,32}"))return "org.telegram.messenger";
        return null;
    }
    ArrayList<String> keys(){return new ArrayList<>(visible.keySet());}
    int[] copies(){return visible.values().stream().mapToInt(Integer::intValue).toArray();}
    void restoreVisible(List<String> keys,int[] counts){
        if(keys!=null&&counts!=null)for(int i=0;i<keys.size();i++)visible.put(keys.get(i),counts[i]);
    }
    // Each accepted exposure represents a new physical batch. Keep serials unique
    // across batches, but allow identical unnumbered packages in different boxes.
    StockLedger previewBatch(List<GenericCode> codes){
        StockLedger batch=new StockLedger(true);
        batch.serials.addAll(serials);
        batch.observe(codes,0);
        return batch;
    }
    void appendBatch(StockLedger batch){
        for(Row r:batch.rows.values()){
            Row dest=rows.computeIfAbsent(r.key(),k->new Row(r.article,r.gtin,r.lot,r.expiry));
            dest.quantity+=r.quantity;
            total+=r.quantity;
        }
        serials.addAll(batch.serials);
    }
    String csv(){
        StringBuilder out=new StringBuilder();
        for(Row r:rows.values()){
            if(r.gtin.isEmpty())continue;
            for(int i=0;i<r.quantity;i++)out.append(r.gtin).append("\r\n");
        }
        return out.toString();
    }
}


