package com.bmd.scanner;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;
import org.json.*;
import static com.bmd.scanner.ScanTracker.Detection;

/** An accepted photo and its exact, normalised readings stay together in the private draft.
 * Only the file name travels back through Android. Nothing is written during a retake. */
final class PicklistCapture {
    static final String DIRECTORY="picklistScanDir", CAPTION="picklistScanCaption",
        OVERVIEW="picklistOverview", TARGET="picklistTarget", PHOTO="picklistPhoto";
    private PicklistCapture(){}

    static Intent request(Context context,File draft,String lang,String caption,int target,boolean overview){
        return new Intent(context,GenericScanActivity.class)
            .putExtra("language",lang).putExtra("stockControl",true)
            .putExtra(DIRECTORY,draft.getAbsolutePath()).putExtra(CAPTION,caption)
            .putExtra(TARGET,target).putExtra(OVERVIEW,overview);
    }

    private static File directory(Context context,File folder)throws IOException{
        File canonical=folder.getCanonicalFile();
        if(!canonical.isDirectory()||!new File(context.getFilesDir(),"boxes").getCanonicalFile().equals(canonical.getParentFile()))
            throw new IOException("Unknown scan session");
        return canonical;
    }

    static List<Detection> normalise(List<Detection> source,Bitmap image){
        List<Detection> codes=new ArrayList<>();
        float w=image.getWidth(),h=image.getHeight();
        for(Detection d:source){
            String kind=d.kind.contains("QR")?"QR":"Data Matrix";
            codes.add(new Detection(d.value,kind,Math.max(0,d.left/w),Math.max(0,d.top/h),
                Math.min(1,d.right/w),Math.min(1,d.bottom/h)));
        }
        return codes;
    }

    static Intent save(Context context,Intent request,Bitmap frame,List<Detection> products)throws Exception{
        File folder=directory(context,new File(request.getStringExtra(DIRECTORY)));
        File photo=new File(folder,"scan-"+UUID.randomUUID()+".jpg");
        JSONArray rows=new JSONArray();
        for(Detection d:products){
            if(StockLedger.identify(d.value)==null)throw new IOException("Unexpected product");
            rows.put(new JSONArray().put(d.value).put(d.kind).put(d.left).put(d.top).put(d.right).put(d.bottom));
        }
        if(rows.length()==0&&!request.getBooleanExtra(OVERVIEW,false))throw new IOException("No products");
        try{
            try(FileOutputStream out=new FileOutputStream(photo)){
                if(!frame.compress(Bitmap.CompressFormat.JPEG,98,out))throw new IOException("Image");
                out.getFD().sync();
            }
            OrderTransfer.save(metadata(photo),new JSONObject().put("codes",rows));
            return new Intent().putExtra(PHOTO,photo.getName());
        }catch(Exception e){
            photo.delete();
            throw e;
        }
    }

    private static File metadata(File image){return new File(image.getParentFile(),image.getName()+".json");}
    static File accepted(Context context,File folder,Intent result)throws IOException{
        String name=result.getStringExtra(PHOTO);
        if(name==null||!name.matches("scan-[a-f0-9-]{36}[.]jpg"))throw new IOException("Missing scan");
        File file=new File(directory(context,folder),name);
        if(!file.isFile()||!metadata(file).isFile())throw new IOException("Missing scan evidence");
        return file;
    }
    static List<Detection> read(File image)throws Exception{
        JSONObject json=new JSONObject(new String(java.nio.file.Files.readAllBytes(metadata(image).toPath()),
            java.nio.charset.StandardCharsets.UTF_8));
        JSONArray rows=json.getJSONArray("codes");
        List<Detection> found=new ArrayList<>();
        for(int i=0;i<rows.length();i++){
            JSONArray row=rows.getJSONArray(i);
            Detection d=new Detection(row.getString(0),row.getString(1),(float)row.getDouble(2),
                (float)row.getDouble(3),(float)row.getDouble(4),(float)row.getDouble(5));
            if(StockLedger.identify(d.value)==null||!(d.left>=0&&d.top>=0&&d.right<=1&&d.bottom<=1
                    &&d.left<d.right&&d.top<d.bottom))throw new IOException("Invalid reading");
            found.add(d);
        }
        return found;
    }
}
