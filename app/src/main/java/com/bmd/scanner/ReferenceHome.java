package com.bmd.scanner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;

/** Reference-driven artwork with real, accessible Android controls aligned to its tiles. */
final class ReferenceHome extends FrameLayout {
    static final int LEFT=0,TOP=0,RIGHT=868,BOTTOM=1812;
    private final UiArt.ScannerMark scanner;private final UiArt.Brand brand;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private static final Rect SCANNER_STAR_LEFT=new Rect(138,191,163,221);
    private static final Rect SCANNER_STAR_TOP=new Rect(262,115,287,145);
    private static final Rect SCANNER_STAR_SMALL=new Rect(283,135,304,157);
    private static final Rect ORIGINAL_SCANNER_BODY=new Rect(144,138,274,301);
    private final Rect source;
    private final RectF destination=new RectF();
    private final ImageButton chatGPT;
    private final int[] edges=HomeGeometry.EDGES;
    private float[] screenEdges;
    private float artworkScale;private float headerNameRight;
    private float headerOffset=Float.NaN,headerInkBottom;private int headerMeasureWidth,headerMeasureHeight;
    private float brandInkTop=Float.NaN;private int brandMeasureWidth,brandMeasureHeight;
    private HomeGeometry geometry;
    private final View[] targets=new View[6];
    private final RectF[] boxes={new RectF(38,477,430,899),new RectF(439,477,831,899),new RectF(38,909,430,1331),new RectF(439,909,831,1331),new RectF(125,40,766,245),new RectF(190,1490,678,1648)};
    private boolean menu=false,directControl=false;private String menuTitle="";private final boolean dutch;private final String[] labels;private final String name;

