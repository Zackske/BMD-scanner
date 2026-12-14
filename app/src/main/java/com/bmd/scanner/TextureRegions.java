package com.bmd.scanner;

import android.graphics.Bitmap;
import android.graphics.Rect;
import java.util.*;

/** Find unresolved patches of two-dimensional detail for additional decoding.
 * A texture alone is never a detection. Only a decoded payload may be counted. */
final class TextureRegions {
    private static final int STEP=16, BORDER=36;
    static List<Rect> find(Bitmap tile,int left,int top,List<ScanTracker.Detection> decoded){
        int w=tile.getWidth(),h=tile.getHeight();
        int cols=(w+STEP-1)/STEP,rows=(h+STEP-1)/STEP;
        boolean[] busy=new boolean[cols*rows];
        int[] strip=new int[STEP*w];
        for(int by=0;by<rows;by++){
            int height=Math.min(STEP,h-by*STEP);
            tile.getPixels(strip,0,w,0,by*STEP,w,height);
            for(int bx=0;bx<cols;bx++){
                int start=bx*STEP,end=Math.min(w,start+STEP),horizontal=0,vertical=0;
                // Two-pixel differences suppress smooth shading while retaining
                // small modules even after lens blur. Green approximates luminance.
                for(int y=2;y<height;y++)for(int x=start+2;x<end;x++){
                    int i=y*w+x,v=(strip[i]>>8)&255;
                    if(Math.abs(v-((strip[i-2]>>8)&255))>=18)horizontal++;
                    if(Math.abs(v-((strip[i-2*w]>>8)&255))>=18)vertical++;
                }
                busy[by*cols+bx]=horizontal>=32&&vertical>=32;
            }
        }
        for(ScanTracker.Detection d:decoded){
            for(int y=Math.max(0,(int)(d.top-top)/STEP);y<rows&&y*STEP<=d.bottom-top;y++)
                for(int x=Math.max(0,(int)(d.left-left)/STEP);x<cols&&x*STEP<=d.right-left;x++)
                    busy[y*cols+x]=false;
        }
        List<Rect> regions=new ArrayList<>();
        int[] queue=new int[busy.length];
        int area=0;
        for(int seed=0;seed<busy.length;seed++){
            if(!busy[seed])continue;
            Rect bounds=new Rect();
            queue[0]=seed;busy[seed]=false;
            int count=1;
            for(int head=0;head<count;head++){
                int x=queue[head]%cols,y=queue[head]/cols;
                bounds.union(x*STEP,y*STEP,(x+1)*STEP,(y+1)*STEP);
                for(int j=Math.max(0,y-1);j<=Math.min(y+1,rows-1);j++)
                    for(int i=Math.max(0,x-1);i<=Math.min(x+1,cols-1);i++){
                        int k=j*cols+i;
                        if(busy[k]){queue[count++]=k;busy[k]=false;}
                    }
            }
            if(count<3||bounds.width()<STEP*2||bounds.height()<STEP*2)continue;
            bounds.inset(-BORDER,-BORDER);
            bounds.intersect(0,0,w,h);
            area+=bounds.width()*bounds.height();
            // Bound overhead on highly textured scenes and large batches.
            if(area>=w*h||regions.size()>=24)return Collections.singletonList(new Rect(0,0,w,h));
            regions.add(bounds);
        }
        return regions;
    }
}
