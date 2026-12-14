package com.bmd.scanner;

final class CameraResolutionOptions {
    static final int HIGHEST=2;
    static final class Target {
        final int width,height;final String label;
        Target(int width,int height,String label){this.width=width;this.height=height;this.label=label;}
        int longEdge(){return Math.max(width,height);}
        int shortEdge(){return Math.min(width,height);}
    }
    static final Target[] TARGETS={
        new Target(1280,720,"HD · 1280 × 720"),new Target(1920,1080,"Full HD · 1920 × 1080"),null
    };
    static int normalize(int saved){
        // Keep the original three IDs. Retired presets default to Full HD.
        return saved>=0 && saved<TARGETS.length ? saved : 1;
    }
    static String[] labels(String highest){String[] labels=new String[TARGETS.length];for(int i=0;i<labels.length;i++)labels[i]=i==HIGHEST?highest:TARGETS[i].label;return labels;}
    private CameraResolutionOptions(){}
}
