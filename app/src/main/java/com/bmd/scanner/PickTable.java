package com.bmd.scanner;

import android.graphics.*;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** The printed BMD pick form has no expiry column. Read its numeric fields
 * independently of handwritten checks, warehouse codes and the carrier account. */
final class PickTable {
    private static final Pattern ARTICLE=Pattern.compile("PRO[0-9]{4}");
    private static final Pattern UNITS=Pattern.compile("(?i)^[✓✔√vwüư/\\\\'\" ]*([1-9][0-9]{0,3})$");

    private static final class Vote {
        final Map<String,Integer> counts=new LinkedHashMap<>();
        void add(String s){if(!s.isEmpty())counts.put(s,counts.getOrDefault(s,0)+1);}
        String best(int minimum){
            int high=0;String result="";
            for(Map.Entry<String,Integer> entry:counts.entrySet()){
                if(entry.getValue()>high){high=entry.getValue();result=entry.getKey();}
                else if(entry.getValue()==high)result="";
            }
            return high>=minimum?result:"";
        }
    }

    private static final class Row {
        final float y;
        final Vote part=new Vote(), units=new Vote(), lot=new Vote();
        boolean wideQuantity;
        Row(float y){this.y=y;}
        void accept(int column,String value){
            String token=Normalizer.normalize(value,Normalizer.Form.NFD)
                .replaceAll("\\p{M}","").toUpperCase(Locale.ROOT).replace(" ","");
            if(column==0 && ARTICLE.matcher(token).matches())part.add(token);
            if(column==1){
                Matcher m=UNITS.matcher(token);
                if(m.matches())units.add(m.group(1));
            }
            if(column==2 && token.matches("[0-9]{7}"))lot.add(token);
        }
        String line(){
            String id=part.best(2),n=units.best(1),batch=lot.best(2);
            if(id.isEmpty()||n.isEmpty()||batch.isEmpty())return (id.isEmpty()?"PRO?":id)+" ?";
            return id+" "+n+" "+batch;
        }
    }

    private final List<Row> rows=new ArrayList<>();
    private final int partX,lotX,top,bottom;
    private final float height;

    private PickTable(Rect part,Rect lot,int end,Bitmap image){
        height=lot.height();
        partX=part.left;lotX=lot.left;
        top=Math.max(0,lot.bottom+Math.round(.3f*height));
        bottom=Math.min(image.getHeight(),end+Math.round(.9f*height));
    }

    static boolean refine(TextRecognizer reader,Bitmap image,List<List<Text.Element>> bands,
                          List<String> lines)throws Exception {
        int header=-1;
        for(int i=0;i<lines.size();i++)if(PicklistData.undatedHeader(lines.get(i))){header=i;break;}
        if(header<0)return false;
        Rect part=null,lot=null;
        for(Text.Element e:bands.get(header)){
            if(part==null&&"part".equalsIgnoreCase(e.getText()))part=e.getBoundingBox();
            if("lot".equalsIgnoreCase(e.getText()))lot=e.getBoundingBox();
        }
        if(part==null||lot==null||lot.height()<4||lot.left<=part.right)return false;
        int last=header,end=0;
        for(int i=header+1;i<lines.size();i++) {
            if(lines.get(i).matches("(?i)^(Total|Shipment Remarks|Packed by)\\b.*"))break;
            for(Text.Element e:bands.get(i)){
                Rect r=e.getBoundingBox();
                if((Math.abs(r.left-part.left)<lot.height()*2 && e.getText().matches("(?i)PR.*"))
                        || (Math.abs(r.left-lot.left)<lot.height() && e.getText().matches("\\d{6,8}"))){
                    last=i;
                    end=Math.max(end,r.bottom);
                }
            }
        }
        if(last==header)return false;
        PickTable table=new PickTable(part,lot,end,image);
        if(table.bottom-table.top<lot.height())return false;
        table.readOriginal(bands.subList(header+1,last+1));
        if(table.rows.isEmpty())return false;
        table.readDetails(reader,image);
        for(Row row:table.rows)row.wideQuantity=row.units.counts.keySet().stream().anyMatch(n->n.length()>2);
        table.readColumns(reader,image,4,1.30f,true);
        table.readColumns(reader,image,5,1.20f,true);
        table.readColumns(reader,image,4,1.25f,false);
        for(int i=last+1;i<lines.size();i++){
            if(!lines.get(i).matches("(?i)^Total\\b.*"))continue;
            Rect label=bands.get(i).get(0).getBoundingBox();
            String total=table.readTotal(reader,image,label);
            if(!total.isEmpty())lines.set(i,"Total "+total);
            break;
        }
        List<String> result=new ArrayList<>();
        for(Row row:table.rows)result.add(row.line());
        lines.subList(header+1,last+1).clear();
        lines.addAll(header+1,result);
        return true;
    }

