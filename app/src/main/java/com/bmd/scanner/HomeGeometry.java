package com.bmd.scanner;

/** Fits the approved foreground proportionally; only internal background gaps flex. */
final class HomeGeometry {
    static final int[] EDGES={0,300,477,1337,1490,1648,1685,1812};
    final float scale,left,right;
    private final float headerInset;
    final float[] rows=new float[8];
    HomeGeometry(int width,int height){this(width,height,0);}
    HomeGeometry(int width,int height,float headerInset){
        this.headerInset=headerInset;
        scale=Math.min(width/868f,height/1812f);
        float contentWidth=868*scale;
        left=(width-contentWidth)/2;right=(width+contentWidth)/2;
        float flexible=Math.max(0,height-1445*scale);
        // Preserve the approved positions on roomy screens; reserve a real shortcut gap on short phones.
        float reserve=flexible*153f/367f<96*scale?Math.min(flexible,96*scale):0;
        float remainder=flexible-reserve;
        for(int i=0;i<7;i++){
            int sourceHeight=EDGES[i+1]-EDGES[i];
            boolean gap=i==1||i==3||i==5;
            rows[i+1]=rows[i]+(gap?remainder*sourceHeight/367f+(i==3?reserve:0):sourceHeight*scale);
        }
        rows[7]=height;
    }
    float[] brand(){return brandBelowRibbon(y(300)+headerInset);}
    float[] brandBelowRibbon(float topRibbonY){float height=rows[7],centre=height-topRibbonY/2,logoHeight=Math.min(158*scale,topRibbonY*.65f);return new float[]{left+190*scale,centre-logoHeight/2,left+678*scale,centre+logoHeight/2};}
    float bottomRibbonY(){return rows[7]-y(300)-headerInset;}
    float y(float sourceY){for(int i=0;i<7;i++)if(sourceY<=EDGES[i+1])return rows[i]+(sourceY-EDGES[i])*(rows[i+1]-rows[i])/(EDGES[i+1]-EDGES[i]);return rows[7];}
}

