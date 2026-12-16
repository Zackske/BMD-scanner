package com.bmd.scanner;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import androidx.core.view.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Full-screen, read-only view of the accepted captures for this picklist. */
final class PicklistPreview extends Dialog {
    private final PicklistActivity owner;
    private final File directory;
    private final List<PicklistData.Page> pages;
    private final ExecutorService loader=Executors.newSingleThreadExecutor();
    private final ShotReview photo;
    private final TextView message,previous,next,position;
    private int index,request;
    private Future<?> pending;

    PicklistPreview(PicklistActivity owner,Context words,String title,File directory,List<PicklistData.Page> pages){
        super(owner,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.owner=owner;
        this.directory=directory;
        this.pages=new ArrayList<>(pages);
        FrameLayout root=new FrameLayout(owner);
        root.setBackgroundColor(ThemeSkin.BMD.background);
        FrameLayout controls=new FrameLayout(owner);
        TextView zoom=button("+  "+owner.s("shot_zoom"),15);
        zoom.setTag("picklist-source-zoom");
        zoom.setTextColor(0xff95f1ff);
        photo=new ShotReview(owner,new ProductCatalog(),zoom,words);
        photo.setTag("picklist-source-photo");
        photo.setOnClickListener(v->controls.setVisibility(controls.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        root.addView(photo,new FrameLayout.LayoutParams(-1,-1));
        message=new TextView(owner);
        message.setGravity(Gravity.CENTER);
        message.setTextColor(Color.WHITE);
        root.addView(message,new FrameLayout.LayoutParams(-1,-1));
        root.addView(controls,new FrameLayout.LayoutParams(-1,-1));
        ViewCompat.setOnApplyWindowInsetsListener(controls,(view,insets)->{
            androidx.core.graphics.Insets cutout=insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            view.setPadding(cutout.left,cutout.top,cutout.right,cutout.bottom);
            return insets;
        });

        // Keep the title legible even when the white paper fills the viewport.
        View shade=new View(owner);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xf400152d,0xc500152d,0x0000152d}));
        controls.addView(shade,new FrameLayout.LayoutParams(-1,dp(102),Gravity.TOP));
        HeaderWordmark heading=new HeaderWordmark(owner);
        heading.useHomeRules();
        heading.useReadableText();
        heading.setText(title);
        heading.setTypeface(ReferenceArt.menuFace(owner,title));
        heading.setIncludeFontPadding(false);
        heading.setGravity(Gravity.CENTER);
        heading.setMaxLines(1);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                heading,11,21,1,TypedValue.COMPLEX_UNIT_SP);
        FrameLayout.LayoutParams head=new FrameLayout.LayoutParams(-1,dp(43),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        head.setMargins(dp(68),dp(21),dp(68),0);
        controls.addView(heading,head);
        TextView close=button("×",26);
        close.setTag("picklist-source-close");
        close.setPadding(0,0,0,0);
        close.setContentDescription(owner.s("close"));
        close.setOnClickListener(v->dismiss());
        FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(dp(46),dp(46),Gravity.TOP|Gravity.END);
        corner.topMargin=dp(19);
        corner.setMarginEnd(dp(12));
        controls.addView(close,corner);

        LinearLayout bar=new LinearLayout(owner);
        bar.setGravity(Gravity.CENTER);
        previous=button("‹",26);
        next=button("›",26);
        previous.setTag("picklist-source-prev");
        next.setTag("picklist-source-next");
        previous.setOnClickListener(v->render(index-1));
        next.setOnClickListener(v->render(index+1));
        position=new TextView(owner);
        position.setGravity(Gravity.CENTER);
        position.setTextColor(Color.WHITE);
        position.setTypeface(ReferenceArt.face(owner,false,800));
        if(pages.size()>1){
            bar.addView(previous,new LinearLayout.LayoutParams(dp(46),dp(46)));
            bar.addView(position,new LinearLayout.LayoutParams(dp(74),dp(46)));
            bar.addView(next,new LinearLayout.LayoutParams(dp(46),dp(46)));
        }
        zoom.setMaxLines(1);
        zoom.setAutoSizeTextTypeUniformWithConfiguration(9,15,1,TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams zoomSize=new LinearLayout.LayoutParams(dp(134),dp(46));
        if(pages.size()>1)zoomSize.setMarginStart(dp(10));
        bar.addView(zoom,zoomSize);
        FrameLayout.LayoutParams bottom=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        bottom.bottomMargin=dp(24);
        controls.addView(bar,bottom);
        setContentView(root);
        setCanceledOnTouchOutside(false);
    }

    private int dp(float value){return Math.round(value*owner.getResources().getDisplayMetrics().density);}

    private TextView button(String text,int size){
        TextView button=new TextView(owner);
        button.setGravity(Gravity.CENTER);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTypeface(ReferenceArt.face(owner,false,800));
        button.setIncludeFontPadding(false);
        button.setTextSize(size);
        button.setPadding(dp(6),0,dp(6),0);
        button.setFocusable(true);
        GradientDrawable capsule=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ThemeSkin.BMD.top,ThemeSkin.BMD.bottom});
        capsule.setStroke(dp(1),ThemeSkin.BMD.accent);
        capsule.setCornerRadius(dp(24));
        button.setBackground(capsule);
        return button;
    }

    void open(int recent){
        Window window=getWindow();
        WindowCompat.setDecorFitsSystemWindows(window,false);
        window.setLayout(-1,-1);
        show();
        WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(window,window.getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
        render(recent>=0&&recent<pages.size()?recent:pages.size()-1);
    }

    private void render(int page){
        if(page<0||page>=pages.size())return;
        index=page;
        int token=++request;
        if(pending!=null)pending.cancel(true);
        previous.setEnabled(page>0);
        next.setEnabled(page+1<pages.size());
        previous.setAlpha(previous.isEnabled()?1f:.3f);
        next.setAlpha(next.isEnabled()?1f:.3f);
        previous.setContentDescription(owner.s("pl_picklist")+" "+page);
        next.setContentDescription(owner.s("pl_picklist")+" "+(page+2));
        position.setText((page+1)+" / "+pages.size());
        photo.clear();
        message.setVisibility(View.VISIBLE);
        message.setText(owner.s("busy"));
        pending=loader.submit(()->{
            Bitmap result;
            try{result=load(page);}
            catch(Exception unavailable){result=null;}
            Bitmap image=result;
            owner.runOnUiThread(()->{
                if(token!=request||!isShowing()){
                    if(image!=null)image.recycle();
                    return;
                }
                if(image==null){message.setText(owner.s("doc_unavailable"));return;}
                message.setVisibility(View.GONE);
                photo.show(image,Collections.emptyList());
            });
        });
    }

    private Bitmap load(int page)throws IOException{
        PicklistData.Page p=pages.get(page);
        File file;
        int sheet=p.sheet;
        if(!p.source.isEmpty()){
            file=new File(directory,p.source).getCanonicalFile();
            if(!directory.getCanonicalFile().equals(file.getParentFile()))throw new IOException("Invalid source");
        }else{
            // Older drafts have no per-page filename. Never guess between retakes.
            File[] files=directory.listFiles(f->f.isFile()&&(f.getName().startsWith("page-")||f.getName().startsWith("source-")));
            if(files==null||files.length==0)throw new IOException("Missing source");
            if(files.length==1&&files[0].getName().endsWith(".pdf")){
                file=files[0];
                sheet=page;
            }else{
                if(files.length!=pages.size())throw new IOException("Ambiguous source");
                Arrays.sort(files,Comparator.comparingLong(File::lastModified));
                file=files[page];
            }
        }
        if(!file.getName().toLowerCase(Locale.ROOT).endsWith(".pdf"))return PicklistReader.uprightPhoto(file);
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer pdf=new PdfRenderer(fd);PdfRenderer.Page source=pdf.openPage(sheet)){
            float ratio=2600f/Math.max(source.getWidth(),source.getHeight());
            Bitmap image=Bitmap.createBitmap(Math.max(1,Math.round(source.getWidth()*ratio)),
                    Math.max(1,Math.round(source.getHeight()*ratio)),Bitmap.Config.ARGB_8888);
            image.eraseColor(Color.WHITE);
            source.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return image;
        }
    }

    @Override protected void onStop(){
        request++;
        loader.shutdownNow();
        photo.clear();
        super.onStop();
    }
}
