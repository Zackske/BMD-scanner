package com.bmd.scanner;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;

/** Private local journal. Accepted captures are immutable; only the dossier pointer changes. */
final class OrderDossier {
    static final Object LOCK=new Object();
    final Context context;final File directory;JSONObject data;private int generation;
    private OrderDossier(Context context,File directory,JSONObject data){this.context=context.getApplicationContext();this.directory=directory;this.data=data;generation=data.optInt("generation");}
    static File root(Context c){return new File(c.getNoBackupFilesDir(),"orders");}
    static OrderDossier create(Context c,String customerId,String customerCode,String customerName,String reference,JSONArray required)throws Exception{
        String id=UUID.randomUUID().toString();File dir=new File(root(c),id);if(!dir.mkdirs())throw new IOException("Order folder");
        JSONObject data=new JSONObject().put("schema",1).put("id",id).put("customerId",customerId).put("customerCode",customerCode).put("customerName",customerName).put("reference",reference.trim().isEmpty()?"BMD-"+System.currentTimeMillis():reference.trim()).put("created",System.currentTimeMillis()).put("createdDate",java.time.LocalDate.now().toString()).put("revision",0).put("generation",0).put("countConfirmed",false).put("phases",new JSONArray()).put("evidence",new JSONArray()).put("required",required).put("rows",new JSONArray()).put("gtinArticles",new JSONObject()).put("operator","").put("transfer",new JSONObject().put("status","pending"));
        OrderDossier order=new OrderDossier(c,dir,data);order.save(true,true);return order;
    }
    static OrderDossier load(Context c,String id)throws Exception{
        if(id==null||!id.matches("[a-f0-9-]{36}"))throw new IOException("Order identity");File dir=new File(root(c),id).getCanonicalFile();
        if(!root(c).getCanonicalFile().equals(dir.getParentFile()))throw new IOException("Order path");JSONObject data;
        synchronized(LOCK){try(InputStream input=new AtomicFile(new File(dir,"order.json")).openRead()){data=new JSONObject(new String(read(input,8_000_000),StandardCharsets.UTF_8));}}
        if(data.getInt("schema")!=1||!id.equals(data.getString("id")))throw new IOException("Order schema");return new OrderDossier(c,dir,data);
    }
    static List<OrderDossier> list(Context c,String customerId)throws Exception{
        List<OrderDossier> result=new ArrayList<>();File[] dirs=root(c).listFiles();if(dirs==null)return result;
        Set<String> owners=customerId==null?Collections.emptySet():CustomerIdentity.historyIds(c,customerId);
        for(File dir:dirs)if(dir.isDirectory())try{OrderDossier order=load(c,dir.getName());if(customerId==null||owners.contains(order.data.optString("customerId")))result.add(order);}catch(Exception damagedRecord){/* Keep all original files; one damaged draft must not hide other orders. */}
        result.sort((a,b)->Long.compare(b.data.optLong("updated"),a.data.optLong("updated")));return result;
    }
    boolean inHistory(){return data.optInt("archivedRevision",-1)==data.optInt("revision");}
    String displayDate(){return data.optString("packingDate",data.has("picklist")?"":data.optString("createdDate"));}
    boolean readyToArchive()throws Exception{
        return !data.optString("customerId").isEmpty()&&data.has("picklist")&&data.optBoolean("countConfirmed")
                &&canConfirmCount()&&evidenceComplete()&&GuidedChecks.complete(this);
    }

