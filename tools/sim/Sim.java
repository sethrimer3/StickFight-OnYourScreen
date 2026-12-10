package com.seth.stickranger;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Runs the game's World headless on a desktop JVM (World, Stick, StickBody and
 * Bend use no Android classes) and saves frames as PNGs, to preview and tune
 * behaviour without a phone.
 *
 *   tools/sim/run.sh [seconds] [classes] [teams]
 *     classes: four letters, one per stickman: W=weapons, a=water, e=earth, f=fire, t=tech
 *     teams:   four digits 0-3 (0 yellow, 1 red, 2 blue, 3 green)
 *   e.g. tools/sim/run.sh 20 tafW 0123
 *
 * Frames go to tools/sim/out/frame_NNNN.png (every 2 ticks = 25 fps), drawn at
 * 3x on a dark blue-grey backdrop.
 */
public class Sim {
    public static void main(String[] a) throws Exception {
        int seconds = a.length > 0 ? Integer.parseInt(a[0]) : 20;
        String classes = a.length > 1 ? a[1] : "WWWW";
        String teams = a.length > 2 ? a[2] : "0123";
        String out = a.length > 3 ? a[3] : "tools/sim/out";
        String slimePng = a.length > 4 ? a[4] : "res/drawable-nodpi/green_slime.png";
        new File(out).mkdirs();

        World w = new World();
        File sp = new File(slimePng);
        if (sp.exists()) {
            BufferedImage spr = ImageIO.read(sp);
            int[] px = new int[256];
            spr.getRGB(0, 0, 16, 16, px, 0, 16);
            w.setSlimeSprite16(px);
        }
        int n = Math.max(1, Math.min(4, classes.length()));
        for (int i = 0; i < n; i++) {
            w.setTeam(i, i < teams.length() ? teams.charAt(i) - '0' : 0);
            w.setClass(i, classOf(classes.charAt(i)));
        }
        w.setManCount(n);
        w.spawnMult = 2;
        w.respawnTicks = 250;
        w.resize(135, 290);                      // a typical phone, in 3 dp game pixels

        int[] buf = new int[w.gw * w.gh];
        int frame = 0;
        for (int t = 0; t < seconds * 50; t++) {
            w.tick();
            if (t % 2 == 0) save(w, buf, String.format("%s/frame_%04d.png", out, frame++));
        }
        System.out.println(frame + " frames in " + out);
    }

    static int classOf(char c) {
        switch (c) {
            case 'a': return Stick.CLASS_WATER;
            case 'e': return Stick.CLASS_EARTH;
            case 'f': return Stick.CLASS_FIRE;
            case 't': return Stick.CLASS_TECH;
            default: return Stick.CLASS_NONE;
        }
    }

    static void save(World w, int[] buf, String path) throws Exception {
        w.render(buf);
        int S = 3, bg = 0x2b3a4f;
        BufferedImage im = new BufferedImage(w.gw * S, w.gh * S, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < w.gh; y++)
            for (int x = 0; x < w.gw; x++) {
                int c = buf[y * w.gw + x], al = c >>> 24;
                int r = ((c >> 16 & 255) * al + (bg >> 16 & 255) * (255 - al)) / 255;
                int g = ((c >> 8 & 255) * al + (bg >> 8 & 255) * (255 - al)) / 255;
                int b = ((c & 255) * al + (bg & 255) * (255 - al)) / 255;
                int rgb = (r << 16) | (g << 8) | b;
                for (int yy = 0; yy < S; yy++) for (int xx = 0; xx < S; xx++) im.setRGB(x * S + xx, y * S + yy, rgb);
            }
        ImageIO.write(im, "png", new File(path));
    }
}
