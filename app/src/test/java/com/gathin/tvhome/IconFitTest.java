package com.gathin.tvhome;
import org.junit.Test;
import static org.junit.Assert.*;

public class IconFitTest {
    @Test public void marginsAreRemovedAndAspectIsPreserved() {
        int[] p=new int[10000];
        for (int y=20;y<80;y++) for(int x=10;x<50;x++) p[y*100+x]=0xff36ae52;
        p[0]=0x0fffffff;
        IconFit f=new IconFit(p,100);
        assertEquals(10,f.left);
        assertEquals(50,f.right);
        assertEquals(20,f.top);
        assertEquals(80,f.bottom);
        assertEquals(142f/60,f.scale,.001f);
        assertEquals(160f,f.x,.01f);
        assertEquals(90f,f.y,.01f);
        assertTrue((f.surface >> 8 & 255) > (f.surface & 255));
    }
    @Test public void lightAndDarkSymbolsGetContrastingSurfaces() {
        IconFit light=new IconFit(new int[]{0xffffffff},1);
        IconFit dark=new IconFit(new int[]{0xff111111},1);
        assertTrue((dark.surface & 255) > (light.surface & 255));
    }
    @Test(expected=IllegalArgumentException.class) public void transparentIsRejected() {
        new IconFit(new int[16],4);
    }
    @Test public void extremeShapesRemainInFrame() {
        int[] pixels=new int[256*256];
        for(int i=0;i<256;i++) pixels[i]=0xffb03040;
        IconFit f=new IconFit(pixels,256);
        assertTrue(f.scale*256 <= 252);
        assertEquals(25f,AppAdapter.cornerRadius(640,2),0.01f);
    }
}