    static List<String> unavailable(Context c){List<String> result=new ArrayList<>();File[] dirs=root(c).listFiles();if(dirs!=null)for(File dir:dirs)if(dir.isDirectory())try{load(c,dir.getName());}catch(Exception damaged){File[] contents=dir.listFiles();if(contents!=null&&contents.length>0)result.add(dir.getName());}return result;}
    void save(boolean changed,boolean recount)throws Exception{synchronized(LOCK){
        AtomicFile target=new AtomicFile(new File(directory,"order.json"));if(target.getBaseFile().exists()){try(InputStream in=target.openRead()){JSONObject current=new JSONObject(new String(read(in,8_000_000),StandardCharsets.UTF_8));if(current.optInt("generation")!=generation)throw new IOException("Order changed; reopen");}}
        if(changed){data.put("revision",data.optInt("revision")+1);data.put("transfer",new JSONObject().put("status","pending"));}if(recount)data.put("countConfirmed",false);
        data.put("updated",System.currentTimeMillis()).put("generation",generation+1);FileOutputStream out=target.startWrite();try{out.write(data.toString(2).getBytes(StandardCharsets.UTF_8));target.finishWrite(out);generation++;}catch(Exception e){target.failWrite(out);throw e;}
    }}
    JSONObject phase(String id)throws Exception{JSONArray phases=data.getJSONArray("phases");for(int i=0;i<phases.length();i++)if(phases.getJSONObject(i).getString("id").equals(id))return phases.getJSONObject(i);throw new IOException("Phase");}
    String newPhase(String mode)throws Exception{
        if(!mode.equals("box")&&!mode.equals("stack"))throw new IllegalArgumentException();String id=UUID.randomUUID().toString();data.getJSONArray("phases").put(new JSONObject().put("id",id).put("mode",mode).put("history",new JSONArray()));save(true,true);return id;
    }
    static void bindDraft(Context c,String orderId,String phaseId,File draft)throws Exception{synchronized(LOCK){
        File path=draft.getCanonicalFile();if(!new File(c.getFilesDir(),"boxes").getCanonicalFile().equals(path.getParentFile()))throw new IOException("Draft path");OrderDossier o=load(c,orderId);JSONObject phase=o.phase(phaseId);if(!path.getPath().equals(phase.optString("draft"))){phase.put("draft",path.getPath());o.save(true,true);}
    }}
    void discardDraft(String phaseId)throws Exception{JSONObject p=phase(phaseId);p.remove("draft");if(!p.has("accepted")){JSONArray next=new JSONArray(),phases=data.getJSONArray("phases");for(int i=0;i<phases.length();i++)if(!phases.getJSONObject(i).getString("id").equals(phaseId))next.put(phases.getJSONObject(i));data.put("phases",next);}save(true,true);}
    void confirmPhase(String phaseId,File draft,String operator)throws Exception{
        if(operator.trim().isEmpty())throw new IOException("Reviewer");JSONObject p=phase(phaseId);if(!draft.getCanonicalPath().equals(new File(p.getString("draft")).getCanonicalPath()))throw new IOException("Draft ownership");
        JSONObject session=new JSONObject(new String(Files.readAllBytes(new File(draft,"session.json").toPath()),StandardCharsets.UTF_8));
        if(!data.getString("id").equals(session.optString("orderDossierId"))||!phaseId.equals(session.optString("orderPhaseId"))||!session.optBoolean("complete")||!session.optBoolean("reviewed")||session.getJSONArray("products").length()<1)throw new IOException("Phase incomplete");
        String mode=session.optString("flowMode");if(!mode.equals("box")&&!mode.equals("stack"))throw new IOException("Phase mode");
        JSONArray shots=session.getJSONArray("shots");if(shots.length()<(mode.equals("box")?4:1))throw new IOException("Missing photos");File ref=new File(draft,session.getString("referenceImage"));if(!ref.isFile())throw new IOException("Overview");
        String relative="Scanfases/"+phaseId+"/"+UUID.randomUUID();File target=child(relative);if(!target.mkdirs())throw new IOException("Capture folder");JSONArray files=new JSONArray();
        Set<String> names=new LinkedHashSet<>();names.add("session.json");names.add(session.getString("referenceImage"));for(int i=0;i<shots.length();i++)names.add(shots.getJSONObject(i).getString("file"));
        if(mode.equals("box")){if(!session.optBoolean("markerAcknowledged"))throw new IOException("Marker acknowledgement");Set<String> markers=new HashSet<>();JSONArray ms=session.getJSONArray("markers");for(int i=0;i<ms.length();i++)markers.add(ms.getJSONObject(i).getString("value"));if(!markers.containsAll(Arrays.asList("BMD-BOX-A","BMD-BOX-B","BMD-BOX-C","BMD-BOX-D")))throw new IOException("Overview markers");}
        for(String name:names){if(!name.matches("[A-Za-z0-9._-]{1,200}")||name.equals(".")||name.equals(".."))throw new IOException("Capture name");File f=new File(draft,name);if(!f.isFile())throw new IOException("Capture missing");File copied=new File(target,name);copy(f,copied);files.put(fileInfo(copied,relative+"/"+name));}
        for(int i=0;i<shots.length();i++)if(!new File(target,shots.getJSONObject(i).getString("file")).isFile())throw new IOException("Missing accepted image");
        if(data.has("picklist"))writePhaseReports(target,relative,session,operator.trim(),files);
        JSONObject accepted=new JSONObject().put("folder",relative).put("mode",mode).put("count",session.getJSONArray("products").length()).put("time",System.currentTimeMillis()).put("reviewer",operator.trim()).put("files",files).put("session",session);
        if(p.has("accepted"))p.getJSONArray("history").put(p.getJSONObject("accepted"));p.put("accepted",accepted).put("mode",mode);p.remove("draft");data.put("operator",operator.trim());save(true,true);
    }

