package com.bmd.scanner;

import android.content.pm.PackageManager;
import android.os.Bundle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import java.io.*;
import org.json.JSONObject;

/** Camera-only evidence. A cancelled retake leaves the previous original intact. */
final class PackingCamera {
    private final GuidedControlActivity a;
    private final ActivityResultLauncher<android.net.Uri> camera;
    private final ActivityResultLauncher<String> permission;
    private String slot;
    private File file;

    PackingCamera(GuidedControlActivity activity,Bundle state){
        a=activity;
        if(state!=null){
            slot=state.getString("packingSlot");
            if(state.containsKey("packingFile"))file=new File(state.getString("packingFile"));
        }
        camera=a.registerForActivityResult(new ActivityResultContracts.TakePicture(),this::returned);
        permission=a.registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{
            if(ok)take(slot);else slot=null;
        });
    }

    void save(Bundle state){
        state.putString("packingSlot",slot);
        if(file!=null)state.putString("packingFile",file.getPath());
    }

    void take(String type){
        try{
            if(file!=null||!PackingPhotos.slots(a.order.data).contains(type))return;
            slot=type;
            if(a.checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
                permission.launch(android.Manifest.permission.CAMERA);
                return;
            }
            File dir=new File(a.getCacheDir(),"exports");
            dir.mkdirs();
            file=File.createTempFile("pack-",".jpg",dir);
            camera.launch(FileProvider.getUriForFile(a,a.getPackageName()+".provider",file));
        }catch(Exception e){cleanup();a.error(e);}
    }

    private void cleanup(){
        if(file!=null)file.delete();
        slot=null;
        file=null;
    }

    private void returned(boolean ok){
        if(!ok||file==null){cleanup();return;}
        File image=file;
        String type=slot;
        a.savingPhoto(true);
        new Thread(()->{
            Exception failure=null;
            try(FileInputStream in=new FileInputStream(image)){
                OrderDossier current=OrderDossier.load(a,a.orderId);
                if(!GuidedChecks.current(current,"document_order")||!GuidedChecks.current(current,"signature_stamp"))
                    throw new IOException("Review documents first");
                store(current,type,in);
            }catch(Exception e){failure=e;}
            Exception error=failure;
            a.runOnUiThread(()->{
                cleanup();
                if(a.isDestroyed()||a.isFinishing())return;
                a.savingPhoto(false);
                a.refresh();
                if(error!=null)a.error(error);
            });
        },"packing-photo").start();
    }

    static void store(OrderDossier order,String type,InputStream image)throws Exception{
        if(!PackingPhotos.slots(order.data).contains(type))throw new IOException("Unknown photo");
        String who=order.data.optString("operator").trim();
        if(who.isEmpty())throw new IOException("Operator");
        JSONObject previous=PackingPhotos.find(order.data,type);
        String id=previous==null?order.newEvidence(type,""):previous.getString("id");
        order.addEvidenceFile(id,image,".jpg","image/jpeg");
        order.confirmEvidence(id,who);
    }
}