    ReferenceHome(Context context,String language,String[] labels,String name,Runnable[] actions){super(context);setTag("reference-home");setWillNotDraw(false);setLayerType(View.LAYER_TYPE_SOFTWARE,null);this.labels=labels;this.name=name;dutch=false;
        scanner=new UiArt.ScannerMark(context);brand=new UiArt.Brand(context);
        chatGPT=new ChatGPTButton(context);chatGPT.setTag("home-chatgpt");chatGPT.setVisibility(GONE);chatGPT.setContentDescription("ChatGPT");
        source=new Rect(LEFT,TOP,RIGHT,BOTTOM);
        String[] tags={"qr","photo","list","settings","home-identity","home-brand"};
        for(int i=0;i<targets.length;i++){final int index=i;View v;if(i<4){Button button=new Button(context);button.setAllCaps(false);button.setText("");button.setPadding(0,0,0,0);button.setMinimumWidth(0);button.setMinimumHeight(0);GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(22*getResources().getDisplayMetrics().density);button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),null,mask));button.setStateListAnimator(null);button.setElevation(0);button.setContentDescription(labels[i]);button.setOnClickListener(view->actions[index].run());v=button;}else{v=new View(context);v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);v.setContentDescription(i==4?"BMD "+name:"Blue Medical, A Translumina Group Company");}v.setTag(tags[i]);targets[i]=v;addView(v,new FrameLayout.LayoutParams(1,1));}
        addView(chatGPT,new FrameLayout.LayoutParams(1,1));setBackgroundColor(ThemeSkin.active.background);
    }
    ReferenceHome menu(String title){menu=true;menuTitle=title;targets[4].setContentDescription(title);setTag("scan-menu");invalidate();return this;}
    ReferenceHome finalControl(){directControl=true;invalidate();return this;}
    ReferenceHome chatGPT(String label,Runnable open){chatGPT.setContentDescription(label);chatGPT.setTooltipText(label);chatGPT.setVisibility(VISIBLE);chatGPT.setOnClickListener(v->open.run());requestLayout();return this;}
    private void fit(int width,int height){geometry=new HomeGeometry(width,height,4*getResources().getDisplayMetrics().density);artworkScale=geometry.scale;screenEdges=geometry.rows;destination.set(geometry.left,0,geometry.right,height);}
    private float screenY(float y){return geometry.y(y);}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){fit(r-l,b-t);for(int i=0;i<targets.length;i++){RectF box=boxes[i];targets[i].layout(Math.round(destination.left+(box.left-LEFT)*artworkScale),Math.round(screenY(box.top)),Math.round(destination.left+(box.right-LEFT)*artworkScale),Math.round(screenY(box.bottom)));}float[] footer=geometry.brand();targets[5].layout(Math.round(footer[0]),Math.round(footer[1]),Math.round(footer[2]),Math.round(footer[3]));if(chatGPT.getVisibility()!=GONE){float density=getResources().getDisplayMetrics().density;brand.layout(0,0,Math.round(footer[2])-Math.round(footer[0]),Math.round(footer[3])-Math.round(footer[1]));measureBrandInk();int[] anchor=geometry.shortcutBounds(density);float lineTop=ReferenceArt.ribbonTopBetween(getWidth(),geometry.shortcutVisibleBottom(density),Math.round(footer[1])+brandInkTop,anchor[0],anchor[2]);int[] box=geometry.shortcutBetweenTilesAndRibbon(density,lineTop);((ChatGPTButton)chatGPT).fitVisualHeight(geometry.shortcutVisualLimit(density));chatGPT.layout(box[0],box[1],box[2],box[3]);}}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);fit(getWidth(),getHeight());
        ReferenceArt.background(canvas,getWidth(),getHeight(),false);
        float[] logo=geometry.brand();
        brand.layout(0,0,Math.round(logo[2])-Math.round(logo[0]),Math.round(logo[3])-Math.round(logo[1]));
        measureBrandInk();
        float shortcutBottom=chatGPT.getVisibility()==VISIBLE?geometry.shortcutVisibleBottom(getResources().getDisplayMetrics().density):screenY(1331);
        if(menu){canvas.save();canvas.translate(0,getHeight());canvas.scale(1,-1);ReferenceArt.ribbon(canvas,getWidth(),getHeight()-geometry.bottomRibbonY()-28*getResources().getDisplayMetrics().density,ThemeSkin.active,true);canvas.restore();}
        else ReferenceArt.ribbonBetween(canvas,getWidth(),shortcutBottom,Math.round(logo[1])+brandInkTop,ThemeSkin.active,true);
        if(!menu){
            centreIdentity();canvas.save();canvas.translate(headerOffset,0);drawIdentity(canvas);canvas.restore();
            ReferenceArt.ribbonBetween(canvas,getWidth(),headerInkBottom,screenY(477),ThemeSkin.active,false);
        }
        canvas.save();canvas.translate(Math.round(logo[0]),Math.round(logo[1]));
        brand.layout(0,0,Math.round(logo[2])-Math.round(logo[0]),Math.round(logo[3])-Math.round(logo[1]));brand.draw(canvas);canvas.restore();
        if(chatGPT.getVisibility()==VISIBLE)((ChatGPTButton)chatGPT).drawAmbient(canvas);
    }
    private void drawIdentity(Canvas canvas){
        RectF id=boxes[4];float scale=artworkScale,left=destination.left,y=screenY(id.top),height=screenY(id.bottom)-y;
        if(menu){
            canvas.save();canvas.translate(left+105*scale,y+height*.1f);
            int size=Math.round(height*.78f);
            scanner.layout(0,0,size,size);scanner.draw(canvas);canvas.restore();
        }else{
            drawHomeScanner(canvas,left,y,height,scale);
        }
        float wordmarkOffset = menu ? 260 : 245;
        drawWordmark(canvas,left+wordmarkOffset*scale,y,height,545*scale);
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

    /** Centre the visible scanner, wordmark and stars once per viewport. */
    private void centreIdentity(){
        int width=getWidth(),height=getHeight();
        if(!Float.isNaN(headerOffset)&&headerMeasureWidth==width&&headerMeasureHeight==height)return;
        RectF id=boxes[4];int band=Math.min(height,Math.max(1,(int)Math.ceil(screenY(id.top)+(screenY(id.bottom)-screenY(id.top))*1.4f+2)));
        Bitmap mask=Bitmap.createBitmap(width,band,Bitmap.Config.ARGB_8888);
        try{
            drawIdentity(new Canvas(mask));int[] pixels=new int[width*band];mask.getPixels(pixels,0,width,0,0,width,band);
            int left=width,right=0;headerInkBottom=0;
            for(int y=0;y<band;y++)for(int x=0;x<width;x++)if(Color.alpha(pixels[y*width+x])>12){left=Math.min(left,x);right=Math.max(right,x+1);headerInkBottom=Math.max(headerInkBottom,y+1);}
            headerOffset=right>left?width/2f-(left+right)/2f:0;
            headerMeasureWidth=width;headerMeasureHeight=height;
            targets[4].setTranslationX(headerOffset);
        }finally{mask.recycle();}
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

    @Override protected void dispatchDraw(Canvas canvas){
        for(int i=0;i<4;i++){
            RectF sourceBox=boxes[i];RectF r=new RectF(destination.left+sourceBox.left*artworkScale,screenY(sourceBox.top),destination.left+sourceBox.right*artworkScale,screenY(sourceBox.bottom));
            int[][] colours=menu?new int[][]{{0xff00e7de,0xff00565d,0xff65fff2},{0xffffcf22,0xffd33a00,0xffffec73},{0xff17b4ff,0xff0721b8,0xff70eaff},{0xffc737ef,0xff480076,0xfff89dff}}:new int[][]{{0xff31bdff,0xff071bc0,0xff73edff},{0xff39f997,0xff006b2b,0xff8affb3},{0xffd34cff,0xff460096,0xfff1a2ff},{0xffffc02d,0xff8e230b,0xffffdb76}};
            android.graphics.drawable.Drawable face=menu?UiArt.tile(colours[i][0],colours[i][1],colours[i][2],r.width()*.14f):ReferenceArt.homeTile(colours[i][0],colours[i][1],colours[i][2],r.width()*.14f);face.setBounds(Math.round(r.left),Math.round(r.top),Math.round(r.right),Math.round(r.bottom));face.draw(canvas);
            int size=Math.round(Math.min(r.width(),r.height())*.69f);float x=r.centerX()-size/2f,y=r.top+r.height()*.385f-size/2f;RectF iconBounds=new RectF(x,y,x+size,y+size);if(menu)ReferenceArt.scanMenuIcon(canvas,getContext(),i,iconBounds);else ReferenceArt.homeTileIcon(canvas,getContext(),i,directControl,iconBounds,colours[i][0]);

            Rect band=new Rect(Math.round(r.left+r.width()*.06f),Math.round(r.top+r.height()*.59f),Math.round(r.right-r.width()*.06f),Math.round(r.bottom-r.height()*.1f));drawLabel(canvas,band,labels[i],false);
        }
        super.dispatchDraw(canvas);
    }
    private void drawWordmark(Canvas canvas,float x,float y,float height,float availableWidth){
        String heading=menu?menuTitle:name;
        TextPaint namePaint=new TextPaint(3);namePaint.setTypeface(ReferenceArt.headerFace(getContext(),heading));namePaint.setTextSize(100);
        TextPaint initials=new TextPaint(3);initials.setTypeface(ReferenceArt.face(getContext(),true,850));initials.setTextSize(100);
        Rect nameInk=new Rect(),initialsInk=new Rect();namePaint.getTextBounds(heading,0,heading.length(),nameInk);initials.getTextBounds("BMD",0,3,initialsInk);
        float factor=Math.min(height*.34f/Math.max(1,nameInk.height()),availableWidth/Math.max(1,namePaint.measureText(heading)));
        namePaint.setTextSize(100*factor);
        initials.setTextSize(100*Math.min(height*.25f/Math.max(1,initialsInk.height()),availableWidth*.55f/Math.max(1,initials.measureText("BMD"))));
        namePaint.getTextBounds(heading,0,heading.length(),nameInk);initials.getTextBounds("BMD",0,3,initialsInk);
        float total=namePaint.measureText(heading),left=x+(availableWidth-total)/2f,centre=y+height*(menu?.48f:.69f);
        float top=menu?centre-nameInk.height()*.82f:y+height*.055f;
        float ruleStroke=Math.max(1,2.4f*artworkScale);
        if(menu)HeaderWordmark.rules(canvas,left-5*artworkScale,left+total+5*artworkScale,top,centre+nameInk.height()*.75f,ruleStroke);
        else{
            float initialsLeft=x+(availableWidth-initials.measureText("BMD"))/2f;
            HeaderWordmark.rule(canvas,initialsLeft,initialsLeft+initialsInk.width(),top,ruleStroke);
            HeaderWordmark.rule(canvas,left-5*artworkScale,left+total+5*artworkScale,centre+nameInk.height()*.75f,ruleStroke);
        }
        if(!menu){
            float initialsCentre=y+height*.27f;
            initials.setShader(new LinearGradient(0,initialsCentre-initialsInk.height(),0,initialsCentre+initialsInk.height(),new int[]{0xffffffff,0xffd7e5ef,0xff9bb0c0,0xfff3f8fc},null,Shader.TileMode.CLAMP));
            drawOutlinedWord(canvas,"BMD",x+(availableWidth-initials.measureText("BMD"))/2f-initialsInk.left,initialsCentre-(initialsInk.top+initialsInk.bottom)/2f,initials);
        }
        ThemeSkin wordmarkSkin = menu ? ThemeSkin.active : ThemeSkin.BMD;
        namePaint.setShader(new LinearGradient(left,0,left+Math.max(1,namePaint.measureText(heading)),0,wordmarkSkin.titleGradient(),null,Shader.TileMode.CLAMP));
        drawOutlinedWord(canvas,heading,left-nameInk.left,centre-(nameInk.top+nameInk.bottom)/2f,namePaint);
        headerNameRight=left+namePaint.measureText(heading);spark(canvas,Math.min(getWidth()-18*artworkScale,headerNameRight+18*artworkScale),centre,13*artworkScale);
    }
    /** A thin contour follows the shaped glyphs, without changing their gradient or layout. */
    private void drawOutlinedWord(Canvas canvas,String text,float x,float y,TextPaint face){
        TextPaint contour=new TextPaint(face);contour.setShader(null);contour.clearShadowLayer();
        contour.setColor(0xff00101f);contour.setStyle(Paint.Style.STROKE);
        contour.setStrokeJoin(Paint.Join.ROUND);contour.setStrokeWidth(Math.max(1.5f,5f*artworkScale));
        canvas.drawText(text,x,y,contour);contour.setColor(0xffc7dae8);contour.setStrokeWidth(Math.max(.8f,1.8f*artworkScale));canvas.drawText(text,x,y,contour);canvas.drawText(text,x,y,face);
    }
    private void drawLabel(Canvas canvas,Rect rect,String text,boolean title){TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);p.setColor(title?ThemeSkin.active.accent:ThemeSkin.active.text);p.setTypeface(title?ReferenceArt.magicFace(getContext(),text):ReferenceArt.face(getContext(),false,850));if(title)p.setShader(new LinearGradient(0,0,rect.width(),0,ThemeSkin.active.titleGradient(),null,Shader.TileMode.CLAMP));StaticLayout layout=null;for(int size=title?62:Math.max(24,Math.round(rect.width()*.14f));size>=14;size--){p.setTextSize(size);layout=StaticLayout.Builder.obtain(text,0,text.length(),p,rect.width()).setAlignment(title?Layout.Alignment.ALIGN_NORMAL:Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();if(layout.getHeight()<=rect.height()-8&&layout.getLineCount()<=(title?1:(text.contains(" ")||text.contains("/")?2:1)))break;}if(layout!=null){if(title){float width=0;for(int line=0;line<layout.getLineCount();line++)width=Math.max(width,layout.getLineWidth(line));headerNameRight=rect.left+width;}canvas.save();canvas.translate(rect.left,rect.top+(rect.height()-layout.getHeight())/2f);layout.draw(canvas);canvas.restore();}}
    private void spark(Canvas canvas,float x,float y,float r){Paint p=new Paint(3);p.setColor(0xffffd436);Path star=new Path();star.moveTo(x,y-r);star.quadTo(x+r*.15f,y-r*.15f,x+r,y);star.quadTo(x+r*.15f,y+r*.15f,x,y+r);star.quadTo(x-r*.15f,y+r*.15f,x-r,y);star.quadTo(x-r*.15f,y-r*.15f,x,y-r);canvas.drawPath(star,p);}

}

