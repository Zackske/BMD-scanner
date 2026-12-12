package com.bmd.scanner;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;

/** Renders only verified copies from the open order. Closing the preview never changes the order. */
final class DocumentPreview extends Dialog {
    private final GuidedControlActivity a;
    private final OrderDossier order;
    private final JSONArray files;
    private final String title;
    private final Runnable replace;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final FrameLayout content;
    private final LinearLayout controls;
    private final TextView original;
    private JSONObject currentFile;
    private int request;

    DocumentPreview(GuidedControlActivity a,String type,JSONArray files,Runnable replace){
        super(a);
        this.a=a;
        this.order=a.order;
        this.files=files;
        this.replace=replace;
        title=OrderRequirements.documentName(a.words,type)+(type.equals("invoice")&&order.data.has("invoiceNumber")
                ?"  "+order.data.optString("invoiceNumber"):"");
        content=new FrameLayout(a);
        controls=new LinearLayout(a);
        controls.setGravity(Gravity.CENTER);
        original=a.button(a.s("doc_original"),"preview-original",this::openOriginal);
    }

    void present(){
        LinearLayout form=a.column();
        form.setBackground(a.panel(false,false));
        form.setPadding(a.dp(10),a.dp(6),a.dp(10),a.dp(10));
        LinearLayout header=new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=a.text(title,17,true);
        heading.setTag("preview-title");
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=a.button("×","preview-close",this::dismiss);
        close.setTextSize(22);
        close.setContentDescription(a.s("close"));
        close.setPadding(0,0,0,0);
        close.setBackground(null);
        header.addView(close,new LinearLayout.LayoutParams(a.dp(46),a.dp(46)));
        form.addView(header);
        form.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        form.addView(controls);
        LinearLayout actions=new LinearLayout(a);
        TextView change=a.button(a.s("doc_replace"),"preview-replace",replace);
        actions.addView(change,new LinearLayout.LayoutParams(0,-2,4));
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,6);
        size.setMarginStart(a.dp(6));
        original.setBackground(a.panel(false,true));
        original.setTextColor(ThemeSkin.active.accent);
        actions.addView(original,size);
        form.addView(actions);
        DocumentReview.present(a,this,form,(int)(a.getWindow().getDecorView().getHeight()*.82));
        render(0,0);
    }

    @Override protected void onStop(){
        request++;
        worker.shutdownNow();
        super.onStop();
    }

    private void message(String value){
        content.removeAllViews();
        content.setBackgroundColor(Color.WHITE);
        TextView text=a.text(value,13,false);
        text.setTextColor(0xff173148);
        text.setGravity(Gravity.CENTER);
        content.addView(text,new FrameLayout.LayoutParams(-1,-1));
    }

    private void render(int index,int page){
        int token=++request;
        message(a.s("busy"));
        controls.removeAllViews();
        original.setEnabled(false);
        JSONObject info=files.optJSONObject(index);
        worker.execute(()->{
            boolean verified=false;
            try{
                order.verify(info);
                verified=true;
                File file=order.child(info.getString("path"));
                String mime=info.optString("mime",OrderTransfer.mime(file.getName()));
                Bitmap image=null;
                String text=null;
                int pages=1;
                if(mime.equals("application/pdf")){
                    try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
                        PdfRenderer pdf=new PdfRenderer(fd);
                        PdfRenderer.Page sheet=pdf.openPage(page)){
                        pages=pdf.getPageCount();
                        float scale=Math.min(1800f/sheet.getWidth(),2400f/sheet.getHeight());
                        image=Bitmap.createBitmap(Math.max(1,Math.round(sheet.getWidth()*scale)),
                                Math.max(1,Math.round(sheet.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                        image.eraseColor(Color.WHITE);
                        sheet.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    }
                }else if(mime.startsWith("image/")){
                    BitmapFactory.Options opts=new BitmapFactory.Options();
                    opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(file.getPath(),opts);
                    opts.inJustDecodeBounds=false;
                    opts.inSampleSize=1;
                    while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2400)opts.inSampleSize*=2;
                    image=BitmapFactory.decodeFile(file.getPath(),opts);
                    if(image==null)throw new IOException("Image");
                }else text=OfficeExcerpt.read(file,mime);
                Bitmap result=image;
                String excerpt=text;
                int count=pages;
                a.runOnUiThread(()->{
                    if(token!=request||!isShowing())return;
                    content.removeAllViews();
                    if(result!=null)showImage(result);
                    else showText(excerpt);
                    navigation(index,page,count,excerpt!=null,info);
                });
            }catch(Exception e){
                boolean canOpen=verified;
                a.runOnUiThread(()->{
                    if(token!=request||!isShowing())return;
                    message(a.s("doc_unavailable"));
                    navigation(index,0,1,false,canOpen?info:null);
                });
            }
        });
    }

    private void showImage(Bitmap image){
        content.setBackgroundColor(0xff061d30);
        HorizontalScrollView horizontal=new HorizontalScrollView(a);
        ScrollView vertical=new ScrollView(a);
        FrameLayout surface=new FrameLayout(a);
        horizontal.setFillViewport(true);
        vertical.setFillViewport(true);
        ImageView picture=new ImageView(a);
        picture.setTag("preview-image");
        picture.setContentDescription(title);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        picture.setImageBitmap(image);
        picture.setOnClickListener(v->{
            boolean zoom=!v.isSelected();
            v.setSelected(zoom);
            ViewGroup.LayoutParams size=v.getLayoutParams();
            size.width=zoom?content.getWidth()*2:content.getWidth();
            size.height=zoom?Math.max(content.getHeight(),Math.round(size.width*(float)image.getHeight()/image.getWidth())):content.getHeight();
            v.setLayoutParams(size);
        });
        // A ScrollView measures its direct child without a height limit. Constrain the
        // image inside a frame so the unzoomed page fits even for high resolution PDFs.
        surface.addView(picture,new FrameLayout.LayoutParams(1,1));
        vertical.addView(surface,new ScrollView.LayoutParams(-1,-1));
        horizontal.addView(vertical,new HorizontalScrollView.LayoutParams(-1,-1));
        content.addView(horizontal,new FrameLayout.LayoutParams(-1,-1));
        content.post(()->{
            if(picture.isAttachedToWindow()&&!picture.isSelected())
                picture.setLayoutParams(new FrameLayout.LayoutParams(content.getWidth(),content.getHeight()));
        });
    }

    private void showText(String excerpt){
        TextView text=new TextView(a);
        text.setText(excerpt);
        text.setTextSize(14);
        text.setTextColor(0xff0b2637);
        text.setTextIsSelectable(true);
        text.setPadding(a.dp(12),a.dp(12),a.dp(12),a.dp(12));
        text.setTag("preview-text");
        ScrollView scroll=new ScrollView(a);
        scroll.addView(text);
        content.addView(scroll);
    }

    private void navigation(int index,int page,int pages,boolean excerpt,JSONObject info){
        controls.removeAllViews();
        if(index>0||page>0)controls.addView(a.button("‹","preview-prev",()->{
            if(page>0)render(index,page-1);else render(index-1,0);
        }));
        String counter=files.length()>1?a.s("doc_column_file")+" "+(index+1)+"/"+files.length()+"  ·  ":"";
        counter+=excerpt?a.s("doc_excerpt"):(page+1)+" / "+pages;
        TextView position=a.text(counter,12,true);
        position.setTextColor(ThemeSkin.active.secondary);
        position.setGravity(Gravity.CENTER);
        position.setMinHeight(a.dp(35));
        controls.addView(position,new LinearLayout.LayoutParams(0,-2,1));
        if(page+1<pages||index+1<files.length())controls.addView(a.button("›","preview-next",()->{
            if(page+1<pages)render(index,page+1);else render(index+1,0);
        }));
        original.setEnabled(info!=null);
        original.setAlpha(info==null?.4f:1f);
        currentFile=info;
    }

    private void openOriginal(){
        JSONObject info=currentFile;
        if(info==null)return;
        original.setEnabled(false);
        worker.execute(()->{
            try{
                order.verify(info);
                File source=order.child(info.getString("path"));
                File exports=new File(a.getCacheDir(),"exports");
                exports.mkdirs();
                File copy=new File(exports,UUID.randomUUID()+"-"+source.getName());
                OrderDossier.copy(source,copy);
                Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(
                        FileProvider.getUriForFile(a,a.getPackageName()+".provider",copy),
                        info.optString("mime",OrderTransfer.mime(source.getName())))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.runOnUiThread(()->{
                    if(!isShowing())return;
                    original.setEnabled(true);
                    try{a.startActivity(intent);}catch(Exception e){a.error(e);}
                });
            }catch(Exception e){a.runOnUiThread(()->{if(isShowing()){original.setEnabled(true);a.error(e);}});}
        });
    }
}
