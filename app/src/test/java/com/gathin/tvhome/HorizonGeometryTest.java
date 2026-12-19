package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.assertTrue;

/** Covers the physical TV and alternate Android TV viewports without changing wm density. */
public class HorizonGeometryTest {
    @Test public void focusAndTitlesFitTheViewport() {
        int[][] profiles = {{1280,720,213},{1280,720,160},{1920,1080,320},
                            {1920,1080,240},{3840,2160,640},{3840,2160,480}};
        for (int[] p : profiles) {
            float d = p[2]/160f;
            int inner = p[0] - Math.round(132*d);
            int grid = p[1] - Math.round(100*d);
            for (int cols=4; cols<=7; cols++) {
                for (int rows=0; rows<=3; rows++) {
                    String spec = p[0]+" at "+p[2]+" dpi, "+cols+" × "+(rows+1);
                    int w = AppAdapter.tileWidthPx(inner,grid,cols,rows,true,true,d);
                    int h = AppAdapter.tileHeightPx(w);
                    assertTrue(spec, Math.round(w*1.045f+12*d) <= inner/cols);
                    assertTrue(spec, Math.abs(h - w*9f/16f) <= 2);
                    assertTrue(spec, AppAdapter.itemHeightPx(h,d)
                           + Math.round((AppAdapter.TITLE_ROOM_DP+AppAdapter.DOCK_EXTRA_DP+26)*d) <= grid);
                }
            }
        }
    }
}
