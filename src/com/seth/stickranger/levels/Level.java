package com.seth.stickranger;

import java.util.ArrayList;
import java.util.Random;
import static com.seth.stickranger.Sand.*;

abstract class Level {
    static final int FIRST = 3;
    static final Level[] ALL = {new Grasslands(), new FlowerHills(), new FloatingIslands(),
        new Mountain(), new Mountains(), new City()};
    final String name;
    Level(String name) { this.name = name; }
    abstract void build(Map m);

    final Map generate(long seed, int width, int height) {
        Map m = new Map(seed, width, height);
        build(m);
        m.spawn();
        return m;
    }

    static final class Map {
        final int w, h;
        final Random random;
        final byte[] grid;
        final int[] x = new int[4], y = new int[4];
        final ArrayList<Blade> plants = new ArrayList<>();
        final ArrayList<Integer> crystals = new ArrayList<>();
        int left, top, bottom;
        float wind;

        Map(long seed, int width, int height) {
            random = new Random(seed);
            w = width;
            h = height;
            grid = new byte[w*h];
            bottom = Math.max(21, h/3);
        }

        // Each generator leaves a common horizontal corridor [top,bottom).
        // Drop each footprint to first contact without crossing a roof.
        void spawn() {
            for (int k = 0; k < 4; k++) {
                x[k] = left + (2*k+1)*(w-2*left)/8;
                int foot = bottom;
                search: while (foot < h-1) {
                    for (int dx = -3; dx <= 3; dx++)
                        if (grid[foot*w+x[k]+dx] != 0) break search;
                    foot++;
                }
                y[k] = foot-1;
            }
        }

        void fill(int x, int from, int to, byte material) {
            for (int y = Math.max(0,from); y < Math.min(h,to); y++) grid[y*w+x] = material;
        }

        void meadow(boolean flowers) {
            double phase = random.nextDouble()*6.28;
            double amplitude = Math.min(w*.055, h*(flowers ? .11 : .025));
            for (int x = 0; x < w; x++) {
                double t = x*12.57/w + phase;
                int depth = 2+(int)(amplitude*(1.3+Math.sin(t)+.27*Math.cos(2.4*t)));
                fill(x, Math.max(bottom,h-depth), h, M_DIRT);
                if (!flowers && h >= 32 && w >= 34) {
                    left = 1;
                    top = 1;
                    fill(x,0,1,M_DIRT);
                    if (x == 0 || x == w-1) fill(x,0,h,M_DIRT);
                }
            }
            int cluster = 0, petal = 0;
            for (int x = 0; x < w; x++) {
                if (flowers && (x == w/5 || random.nextInt(26)==0)) {
                    cluster = 7;
                    petal = random.nextInt(6);
                }
                for (int y = 0; y < h; y++) {
                    int i = y*w+x;
                    if (grid[i]==0) continue;
                    for (int d = 0; d < 4; d++) {
                        int u = x+DX[d], v = y+DY[d];
                        if (u<0 || u>=w || v<0 || v>=h || grid[v*w+u]!=0) continue;
                        grid[i] = M_GRASS;
                        boolean bloom = d==2 && cluster>0 && cluster%2==1;
                        if (bloom || random.nextBoolean())
                            plants.add(new Blade(x,y,d,2+random.nextInt(3),bloom ? petal : -1));
                    }
                }
                cluster--;
            }
        }

        void gust(float cx, float cy, float radius) {
            for (Blade b : plants) {
                float dx = b.x-cx, dy = b.y-cy;
                float strength = 1-(dx*dx+dy*dy)/(radius*radius);
                if (strength>0) b.speed += Math.copySign(strength*.65f,dx*TX[b.d]+dy*TY[b.d]);
            }
        }

        void tick(World world) {
            wind = (float)Math.sin(world.clock*.035);
            for (Blade b : plants) {
                b.speed = .78f*b.speed - .14f*b.bend;
                b.bend = Math.max(-3,Math.min(3,b.bend+b.speed));
            }
        }

        void render(World world) {
            Sand s = world.sand;
            for (Blade b : plants) {
                int root = b.y*w+b.x;
                if (s.cell[root]!=TERRAIN || s.mat[root]!=M_GRASS) continue;
                float lean = b.bend + wind + .45f*(float)Math.sin((b.x+b.y)*.17+world.clock*.05);
                for (int j=1; j<=b.length; j++) {
                    int shift = Math.round(lean*j*j/(b.length*b.length));
                    int u = b.x+DX[b.d]*j+TX[b.d]*shift, v = b.y+DY[b.d]*j+TY[b.d]*shift;
                    if (!s.in(u,v) || s.cell[v*w+u]!=EMPTY) break;
                    world.put(u,v,j==b.length && b.flower>=0 ? flowerColor(b.flower) : GRASS_PAL[j==b.length?2:1]);
                }
            }
            for (int i : crystals) if (s.cell[i]==TERRAIN && s.mat[i]==M_CRYSTAL) {
                for (int a=-6;a<=6;a++) for (int b=-6;b<=6;b++) {
                    int light = 32+(int)(5*Math.sin(world.clock*.07))-a*a-b*b;
                    if (light>0) world.blend(i%w+a,i/w+b,(light*4<<24)|(ICE_PAL[3]&0xffffff));
                }
            }
        }
    }

    static final class Blade {
        final int x,y,d,length,flower;
        float bend,speed;
        Blade(int x,int y,int d,int length,int flower) {
            this.x=x; this.y=y; this.d=d; this.length=length; this.flower=flower;
        }
    }

    static String[] names() {
        String[] names = java.util.Arrays.copyOf(new String[]{"None","Some","Lots"},FIRST+ALL.length);
        for (int i=0;i<ALL.length;i++) names[i+FIRST] = ALL[i].name;
        return names;
    }

    // An isolated world uses the same palette and renderer without running combat.
    static final class Preview {
        final World world = new World();
        final int[] pixels = new int[112*64];

        Preview(int index) {
            world.terrainMode = FIRST+index;
            world.terrainSeed = 731;
            world.setManCount(0);
            world.resize(112,64);
            world.buf = pixels;
        }

        int[] frame(int tick) {
            world.clock = tick;
            world.map.tick(world);
            java.util.Arrays.fill(pixels,0);
            world.sand.render();
            world.map.render(world);
            return pixels;
        }
    }
}
