package com.bmd.scanner;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Original documents are privately imported, never bundled in the public APK. */
final class WorkInstructionStore {
    static final String[] IDS={"ups-address","ups-return","ups-shipment","dhl-shipment","dhl-return","dhl-address","fedex-address","fedex-return","fedex-shipment","packing","outlook-folders","shipping-email","pickup-email","outlook-signature","fedex-cancel","dhl-cancel","ups-cancel","fedex-invoices","fedex-missing-invoice","dhl-invoices","dhl-missing-invoice","ups-invoices","ups-missing-invoice"};
    private static boolean requiredDocument(String id){return !id.endsWith("-cancel")&&!id.endsWith("-invoices")&&!id.endsWith("-missing-invoice");}
    final File root;final AtomicFile index;
    WorkInstructionStore(Context c){root=new File(c.getNoBackupFilesDir(),"work-instructions");index=new AtomicFile(new File(root,"current.json"));}
    static byte[] read(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Document limit");out.write(b,0,n);}return out.toByteArray();}
    static String sha(File file)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}StringBuilder out=new StringBuilder();for(byte b:md.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
    synchronized boolean hasImportedPackage(){
        // Only a committed package unlocks the menu. Orphaned/failed imports do not.
        try(InputStream in=index.openRead()){
            JSONObject manifest=new JSONObject(new String(read(in,100000),StandardCharsets.UTF_8));
            String directory=manifest.getString("directory");if(manifest.getInt("schema")!=1||!directory.matches("[a-f0-9-]{36}"))return false;
            JSONArray documents=manifest.getJSONArray("documents");Set<String> ids=new HashSet<>();
            for(int i=0;i<documents.length();i++){JSONObject doc=documents.getJSONObject(i);String id=doc.getString("id"),path=doc.getString("path");if(!Arrays.asList(IDS).contains(id)||!ids.add(id)||!path.matches("documents/"+id+"\\.(pdf|png)"))return false;File file=new File(new File(root,directory),path);if(!file.isFile()||file.length()!=doc.getLong("bytes"))return false;}
            for(String required:IDS)if(requiredDocument(required)&&!ids.contains(required))return false;
            return true;
        }catch(Exception absent){return false;}
    }
    synchronized void importZip(InputStream input)throws Exception{
        root.mkdirs();File destination=new File(root,UUID.randomUUID().toString());if(!destination.mkdir())throw new IOException("Private directory");
        boolean committed=false;
        try{
            Set<String> entries=new HashSet<>();long total=0;int count=0;
            try(ZipInputStream zip=new ZipInputStream(input)){
                ZipEntry entry;while((entry=zip.getNextEntry())!=null){String name=entry.getName();if(++count>IDS.length+1||entry.isDirectory()||!name.matches("manifest\\.json|documents/[a-z-]+\\.(pdf|png)")||!entries.add(name))throw new IOException("Invalid package entry");
                    File file=new File(destination,name);if(!file.getCanonicalPath().startsWith(destination.getCanonicalPath()+File.separator))throw new IOException("Package path");file.getParentFile().mkdirs();
                    try(OutputStream out=new FileOutputStream(file)){byte[] b=new byte[32768];int n;long size=0;while((n=zip.read(b))!=-1){size+=n;total+=n;if(size>32L*1024*1024||total>64L*1024*1024)throw new IOException("Package size");out.write(b,0,n);}}
                }
            }
            JSONObject manifest;try(InputStream in=new FileInputStream(new File(destination,"manifest.json"))){manifest=new JSONObject(new String(read(in,100000),StandardCharsets.UTF_8));}
            if(manifest.getInt("schema")!=1)throw new IOException("Package schema");JSONArray docs=manifest.getJSONArray("documents");if((docs.length()<14||docs.length()>IDS.length)||entries.size()!=docs.length()+1)throw new IOException("Incomplete package");Set<String> ids=new HashSet<>(),paths=new HashSet<>();
            for(int i=0;i<docs.length();i++){JSONObject doc=docs.getJSONObject(i);String id=doc.getString("id"),path=doc.getString("path");if(!Arrays.asList(IDS).contains(id)||!ids.add(id)||!path.matches("documents/"+id+"\\.(pdf|png)")||!paths.add(path)||!entries.contains(path))throw new IOException("Document identity");File f=new File(destination,path);if(f.length()!=doc.getLong("bytes")||!sha(f).equals(doc.getString("sha256")))throw new IOException("Document integrity");try(InputStream in=new FileInputStream(f)){byte[] signature=new byte[8];if(in.read(signature)<8||!(path.endsWith(".pdf")?new String(signature,0,5,StandardCharsets.US_ASCII).equals("%PDF-"):Arrays.equals(signature,new byte[]{(byte)137,80,78,71,13,10,26,10})))throw new IOException("Document format");}}
            for(String required:IDS)if(requiredDocument(required)&&!ids.contains(required))throw new IOException("Incomplete package");
            manifest.put("directory",destination.getName());FileOutputStream stream=null;try{stream=index.startWrite();stream.write(manifest.toString().getBytes(StandardCharsets.UTF_8));index.finishWrite(stream);committed=true;}catch(Exception e){if(stream!=null)index.failWrite(stream);throw e;}
        }finally{if(!committed)remove(destination);}
    }
    synchronized File document(String id)throws Exception{
        if(!Arrays.asList(IDS).contains(id))throw new IOException("Unknown instruction");JSONObject m;try(InputStream in=index.openRead()){m=new JSONObject(new String(read(in,100000),StandardCharsets.UTF_8));}
        String dir=m.getString("directory");if(!dir.matches("[a-f0-9-]{36}"))throw new IOException("Private directory");JSONArray docs=m.getJSONArray("documents");for(int i=0;i<docs.length();i++){JSONObject d=docs.getJSONObject(i);if(!id.equals(d.getString("id")))continue;String path=d.getString("path");if(!path.matches("documents/"+id+"\\.(pdf|png)"))throw new IOException("Path");File f=new File(new File(root,dir),path);if(!f.isFile()||f.length()!=d.getLong("bytes")||!sha(f).equals(d.getString("sha256")))throw new IOException("Document changed");return f;}throw new IOException("Missing instruction");
    }
    static void remove(File file){File[] files=file.listFiles();if(files!=null)for(File child:files)remove(child);file.delete();}
}
