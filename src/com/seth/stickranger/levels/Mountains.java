package com.seth.stickranger;

final class Mountains extends Level {
    Mountains() { super("Mountains"); }

    void build(Map m) {
        m.left = Math.min(m.w/5,(m.w-32)/2);
        m.top = Math.min(m.h/4,(m.h-21)/2);
        m.bottom = m.h-m.top;
        for (int side=0;side<4;side++) {
            double phase = m.random.nextDouble()*6.28;
            boolean horizontal = side%2==0;
            int length = horizontal ? m.w : m.h;
            int limit = horizontal ? m.top : m.left;
            for (int i=0;i<length;i++) {
                int depth = Math.min(limit,Mountain.ridge(i,length,limit,phase));
                for (int j=0;j<depth;j++) {
                    int x = horizontal ? i : side==1 ? m.w-1-j : j;
                    int y = horizontal ? (side==0 ? m.h-1-j : j) : i;
                    m.grid[y*m.w+x] = Sand.M_ROCK;
                }
            }
        }
    }
}
