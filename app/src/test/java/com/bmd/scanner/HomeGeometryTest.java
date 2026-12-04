package com.bmd.scanner;
import org.junit.Test;
import static org.junit.Assert.*;
public class HomeGeometryTest {
    @Test public void portraitPagesFillBothEdgesWithoutTopOrBottomBands(){
        for(int[] size:new int[][]{{720,1280},{720,1600},{1080,1920},{1080,2340},{1080,2400},{1440,3120}}){
            HomeGeometry g=new HomeGeometry(size[0],size[1]);
            assertTrue(g.left>=0&&g.right<=size[0]);assertEquals(size[0]/2f,(g.left+g.right)/2,.01f);
            assertEquals(0,g.y(0),.01f);assertEquals(size[1],g.y(1812),.01f);
            // Header, both tile rows and logo retain the same horizontal/vertical scale.
            assertEquals(205*g.scale,g.y(245)-g.y(40),.01f);
            assertEquals(422*g.scale,g.y(899)-g.y(477),.01f);
            assertEquals(422*g.scale,g.y(1331)-g.y(909),.01f);
            assertEquals(158*g.scale,g.y(1648)-g.y(1490),.01f);
            assertTrue("ChatGPT has a dedicated gap above the footer",g.y(1490)-g.y(1331)+.1f>=96*g.scale);
            assertEquals("Top and bottom ribbons have equal edge distances",g.y(300),size[1]-g.bottomRibbonY(),.01f);
            float[] brand=g.brand();assertTrue(brand[1]>g.bottomRibbonY()&&brand[3]<size[1]);
            float density=size[0]/360f,ribbonTop=(g.shortcutVisibleBottom(density)+brand[1])/2;
            int[] shortcut=g.shortcutBetweenTilesAndRibbon(density,ribbonTop);
            assertEquals("Emblem has equal clearance above and below",shortcut[1]-Math.round(g.y(1331)),ribbonTop-shortcut[3],1.01f);
            assertEquals("Emblem remains horizontally centred",size[0]/2f,(shortcut[0]+shortcut[2])/2f,.51f);
            assertTrue("Emblem stays below tiles",shortcut[1]>g.y(1331));
            assertTrue("Emblem stays above lower curve",shortcut[3]<ribbonTop);
            assertTrue("Shortcut retains accessible target",shortcut[2]-shortcut[0]>=Math.round(44*density));
            for(int i=0;i<7;i++)assertTrue(g.rows[i+1]>g.rows[i]);
        }
    }
    @Test public void approvedReferenceSizeReproducesExactVerticalPositions(){HomeGeometry g=new HomeGeometry(868,1812);assertEquals(1,g.scale,.001f);for(int y:HomeGeometry.EDGES)assertEquals(y,g.y(y),.001f);}
    @Test public void shortScreensKeepEverySectionVisible(){HomeGeometry g=new HomeGeometry(1600,720);assertEquals(0,g.y(0),.01f);assertEquals(720,g.y(1812),.01f);assertTrue(g.left>=0&&g.right<=1600);}
}

