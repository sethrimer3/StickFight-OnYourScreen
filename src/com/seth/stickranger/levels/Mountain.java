package com.seth.stickranger;

final class Mountain extends Level {
    Mountain() { super("Mountain"); }

    static int ridge(int x,int length,int depth,double phase) {
        double t = x*6.28/length;
        double peak = 1-Math.abs(2.0*x/length-1);
        double teeth = Math.abs(Math.sin(5*t+phase))*.22 + Math.abs(Math.sin(13*t+phase))*.09;
        return 1+2*(int)(depth*(.12+.52*peak+teeth)/2);
    }

    void build(Map m) {
        double phase = m.random.nextDouble()*6.28;
        int[] roof = new int[m.w];
        for (int x=0;x<m.w;x++) {
            roof[x] = Math.max(m.bottom,m.h-ridge(x,m.w,m.h-m.bottom,phase));
            m.fill(x,roof[x],m.h,Sand.M_ROCK);
        }
        // Side entrances cut into the slopes, with a flat shelf under each arch.
        int radius = Math.min(m.w/12,m.h/10);
        if (radius<3) return;
        for (int k=0;k<3;k++) {
            int cx = (k+1)*m.w/4;
            int floor = Math.min(m.h-2,roof[cx]+radius+2);
            int dir = k==2 ? 1 : -1;
            for (int j=-radius;j<=radius*2;j++) {
                int x = cx+j*dir;
                int arch = (int)Math.sqrt(radius*radius-Math.min(0,j)*Math.min(0,j));
                m.fill(x,j>=radius ? 0 : floor-arch,floor,(byte)0);
            }
        }
    }
}
