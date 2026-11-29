package com.bmd.scanner;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** SAF transfer: remote readback is checked; availability still requires the PC receipt. */
final class OrderTransfer {
    static final String PREFS="order-company-folder",TREE="tree";
    final Context context;final ContentResolver resolver;final Uri tree;
    OrderTransfer(Context c,Uri tree){context=c;resolver=c.getContentResolver();this.tree=tree;}
    static Uri configured(Context c){String value=c.getSharedPreferences(PREFS,0).getString(TREE,null);return value==null?null:Uri.parse(value);}
    static void configure(Context c,Uri tree){c.getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);c.getSharedPreferences(PREFS,0).edit().putString(TREE,tree.toString()).apply();}
    Uri transfer(OrderDossier source,OrderBundle bundle)throws Exception{
        String id=source.data.getString("id");int revision=bundle.revision;Uri current=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        JSONObject location=source.data.optJSONObject("companyLocation");
        if(location!=null&&tree.toString().equals(location.optString("tree"))){current=Uri.parse(location.getString("orderFolder"));try(Cursor check=resolver.query(current,new String[]{DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){if(check==null||!check.moveToFirst()||!DocumentsContract.Document.MIME_TYPE_DIR.equals(check.getString(0)))throw new IOException("Existing order folder unavailable");}}
        else{current=directory(current,"BMD Orders");String customer=source.data.optString("customerId").isEmpty()?"Losse tellingen":OrderBundle.safeName(source.data.optString("customerCode"));current=directory(current,customer);current=directory(current,OrderBundle.safeName(GuidedChecks.title(source,new WorkflowText(context,Locale.getDefault().toLanguageTag())))+"--"+id);OrderDossier latest=OrderDossier.load(context,id);if(latest.data.getInt("revision")!=revision)throw new IOException("Order changed");latest.data.put("companyLocation",new JSONObject().put("tree",tree.toString()).put("orderFolder",current.toString()));latest.save(false,false);}
        if(source.data.optBoolean("guided")){String display=OrderBundle.safeName(GuidedChecks.title(source,new WorkflowText(context,Locale.getDefault().toLanguageTag())))+"--"+id;String existingName="";try(Cursor cursor=resolver.query(current,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst())existingName=cursor.getString(0);}if(!display.equals(existingName)){Uri renamed=DocumentsContract.renameDocument(resolver,current,display);if(renamed==null)throw new IOException("Order folder rename");current=renamed;OrderDossier latest=OrderDossier.load(context,id);latest.data.put("companyLocation",new JSONObject().put("tree",tree.toString()).put("orderFolder",current.toString()));latest.save(false,false);}}Uri orderFolder=current;
        current=directory(current,"r"+revision+"-"+bundle.digest.substring(0,12));Uri revisionFolder=current;
        File ledgerFile=new File(source.directory,"transfer-"+revision+"-"+bundle.digest.substring(0,12)+".json");JSONObject ledger=new JSONObject();if(ledgerFile.isFile())try(InputStream in=new FileInputStream(ledgerFile)){ledger=new JSONObject(new String(OrderDossier.read(in,4_000_000),StandardCharsets.UTF_8));}
        JSONArray files=new JSONArray(bundle.manifest.getJSONArray("files").toString());files.put(OrderDossier.fileInfo(new File(bundle.directory,"manifest.json"),"manifest.json"));
        for(int i=0;i<files.length();i++){
            JSONObject info=files.getJSONObject(i);String relative=info.getString("path");String[] parts=relative.split("/");Uri parent=revisionFolder;for(int n=0;n<parts.length-1;n++)parent=directory(parent,parts[n]);String name=parts[parts.length-1];Uri remote=find(parent,name);JSONObject owned=ledger.optJSONObject(relative);
            if(remote!=null&&hash(remote).equals(info.getString("sha256")))continue;
            if(remote!=null&&(owned==null||!owned.optString("uri").equals(remote.toString())||owned.optBoolean("complete")))throw new IOException("Destination conflict");
            if(remote==null){remote=DocumentsContract.createDocument(resolver,parent,mime(name),name);if(remote==null)throw new IOException("Create file");owned=new JSONObject().put("uri",remote.toString()).put("complete",false);ledger.put(relative,owned);save(ledgerFile,ledger);}
            try(InputStream in=new FileInputStream(OrderBundle.safe(bundle.directory,relative));OutputStream out=resolver.openOutputStream(remote,"wt")){if(out==null)throw new IOException("Open destination");byte[] b=new byte[65536];int count;while((count=in.read(b))!=-1)out.write(b,0,count);out.flush();}
            if(!hash(remote).equals(info.getString("sha256")))throw new IOException("Destination readback");owned.put("complete",true);save(ledgerFile,ledger);
        }
        if(OrderDossier.load(context,id).data.getInt("revision")!=revision)throw new IOException("Order changed");
        OrderDossier order=OrderDossier.load(context,id);order.data.put("transfer",new JSONObject().put("status","awaiting_pc").put("revision",revision).put("manifestSha256",bundle.digest).put("destination",revisionFolder.toString()).put("orderFolder",orderFolder.toString()).put("files",bundle.manifest.getJSONArray("files").length()).put("time",System.currentTimeMillis()));order.save(false,false);return revisionFolder;
    }
    static void acknowledge(OrderDossier order,JSONObject receipt)throws Exception{
        JSONObject transfer=order.data.optJSONObject("transfer");if(transfer==null)throw new IOException("No transfer");
        if(receipt.optInt("schema")!=1||!receipt.optBoolean("filesVerified")||!receipt.optString("orderId").equals(order.data.getString("id"))||receipt.optInt("revision",-1)!=order.data.getInt("revision")||!receipt.optString("manifestSha256").equals(transfer.optString("manifestSha256"))||receipt.optString("reviewer").trim().isEmpty()||receipt.optInt("fileCount",-1)!=transfer.optInt("files",-2))throw new IOException("Wrong or stale PC receipt");
        transfer.put("status","available").put("receipt",receipt);order.save(false,false);
    }
    static void awaitManualReceipt(OrderDossier order,OrderBundle bundle)throws Exception{if(order.data.getInt("revision")!=bundle.revision)throw new IOException("Order changed");order.data.put("transfer",new JSONObject().put("status","awaiting_pc").put("manual",true).put("revision",bundle.revision).put("manifestSha256",bundle.digest).put("files",bundle.manifest.getJSONArray("files").length()));order.save(false,false);}
    Uri directory(Uri parent,String name)throws Exception{Uri found=find(parent,name);if(found!=null){try(Cursor c=resolver.query(found,new String[]{DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){if(c==null||!c.moveToFirst()||!DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(0)))throw new IOException("Directory conflict");}return found;}Uri created=DocumentsContract.createDocument(resolver,parent,DocumentsContract.Document.MIME_TYPE_DIR,name);if(created==null)throw new IOException("Create folder");return created;}
    Uri find(Uri parent,String name)throws Exception{
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(parent));Uri result=null;
        try(Cursor c=resolver.query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null||c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING,false))throw new IOException("Destination unavailable");while(c.moveToNext())if(name.equals(c.getString(1))){if(result!=null)throw new IOException("Duplicate destination");result=DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0));}
        }return result;
    }
    String hash(Uri uri)throws Exception{MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=resolver.openInputStream(uri)){if(in==null)throw new IOException("Destination unreadable");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)digest.update(b,0,n);}return OrderDossier.hex(digest.digest());}
    static String mime(String name){return name.endsWith(".json")?"application/json":name.endsWith(".html")?"text/html":name.endsWith(".csv")?"text/csv":name.endsWith(".pdf")?"application/pdf":name.endsWith(".png")?"image/png":name.endsWith(".jpg")?"image/jpeg":"application/octet-stream";}
    static void save(File file,JSONObject json)throws Exception{AtomicFile atomic=new AtomicFile(file);FileOutputStream out=atomic.startWrite();try{out.write(json.toString().getBytes(StandardCharsets.UTF_8));atomic.finishWrite(out);}catch(Exception e){atomic.failWrite(out);throw e;}}
}
