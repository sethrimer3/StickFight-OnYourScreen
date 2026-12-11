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

    // A cut can split several islands in one tick. Flood once from all surviving cores.
    static void detach(Sand s) {
        int[] queue = new int[s.terrainCount];
        boolean[] seen = new boolean[s.cell.length];
        int n = 0;
        for (int i : s.w.map.crystals) if (s.cell[i]==TERRAIN && s.mat[i]==M_CRYSTAL) {
            queue[n++] = i;
            seen[i] = true;
        }
        for (int k=0;k<n;k++) for (int d=0;d<4;d++) {
            int x = queue[k]%s.gw+DX[d], y = queue[k]/s.gw+DY[d];
            int i = y*s.gw+x;
            if (s.in(x,y) && !seen[i] && s.cell[i]==TERRAIN) {
                seen[i] = true;
                queue[n++] = i;
            }
        }
        // Move each unsupported component intact until impact, then let the
        // ordinary loose-rock simulation handle the rubble.
        for (int start=seen.length-1;start>=0;start--) {
            if (seen[start] || s.cell[start]!=TERRAIN) continue;
            seen[start] = true;
            queue[0] = start;
            n = 1;
            boolean landed = false;
            for (int k=0;k<n;k++) {
                int below = queue[k]+s.gw;
                if (below>=seen.length || (s.cell[below]!=EMPTY && s.cell[below]!=TERRAIN)) landed = true;
                for (int d=0;d<4;d++) {
                    int x = queue[k]%s.gw+DX[d], y = queue[k]/s.gw+DY[d];
                    int i = y*s.gw+x;
                    if (s.in(x,y) && !seen[i] && s.cell[i]==TERRAIN) {
                        seen[i] = true;
                        queue[n++] = i;
                    }
                }
            }
            java.util.Arrays.sort(queue,0,n);
            for (int k=n-1;k>=0;k--) {
                int i = queue[k];
                byte material = s.mat[i], tone = s.tone[i], durability = s.dur[i];
                s.remove(i);
                if (landed) {
                    s.place(i,LOOSE,World.BOTTOM,tone,World.NO_TEAM,0);
                    s.mat[i] = material;
                } else {
                    s.placeTerrain(i%s.gw,i/s.gw+1,material,World.BOTTOM,tone);
                    s.dur[i+s.gw] = durability;
                    seen[i+s.gw] = true;
                }
            }
        }
    }
}
