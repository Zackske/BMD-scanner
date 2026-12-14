package com.bmd.scanner;
import android.graphics.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class MetalRenderingTest {
    @Test public void settingsGearsKeepOpenCentresAndDistinctMetals(){
        SettingsGears gears=new SettingsGears();
        for(int size:new int[]{32,48,96,384}){
            Bitmap image=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            try{
                gears.setBounds(0,0,size,size);
                gears.draw(new Canvas(image));
                assertEquals(0,Color.alpha(image.getPixel(size*35/100,size*63/100)));
                assertEquals(0,Color.alpha(image.getPixel(size*74/100,size*26/100)));
                int silver=0,gold=0;
                for(int y=0;y<size;y++)for(int x=0;x<size;x++){
                    int p=image.getPixel(x,y);
                    if(Color.alpha(p)<180)continue;
                    if(y>size/2 && Color.blue(p)>160 && Color.red(p)<=Color.blue(p))silver++;
                    if(y<size/2 && Color.red(p)>190 && Color.red(p)-Color.blue(p)>80)gold++;
                }
                assertTrue("Silver at "+size,silver>size*size/10);
                assertTrue("Gold at "+size,gold>size*size/20);
            }finally{image.recycle();}
        }
    }
    @Test public void menuIconsKeepBothStarsAndAnAscendingRing(){
        int[] icons={R.drawable.ref_scan_final_check,R.drawable.ref_home_customers,
                R.drawable.ref_home_instructions,R.drawable.ref_home_settings,R.drawable.ref_home_scan,
                R.drawable.ref_scan_document_blue,R.drawable.active_order_box,R.drawable.archive_cabinet,
                R.drawable.core_stack,R.drawable.core_scan_count,R.drawable.core_settings_language,
                R.drawable.core_settings_theme,R.drawable.core_settings_about,R.drawable.wi_carton_orbit,
                R.drawable.wi_packing_orbit,R.drawable.wi_fedex_orbit,R.drawable.wi_dhl_orbit,
                R.drawable.wi_ups_orbit,R.drawable.wi_outlook_orbit};
        Bitmap sample=Bitmap.createBitmap(240,200,Bitmap.Config.ARGB_8888);
        try{
            for(int id:icons){
                sample.eraseColor(Color.TRANSPARENT);
                OrbitalArtwork.draw(new Canvas(sample),DeviceSupport.context(),id,new RectF(20,0,220,200),0xff00ccff);
                String name=DeviceSupport.context().getResources().getResourceEntryName(id);
                int gold=0,silver=0,left=0,right=0;
                for(int y=0;y<200;y++)for(int x=0;x<240;x++){
                    int pixel=sample.getPixel(x,y);
                    if(Color.alpha(pixel)<160)continue;
                    if(x>172&&x<204&&y<45&&Color.red(pixel)>185&&Color.blue(pixel)<100)gold++;
                    if(x>=207&&y>45&&y<62&&Color.blue(pixel)>140&&Math.abs(Color.red(pixel)-Color.blue(pixel))<8)silver++;
                    if(x<40&&y>134)left++;
                    if(x>200&&y<115&&y>70)right++;
                }
                assertTrue(name+" gold star",gold>20);
                assertTrue(name+" silver star",silver>5);
                assertTrue(name+" lower left and upper right arcs",left>10&&right>10);
            }
        }finally{sample.recycle();}
    }
    @Test public void sharedArtworkKeepsGoldSparkleAndRingColourAcrossThemes(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{ThemeSkin previous=ThemeSkin.active;try{
            int[][] colours={{0xff31bdff,0xff071bc0,0xff73edff},{0xff39f997,0xff006b2b,0xff8affb3},{0xffd34cff,0xff460096,0xfff1a2ff},{0xffffc02d,0xff8e230b,0xffffdb76}};
            Bitmap[] originalIcons=new Bitmap[4],originalFaces=new Bitmap[4];
            try{for(String theme:ThemeSkin.IDS)for(int tile=0;tile<4;tile++){
                ThemeSkin.active=ThemeSkin.forId(theme);Bitmap image=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
                ReferenceArt.homeTileIcon(new Canvas(image),DeviceSupport.context(),tile,true,new RectF(0,0,256,256),colours[tile][0]);
                int gold=0,ring=0;float[] hsv=new float[3],expected=new float[3];Color.colorToHSV(colours[tile][0],expected);
                for(int y=0;y<256;y++)for(int x=0;x<256;x++){int pixel=image.getPixel(x,y);if(Color.alpha(pixel)<180)continue;Color.colorToHSV(pixel,hsv);
                    if(x>190&&y<65&&hsv[0]>25&&hsv[0]<65&&hsv[1]>.35f&&hsv[2]>.5f)gold++;
                    if(y>100&&(x<30||x>225||y>220)&&hsv[1]>.10f&&hsv[2]>.25f){float difference=Math.abs(hsv[0]-expected[0]);if(Math.min(difference,360-difference)<20)ring++;}
                }
                assertTrue("Gold sparkle must remain visible in "+theme+" tile "+tile,gold>25);
                assertTrue("Shared ring must follow its tile colour in "+theme+" tile "+tile,ring>25);
                assertEquals("Transparent corner must remain clean",0,Color.alpha(image.getPixel(0,0)));
                Bitmap face=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);android.graphics.drawable.Drawable art=ReferenceArt.homeTile(colours[tile][0],colours[tile][1],colours[tile][2],36);art.setBounds(0,0,256,256);art.draw(new Canvas(face));
                if(originalIcons[tile]==null){originalIcons[tile]=image;originalFaces[tile]=face;}
                else{try{assertTrue("Approved icon, ring and star stay identical in "+theme+" tile "+tile,image.sameAs(originalIcons[tile]));assertTrue("Home tile colours stay identical in "+theme+" tile "+tile,face.sameAs(originalFaces[tile]));}finally{image.recycle();face.recycle();}}
            }}finally{for(Bitmap image:originalIcons)if(image!=null)image.recycle();for(Bitmap image:originalFaces)if(image!=null)image.recycle();}
        }finally{ThemeSkin.active=previous;}});
    }
    @Test public void metalCannotLeakBrushTransparencyIntoTheNextControlFrame(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{ThemeSkin previous=ThemeSkin.active;try{ThemeSkin.active=ThemeSkin.BMD;Paint paint=new Paint(3);Path path=new Path();path.addRect(0,0,40,40,Path.Direction.CW);Bitmap sample=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888);ScannerControls.metal(new Canvas(sample),path,paint,new RectF(0,0,40,40));assertEquals(255,paint.getAlpha());assertNull(paint.getShader());sample.recycle();
            Bitmap image;Canvas c;
            ScannerControls.Save save=new ScannerControls.Save(DeviceSupport.context(),"Opslaan","Opslaan");save.layout(0,0,192,192);image=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);c=new Canvas(image);for(int n=0;n<3;n++){c.drawColor(Color.WHITE);save.draw(c);assertTrue("Save face must remain navy, not transparent",ThemeSkin.luminance(image.getPixel(48,110))<.15);}image.recycle();
            for(String theme:ThemeSkin.IDS){ThemeSkin.active=ThemeSkin.forId(theme);android.graphics.drawable.Drawable glass=ScannerControls.glass(DeviceSupport.context());int size=Math.round(54*DeviceSupport.context().getResources().getDisplayMetrics().density);glass.setBounds(0,0,size,size);image=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);c=new Canvas(image);for(int n=0;n<3;n++){image.eraseColor(Color.TRANSPARENT);glass.draw(c);assertEquals("Glass face must remain opaque: "+theme,255,Color.alpha(image.getPixel(size/2,size/2)));assertEquals("No external shadow outside glass: "+theme,0,Color.alpha(image.getPixel(0,0)));}image.recycle();}
        }finally{ThemeSkin.active=previous;}});
    }
}
