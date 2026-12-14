package com.bmd.scanner;
import org.junit.Test;
import static org.junit.Assert.*;

public class CameraResolutionOptionsTest {
    @Test public void onlyHdFullHdAndHighestAreSelectable(){
        assertArrayEquals(new String[]{"HD · 1280 × 720","Full HD · 1920 × 1080","Highest"},
                CameraResolutionOptions.labels("Highest"));
        assertEquals(1280,CameraResolutionOptions.TARGETS[0].width);
        assertEquals(720,CameraResolutionOptions.TARGETS[0].height);
        assertEquals(1920,CameraResolutionOptions.TARGETS[1].width);
        assertEquals(1080,CameraResolutionOptions.TARGETS[1].height);
        assertNull(CameraResolutionOptions.TARGETS[CameraResolutionOptions.HIGHEST]);
    }
    @Test public void retainedPreferencesKeepTheirIndexAndRetiredOnesFallBackToFullHd(){
        for(int i=0;i<3;i++)assertEquals(i,CameraResolutionOptions.normalize(i));
        for(int i=3;i<=12;i++)assertEquals(1,CameraResolutionOptions.normalize(i));
        assertEquals(1,CameraResolutionOptions.normalize(-1));
    }
}
