package com.seth.stickranger;

import java.util.Arrays;

public class MapTest {
    static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    public static void main(String[] args) {
        int[][] sizes = {{32,24},{33,80},{34,32},{120,256},{256,120},{800,32},{40,720},{192,108}};
        for (int i=0;i<Level.ALL.length;i++) {
            Level level = Level.ALL[i];
            int[] image = new Level.Preview(i).frame(0);
            check(Arrays.equals(image,new Level.Preview(i).frame(0)) && !Arrays.equals(image,new int[image.length]),"preview");
            for (int[] size : sizes) for (int seed=0;seed<40;seed++) {
                int w=size[0], h=size[1];
                Level.Map m = level.generate(seed,w,h);
                check(Arrays.equals(m.grid,level.generate(seed,w,h).grid),"replay");
                check(m.bottom-m.top>=20,"headroom");
                for (int y=m.top;y<m.bottom;y++) for (int x=m.left;x<w-m.left;x++)
                    check(m.grid[y*w+x]==0,level.name+" corridor "+w+"x"+h);
                for (int k=0;k<4;k++) {
                    check(k==0 || m.x[k]-m.x[k-1]>=8,"spacing");
                    for (int y=m.top;y<=m.y[k];y++) for (int x=m.x[k]-3;x<=m.x[k]+3;x++)
                        check(m.grid[y*w+x]==0,"spawn path");
                }
            }

            World game = new World();
            game.resize(192,108);
            game.setManCount(4);
            game.setTerrain(Level.FIRST+i,false);
            game.replay(12345);
            Sand s = game.sand;
            byte[] original = s.mat.clone();
            for (Stick man : game.men) for (int j=0;j<StickBody.N;j++)
                check(!s.solidAt(man.body.x[j],man.body.y[j]),"joint buried");
            if (level instanceof FloatingIslands) {
                int core = game.map.crystals.get(0);
                int surface = core;
                while (s.cell[surface-s.gw]==Sand.TERRAIN) surface -= s.gw;
                for (int cut=surface+1;s.cell[cut]==Sand.TERRAIN;cut+=s.gw) s.remove(cut);
                s.tick();
                check(s.cell[surface]==Sand.TERRAIN && s.cell[surface+2]==Sand.EMPTY
                        && s.cell[surface+2+s.gw]==Sand.TERRAIN,"cut beside surviving crystal");
                game.replay(12345);
                int count = s.terrainCount;
                s.remove(core);
                s.tick();
                check(s.terrainCount==count-1,"chunk intact in flight");
                for (int j=0;j<108 && s.looseCount==0;j++) s.tick();
                check(s.terrainCount<count-1 && s.looseCount>0 && s.terrainCount>0,"island fall");
            }
            if (level instanceof City) {
                int window = 0;
                while (window<s.mat.length && s.mat[window]!=Sand.M_GLASS) window++;
                check(window<s.mat.length,"skyline windows");
                s.hitTerrain(window,0,0);
                check(s.cell[window]!=Sand.TERRAIN,"breakable glass");
            }
            if (level instanceof FlowerHills) {
                Level.Blade b = game.map.plants.get(0);
                s.blast(b.x,b.y-4,1,1);
                game.map.tick(game);
                check(Math.abs(b.bend)>.1,"bend");
                for (int j=0;j<100;j++) game.map.tick(game);
                check(Math.abs(b.bend)<.001,"spring");
            }
            for (int j=0;j<100;j++) game.tick();
            game.render(new int[192*108]);
            game.resetRound();
            check(game.terrainSeed!=12345,"round seed");
            game.replay(12345);
            check(Arrays.equals(original,s.mat),"material replay");
        }
        System.out.println("map test ok: 1920 layouts, previews, spawn paths, physics and replay");
    }
}
