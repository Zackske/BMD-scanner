package com.bmd.scanner;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;

class ScanOverlay extends View {
    private final Path stockTick=new Path();
    private boolean stock;
    private final Map<Integer,Integer> stockColours=new HashMap<>();
    void stockMode(){stock=true;}
    void drawStock(Canvas c,float d,float w,float h,RectF photo){
        final int green=0xff46ff9a;
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(14*d);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        for(ScanTracker.Item item:entries){
            RectF box=photo==null?new RectF(item.left*w,item.top*h,item.right*w,item.bottom*h)
                :new RectF(photo.left+item.left*photo.width(),photo.top+item.top*photo.height(),
                           photo.left+item.right*photo.width(),photo.top+item.bottom*photo.height());
            if(photo==null){if(!box.intersect(0,0,w,h))continue;}
            else if(!box.intersects(0,0,w,h))continue;
            p.setTextSize(14*d);
            if((entries.size()>15 && (photo==null||Math.min(box.width(),box.height())<36*d)) ||
                (entries.size()>1 && Math.min(box.width(),box.height())<18*d)){
                int colour=stockColours.getOrDefault(item.id,0xffabb8c4);
                String id=Integer.toString(item.id);
                float edge=Math.min(box.width(),box.height());
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xe500182a);
                c.drawRoundRect(box,2*d,2*d,p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(colour);
                p.setStrokeWidth(Math.min(1.7f*d,edge*.14f));
                c.drawRoundRect(box,2*d,2*d,p);
                p.setStyle(Paint.Style.FILL);
                p.setTextSize(Math.min(13*d,edge*.68f));
                if(p.measureText(id)>box.width()*.86f)p.setTextSize(p.getTextSize()*box.width()*.86f/p.measureText(id));
                p.setColor(Color.WHITE);
                c.drawText(id,box.centerX()-p.measureText(id)/2,box.centerY()-(p.ascent()+p.descent())/2,p);
                continue;
            }
            box.inset(-4*d,-4*d);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3.6f*d);
            p.setColor(0xaa002d24);
            c.drawRoundRect(box,4*d,4*d,p);
            p.setStrokeWidth(2*d);
            p.setColor(stockColours.getOrDefault(item.id,0xffabb8c4));
            c.drawRoundRect(box,4*d,4*d,p);
            String number=Integer.toString(item.id);
            float width=28*d+p.measureText(number);
            float x=box.right+3*d;
            if(x+width>w-d)x=box.left-3*d-width;
            x=Math.max(d,Math.min(w-width-d,x));
            float y=Math.max(d,Math.min(h-25*d,box.centerY()-12*d));
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xf5001b2d);
            c.drawRoundRect(x,y,x+width,y+24*d,12*d,12*d,p);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(stockColours.getOrDefault(item.id,0xffabb8c4));
            p.setStrokeWidth(1.4f*d);
            c.drawRoundRect(x,y,x+width,y+24*d,12*d,12*d,p);
            p.setStrokeWidth(2.2f*d);
            p.setColor(green);
            stockTick.rewind();
            stockTick.moveTo(x+6*d,y+12*d);
            stockTick.lineTo(x+10*d,y+16*d);
            stockTick.lineTo(x+17*d,y+8*d);
            c.drawPath(stockTick,p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            c.drawText(number,x+21*d,y+12*d-(p.ascent()+p.descent())/2,p);
        }
    }
    private ProductCatalog catalog=new ProductCatalog();void catalog(ProductCatalog value){catalog=value;}
    private List<ScanTracker.Detection> candidates=new ArrayList<>();void candidates(List<ScanTracker.Detection> value){candidates=value;invalidate();}
    private List<ScanTracker.Detection> links=new ArrayList<>();void links(List<ScanTracker.Detection> value){links=new ArrayList<>(value);invalidate();}
    private float photoRatio=0;void photoAspect(float ratio){photoRatio=ratio;invalidate();}
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private List<ScanTracker.Item> entries=new ArrayList<>();
    ScanOverlay(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
    void update(List<ScanTracker.Item> items){
        if(stock){
            entries=new ArrayList<>();
            stockColours.clear();
            for(ScanTracker.Item i:items){
                StockLedger.Row row=StockLedger.identify(i.value);
                if(row==null)continue;
                stockColours.put(i.id,catalog.colour(row.lot));
                entries.add(i);
            }
            entries.sort(Comparator.comparingDouble(ScanTracker.Item::y).thenComparingDouble(ScanTracker.Item::x));
        }else entries=items;
        invalidate();
    }
    ScanTracker.Detection codeAt(float x,float y){
        List<ScanTracker.Detection> codes=new ArrayList<>(links);for(ScanTracker.Item item:entries)codes.add(new ScanTracker.Detection(item.value,item.kind,item.left,item.top,item.right,item.bottom));
        float padX=12*getResources().getDisplayMetrics().density/Math.max(1,getWidth()),padY=12*getResources().getDisplayMetrics().density/Math.max(1,getHeight()),distance=Float.MAX_VALUE;ScanTracker.Detection found=null;
        for(ScanTracker.Detection code:codes)if(x>=code.left-padX&&x<=code.right+padX&&y>=code.top-padY&&y<=code.bottom+padY){float dx=x-code.x(),dy=y-code.y(),d=dx*dx+dy*dy;if(d<distance){distance=d;found=code;}}return found;
    }
    @Override protected void onDraw(Canvas c){super.onDraw(c);float d=getResources().getDisplayMetrics().density,w=getWidth(),h=getHeight();
        if(stock){drawStock(c,d,w,h,null);return;}
        c.save();if(photoRatio>0){float originalW=w,originalH=h;if(w/h>photoRatio)w=h*photoRatio;else h=w/photoRatio;c.translate((originalW-w)/2,(originalH-h)/2);c.clipRect(0,0,w,h);}
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f*d);p.setColor(Color.WHITE);p.setPathEffect(new DashPathEffect(new float[]{5*d,4*d},0));for(ScanTracker.Detection unknown:candidates)c.drawRoundRect(new RectF(unknown.left*w,unknown.top*h,unknown.right*w,unknown.bottom*h),3*d,3*d,p);p.setPathEffect(null);p.setStyle(Paint.Style.FILL);p.setTextSize(14*d);for(ScanTracker.Detection unknown:candidates)c.drawText("?",unknown.left*w,Math.max(14*d,unknown.top*h),p);
        for(ProductCatalog.Product product:catalog.view(entries)){for(ScanTracker.Item code:product.codes){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setColor(product.conflict?0xffabb8c4:product.colour);c.drawRoundRect(new RectF(code.left*w,code.top*h,code.right*w,code.bottom*h),3*d,3*d,p);}ScanTracker.Item i=product.codes.get(0);String label=(product.conflict?"! ":"✓ ")+product.number;p.setTextSize(13*d);p.setTypeface(Typeface.DEFAULT_BOLD);float width=p.measureText(label)+14*d,x=Math.max(0,Math.min(w-width,i.right*w)),y=Math.max(0,Math.min(h-24*d,i.top*h));p.setStyle(Paint.Style.FILL);p.setColor(0xee001b2d);c.drawRoundRect(x,y,x+width,y+24*d,11*d,11*d,p);p.setColor(product.conflict?0xffabb8c4:product.colour);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.4f*d);c.drawRoundRect(x,y,x+width,y+24*d,11*d,11*d,p);p.setStyle(Paint.Style.FILL);c.drawText(product.conflict?"!":"✓",x+5*d,y+17*d,p);p.setColor(Color.WHITE);c.drawText(Integer.toString(product.number),x+23*d,y+17*d,p);}
        for(ScanTracker.Detection link:links){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setColor(ScannerControls.accent());c.drawRoundRect(new RectF(link.left*w,link.top*h,link.right*w,link.bottom*h),4*d,4*d,p);p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(18*d);c.drawText("↗",Math.min(w-20*d,link.right*w),Math.max(20*d,link.top*h),p);}c.restore();
    }
}