    private Row nearest(float y){
        Row found=null;
        float limit=height*.74f;
        for(Row row:rows)if(Math.abs(row.y-y)<limit){found=row;limit=Math.abs(row.y-y);}
        return found;
    }

    private void readOriginal(List<List<Text.Element>> bands){
        for(List<Text.Element> band:bands)for(Text.Element e:band){
            Rect r=e.getBoundingBox();
            if(Math.abs(r.left-partX)<height*2 && e.getText().matches("(?i)PR.*") && nearest(r.exactCenterY())==null)
                rows.add(new Row(r.exactCenterY()));
        }
        for(List<Text.Element> band:bands)for(Text.Element e:band){
            Rect r=e.getBoundingBox();
            if(Math.abs(r.left-lotX)<height && e.getText().matches("[0-9]{7}") && nearest(r.exactCenterY())==null)
                rows.add(new Row(r.exactCenterY()));
        }
        rows.sort(Comparator.comparingDouble(row->row.y));
        for(List<Text.Element> band:bands)for(Text.Element e:band){
            Rect r=e.getBoundingBox();
            Row row=nearest(r.exactCenterY());
            if(row==null)continue;
            if(Math.abs(r.left-partX)<height*2)row.accept(0,e.getText());
            else if(Math.abs(r.left-lotX)<height*.6f)row.accept(2,e.getText());
            else if(r.right>lotX-height*1.6f&&r.right<lotX)row.accept(1,e.getText());
        }
    }

    // Keep an independent view including the descriptions and the full
    // quantity width. Single digits can be missed when scanned in isolation.
    private void readDetails(TextRecognizer reader,Bitmap image)throws Exception{
        int pad=Math.round(height*2);
        Rect crop=new Rect(partX-pad,top-3*pad/2,lotX+Math.round(height*7),bottom+pad/2);
        if(!crop.intersect(0,0,image.getWidth(),image.getHeight()))return;
        float scale=Math.min(30/height,(float)Math.sqrt(4_000_000.0/(crop.width()*crop.height())));
        Matrix m=new Matrix();m.setScale(scale,scale);
        Bitmap zoom=Bitmap.createBitmap(image,crop.left,crop.top,crop.width(),crop.height(),m,true);
        try{
            for(List<Text.Element> band:PicklistReader.bands(reader,zoom))for(Text.Element e:band){
                Rect r=e.getBoundingBox();
                Row row=nearest(r.exactCenterY()/scale+crop.top);
                if(row==null)continue;
                float left=r.left/scale+crop.left,right=r.right/scale+crop.left;
                if(Math.abs(left-partX)<height*2)row.accept(0,e.getText());
                if(right>lotX-height*1.6f&&right<lotX)row.accept(1,e.getText());
            }
        }finally{if(zoom!=image)zoom.recycle();}
    }

    private String readTotal(TextRecognizer reader,Bitmap image,Rect label)throws Exception{
        int pad=Math.round(height);
        Rect crop=new Rect(label.left-pad,label.top-pad,lotX+pad,label.bottom+pad);
        if(!crop.intersect(0,0,image.getWidth(),image.getHeight()))return "";
        Matrix m=new Matrix();m.setScale(35/height,35/height);
        Bitmap zoom=Bitmap.createBitmap(image,crop.left,crop.top,crop.width(),crop.height(),m,true);
        try{
            for(List<Text.Element> band:PicklistReader.bands(reader,zoom)){
                Matcher total=Pattern.compile("(?i)^Total\\s+(\\d{1,5})$").matcher(PicklistReader.line(band));
                if(total.matches())return total.group(1);
            }
            return "";
        }finally{if(zoom!=image)zoom.recycle();}
    }

