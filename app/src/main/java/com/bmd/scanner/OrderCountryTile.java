package com.bmd.scanner;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;
import android.widget.LinearLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Shared country silhouette, flag palette and name panel for order history and picklist review. */
class OrderCountryTile extends LinearLayout {
    final LinearLayout left,details;
    private final ImageView map;
    private final GradientDrawable surface=new GradientDrawable();

    OrderCountryTile(Context context,int panelColour){
        super(context);
        setOrientation(HORIZONTAL);
        setPadding(dp(8),dp(7),dp(7),dp(7));
        surface.setOrientation(GradientDrawable.Orientation.TL_BR);
        surface.setCornerRadius(dp(20));
        surface.setStroke(dp(1),Color.rgb(211,226,238));
        setBackground(surface);
        left=new LinearLayout(context);
        left.setOrientation(VERTICAL);
        left.setPadding(0,0,dp(6),0);
        addView(left,new LinearLayout.LayoutParams(0,-1,40));
        map=new ImageView(context);
        map.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        map.setScaleType(ImageView.ScaleType.FIT_CENTER);
        left.addView(map,new LinearLayout.LayoutParams(-1,0,1));
        details=new LinearLayout(context);
        details.setOrientation(VERTICAL);
        details.setPadding(dp(4),dp(5),dp(4),dp(5));
        GradientDrawable inset=new GradientDrawable();
        inset.setColor(panelColour);
        inset.setCornerRadius(dp(14));
        details.setBackground(inset);
        addView(details,new LinearLayout.LayoutParams(0,-1,60));
    }

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}

    void setCountry(Art art){
        surface.setColors(art.colours);
        map.setImageBitmap(art.icon);
    }

    static final class Art {
        final int[] colours;
        final Bitmap icon;
        Art(Context context,String country,JSONObject maps){
            colours=palette(context,country);
            JSONObject map=maps.optJSONObject(country);
            Bitmap flag=flag(context,country);
            icon=map==null||flag==null?null:countryIcon(context,map.optString("outline"),flag);
        }
    }

    static int[] palette(Context context,String country){
        try(InputStream input=context.getAssets().open("customer-portal/order-colours.json")){
            JSONArray palette=new JSONObject(new String(OrderDossier.read(input,20000),StandardCharsets.UTF_8)).getJSONArray(country);
            int[] colours=new int[3];
            for(int i=0;i<colours.length;i++){
                String hex=palette.getString(i);
                if(hex.length()==4)hex="#"+hex.charAt(1)+hex.substring(1,3)+hex.substring(2,4)+hex.charAt(3);
                colours[i]=Color.parseColor(hex);
            }
            return colours;
        }catch(Exception missing){
            return new int[]{ThemeSkin.active.accent,ThemeSkin.active.top,ThemeSkin.active.bottom};
        }
    }

    static Bitmap flag(Context context,String country){
        String path="customer-portal/images/art-flags-"+country.toLowerCase(Locale.ROOT);
        for(String extension:new String[]{".webp","-native.png"}){
            try(InputStream input=context.getAssets().open(path+extension)){
                return BitmapFactory.decodeStream(input);
            }catch(IOException missing){}
        }
        return null;
    }

    static Bitmap countryIcon(Context context,String outline,Bitmap flag){
        Path shape=androidx.core.graphics.PathParser.createPathFromPathData(outline);
        if(shape==null||shape.isEmpty())return null;
        RectF bounds=new RectF();
        shape.computeBounds(bounds,true);
        float density=context.getResources().getDisplayMetrics().density;
        int width=Math.round(114*density),height=Math.round(58*density);
        // Leave room for the outline and shadow on every tile.
        int inset=Math.round(4*density);
        RectF frame=new RectF(inset,inset,width-inset,height-inset);
        Matrix fit=new Matrix();
        fit.setRectToRect(bounds,frame,Matrix.ScaleToFit.CENTER);
        shape.transform(fit);
        shape.computeBounds(bounds,true);
        Bitmap icon=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(icon);
        Paint paint=new Paint(3);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.round(1.6f*density));
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setShadowLayer(Math.round(2*density),0,Math.round(1*density),0xaa00152a);
        canvas.drawPath(shape,paint);
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.FILL);
        BitmapShader fill=new BitmapShader(flag,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        fit.setRectToRect(new RectF(0,0,flag.getWidth(),flag.getHeight()),bounds,Matrix.ScaleToFit.FILL);
        fill.setLocalMatrix(fit);
        paint.setShader(fill);
        canvas.drawPath(shape,paint);
        return icon;
    }
}
