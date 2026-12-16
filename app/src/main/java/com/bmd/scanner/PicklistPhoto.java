package com.bmd.scanner;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;
import java.util.*;
import java.util.regex.*;

/** Second readings of small print. Never replace a complete row with a zoomed one:
 * a single-digit quantity can disappear between the description and lot. */
final class PicklistPhoto {
    private static final Pattern PRODUCT = Pattern.compile("(?i)^PRO\\d{4}\\b.*\\s\\d+\\s+([A-Z0-9._/-]{1,40})\\s+(\\S+)$");
    private static final Pattern ORDER = Pattern.compile("(?i)^[OG0]rder\\s*[:#]?\\s*(\\d{6,12})$");
    private static final int MAX_PIXELS = 5_000_000;

    private static final class Field {
        final int line;
        final Rect box;
        final String original, expiry;
        Field(int line,Rect box,String original,String expiry) {
            this.line=line;
            this.box=box;
            this.original=original;
            this.expiry=expiry;
        }

        // Register each reading against the original word, even if adjacent
        // rows happen to have identical article numbers and expiry dates.
        String candidate(List<List<Text.Element>> bands,Rect crop,float scale) {
            String result=null;
            for(List<Text.Element> band:bands) {
                if(band.size()<2)continue;
                Text.Element lot=band.get(band.size()-2);
                Rect bounds=lot.getBoundingBox();
                if(Math.abs(bounds.exactCenterY()/scale+crop.top-box.exactCenterY())>box.height()*.48f ||
                   Math.abs(bounds.exactCenterX()/scale+crop.left-box.exactCenterX())>box.width()*.28f)continue;
                if(!expiry.equals(PicklistData.date(band.get(band.size()-1).getText())))continue;
                String value=lot.getText();
                if(result!=null || value.length()!=original.length() ||
                   !value.matches("[A-Za-z0-9._/-]+"))return null;
                result=value;
            }
            return result;
        }
    }

    static void refine(TextRecognizer reader,Bitmap image,List<List<Text.Element>> bands,
                       List<String> lines)throws Exception {
        // A carrier account on the same baseline belongs to the right-hand column.
        for(int i=0;i<bands.size();i++){
            List<Text.Element> band=bands.get(i);
            for(int j=1;j<band.size();j++){
                Rect previous=band.get(j-1).getBoundingBox(), next=band.get(j).getBoundingBox();
                if(next.left-previous.right<Math.max(previous.height()*5,image.getWidth()/6))continue;
                String prefix=PicklistReader.line(band.subList(0,j));
                if(PicklistCustomer.isCode(prefix))lines.set(i,prefix);
            }
        }
        if(PickTable.refine(reader,image,bands,lines))return;
        List<Field> fields=new ArrayList<>();
        Rect table=new Rect();
        for(int i=0;i<lines.size();i++) {
            Matcher m=PRODUCT.matcher(lines.get(i));
            if(!m.matches())continue;
            List<Text.Element> band=bands.get(i);
            if(band.size()<3)continue;
            Text.Element lot=band.get(band.size()-2);
            String expiry=PicklistData.date(m.group(2));
            if(!lot.getText().equals(m.group(1))||expiry.isEmpty())continue;
            Rect box=lot.getBoundingBox();
            fields.add(new Field(i,box,m.group(1),expiry));
            table.union(box);
            table.union(band.get(band.size()-1).getBoundingBox());
            table.union(band.get(band.size()-3).getBoundingBox());
        }
        if(fields.isEmpty())return;
        int pad=fields.get(0).box.height()*3;
        table.inset(-pad,-pad);
        if(!table.intersect(0,0,image.getWidth(),image.getHeight()))return;
        // Include the heading where it fits. On larger pages prioritise the lot column.
        Rect crop=new Rect(0,0,image.getWidth(),table.bottom);
        if((long)crop.width()*crop.height()*9>MAX_PIXELS)crop=table;
        float max=(float)Math.sqrt(MAX_PIXELS/(double)(crop.width()*crop.height()));
        if(max<1.5f)return;
        float first=Math.min(2f,max*.75f),second=Math.min(3f,max);
        List<List<Text.Element>> a=readCrop(reader,image,crop,first);
        List<List<Text.Element>> b=readCrop(reader,image,crop,second);
        for(Field field:fields) {
            String x=field.candidate(a,crop,first),y=field.candidate(b,crop,second);
            if(x==null || !x.equals(y) || x.equals(field.original))continue;
            String line=lines.get(field.line);
            Matcher m=PRODUCT.matcher(line);
            if(m.matches())lines.set(field.line,line.substring(0,m.start(1))+x+line.substring(m.end(1)));
        }
        // Only recover a damaged heading when both crops read an explicit Order
        // label and the original digits agree. Never use a shipment or invoice ID.
        for(int i=0;i<fields.get(0).line;i++) {
            Matcher m=ORDER.matcher(lines.get(i));
            if(!m.matches() || lines.get(i).regionMatches(true,0,"Order",0,5))continue;
            String order="Order "+m.group(1);
            if(hasLine(a,order)&&hasLine(b,order))lines.set(i,order);
        }
    }

    private static boolean hasLine(List<List<Text.Element>> bands,String value) {
        for(List<Text.Element> band:bands)if(value.equalsIgnoreCase(PicklistReader.line(band)))return true;
        return false;
    }

    private static List<List<Text.Element>> readCrop(TextRecognizer reader,Bitmap image,
                                                     Rect crop,float scale)throws Exception {
        Matrix m=new Matrix();
        m.setScale(scale,scale);
        Bitmap zoom=Bitmap.createBitmap(image,crop.left,crop.top,crop.width(),crop.height(),m,true);
        try{return PicklistReader.bands(reader,zoom);}
        finally{if(zoom!=image)zoom.recycle();}
    }
}
