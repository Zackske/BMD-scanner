package com.bmd.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextPaint;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;

/** Home keeps the wordmark, four navigation tiles and two independent shortcuts. */
final class ReferenceHome extends FrameLayout {
    private static final Rect SCANNER_STAR_LEFT=new Rect(138,191,163,221);
    private static final Rect SCANNER_STAR_TOP=new Rect(262,115,287,145);
    private static final Rect SCANNER_STAR_SMALL=new Rect(283,135,304,157);
    private static final Rect ORIGINAL_SCANNER_BODY=new Rect(144,138,274,301);
    private final HomeTile[] tiles=new HomeTile[4];
    private final View identity,footer;
    // The visible rim is smaller than the touch target.
    private static final float SETTINGS_INSET=.125f;
    private static final int SETTINGS_CENTER_Y=72;
    private final ImageButton settings;
    private final ChatGPTButton chatGPT;
    private final UiArt.Brand brand;
    private final String name;
    private float artworkScale,brandInkTop=Float.NaN;
    private int brandMeasureWidth,brandMeasureHeight;
    private HomeGeometry geometry;

    ReferenceHome(Context context,String name,String[] labels,Runnable[] actions,String settingsLabel,Runnable openSettings){
        super(context);
        this.name=name;
        setTag("reference-home");
        setWillNotDraw(false);
        setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        setBackgroundColor(ThemeSkin.active.background);
        identity=marker("home-identity","BMD "+name);
        settings=new ImageButton(context);
        settings.setTag("settings");
        settings.setContentDescription(settingsLabel);
        settings.setTooltipText(settingsLabel);
        settings.setOnClickListener(v->openSettings.run());
        settings.setPadding(0,0,0,0);
        settings.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        settings.setImageDrawable(new SettingsGears());
        GradientDrawable face=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ThemeSkin.active.halo,ThemeSkin.active.top,ThemeSkin.active.bottom});
        face.setShape(GradientDrawable.OVAL);
        face.setStroke(Math.max(1,Math.round(1.5f*getResources().getDisplayMetrics().density)),0xffc2dbe9);
        settings.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff),new InsetDrawable(face,SETTINGS_INSET),null));
        addView(settings);
        String[] tags={"qr","product-orders","photo","list"};
        int[] colours={HomeTile.BLUE,HomeTile.YELLOW,HomeTile.GREEN,HomeTile.PURPLE};
        int[] icons={R.drawable.ref_scan_final_check,OrderFolder.ARTWORK,
                R.drawable.ref_home_customers,R.drawable.ref_home_instructions};
        for(int i=0;i<tiles.length;i++){
            HomeTile tile=new HomeTile(context,colours[i],icons[i],labels[i]);
            tile.setTag(tags[i]);
            Runnable action=actions[i];
            tile.setOnClickListener(v->action.run());
            tiles[i]=tile;
            addView(tile);
        }
        chatGPT=new ChatGPTButton(context);
        chatGPT.setTag("home-chatgpt");
        addView(chatGPT);
        brand=new UiArt.Brand(context);
        footer=marker("home-brand","Blue Medical, A Translumina Group Company");
    }

    private View marker(String tag,String label){
        View view=new View(getContext());
        view.setTag(tag);
        view.setContentDescription(label);
        view.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        addView(view);
        return view;
    }

    void chatGPT(String label,Runnable open){
        chatGPT.setContentDescription(label);
        chatGPT.setTooltipText(label);
        chatGPT.setOnClickListener(v->open.run());
    }

    private static void place(View child,int l,int t,int r,int b){
        child.measure(MeasureSpec.makeMeasureSpec(r-l,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(b-t,MeasureSpec.EXACTLY));
        child.layout(l,t,r,b);
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        float density=getResources().getDisplayMetrics().density;
        geometry=new HomeGeometry(r-l,b-t,4*density);
        float scale=geometry.scale;
        for(int i=0;i<tiles.length;i++){
            int x=i%2==0?38:439,y=i<2?477:909;
            place(tiles[i],Math.round(geometry.left+x*scale),Math.round(geometry.y(y)),
                    Math.round(geometry.left+(x+392)*scale),Math.round(geometry.y(y+422)));
        }
        int diameter=Math.round(Math.min(180*scale,Math.max(48*density,116*scale)));
        int inset=(int)(diameter*SETTINGS_INSET);
        int right=Math.min(getWidth(),tiles[1].getRight()+inset);
        int mid=Math.max(diameter/2,Math.round(geometry.y(SETTINGS_CENTER_Y)));
        int pad=inset+Math.round((diameter-2*inset)*.17f);
        settings.setPadding(pad,pad,pad,pad);
        place(settings,right-diameter,mid-diameter/2,right,mid-diameter/2+diameter);
        place(identity,tiles[0].getLeft(),Math.round(geometry.y(32)),tiles[1].getRight()-diameter-Math.round(22*scale),Math.round(geometry.y(250)));
        artworkScale=Math.min(identity.getWidth()/740f,identity.getHeight()/245f);

        float[] logo=geometry.brand();
        place(footer,Math.round(logo[0]),Math.round(logo[1]),Math.round(logo[2]),Math.round(logo[3]));
        brand.layout(0,0,footer.getWidth(),footer.getHeight());
        measureBrandInk();
        int[] anchor=geometry.shortcutBounds(density);
        float lineTop=ReferenceArt.ribbonTopBetween(getWidth(),geometry.shortcutVisibleBottom(density),
                footer.getTop()+brandInkTop,anchor[0],anchor[2]);
        int[] box=geometry.shortcutBetweenTilesAndRibbon(density,lineTop);
        chatGPT.fitVisualHeight(geometry.shortcutVisualLimit(density));
        place(chatGPT,box[0],box[1],box[2],box[3]);
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        ReferenceArt.background(canvas,getWidth(),getHeight(),false);
        float scale=artworkScale;
        float left=identity.getLeft()+identity.getWidth()/2f-437*scale;
        float y=identity.getTop()+identity.getHeight()/2f-105*scale;
        drawHomeScanner(canvas,left,y,205*scale,scale);
        drawWordmark(canvas,left+245*scale,y,205*scale,545*scale);
        ReferenceArt.ribbonBetween(canvas,getWidth(),identity.getBottom(),tiles[0].getTop(),ThemeSkin.active,false);
        ReferenceArt.ribbonBetween(canvas,getWidth(),geometry.shortcutVisibleBottom(getResources().getDisplayMetrics().density),
                footer.getTop()+brandInkTop,ThemeSkin.active,true);
        canvas.save();
        canvas.translate(footer.getLeft(),footer.getTop());
        brand.draw(canvas);
        canvas.restore();
        chatGPT.drawAmbient(canvas);
    }

    private void drawHomeScanner(Canvas canvas,float left,float y,float height,float scale){
        ThemeSkin skin=ThemeSkin.active;
        Bitmap shell=ReferenceArt.homeScanner(getContext(),skin);
        float previousHeight=height*.97f*1.10f;
        float shellHeight=previousHeight*1.10f;
        float shellWidth=shellHeight*shell.getWidth()/shell.getHeight();
        float x=left+68*scale,top=y+height*.065f-(shellHeight-previousHeight);
        Paint art=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(shell,null,new RectF(x,top,x+shellWidth,top+shellHeight),art);

        boolean ocean=skin==ThemeSkin.BMD;
        float originX=x+shellWidth*(ocean?.732f:.672f);
        float originY=top+shellHeight*(ocean?.295f:.238f);
        float length=350*scale,endY=originY+length*.22f;
        int rgb=(ocean?0xff32daff:skin==ThemeSkin.DARK?0xffe3edf8:skin.accent)&0x00ffffff;
        art.setShader(new LinearGradient(originX,originY,originX+length,endY,
            new int[]{0xd0000000|rgb,0x64000000|rgb,rgb},new float[]{0,.32f,1},Shader.TileMode.CLAMP));
        art.setMaskFilter(new BlurMaskFilter(Math.max(1,5*scale),BlurMaskFilter.Blur.NORMAL));
        Path cone=new Path();
        cone.moveTo(originX,originY);
        cone.lineTo(originX+length,endY-63*scale);
        cone.lineTo(originX+length,endY+63*scale);
        cone.close();
        canvas.drawPath(cone,art);
        art.setMaskFilter(null);
        art.setShader(null);
        Bitmap original=ReferenceArt.bitmap(getContext(),R.drawable.launcher_foreground);
        float bodyLeft=x+shellWidth*(ocean?.12f:.114f);
        float bodyTop=top+shellHeight*(ocean?.06f:.039f);
        float factorX=shellWidth*(ocean?.77f:.726f)/ORIGINAL_SCANNER_BODY.width();
        float factorY=shellHeight*(ocean?.90f:.911f)/ORIGINAL_SCANNER_BODY.height();
        drawScannerStar(canvas,original,SCANNER_STAR_LEFT,bodyLeft,bodyTop,factorX,factorY,art);
        drawScannerStar(canvas,original,SCANNER_STAR_TOP,bodyLeft,bodyTop,factorX,factorY,art);
        drawScannerStar(canvas,original,SCANNER_STAR_SMALL,bodyLeft,bodyTop,factorX,factorY,art);
    }

    private static void drawScannerStar(Canvas canvas,Bitmap original,Rect crop,float bodyLeft,float bodyTop,float factorX,float factorY,Paint paint){
        float x=bodyLeft+(crop.left-ORIGINAL_SCANNER_BODY.left)*factorX;
        float y=bodyTop+(crop.top-ORIGINAL_SCANNER_BODY.top)*factorY;
        canvas.drawBitmap(original,crop,new RectF(x,y,x+crop.width()*factorX,y+crop.height()*factorY),paint);
    }

    private void measureBrandInk(){
        int width=brand.getWidth(),height=brand.getHeight();
        if(!Float.isNaN(brandInkTop)&&brandMeasureWidth==width&&brandMeasureHeight==height)return;
        Bitmap mask=Bitmap.createBitmap(Math.max(1,width),Math.max(1,height),Bitmap.Config.ARGB_8888);
        try{brand.draw(new Canvas(mask));int[] pixels=new int[width*height];mask.getPixels(pixels,0,width,0,0,width,height);brandInkTop=0;
            outer:for(int y=0;y<height;y++)for(int x=0;x<width;x++)if(Color.alpha(pixels[y*width+x])>12){brandInkTop=y;break outer;}
            brandMeasureWidth=width;brandMeasureHeight=height;
        }finally{mask.recycle();}
    }

    private void drawWordmark(Canvas canvas,float x,float y,float height,float availableWidth){
        String heading=name;
        TextPaint namePaint=new TextPaint(3);namePaint.setTypeface(ReferenceArt.headerFace(getContext(),heading));namePaint.setTextSize(100);
        TextPaint initials=new TextPaint(3);initials.setTypeface(ReferenceArt.face(getContext(),true,850));initials.setTextSize(100);
        Rect nameInk=new Rect(),initialsInk=new Rect();namePaint.getTextBounds(heading,0,heading.length(),nameInk);initials.getTextBounds("BMD",0,3,initialsInk);
        float factor=Math.min(height*.34f/Math.max(1,nameInk.height()),availableWidth/Math.max(1,namePaint.measureText(heading)));
        namePaint.setTextSize(100*factor);
        initials.setTextSize(100*Math.min(height*.25f/Math.max(1,initialsInk.height()),availableWidth*.55f/Math.max(1,initials.measureText("BMD"))));
        namePaint.getTextBounds(heading,0,heading.length(),nameInk);initials.getTextBounds("BMD",0,3,initialsInk);
        float total=namePaint.measureText(heading),left=x+(availableWidth-total)/2f,centre=y+height*.69f;
        float top=y+height*.055f;
        float ruleStroke=Math.max(1,2.4f*artworkScale);

        float initialsLeft=x+(availableWidth-initials.measureText("BMD"))/2f;
        HeaderWordmark.rule(canvas,initialsLeft,initialsLeft+initialsInk.width(),top,ruleStroke);
        HeaderWordmark.rule(canvas,left,left+nameInk.width(),centre+nameInk.height()*.75f,ruleStroke);

        float initialsCentre=y+height*.27f;
        initials.setShader(new LinearGradient(0,initialsCentre-initialsInk.height(),0,initialsCentre+initialsInk.height(),new int[]{0xffffffff,0xffd7e5ef,0xff9bb0c0,0xfff3f8fc},null,Shader.TileMode.CLAMP));
        drawOutlinedWord(canvas,"BMD",x+(availableWidth-initials.measureText("BMD"))/2f-initialsInk.left,initialsCentre-(initialsInk.top+initialsInk.bottom)/2f,initials);
        ThemeSkin wordmarkSkin=ThemeSkin.BMD;
        namePaint.setShader(new LinearGradient(left,0,left+Math.max(1,namePaint.measureText(heading)),0,wordmarkSkin.titleGradient(),null,Shader.TileMode.CLAMP));
        drawOutlinedWord(canvas,heading,left-nameInk.left,centre-(nameInk.top+nameInk.bottom)/2f,namePaint);
        float headerNameRight=left+namePaint.measureText(heading);spark(canvas,Math.min(getWidth()-18*artworkScale,headerNameRight+18*artworkScale),centre,13*artworkScale);
    }
    /** A thin contour follows the shaped glyphs, without changing their gradient or layout. */
    private void drawOutlinedWord(Canvas canvas,String text,float x,float y,TextPaint face){
        TextPaint contour=new TextPaint(face);contour.setShader(null);contour.clearShadowLayer();
        contour.setColor(0xff00101f);contour.setStyle(Paint.Style.STROKE);
        contour.setStrokeJoin(Paint.Join.ROUND);contour.setStrokeWidth(Math.max(1.5f,5f*artworkScale));
        canvas.drawText(text,x,y,contour);contour.setColor(0xffc7dae8);contour.setStrokeWidth(Math.max(.8f,1.8f*artworkScale));canvas.drawText(text,x,y,contour);canvas.drawText(text,x,y,face);
    }
    private void spark(Canvas canvas,float x,float y,float r){Paint p=new Paint(3);p.setColor(0xffffd436);Path star=new Path();star.moveTo(x,y-r);star.quadTo(x+r*.15f,y-r*.15f,x+r,y);star.quadTo(x+r*.15f,y+r*.15f,x,y+r);star.quadTo(x-r*.15f,y+r*.15f,x-r,y);star.quadTo(x-r*.15f,y-r*.15f,x,y-r);canvas.drawPath(star,p);}

}

