package com.bmd.scanner;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** A self-contained, PC-readable snapshot with verified original evidence and no phone paths. */
final class OrderBundle {
    final File directory,zip;final JSONObject manifest;final String digest;final int revision;
    private OrderBundle(File directory,File zip,JSONObject manifest,String digest,int revision){this.directory=directory;this.zip=zip;this.manifest=manifest;this.digest=digest;this.revision=revision;}
    static OrderBundle prepare(Context c,OrderDossier order,WorkflowText text)throws Exception{
        if(!order.data.optBoolean("countConfirmed")||!order.canConfirmCount()||!order.evidenceComplete())throw new IOException("Order incomplete");
        int revision=order.data.getInt("revision");File dir=new File(new File(c.getCacheDir(),"exports"),"order-"+UUID.randomUUID());if(!dir.mkdirs())throw new IOException();
        LinkedHashMap<String,JSONObject> originals=new LinkedHashMap<>();JSONArray phases=order.data.getJSONArray("phases");
        for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);collect(originals,p.getJSONObject("accepted"));JSONArray history=p.getJSONArray("history");for(int j=0;j<history.length();j++)collect(originals,history.getJSONObject(j));}
        if(order.data.has("picklist"))collect(originals,order.data.getJSONObject("picklist"));JSONArray oldLists=order.data.optJSONArray("picklistHistory");if(oldLists!=null)for(int i=0;i<oldLists.length();i++)collect(originals,oldLists.getJSONObject(i));
        JSONArray es=order.data.getJSONArray("evidence");for(int i=0;i<es.length();i++){JSONObject item=es.getJSONObject(i);if(item.has("accepted"))collect(originals,item.getJSONObject("accepted"));JSONArray history=item.getJSONArray("history");for(int j=0;j<history.length();j++)collect(originals,history.getJSONObject(j));}
        for(JSONObject info:originals.values()){order.verify(info);File to=safe(dir,info.getString("path"));to.getParentFile().mkdirs();OrderDossier.copy(order.child(info.getString("path")),to);}
        JSONObject snapshot=new JSONObject(order.data.toString());snapshot.remove("transfer");snapshot.remove("legacyOrigin");snapshot.remove("generation");
        write(dir,"Controle/order.json",snapshot.toString(2));
        WorkflowCounts tally=order.counts();Map<String,Integer> expected=PicklistData.expected(order.rows()),observed=tally.totals();Set<String> keys=new LinkedHashSet<>(expected.keySet());keys.addAll(observed.keySet());StringBuilder csv=new StringBuilder("Article,Lot,Expiry,Expected,Observed\r\n");
        for(String key:keys){String[] parts=key.split("\\|",-1);csv.append(WorkflowCounts.csv(parts[0])).append(',').append(WorkflowCounts.csv(parts[1])).append(',').append(WorkflowCounts.csv(parts[2])).append(',').append(expected.containsKey(key)?expected.get(key):"").append(',').append(observed.getOrDefault(key,0)).append("\r\n");}if(tally.unknown()>0)csv.append("UNKNOWN,,,0,").append(tally.unknown()).append("\r\n");write(dir,"Controle/telling.csv","\ufeff"+csv);
        StringBuilder html=new StringBuilder("<!doctype html><meta charset='utf-8'><meta name='viewport' content='width=device-width'><style>body{font:18px system-ui;max-width:1000px;margin:35px auto;padding:20px;color:#123}table{border-collapse:collapse;width:100%}td,th{padding:10px;border:1px solid #abc;text-align:left}a{overflow-wrap:anywhere}li{margin:10px 0}</style>");
        html.append("<h1>").append(escape(text.s("wf_dossier"))).append(" · ").append(escape(order.data.getString("reference"))).append("</h1><p>").append(escape(order.data.optString("customerName"))).append("</p><p>").append(escape(text.s("wf_count"))).append(": ").append(tally.count()).append(" · ").append(escape(text.s(order.rows().isEmpty()?"wf_counted_no_list":"wf_count_confirmed"))).append("</p><table><tr><th>"+escape(text.s("pl_article"))+"</th><th>"+escape(text.s("pl_lot"))+"</th><th>"+escape(text.s("pl_expiry"))+"</th><th>"+escape(text.s("pl_quantity"))+"</th><th>"+escape(text.s("wf_count"))+"</th></tr>");
        for(String key:keys){String[] p=key.split("\\|",-1);html.append("<tr><td>").append(escape(p[0])).append("</td><td>").append(escape(p[1])).append("</td><td>").append(escape(p[2])).append("</td><td>").append(expected.containsKey(key)?expected.get(key):"—").append("</td><td>").append(observed.getOrDefault(key,0)).append("</td></tr>");}html.append("</table><h2>").append(escape(text.s("wf_phases"))).append("</h2>");
        for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i),a=p.getJSONObject("accepted");html.append("<h3>").append(escape(text.s("wf_phase"))).append(' ').append(i+1).append(" · ").append(a.getInt("count")).append("</h3><p>").append(escape(a.optString("reviewer"))).append(" · ").append(new java.util.Date(a.getLong("time"))).append("</p>");}
        html.append("<h2>").append(escape(text.s("wf_originals"))).append("</h2><ul>");for(String path:originals.keySet())html.append("<li><a href='../").append(escape(path)).append("'>").append(escape(path)).append("</a></li>");html.append("</ul><p><a href='../pc-controle.html'>").append(escape(text.s("wf_verify_pc"))).append("</a></p>");write(dir,"Controle/overzicht.html",html.toString());
        JSONObject ui=new JSONObject();for(String key:new String[]{"wf_verify_pc","wf_choose_folder","wf_reviewer","wf_check_files","wf_files_verified","wf_receipt","wf_error","wf_order","wf_reference","wf_pc_help"})ui.put(key,text.s(key));JSONObject config=new JSONObject().put("id",order.data.getString("id")).put("revision",revision).put("reference",order.data.getString("reference")).put("ui",ui).put("language",text.language);
        String template;try(InputStream in=c.getAssets().open("order-pc-check.html")){template=new String(OrderDossier.read(in,1_000_000),StandardCharsets.UTF_8);}write(dir,"pc-controle.html",template.replace("/*BMD_ORDER_CONFIG*/null",config.toString().replace("<","\\u003c")));
        JSONArray files=new JSONArray();listFiles(dir,dir,files);JSONObject manifest=new JSONObject().put("schema",1).put("orderId",order.data.getString("id")).put("reference",order.data.getString("reference")).put("revision",revision).put("files",files);write(dir,"manifest.json",manifest.toString(2));String digest=OrderDossier.sha(new File(dir,"manifest.json"));
        if(OrderDossier.load(c,order.data.getString("id")).data.getInt("revision")!=revision)throw new IOException("Order changed during export");File zip=new File(dir.getParentFile(),"BMD-Order-"+safeName(order.data.getString("reference"))+"-r"+revision+"-"+order.data.getString("id").substring(0,8)+".zip");
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){for(int i=0;i<files.length();i++)zip(out,dir,files.getJSONObject(i).getString("path"));zip(out,dir,"manifest.json");}return new OrderBundle(dir,zip,manifest,digest,revision);
    }
    static void collect(Map<String,JSONObject> entries,JSONObject item)throws Exception{JSONArray files=item.getJSONArray("files");for(int i=0;i<files.length();i++){JSONObject file=files.getJSONObject(i);String key=file.getString("path");if(entries.containsKey(key)&&!entries.get(key).getString("sha256").equals(file.getString("sha256")))throw new IOException("Conflicting evidence");entries.put(key,file);}}
    static File safe(File root,String path)throws IOException{File f=new File(root,path).getCanonicalFile();if(!f.getPath().startsWith(root.getCanonicalPath()+File.separator))throw new IOException("Path");return f;}
    static void write(File dir,String path,String value)throws Exception{File file=safe(dir,path);file.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(file)){out.write(value.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}}
    static void listFiles(File root,File dir,JSONArray result)throws Exception{File[] files=dir.listFiles();if(files==null)throw new IOException();Arrays.sort(files,Comparator.comparing(File::getName));for(File file:files)if(file.isDirectory())listFiles(root,file,result);else result.put(OrderDossier.fileInfo(file,root.toPath().relativize(file.toPath()).toString().replace('\\','/')));}
    static void zip(ZipOutputStream zip,File root,String name)throws Exception{zip.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(safe(root,name))){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)zip.write(b,0,n);}zip.closeEntry();}
    static String safeName(String name){String s=name.replaceAll("[^\\p{L}\\p{N}._-]","_");return s.substring(0,Math.min(70,s.length()));}
    static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("'","&#39;").replace("\"","&quot;");}
}