    // Some camera streams repeat neighbouring pixel rows/columns at low
    // resolution. Collapse near-identical samples before magnifying the type.
    private static Bitmap strip(Bitmap src,Rect b,boolean collapse,int[] y){
        int w=b.width(),h=b.height();int[] pix=new int[w*h];
        src.getPixels(pix,0,w,b.left,b.top,w,h);
        int[] x=new int[w];int nx=0,ny=0;
        for(int i=0;i<pix.length;i++){
            int v=Color.red(pix[i]); // suppress red pen underlines
            pix[i]=Color.rgb(v,v,v);
        }
        if(!collapse){
            for(int j=0;j<h;j++)y[j]=j;
            return Bitmap.createBitmap(pix,w,h,Bitmap.Config.ARGB_8888);
        }
        for(int i=0;i<w;i++){
            int d=0;
            if(i>0)for(int j=0;j<h;j++)d+=Math.abs((pix[j*w+i]&255)-(pix[j*w+i-1]&255));
            if(i==0||d>8*h)x[nx++]=i;
        }
        for(int j=0;j<h;j++){
            int d=0;
            if(j>0)for(int i=0;i<w;i++)d+=Math.abs((pix[j*w+i]&255)-(pix[(j-1)*w+i]&255));
            if(j==0||d>8*w)y[ny++]=j;
        }
        if(nx<w/2||ny<h/2){
            for(int j=0;j<h;j++)y[j]=j;
            return Bitmap.createBitmap(pix,w,h,Bitmap.Config.ARGB_8888);
        }
        int[] dest=new int[nx*ny];
        for(int j=0;j<ny;j++)for(int i=0;i<nx;i++)dest[j*nx+i]=pix[y[j]*w+x[i]];
        return Bitmap.createBitmap(dest,nx,ny,Bitmap.Config.ARGB_8888);
    }

    private void readColumns(TextRecognizer reader,Bitmap image,int factor,float stretch,boolean collapse)throws Exception{
        int h=bottom-top;
        float u=height/10f;
        float k=Math.min(factor/u,(float)Math.sqrt(4_000_000.0/(220*u*(h+36*u))));
        int width=Math.round(220*u*k),outHeight=Math.round((h+36*u)*k);
        if(width<1||outHeight<1)return;
        Bitmap frame=Bitmap.createBitmap(width,outHeight,Bitmap.Config.ARGB_8888);
        try{
            Canvas canvas=new Canvas(frame);canvas.drawColor(Color.WHITE);
            Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            float v=collapse?1.35f:1.65f,bias=128-152*v;
            paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                v,0,0,0,bias,0,v,0,0,bias,0,0,v,0,bias,0,0,0,1,0})));
            // Offsets are measured in tenths of the printed header height.
            // Isolate the right-aligned units next to the lot. The full-width
            // reading also sees any leading digits that extend into the margin.
            int[] origin={partX,lotX,lotX},left={-9,-23,-4},right={65,-5,52},dest={4,91,131};
            float pad=8*u*k;
            int[][] originalY=new int[3][h];
            int[] heights=new int[3];
            for(int i=0;i<3;i++){
                Rect box=new Rect(origin[i]+Math.round(left[i]*u),top,origin[i]+Math.round(right[i]*u),bottom);
                if(!box.intersect(0,0,image.getWidth(),image.getHeight()))return;
                Bitmap col=strip(image,box,collapse,originalY[i]);
                heights[i]=col.getHeight();
                float start=dest[i]*u*k;
                canvas.drawBitmap(col,null,new RectF(start,pad,start+box.width()*k*(i==2?stretch:1),pad+h*k),paint);
                col.recycle();
            }
            for(List<Text.Element> band:PicklistReader.bands(reader,frame)){
                String[] words={"","",""};
                float[] centers=new float[3];
                for(Text.Element e:band){
                    Rect r=e.getBoundingBox();
                    float x=r.exactCenterX()/(u*k);
                    int col=x<82?0:x<120?1:2;
                    words[col]+=e.getText();
                    // Convert the compacted coordinates back to pixels of the
                    // source page before pairing a lot with its product.
                    int sample=(int)((r.exactCenterY()-pad)*heights[col]/(k*h));
                    if(sample>=0&&sample<heights[col])centers[col]=top+originalY[col][sample]+.5f;
                }
                for(int i=0;i<3;i++){
                    Row row=nearest(centers[i]);
                    if(row!=null&&!(i==1&&row.wideQuantity))row.accept(i,words[i]);
                }
            }
        }finally{frame.recycle();}
    }
}
