package com.bmd.scanner;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class ArchivedOrderHistory {
    static final String REGISTER_ENTRY = "customer-register.json";

    static File bundle(Context context) {
        return new File(context.getNoBackupFilesDir(), "customer-portal.zip");
    }

    private static File archive(Context context) {
        File bundle=bundle(context);
        return bundle.isFile()?bundle:new File(context.getNoBackupFilesDir(), "order-history.zip");
    }

    static void install(Context context, InputStream input, JSONArray customers) throws Exception {
        install(context,input,new File(context.getNoBackupFilesDir(),"order-history.zip"),customers,null);
    }

    static int installBundle(Context context, InputStream input, CustomerRegister register) throws Exception {
        return install(context,input,bundle(context),null,register);
    }

    private static int install(Context context, InputStream input, File destination, JSONArray customers, CustomerRegister register) throws Exception {
        if (input == null) throw new IOException("Cannot read archive");
        File staged = File.createTempFile("order-history-", ".zip", destination.getParentFile());
        int count;
        try {
            try (FileOutputStream output = new FileOutputStream(staged)) {
                transfer(input, output, 1_000_000_000L);
            }
            try (ZipFile zip = new ZipFile(staged)) {
                if(register!=null){
                    ZipEntry entry=zip.getEntry(REGISTER_ENTRY);
                    if(entry==null||entry.isDirectory())throw new IOException("Customer register missing");
                    try(InputStream rows=zip.getInputStream(entry)){
                        customers=register.validate(CustomerRegister.readText(rows));
                    }
                }
                List<JSONObject> orders=read(zip);
                count=orders.size();
                Set<String> names = new HashSet<>();
                for (JSONObject order : orders) {
                    JSONObject owner = CustomerIdentity.owner(customers, order.getString("customerId"));
                    if (owner == null) throw new IOException("Import the matching customer register first");
                    CustomerIdentity.profile(owner, order.getString("profileId"));
                    String id = order.getString("id");
                    if (!id.matches("[0-9a-f-]{36}") || !names.add(id)) throw new IOException("Order identity");
                    LocalDate.parse(order.getString("date"));
                    order.getString("reference");
                    order.getJSONArray("invoices");
                    JSONArray files = order.getJSONArray("files");
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject file = files.getJSONObject(i);
                        String path = file.getString("path");
                        if (!path.matches(id + "/[0-9]{4}\\.[a-z0-9]{1,8}") || !names.add(path))
                            throw new IOException("Document path");
                        ZipEntry entry = zip.getEntry(path);
                        if (entry == null || entry.getSize() != file.getLong("bytes")
                                || entry.getSize() > 150_000_000L || !file.getString("sha256").matches("[a-f0-9]{64}"))
                            throw new IOException("Document metadata");
                        file.getString("name");
                        if(register!=null)verifyOriginal(zip,entry,file.getString("sha256"));
                    }
                }
            }
            Files.move(staged.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return count;
        } finally {
            staged.delete();
        }
    }

    private static void verifyOriginal(ZipFile zip, ZipEntry entry, String expected) throws Exception {
        java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
        byte[] buffer=new byte[65536];
        long length=0;
        try(InputStream stream=zip.getInputStream(entry)){
            int read;
            while((read=stream.read(buffer))!=-1){
                length+=read;
                if(length>entry.getSize())throw new IOException("Document size");
                digest.update(buffer,0,read);
            }
        }
        if(length!=entry.getSize()||!OrderDossier.hex(digest.digest()).equals(expected))
            throw new IOException("Document checksum");
    }

    static List<JSONObject> list(Context context) throws Exception {
        File file = archive(context);
        if (!file.isFile()) return new ArrayList<>();
        try (ZipFile zip = new ZipFile(file)) {
            return read(zip);
        }
    }

    static JSONObject documentSearch(Context context) throws Exception {
        return documentSearch(list(context));
    }

    static JSONObject documentSearch(List<JSONObject> orders) throws Exception {
        java.util.Map<String,Set<String>> entries=new java.util.LinkedHashMap<>();
        for(JSONObject order:orders){
            String key=order.getString("customerId")+"/"+order.getString("profileId");
            Set<String> terms=entries.computeIfAbsent(key,unused->new java.util.LinkedHashSet<>());
            JSONArray internal=order.optJSONArray("shipmentOrders");
            for(int i=0;internal!=null&&i<internal.length();i++)terms.add(internal.getString(i));
            JSONArray invoices=order.getJSONArray("invoices");
            for(int i=0;i<invoices.length();i++)terms.add("Invoice "+invoices.getString(i));
            JSONArray files=order.getJSONArray("files");
            for(int i=0;i<files.length();i++){
                String path=files.getJSONObject(i).getString("name");
                String name=path.substring(path.lastIndexOf('/')+1);
                if(name.matches(".*[0-9].*"))terms.add(name);
            }
        }
        JSONObject index=new JSONObject();
        for(java.util.Map.Entry<String,Set<String>> row:entries.entrySet())
            index.put(row.getKey(),String.join(" ",row.getValue()));
        return index;
    }

    static JSONObject documentPreviews(List<JSONObject> orders,JSONArray customers) throws Exception {
        JSONObject index=new JSONObject();
        for(JSONObject order:orders){
            String ownerId=order.getString("customerId"),profileId=order.getString("profileId");
            JSONObject owner=CustomerIdentity.owner(customers,ownerId);
            if(owner==null)continue;
            JSONObject profile;
            try{profile=CustomerIdentity.profile(owner,profileId);}
            catch(IllegalArgumentException obsolete){continue;}
            List<java.util.regex.Pattern> names=OrderWorkflowActivity.archiveCustomerNames(owner,profile);
            JSONArray files=order.getJSONArray("files"),documents=new JSONArray();
            for(int i=0;i<files.length();i++){
                String name=OrderWorkflowActivity.documentName(files.getJSONObject(i).getString("name"),names);
                documents.put(new JSONArray().put(name).put(OrderWorkflowActivity.archiveDocumentPreview(name)));
            }
            String reference=order.getString("reference");
            String key=ownerId+"/"+profileId;
            JSONArray rows=index.optJSONArray(key);
            if(rows==null){rows=new JSONArray();index.put(key,rows);}
            rows.put(new JSONArray().put(reference.substring(reference.lastIndexOf('/')+1))
                    .put(order.optJSONArray("shipmentOrders")).put(documents).put(order.getString("id")).put(order.getString("date")));
        }
        return index;
    }

    private static List<JSONObject> read(ZipFile zip) throws Exception {
        ZipEntry index = zip.getEntry("order-history.json");
        if (index == null) throw new IOException("Order history index");
        try (InputStream input = zip.getInputStream(index)) {
            JSONObject data = new JSONObject(new String(OrderDossier.read(input, 8_000_000), StandardCharsets.UTF_8));
            if (data.getInt("schema") != 1) throw new IOException("Order history format");
            JSONArray orders = data.getJSONArray("orders");
            if (orders.length() == 0 || orders.length() > 10_000) throw new IOException("Order count");
            List<JSONObject> result = new ArrayList<>();
            for (int i = 0; i < orders.length(); i++) result.add(orders.getJSONObject(i));
            result.sort(Comparator.comparing((JSONObject row) -> row.optString("date")).reversed());
            return result;
        }
    }

    static File copyOriginal(Context context, JSONObject file) throws Exception {
        File folder = new File(context.getCacheDir(), "exports");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Export folder");
        String path = file.getString("path");
        File output = File.createTempFile("order-original-", path.substring(path.lastIndexOf('.')), folder);
        try (ZipFile zip = new ZipFile(archive(context))) {
            ZipEntry entry = zip.getEntry(path);
            if (entry == null) throw new IOException("Document missing");
            try (InputStream input = zip.getInputStream(entry); FileOutputStream stream = new FileOutputStream(output)) {
                transfer(input, stream, file.getLong("bytes"));
            }
            if (output.length() != file.getLong("bytes") || !OrderDossier.sha(output).equals(file.getString("sha256")))
                throw new IOException("Document checksum");
            return output;
        } catch (Exception failure) {
            output.delete();
            throw failure;
        }
    }

    private static void transfer(InputStream input, FileOutputStream output, long limit) throws IOException {
        byte[] buffer = new byte[65536];
        long total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new IOException("Archive size limit");
            output.write(buffer, 0, count);
        }
    }
}
