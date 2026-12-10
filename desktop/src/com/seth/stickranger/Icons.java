package com.seth.stickranger;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * The app icon, drawn from the same shapes as res/drawable/ic_launcher.xml
 * (cream disc, stickman with a sword, on a 64-unit grid).
 *
 *   java -cp ... com.seth.stickranger.Icons out.ico out.png   (build step)
 */
final class Icons {
    static BufferedImage stickman(int size) {
        BufferedImage im = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(size / 64.0, size / 64.0);
        g.setColor(new Color(0xF4E8C1));
        g.fill(new Ellipse2D.Double(2, 2, 60, 60));
        // thicker strokes when tiny, so the figure still reads in the tray
        float k = size <= 20 ? 1.6f : size <= 32 ? 1.25f : 1f;
        g.setStroke(new BasicStroke(3.5f * k, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x111111));
        g.draw(new Ellipse2D.Double(26, 9, 12, 12));
        line(g, 32, 21, 32, 38);
        line(g, 32, 38, 24, 54);
        line(g, 32, 38, 40, 54);
        line(g, 32, 25, 22, 34);
        line(g, 32, 25, 42, 32);
        g.setStroke(new BasicStroke(3f * k, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x666666));
        line(g, 42, 32, 52, 20);
        line(g, 40, 27, 47, 34);
        g.dispose();
        return im;
    }

    private static void line(Graphics2D g, double x0, double y0, double x1, double y1) {
        g.draw(new Line2D.Double(x0, y0, x1, y1));
    }

    /** A .ico holding PNG images (Windows Vista and later read these). */
    static void writeIco(File f, int... sizes) throws IOException {
        byte[][] pngs = new byte[sizes.length][];
        for (int i = 0; i < sizes.length; i++) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            ImageIO.write(stickman(sizes[i]), "png", b);
            pngs[i] = b.toByteArray();
        }
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(f))) {
            le16(o, 0);
            le16(o, 1);
            le16(o, sizes.length);
            int off = 6 + 16 * sizes.length;
            for (int i = 0; i < sizes.length; i++) {
                o.writeByte(sizes[i] >= 256 ? 0 : sizes[i]);
                o.writeByte(sizes[i] >= 256 ? 0 : sizes[i]);
                o.writeByte(0);
                o.writeByte(0);
                le16(o, 1);
                le16(o, 32);
                le32(o, pngs[i].length);
                le32(o, off);
                off += pngs[i].length;
            }
            for (byte[] p : pngs) o.write(p);
        }
    }

    private static void le16(DataOutputStream o, int v) throws IOException {
        o.writeByte(v & 0xFF);
        o.writeByte((v >> 8) & 0xFF);
    }

    private static void le32(DataOutputStream o, int v) throws IOException {
        le16(o, v & 0xFFFF);
        le16(o, (v >>> 16) & 0xFFFF);
    }

    public static void main(String[] a) throws IOException {
        writeIco(new File(a[0]), 16, 20, 24, 32, 40, 48, 64, 256);
        if (a.length > 1) ImageIO.write(stickman(256), "png", new File(a[1]));
    }
}
