package com.seth.stickranger;

import static com.seth.stickranger.Sand.*;

final class FloatingIslands extends Level {
    FloatingIslands() { super("Floating Islands"); }

    void build(Map m) {
        int rows = Math.max(1,Math.min(5,m.h/90));
        int cols = Math.max(3,Math.min(9,m.w/55));
        int height = (m.h-m.bottom)/rows;
        for (int row=0;row<rows;row++) for (int col=0;col<cols;col++) {
            int cx = (2*col+1)*m.w/(2*cols);
            int cy = m.bottom+row*height+m.random.nextInt(Math.max(1,height/2));
            int r = Math.max(2,(int)((.24+.18*m.random.nextDouble())*m.w/cols));
            int depth = Math.max(2,Math.min(height/3,r/2));
            for (int dx=-r;dx<=r;dx++) {
                int n = 1+(int)((depth-1)*(1-Math.abs(dx)/(double)r));
                m.fill(cx+dx,cy,cy+n,M_ROCK);
            }
            int core = (cy+depth/2)*m.w+cx;
            m.grid[core] = M_CRYSTAL;
            m.crystals.add(core);
        }
    }
    // Crystals are anchors (Sand.ANCHOR): rock cut off from one falls and rolls (Topple).
}
