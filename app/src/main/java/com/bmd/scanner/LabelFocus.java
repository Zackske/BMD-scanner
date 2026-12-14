package com.bmd.scanner;

/** Find a dense patch of two-dimensional detail anywhere in the preview.
 * A single box seam (one direction only) should not win over a matrix. */
final class LabelFocus {
    static float[] pick(int[] rgb,int w,int h){
        int bin=Math.max(8,Math.min(w,h)/18);
        int cols=(w+bin-1)/bin,rows=(h+bin-1)/bin;
        int[] scores=new int[cols*rows];
        for(int y=1;y<h;y++)for(int x=1;x<w;x++){
            int i=y*w+x,v=(rgb[i]>>8)&255;
            int dx=Math.abs(v-((rgb[i-1]>>8)&255)),dy=Math.abs(v-((rgb[i-w]>>8)&255));
            int contrast=Math.min(dx,dy);
            if(contrast>10)scores[(y/bin)*cols+x/bin]+=Math.min(contrast,55);
        }
        int best=bin*bin;
        float px=.5f,py=.5f;
        for(int i=0;i<scores.length;i++){
            int x=i%cols,y=i/cols;
            int score=4*scores[i]+(x>0?scores[i-1]:0)+(x+1<cols?scores[i+1]:0)
                +(y>0?scores[i-cols]:0)+(y+1<rows?scores[i+cols]:0);
            if(score>best){
                best=score;
                px=Math.min(.96f,Math.max(.04f,(x+.5f)*bin/w));
                py=Math.min(.96f,Math.max(.04f,(y+.5f)*bin/h));
            }
        }
        return new float[]{px,py};
    }
}
