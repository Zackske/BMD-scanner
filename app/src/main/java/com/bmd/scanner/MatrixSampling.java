package com.bmd.scanner;

import android.graphics.Bitmap;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.datamatrix.decoder.Decoder;
import com.google.zxing.ChecksumException;
import com.google.zxing.FormatException;
import com.bmd.scanner.ScanTracker.Detection;

/** Last resort for a square ECC200 label whose timing marks are close to
 * the pixel limit. The enclosing patch must retain a light quiet zone. */
final class MatrixSampling {
    static Detection read(Bitmap patch){
        int n=patch.getWidth();
        int[] pixels=new int[n*n],hist=new int[256];
        patch.getPixels(pixels,0,n,0,0,n,n);
        for(int i=0;i<pixels.length;i++){
            pixels[i]=(pixels[i]>>8)&255;
            hist[pixels[i]]++;
        }
        int low=0,high=255;
        for(int k=n*n/16;k>hist[low];low++)k-=hist[low];
        for(int k=n*n/4;k>hist[high];high--)k-=hist[high];
        if(high-low<22)return null;
        int limit=(low+high)/2;
        int l=n,r=0,t=n,b=0;
        for(int i=4;i<n-4;i++){
            int row=0,col=0;
            for(int j=4;j<n-4;j++){
                if(pixels[i*n+j]<limit)row++;
                if(pixels[j*n+i]<limit)col++;
            }
            if(row>=n/8){t=Math.min(i,t);b=i+1;}
            if(col>=n/8){l=Math.min(i,l);r=i+1;}
        }
        int w=r-l,h=b-t;
        if(w<n/3||h<n/3||Math.abs(w-h)>.15*Math.max(w,h)||l<6||t<6||r>n-6||b>n-6)return null;
        Decoder decoder=new Decoder();
        for(int size=10;size<=26;size+=2){
            float sx=w/(float)size,sy=h/(float)size;
            int[] map=new int[size*size];
            // The thresholded bounding box can be off by a fraction of a
            // module on either compressed axis. Retain the measured centre.
            for(float stretch:new float[]{0,-.25f,.25f}){
                for(float dx:new float[]{0,-.17f,.17f})for(float dy:new float[]{0,-.17f,.17f}){
                    for(int y=0;y<size;y++)for(int x=0;x<size;x++){
                        int xx=(int)(l+(x+.5f+dx+stretch*((2*x+1f)/size-1))*sx);
                        int yy=(int)(t+(y+.5f+dy+stretch*((2*y+1f)/size-1))*sy);
                        map[y*size+x]=pixels[yy*n+xx];
                    }
                    for(int threshold:new int[]{limit,limit+(high-low)/7,limit-(high-low)/7}){
                        for(int turn=0;turn<4;turn++){
                            if(!finder(map,size,threshold,turn))continue;
                            BitMatrix bits=new BitMatrix(size);
                            for(int y=0;y<size;y++)for(int x=0;x<size;x++)
                                if(map[index(x,y,size,turn)]<threshold)bits.set(x,y);
                            try{
                                String text=decoder.decode(bits).getText();
                                if(text==null)continue;
                                StockLedger.Row item=StockLedger.identify(text);
                                if(item!=null&&!item.gtin.isEmpty()&&!item.lot.isEmpty())
                                    return new Detection(text,"DATA MATRIX",l,t,r,b);
                            }catch(ChecksumException|FormatException invalid){/* try the next sampling phase */}
                        }
                    }
                }
            }
        }
        return null;
    }
    private static int index(int x,int y,int n,int rotation){
        switch(rotation){
            case 1:return x*n+n-1-y;
            case 2:return n*n-1-y*n-x;
            case 3:return (n-1-x)*n+y;
            default:return y*n+x;
        }
    }
    private static boolean finder(int[] grid,int n,int threshold,int rotation){
        int errors=0;
        for(int i=0;i<n;i++){
            if(grid[index(0,i,n,rotation)]>=threshold)errors++;
            if(grid[index(i,n-1,n,rotation)]>=threshold)errors++;
            if((grid[index(i,0,n,rotation)]<threshold)!=(i%2==0))errors++;
            if((grid[index(n-1,i,n,rotation)]<threshold)!=(i%2==1))errors++;
            if(errors>n/2)return false;
        }
        return true;
    }
}
