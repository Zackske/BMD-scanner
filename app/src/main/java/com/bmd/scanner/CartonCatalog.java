package com.bmd.scanner;

/** Jack's work-instruction reference. Weight is displayed as supplied, without inferring a shipping limit. */
final class CartonCatalog {
    static final class Box {
        final String code;final int length,width,height,products,grams;
        Box(String code,int l,int w,int h,int products,int grams){this.code=code;length=l;width=w;height=h;this.products=products;this.grams=grams;}
        String dimensions(){return length+" × "+width+" × "+height+" cm";}
    }
    static final Box[] ALL={
        new Box("CAD02A",25,25,10,6,1500),
        new Box("CAD02",25,25,25,16,3000),
        new Box("CAD08C",35,25,30,25,4000),
        new Box("CAD13E",43,31,30,34,6000),
        new Box("CAD17C",50,35,30,51,8000),
        new Box("CAD28",60,40,30,64,10000),
        new Box("CAD34",70,35,30,73,12000),
        new Box("CAD34B",70,35,40,92,14000),
        new Box("CAD36",70,50,30,113,18000),
        new Box("CAD38",80,50,30,125,20000)
    };
}
