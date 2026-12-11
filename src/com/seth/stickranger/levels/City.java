package com.seth.stickranger;

final class City extends Level {
    City() { super("City"); }

    void build(Map m) {
        int unit = Math.max(5,Math.min(30,m.w/10));
        for (int start=1;start<m.w-2;) {
            int end = Math.min(m.w-1,start+unit+m.random.nextInt(unit));
            int roof = m.bottom+m.random.nextInt(Math.max(1,(m.h-m.bottom)*3/4));
            for (int y=roof;y<m.h;y++) {
                boolean ledge = (y-roof)%12==0;
                for (int x=start-1;x<=end;x++) {
                    if (!ledge && (x<start || x==end)) continue;
                    boolean window = !ledge && x>start && x<end-1 && (x-start)%4>=2 && (y-roof)%4>=2;
                    m.grid[y*m.w+x] = window ? Sand.M_GLASS : Sand.M_CONCRETE;
                }
            }
            start = end+3+m.random.nextInt(unit);
        }
    }
}
