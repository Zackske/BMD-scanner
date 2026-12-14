package com.bmd.scanner;

import android.content.Context;
import android.graphics.*;

/** Scalable order folder, with the same orbit and highlights as the other home tiles. */
final class OrderFolder {
    static final int ARTWORK = -1;
    static final OrderFolder YELLOW = new OrderFolder(0xfffffaba,0xffffea34,0xffffcf00,0xffdf8f00,0xff955000,
            0xffbc7400,0x55fff630,0xffffd000);
    private final int[] enamel;
    private final int heading, glint, trim;

    OrderFolder(int light,int upper,int middle,int lower,int dark,int heading,int glint,int trim){
        this.enamel=new int[]{light,upper,middle,lower,dark};
        this.heading=heading;
        this.glint=glint;
        this.trim=trim;
    }

    void draw(Canvas c,Context context,RectF frame,int ring){
        OrbitalArtwork.tileLayer(c,context,frame,ring,false);
        c.save();
        c.translate(frame.left,frame.top);
        c.scale(frame.width()/100,frame.height()/100);
        folder(c);
        c.restore();
        OrbitalArtwork.tileLayer(c,context,frame,ring,true);
    }

    private static final int[] chrome={0xff5d3c30,0xfffcf6ec,0xffbfac9f,0xffffffff,0xffbaa393,0xfffffbef,0xff563123};
    private static Paint fill(int color){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(color);return p;}
    private static Paint gradient(float x,float y,float x2,float y2,int... colors){
        Paint p=fill(Color.WHITE);
        p.setShader(new LinearGradient(x,y,x2,y2,colors,null,Shader.TileMode.CLAMP));return p;
    }
    private static Paint stroke(Paint p,float w){
        p.setStrokeWidth(w);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);return p;
    }
    private void folder(Canvas c){
        Path back=new Path();
        back.moveTo(16,65);back.lineTo(13,25);back.quadTo(13,18,19,18);back.lineTo(36,18);
        back.cubicTo(42,18,41,24,46,24);back.lineTo(76,24);back.quadTo(82,24,82,30);
        back.lineTo(82,64);back.close();
        c.drawPath(back,stroke(fill(0xff431300),2.6f));
        c.drawPath(back,gradient(25,18,30,51,enamel));
        c.drawPath(back,stroke(gradient(13,18,60,58,chrome),1.25f));
        c.save();c.rotate(-9,49,42);
        c.drawRoundRect(23,21,71,58,3,3,stroke(fill(0xff481b09),2));
        c.drawRoundRect(23,21,71,58,3,3,gradient(22,21,73,53,0xffe6c6a9,0xffffffff,0xffc7aa83));
        c.restore();
        c.save();c.rotate(6,52,40);
        c.drawRoundRect(30,14,73,60,3,3,stroke(fill(0xff713509),1.65f));
        c.drawRoundRect(30,14,73,60,3,3,gradient(30,14,75,43,0xfffff3da,0xffffffff,0xffe6d7cd,0xffffffff));
        c.drawLine(37,21,53,21,stroke(fill(heading),3));
        for(int i=0;i<3;i++)c.drawLine(37,27+i*5,66,27+i*5,stroke(fill(0xff8e7163),1.55f));
        c.restore();
        Path face=new Path();face.moveTo(14,44);face.quadTo(13,38,19,38);face.lineTo(82,38);
        face.quadTo(89,38,87,45);face.lineTo(81,70);face.quadTo(80,76,74,76);
        face.lineTo(25,76);face.quadTo(19,76,18,70);face.close();
        c.drawPath(face,stroke(fill(0xff471804),3.7f));
        c.drawPath(face,gradient(35,38,47,78,enamel));
        c.drawPath(face,stroke(gradient(14,38,85,58,chrome),2.5f));
        c.drawPath(face,stroke(gradient(30,38,30,76,0xfffff3bc,glint,trim),.7f));
        Path glow=new Path();glow.moveTo(16,46);glow.quadTo(15,40,21,40);glow.lineTo(81,40);glow.quadTo(86,40,85,45);glow.cubicTo(70,50,37,48,18,58);glow.close();
        c.drawPath(glow,gradient(20,40,21,61,0x98ffffff,0x05ffffff));
        Path tick=new Path();tick.moveTo(38,56);tick.lineTo(46,63);tick.lineTo(62,48);
        c.drawPath(tick,stroke(fill(0xff632102),7.3f));
        c.drawPath(tick,stroke(gradient(40,50,58,62,chrome),6.1f));
        c.drawPath(tick,stroke(gradient(37,52,55,61,0xffffffff,0xfffff0cc,0xffb2a5a1),3.8f));
    }
}