    private void writePhaseReports(File target,String relative,JSONObject session,String reviewer,JSONArray files)throws Exception{
        JSONArray products=session.getJSONArray("products"),items=session.getJSONArray("items");
        Map<Integer,String> values=new HashMap<>();
        for(int i=0;i<items.length();i++){
            JSONObject item=items.getJSONObject(i);
            if(!item.optBoolean("deleted"))values.put(item.getInt("id"),item.getString("value"));
        }
        StringBuilder csv=new StringBuilder("Product,Lot,Code\r\n");
        List<String> report=new ArrayList<>(Arrays.asList("BMD · Picklist Control",
                data.optString("reference")+" · "+displayDate(),data.optString("customerName"),
                "Reviewed by "+reviewer+" · "+products.length()+" products"));
        for(int i=0;i<products.length();i++){
            JSONObject product=products.getJSONObject(i);
            JSONArray ids=product.getJSONArray("ids");
            List<String> codes=new ArrayList<>();
            for(int j=0;j<ids.length();j++){
                String value=values.get(ids.getInt(j));
                if(value!=null)codes.add(value);
            }
            String lot=product.optString("lot"),code=String.join(" | ",codes);
            csv.append(i+1).append(',').append(WorkflowCounts.csv(lot)).append(',').append(WorkflowCounts.csv(code)).append("\r\n");
            report.add((i+1)+"   |   "+lot+"   |   "+code);
        }
        File csvFile=new File(target,"picklist-control.csv"),pdfFile=new File(target,"picklist-control.pdf");
        Files.write(csvFile.toPath(),csv.toString().getBytes(StandardCharsets.UTF_8));
        Files.write(pdfFile.toPath(),DocumentExporter.pdf(report));
        files.put(fileInfo(csvFile,relative+"/"+csvFile.getName()));
        files.put(fileInfo(pdfFile,relative+"/"+pdfFile.getName()));
    }
    WorkflowCounts counts()throws Exception{return counts(false);}
    WorkflowCounts pickingCounts()throws Exception{return counts(true);}
    private WorkflowCounts counts(boolean picking)throws Exception{
        WorkflowCounts result=new WorkflowCounts();JSONArray phases=data.getJSONArray("phases");for(int n=0;n<phases.length();n++){JSONObject phase=phases.getJSONObject(n);boolean pickingPhase=data.optBoolean("separatePicking")&&"stack".equals(phase.optString("mode"));if(!phase.has("accepted")||pickingPhase!=picking)continue;JSONObject s=phase.getJSONObject("accepted").getJSONObject("session");JSONArray ps=s.getJSONArray("products"),items=s.getJSONArray("items");Map<String,Integer> lines=new LinkedHashMap<>();int unknown=0;
            for(int j=0;j<ps.length();j++){JSONObject product=ps.getJSONObject(j);String article="",gtin="",expiry="",lot=product.optString("lot");boolean uncertain=product.optBoolean("conflict");JSONArray ids=product.getJSONArray("ids");
                for(int k=0;k<items.length();k++){JSONObject item=items.getJSONObject(k);boolean use=false;for(int z=0;z<ids.length();z++)if(ids.getInt(z)==item.getInt("id"))use=true;if(!use||item.optBoolean("deleted"))continue;String raw=item.getString("value");LotData parsed=LotData.parse(raw);if(!parsed.gtin.isEmpty()){if(!gtin.isEmpty()&&!gtin.equals(parsed.gtin))uncertain=true;gtin=parsed.gtin;}if(!parsed.expiry.isEmpty()){if(!expiry.isEmpty()&&!expiry.equals(parsed.expiry))uncertain=true;expiry=parsed.expiry;}String a=PicklistJob.article(raw);if(!a.isEmpty()){if(!article.isEmpty()&&!article.equals(a))uncertain=true;article=a;}}
                if(article.isEmpty())article=data.getJSONObject("gtinArticles").optString(gtin);String key=article+"|"+lot+"|"+PicklistData.date(expiry);if(uncertain||article.isEmpty()||lot.isEmpty()||PicklistData.date(expiry).isEmpty())unknown++;else lines.put(key,lines.getOrDefault(key,0)+1);
            }result.confirm(phase.getString("id"),new WorkflowCounts.Phase(lines,ps.length(),unknown));
        }return result;
    }
    List<PicklistData.Row> rows()throws Exception{List<PicklistData.Row> result=new ArrayList<>();JSONArray rows=data.getJSONArray("rows");for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);result.add(new PicklistData.Row(r.getString("article"),r.getString("lot"),r.getString("expiry"),r.getInt("quantity"),r.optBoolean("manual"),r.optBoolean("undated")));}return result;}
    boolean pendingDraft()throws Exception{JSONArray ps=data.getJSONArray("phases");for(int i=0;i<ps.length();i++)if(ps.getJSONObject(i).has("draft")||!ps.getJSONObject(i).has("accepted"))return true;return false;}
    boolean canConfirmCount()throws Exception{
        WorkflowCounts counts=counts();
        if(pendingDraft()||counts.count()==0)return false;
        List<PicklistData.Row> rows=rows();
        if(rows.isEmpty())return !data.optBoolean("separatePicking");
        Map<String,Integer> expected=PicklistData.expected(rows);
        return counts.matches(expected)&&(!data.optBoolean("separatePicking")||pickingCounts().matches(expected));
    }
    void confirmCount(String reviewer)throws Exception{if(reviewer.trim().isEmpty()||!canConfirmCount())throw new IOException("Count incomplete");data.put("countConfirmed",true).put("operator",reviewer.trim());save(true,false);}
    void attachPicklist(PicklistJob job,String reviewer)throws Exception{
        if(reviewer.trim().isEmpty())throw new IOException("Picklist reviewer");
        if(job.rows.isEmpty())throw new IOException("Picklist rows");JSONArray rows=new JSONArray();for(PicklistData.Row r:job.rows)rows.put(new JSONObject().put("article",r.article).put("lot",r.lot).put("expiry",r.expiry).put("undated",r.expiry.isEmpty()).put("quantity",r.quantity).put("manual",r.manual));
        if(!job.order.isEmpty()&&!data.getString("reference").startsWith("BMD-")&&!data.getString("reference").equalsIgnoreCase(job.order))throw new IOException("Wrong picklist order");
        String rel="Documenten/picklist/"+UUID.randomUUID();File dir=child(rel);if(!dir.mkdirs())throw new IOException();JSONArray files=new JSONArray();for(File f:Objects.requireNonNull(job.directory.listFiles()))if(f.isFile()&&(f.getName().startsWith("source-")||f.getName().startsWith("page-"))){File target=new File(dir,f.getName());copy(f,target);files.put(fileInfo(target,rel+"/"+f.getName()));}
        if(!data.optBoolean("guided")&&!data.has("packingDate")&&!job.scannedDate.isEmpty())data.put("packingDate",java.time.LocalDate.parse(job.scannedDate).toString());
        JSONObject picklist=new JSONObject().put("files",files).put("rows",rows).put("time",System.currentTimeMillis()).put("reviewer",reviewer.trim()).put("sourceReference",job.order).put("referenceCheckedManually",job.order.isEmpty());if(data.has("picklist")){JSONArray history=data.optJSONArray("picklistHistory");if(history==null)history=new JSONArray();history.put(data.getJSONObject("picklist"));data.put("picklistHistory",history);}data.put("picklist",picklist).put("rows",rows).put("operator",reviewer.trim());if(data.optBoolean("countOnly")){data.put("countOnly",false);JSONArray required=data.optJSONArray("customerRequired");if(required!=null)data.put("required",required);}if(data.optString("reference").startsWith("BMD-")&&!job.order.isEmpty())data.put("reference",job.order);save(true,true);
    }
    JSONObject evidence(String id)throws Exception{JSONArray es=data.getJSONArray("evidence");for(int i=0;i<es.length();i++)if(es.getJSONObject(i).getString("id").equals(id))return es.getJSONObject(i);throw new IOException("Evidence");}
    String newEvidence(String type,String phaseId)throws Exception{String id=UUID.randomUUID().toString();if(!phaseId.isEmpty())phase(phaseId);data.getJSONArray("evidence").put(new JSONObject().put("id",id).put("type",type).put("phaseId",phaseId).put("drafts",new JSONArray()).put("history",new JSONArray()));save(true,false);return id;}
    void addEvidenceFile(String id,InputStream input,String extension,String mime)throws Exception{addEvidenceFile(id,input,extension,mime,null);}
    private void addEvidenceFile(String id,InputStream input,String extension,String mime,String importId)throws Exception{
        JSONObject item=evidence(id);String rel="Documenten/"+id+"/"+UUID.randomUUID()+extension;File file=child(rel);file.getParentFile().mkdirs();
        try(FileOutputStream out=new FileOutputStream(file)){byte[] buffer=new byte[65536];int n;long bytes=0;while((n=input.read(buffer))!=-1){bytes+=n;if(bytes>100_000_000)throw new IOException("File limit");out.write(buffer,0,n);}if(bytes==0)throw new IOException("Empty file");out.getFD().sync();}validateDocument(file,mime);
        JSONObject info=fileInfo(file,rel).put("mime",mime);if(importId!=null){info.put("importId",importId);JSONArray pending=item.optJSONArray("pending"),remaining=new JSONArray();if(pending!=null)for(int i=0;i<pending.length();i++)if(!importId.equals(pending.getJSONObject(i).optString("id")))remaining.put(pending.getJSONObject(i));item.put("pending",remaining);}item.getJSONArray("drafts").put(info);
        item.remove("notApplicable");
        if ("closed_box".equals(item.optString("type")) && mime.startsWith("image/") && !data.has("packingDate")) {
            int photos=0;
            JSONArray items=data.getJSONArray("evidence");
            for(int i=0;i<items.length();i++){
                JSONObject entry=items.getJSONObject(i);
                if(!"closed_box".equals(entry.optString("type")) || entry.optBoolean("notApplicable")) continue;
                JSONArray files=entry.getJSONArray("drafts");
                if(files.length()==0 && entry.has("accepted")) files=entry.getJSONObject("accepted").getJSONArray("files");
                for(int j=0;j<files.length();j++){
                    if(files.getJSONObject(j).optString("mime").startsWith("image/")) photos++;
                }
            }
            if(photos>=3) data.put("packingDate",java.time.LocalDate.now().toString());
        }
        save(true,false);
    }
    void confirmEvidence(String id,String reviewer)throws Exception{
        confirmEvidence(id,reviewer,"");
    }
    void confirmEvidence(String id,String reviewer,String confirmedMarks)throws Exception{
        JSONObject item=evidence(id);JSONArray drafts=item.getJSONArray("drafts");if(drafts.length()==0||reviewer.trim().isEmpty()||(item.optJSONArray("pending")!=null&&item.getJSONArray("pending").length()>0))throw new IOException("Evidence incomplete");for(int i=0;i<drafts.length();i++)verify(drafts.getJSONObject(i));
        // A replacement must never inherit the checks of the previous original.
        if(confirmedMarks.isEmpty())item.remove("markConfirmed");
        else item.put("markConfirmed",confirmedMarks);
        if(item.has("accepted"))item.getJSONArray("history").put(item.getJSONObject("accepted"));item.put("accepted",new JSONObject().put("files",new JSONArray(drafts.toString())).put("time",System.currentTimeMillis()).put("reviewer",reviewer.trim()));item.put("drafts",new JSONArray());
        if(PackingPhotos.isPhoto(item.optString("type")))PackingPhotos.updateDate(data);
        data.put("operator",reviewer.trim());save(true,false);
    }
    boolean evidenceComplete()throws Exception{
        if(counts().count()==0||pendingDraft())return false;Set<String> done=new HashSet<>();JSONArray es=data.getJSONArray("evidence");for(int i=0;i<es.length();i++){JSONObject item=es.getJSONObject(i);if(item.getJSONArray("drafts").length()>0||(item.optJSONArray("pending")!=null&&item.getJSONArray("pending").length()>0))return false;if(item.has("accepted")||item.optBoolean("notApplicable"))done.add(item.getString("type"));}
        for(String type:PackingPhotos.required(data)){
            if(PackingPhotos.isPhoto(type)){
                if(!PackingPhotos.captured(PackingPhotos.find(data,type)))return false;
            }else if(!done.contains(type))return false;
        }
        return true;
    }
    static void validateDocument(File file,String mime)throws Exception{
        if(mime.equals("application/pdf")){try(android.os.ParcelFileDescriptor fd=android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.MODE_READ_ONLY);android.graphics.pdf.PdfRenderer pdf=new android.graphics.pdf.PdfRenderer(fd)){if(pdf.getPageCount()<1)throw new IOException("PDF pages");}}
        else if(mime.startsWith("image/")){android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(file.getPath(),bounds);if(bounds.outWidth<1||bounds.outHeight<1)throw new IOException("Unreadable photo");}
        else if(mime.contains("openxmlformats")){try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(file)){if(zip.getEntry("[Content_Types].xml")==null||(mime.contains("spreadsheetml")&&zip.getEntry("xl/workbook.xml")==null)||(mime.contains("wordprocessingml")&&zip.getEntry("word/document.xml")==null))throw new IOException("Office document");}}
        else if(!mime.equals("text/csv")&&!mime.equals("text/plain"))throw new IOException("Unsupported original");
    }
    void startEvidenceRevision(String id)throws Exception{JSONObject item=evidence(id);if(item.getJSONArray("drafts").length()==0&&item.has("accepted")){item.put("drafts",new JSONArray(item.getJSONObject("accepted").getJSONArray("files").toString()));item.remove("notApplicable");save(true,false);}}
    void queueEvidence(String id,List<JSONObject> sources)throws Exception{startEvidenceRevision(id);JSONObject item=evidence(id);JSONArray pending=item.optJSONArray("pending");if(pending==null)pending=new JSONArray();for(JSONObject source:sources)pending.put(source);item.put("pending",pending);save(true,false);}
    void importPending(String id)throws Exception{
        JSONObject item=evidence(id);JSONArray pending=item.optJSONArray("pending");while(pending!=null&&pending.length()>0){JSONObject source=pending.getJSONObject(0);String token=source.getString("id");boolean copied=false;JSONArray drafts=item.getJSONArray("drafts");for(int i=0;i<drafts.length();i++)if(token.equals(drafts.getJSONObject(i).optString("importId")))copied=true;
            if(!copied){try(InputStream in=context.getContentResolver().openInputStream(android.net.Uri.parse(source.getString("uri")))){if(in==null)throw new IOException("Original unavailable");addEvidenceFile(id,in,source.getString("extension"),source.getString("mime"),token);}item=evidence(id);}
            JSONArray remaining=new JSONArray();for(int i=1;i<pending.length();i++)remaining.put(pending.get(i));item.put("pending",remaining);save(true,false);pending=remaining;
        }
    }
    void allowNotApplicable(String type,boolean allowed)throws Exception{JSONObject rules=data.optJSONObject("allowNotApplicable");if(rules==null)rules=new JSONObject();rules.put(type,allowed);data.put("allowNotApplicable",rules);save(true,false);}
    void notApplicable(String id,String reviewer)throws Exception{JSONObject item=evidence(id),rules=data.optJSONObject("allowNotApplicable");if(rules==null||!rules.optBoolean(item.getString("type"))||reviewer.trim().isEmpty()||item.getJSONArray("drafts").length()>0)throw new IOException("Not permitted");item.put("notApplicable",true).put("reviewer",reviewer.trim()).put("time",System.currentTimeMillis());save(true,false);}
    void mergeInto(OrderDossier target)throws Exception{synchronized(LOCK){
        String sourceId=data.getString("id");if(sourceId.equals(target.data.getString("id"))||pendingDraft())throw new IOException("Finish phase first");JSONArray imported=target.data.optJSONArray("importedOrders");if(imported==null)imported=new JSONArray();boolean done=false;for(int i=0;i<imported.length();i++)if(sourceId.equals(imported.getString(i)))done=true;
        if(!done){String sourceInvoice=data.optString("invoiceNumber"),targetInvoice=target.data.optString("invoiceNumber");if(!sourceInvoice.isEmpty()&&!targetInvoice.isEmpty()&&!sourceInvoice.equals(targetInvoice))throw new IOException("Conflicting Invoice numbers");if(data.optBoolean("guided")||target.data.optBoolean("guided")){boolean countOnly=data.optBoolean("countOnly")&&target.data.optBoolean("countOnly");target.data.put("guided",true).put("countOnly",countOnly);}if(targetInvoice.isEmpty()&&!sourceInvoice.isEmpty())target.data.put("invoiceNumber",sourceInvoice).put("invoiceEvidenceId",data.optString("invoiceEvidenceId"));if(!rows().isEmpty()&&!target.rows().isEmpty()&&!PicklistData.expected(rows()).equals(PicklistData.expected(target.rows())))throw new IOException("Conflicting picklists");JSONObject maps=data.getJSONObject("gtinArticles"),other=target.data.getJSONObject("gtinArticles");for(Iterator<String> it=maps.keys();it.hasNext();){String key=it.next();if(other.has(key)&&!other.getString(key).equals(maps.getString(key)))throw new IOException("Product mapping conflict");other.put(key,maps.getString(key));}
            LinkedHashMap<String,JSONObject> files=new LinkedHashMap<>();JSONArray phases=data.getJSONArray("phases"),evidence=data.getJSONArray("evidence");for(int i=0;i<phases.length();i++){JSONObject p=phases.getJSONObject(i);OrderBundle.collect(files,p.getJSONObject("accepted"));JSONArray history=p.getJSONArray("history");for(int k=0;k<history.length();k++)OrderBundle.collect(files,history.getJSONObject(k));}for(int i=0;i<evidence.length();i++){JSONObject item=evidence.getJSONObject(i);if(item.getJSONArray("drafts").length()>0)throw new IOException("Finish evidence first");if(item.has("accepted"))OrderBundle.collect(files,item.getJSONObject("accepted"));JSONArray history=item.getJSONArray("history");for(int k=0;k<history.length();k++)OrderBundle.collect(files,history.getJSONObject(k));}if(data.has("picklist"))OrderBundle.collect(files,data.getJSONObject("picklist"));
            JSONArray oldLists=data.optJSONArray("picklistHistory");if(oldLists!=null)for(int i=0;i<oldLists.length();i++)OrderBundle.collect(files,oldLists.getJSONObject(i));
            String prefix="Imported/"+sourceId+"/";for(JSONObject file:files.values()){verify(file);File dest=target.child(prefix+file.getString("path"));dest.getParentFile().mkdirs();if(dest.exists()){if(!sha(dest).equals(file.getString("sha256")))throw new IOException("Imported file conflict");}else copy(child(file.getString("path")),dest);}
            for(int i=0;i<phases.length();i++){JSONObject phase=new JSONObject(phases.getJSONObject(i).toString());rewritePaths(phase,prefix);target.data.getJSONArray("phases").put(phase);}for(int i=0;i<evidence.length();i++){JSONObject item=new JSONObject(evidence.getJSONObject(i).toString());rewritePaths(item,prefix);target.data.getJSONArray("evidence").put(item);}if(target.rows().isEmpty()&&!rows().isEmpty()){target.data.put("rows",new JSONArray(data.getJSONArray("rows").toString()));JSONObject list=new JSONObject(data.getJSONObject("picklist").toString());rewritePaths(list,prefix);target.data.put("picklist",list);}Set<String> required=new LinkedHashSet<>();for(JSONArray list:new JSONArray[]{target.data.getJSONArray("required"),data.getJSONArray("required")})for(int i=0;i<list.length();i++)required.add(list.getString(i));target.data.put("required",new JSONArray(required));if(oldLists!=null){JSONArray targetHistory=target.data.optJSONArray("picklistHistory");if(targetHistory==null)targetHistory=new JSONArray();for(int i=0;i<oldLists.length();i++){JSONObject list=new JSONObject(oldLists.getJSONObject(i).toString());rewritePaths(list,prefix);targetHistory.put(list);}target.data.put("picklistHistory",targetHistory);}imported.put(sourceId);target.data.put("importedOrders",imported);target.save(true,true);
        }data.put("mergedInto",target.data.getString("id"));save(true,false);
    }}
    private static void rewritePaths(Object value,String prefix)throws Exception{if(value instanceof JSONArray){JSONArray a=(JSONArray)value;for(int i=0;i<a.length();i++)rewritePaths(a.get(i),prefix);}else if(value instanceof JSONObject){JSONObject object=(JSONObject)value;for(Iterator<String> it=object.keys();it.hasNext();){String key=it.next();Object child=object.get(key);if((key.equals("path")||key.equals("folder"))&&child instanceof String&&(((String)child).startsWith("Scanfases/")||((String)child).startsWith("Documenten/")||((String)child).startsWith("Imported/")))object.put(key,prefix+child);else rewritePaths(child,prefix);}}}
    File child(String path)throws IOException{File f=new File(directory,path).getCanonicalFile();if(!f.getPath().startsWith(directory.getCanonicalPath()+File.separator))throw new IOException("Outside dossier");return f;}
    void verify(JSONObject info)throws Exception{File f=child(info.getString("path"));if(!f.isFile()||f.length()!=info.getLong("bytes")||!sha(f).equals(info.getString("sha256")))throw new IOException("Evidence integrity");try(InputStream in=new FileInputStream(f)){if(in.read()<0)throw new IOException("Empty evidence");}}
    static JSONObject fileInfo(File file,String relative)throws Exception{return new JSONObject().put("path",relative).put("bytes",file.length()).put("sha256",sha(file));}
    static String sha(File file)throws Exception{MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);}return hex(digest.digest());}
    static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    static byte[] read(InputStream input,int max)throws IOException{try(ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[16384];int n;while((n=input.read(buffer))!=-1){if(out.size()+n>max)throw new IOException("File limit");out.write(buffer,0,n);}return out.toByteArray();}}
    static void copy(File from,File to)throws Exception{if(!from.getCanonicalFile().getParentFile().equals(from.getParentFile().getCanonicalFile()))throw new IOException();try(InputStream in=new FileInputStream(from);FileOutputStream out=new FileOutputStream(to)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);out.getFD().sync();}if(!sha(from).equals(sha(to)))throw new IOException("Copy verification");}
}
