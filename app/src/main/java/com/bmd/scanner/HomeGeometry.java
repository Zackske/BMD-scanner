package com.bmd.scanner;

/** Fits the approved foreground proportionally; only internal background gaps flex. */
final class HomeGeometry {
    static final int[] EDGES={0,300,477,1337,1490,1648,1685,1812};
    final float scale,left,right;
    private final float headerInset;
    private final int width;
    final float[] rows=new float[8];
    HomeGeometry(int width,int height){this(width,height,0);}
    HomeGeometry(int width,int height,float headerInset){
        this.headerInset=headerInset;
        this.width=width;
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
    private float shortcutEnd(float density){return Math.min(y(1490),bottomRibbonY()-width*.02f-8*density);}
    float shortcutVisualLimit(float density){return Math.max(1,shortcutEnd(density)-y(1331)-8*density);}
    int[] shortcutBounds(float density){
        float start=y(1331),end=shortcutEnd(density);
        int size=Math.max(Math.round(44*density),Math.min(Math.round(92*density),Math.round(end-start-12*density)));
        int left=(width-size)/2,top=Math.round((start+end-size)/2);
        return new int[]{left,top,left+size,top+size};
    }
    float shortcutVisibleBottom(float density){int[] box=shortcutBounds(density);float size=box[2]-box[0],ink=Math.max(1,Math.min(size,shortcutVisualLimit(density))-5*density);return box[1]+size/2+ink/2;}
    int[] shortcutBetweenTilesAndRibbon(float density,float ribbonTop){
        int[] box=shortcutBounds(density);int size=box[2]-box[0];
        int top=Math.round((Math.round(y(1331))+ribbonTop-size)/2);
        return new int[]{box[0],top,box[2],top+size};
    }
    float y(float sourceY){for(int i=0;i<7;i++)if(sourceY<=EDGES[i+1])return rows[i]+(sourceY-EDGES[i])*(rows[i+1]-rows[i])/(EDGES[i+1]-EDGES[i]);return rows[7];}
}

