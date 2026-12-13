import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * THE CHOCOLATE COTTAGE - a dreamy, explorable, endless voxel-style world.
 * Compile:  javac ChocolateHouseVR.java
 * Run:      java ChocolateHouseVR
 *
 * W A S D move | SPACE jump | SHIFT sprint | Mouse look (click window to capture)
 * Left click: interact / nibble / open door / toggle lantern | Right click: place chocolate block
 * ESC: release mouse | Arrow keys also turn the camera
 */
public class ChocolateHouseVR extends JPanel {
    static final int R = 32;                       // render distance in blocks
    static final Color FOG = new Color(190, 120, 150);
    static final int Y = 6;                        // ground level around the house
    static final int TOTAL_CRUMBS = 40;

    static class Box {
        double x0, y0, z0, x1, y1, z1; int c; String type, msg; boolean open, alive = true, lit = true;
        Box(double a, double b, double c0, double d, double e, double f, int col, String t, String m) {
            x0 = a; y0 = b; z0 = c0; x1 = d; y1 = e; z1 = f; c = col; type = t; msg = m;
        }
        boolean solid() { return alive && !open && !type.equals("flat") && !type.equals("crumb"); }
        boolean contains(double x, double y, double z) { return x > x0 && x < x1 && y > y0 && y < y1 && z > z0 && z < z1; }
    }
    static class Face { int[] xs, ys; int n; Color col; double d; }

    double px = .5, py, pz = -24, vy, yaw, pitch, ey;
    int w = 1280, h = 720; double F;
    boolean[] keys = new boolean[512]; boolean captured, onGround;
    Robot robot; Cursor blank;
    List<Box> boxes = new ArrayList<>(); List<Face> faces = new ArrayList<>();
    String msg = "Follow the breadcrumbs..."; long msgT = System.nanoTime();
    int nibbled, crumbs; long t0 = System.nanoTime(), last = t0;
    double[][] stars = new double[240][3], fly = new double[90][4];
    Box hitBox; double hitT;
    double wx = -1.5, wz = 3, wr = Math.PI, wt; int wp = 3, sayIdx; boolean witchAlive = true, witchSay;
    Box witchBox = new Box(0, 0, 0, 0, 0, 0, 0, "witch", null);
    double[][] lan = new double[30][3];

    // ---------- world generation ----------
    static int hAt(int x, int z) {
        double n = Math.sin(x * .07) * 3 + Math.cos(z * .06) * 3 + Math.sin((x + z) * .13) * 1.5 + Math.sin(x * .21) * Math.cos(z * .19) * 1.2;
        double d = Math.hypot(x, z), t = Math.min(1, Math.max(0, (d - 14) / 16)); t = t * t * (3 - 2 * t);
        return (int) Math.round(Y + n * 1.4 * t * (1 + Math.min(d, 400) / 60.0));
    }
    static int rgb(int r, int g, int b) { return (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b); }
    Box add(double a, double b, double c, double d, double e, double f, int col, String t, String m) {
        Box bx = new Box(a, b, c, d, e, f, col, t, m); boxes.add(bx); return bx;
    }
    void build() {
        for (int y = 0; y < 5; y++) for (int x = -5; x <= 4; x++) for (int z = -5; z <= 4; z++) {
            if (!(x == -5 || x == 4 || z == -5 || z == 4)) continue;
            if (z == -5 && x == 0 && y < 3) continue;                       // doorway
            boolean win = y == 2 && (((z == -5 || z == 4) && (x == -3 || x == 2)) || ((x == -5 || x == 4) && (z == -1 || z == 1)));
            if (win) { add(x + .12, Y + y + .12, z + .12, x + .88, Y + y + .88, z + .88, rgb(255, 196, 120), "lamp", "A window glowing amber. Something sweet is baking inside."); continue; }
            int v = ((x * 31 + z * 17 + y * 7) & 7) * 3;
            add(x, Y + y, z, x + 1, Y + y + 1, z + 1, rgb(84 + v, 48 + v / 2, 38 + v / 2), "choc", null);
        }
        add(0, Y, -5, 1, Y + 3, -4, rgb(60, 36, 34), "door", "The door opens without a sound. The air smells of cocoa and burnt sugar.");
        for (int i = 0; i <= 5; i++)
            add(-6 + i, Y + 5 + i, -6 + i, 6 - i, Y + 6 + i, 6 - i, i % 2 == 0 ? rgb(233, 218, 206) : rgb(190, 98, 130), "frost", null);
        add(2, Y + 8, 1, 3.2, Y + 12, 2.2, rgb(70, 40, 50), "candy", null);
        add(-4, Y, 2, -2, Y + 2, 4, rgb(44, 38, 44), "oven", "The witch's oven. Still warm. Gretel knew exactly how to use it.");
        add(-3.6, Y + .4, 1.88, -2.4, Y + 1.2, 2, rgb(255, 120, 40), "lamp", "The oven fire flickers.");
        for (double[] p : new double[][]{{-7.4, -7.4}, {6.8, -7.4}, {-7.4, 6.8}, {6.8, 6.8}})
            for (int y = 0; y < 6; y++)
                add(p[0], Y + y, p[1], p[0] + .6, Y + y + 1, p[1] + .6, y % 2 == 0 ? rgb(236, 226, 224) : rgb(170, 50, 70), "candy", "A candy cane pillar, glazed with sugar.");
        int[] jewel = {rgb(140, 40, 80), rgb(90, 60, 140), rgb(40, 120, 130), rgb(200, 150, 60), rgb(170, 70, 110)};
        for (int i = 0; i < 28; i++) {
            double a = i * Math.PI * 2 / 28, x = Math.cos(a) * 11, z = Math.sin(a) * 11;
            if (z < -8 && Math.abs(x) < 3) continue;
            double s = .6 + (i % 3) * .15;
            add(x, Y, z, x + s, Y + s, z + s, jewel[i % 5], "candy", "A gumdrop, jewel-bright and slightly sticky.");
        }
        for (double sx : new double[]{-2.2, 3.2}) {
            add(sx, Y, -9, sx + .2, Y + 2.2, -8.8, rgb(40, 30, 40), "deco", "An iron lamp post.");
            add(sx - .15, Y + 2.2, -9.15, sx + .35, Y + 2.7, -8.65, rgb(255, 200, 120), "lamp", null);
        }
        for (int i = 0; i < 9; i++)
            add(-1, Y, -6 - i, 2, Y + .06, -5 - i, i % 2 == 0 ? rgb(214, 186, 150) : rgb(196, 166, 132), "flat", "A path of wafer tiles.");
        for (int i = 0; i < TOTAL_CRUMBS; i++) {
            double z = -16 - i * 1.5, x = Math.sin(i * .4) * 3.5; int g = hAt((int) Math.floor(x), (int) Math.floor(z));
            add(x, g, z, x + .18, g + .12, z + .18, rgb(236, 220, 190), "crumb", null);
        }
    }

    // ---------- 3D math ----------
    double[] trd(double dx, double dy, double dz) {
        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        double x1 = dx * cy - dz * sy, z1 = dx * sy + dz * cy;
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        return new double[]{x1, dy * cp - z1 * sp, dy * sp + z1 * cp};
    }
    double[] tr(double x, double y, double z) { return trd(x - px, y - ey, z - pz); }

    void face(double[] p, int c, double sh) {
        double[][] q = new double[4][]; double mx = 0, my = 0, mz = 0;
        for (int i = 0; i < 4; i++) { q[i] = tr(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]); mx += p[i * 3]; my += p[i * 3 + 1]; mz += p[i * 3 + 2]; }
        double d = Math.pow(mx / 4 - px, 2) + Math.pow(my / 4 - ey, 2) + Math.pow(mz / 4 - pz, 2);
        double[] cx = new double[8], cy = new double[8], cz = new double[8]; int n = 0;
        for (int i = 0; i < 4; i++) {
            double[] a = q[i], b = q[(i + 1) % 4]; boolean ia = a[2] > .1, ib = b[2] > .1;
            if (ia) { cx[n] = a[0]; cy[n] = a[1]; cz[n++] = a[2]; }
            if (ia != ib) { double t = (.1 - a[2]) / (b[2] - a[2]); cx[n] = a[0] + (b[0] - a[0]) * t; cy[n] = a[1] + (b[1] - a[1]) * t; cz[n++] = .1; }
        }
        if (n < 3) return;
        Face f = new Face(); f.n = n; f.xs = new int[n]; f.ys = new int[n]; f.d = d;
        for (int i = 0; i < n; i++) { f.xs[i] = (int) (w / 2 + cx[i] / cz[i] * F); f.ys[i] = (int) (h / 2 - cy[i] / cz[i] * F); }
        double t = Math.min(1, Math.max(0, (Math.sqrt(d) - 14) / (R - 10))); t *= t;
        f.col = new Color((int) ((c >> 16 & 255) * sh * (1 - t) + FOG.getRed() * t),
                          (int) ((c >> 8 & 255) * sh * (1 - t) + FOG.getGreen() * t),
                          (int) ((c & 255) * sh * (1 - t) + FOG.getBlue() * t));
        faces.add(f);
    }
    void box(double x0, double y0, double z0, double x1, double y1, double z1, int c) {
        if (ey > y1) face(new double[]{x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1}, c, 1);
        if (ey < y0) face(new double[]{x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, c, .45);
        if (px < x0) face(new double[]{x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1}, c, .75);
        if (px > x1) face(new double[]{x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}, c, .75);
        if (pz < z0) face(new double[]{x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0}, c, .6);
        if (pz > z1) face(new double[]{x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1}, c, .6);
    }

    // ---------- the witch ----------
    static final double[][] WP = {{-.5, -3}, {1.2, -1}, {0, 1.5}, {-1.5, 3}, {.2, -.2}};
    static final String[] WL = {"Come closer, my dear. Nibble all you like.", "Such plump little fingers... let me have a feel.",
        "The oven is warm. Climb in and tell me if it's hot enough.", "Sugar and cocoa, and a little patience. That is all it takes.",
        "Do you hear the oven humming? It is hungry too.", "Nobody leaves my house hungry. Nobody leaves at all, in fact."};
    static final double[][] WPARTS = {  // ox, oy, oz, sx, sy, sz, r, g, b
        {0, 0, 0, .95, .95, .75, 74, 48, 104}, {0, .95, .1, .78, .8, .6, 92, 58, 126}, {0, 1.1, -.22, .7, .7, .25, 84, 52, 116},
        {0, 1.55, .12, .9, .22, .7, 170, 70, 120}, {0, 1.7, .28, .44, .44, .42, 176, 194, 150}, {0, 1.78, .55, .1, .1, .2, 156, 174, 134},
        {0, 1.7, .62, .1, .12, .08, 146, 164, 124}, {-.1, 1.9, .5, .07, .05, .04, 255, 80, 70}, {.1, 1.9, .5, .07, .05, .04, 255, 80, 70},
        {-.26, 1.75, .2, .08, .45, .35, 222, 216, 230}, {.26, 1.75, .2, .08, .45, .35, 222, 216, 230}, {0, 1.75, 0, .5, .5, .1, 222, 216, 230},
        {0, 2.15, .25, .95, .07, .95, 48, 32, 72}, {0, 2.22, .25, .58, .4, .58, 52, 36, 80}, {0, 2.62, .2, .38, .4, .38, 52, 36, 80},
        {0, 3.02, .12, .2, .35, .2, 52, 36, 80}, {0, 2.22, .25, .6, .1, .6, 190, 90, 150}, {-.5, 1.0, .3, .16, .65, .18, 92, 58, 126},
        {.5, 1.2, .45, .16, .2, .5, 92, 58, 126}, {.52, 0, .8, .07, 1.6, .07, 130, 90, 56}, {.52, 1.55, .76, .07, .07, .2, 130, 90, 56}};

    void witch(double dt) {
        if (!witchAlive) { witchBox.x0 = 1e9; witchBox.x1 = 1e9 + 1; return; }
        wt += dt; double tx, tz; boolean move = true;
        if (Math.hypot(px - wx, pz - wz) < 5 && Math.abs(px) < 6 && Math.abs(pz) < 6) { tx = px; tz = pz; move = false; }
        else { tx = WP[wp][0]; tz = WP[wp][1]; }
        double dx = tx - wx, dz = tz - wz, dd = Math.hypot(dx, dz);
        double want = Math.atan2(dx, dz), diff = ((want - wr + Math.PI * 3) % (Math.PI * 2)) - Math.PI;
        wr += diff * Math.min(1, dt * 3);
        if (move) { if (dd < .15) wp = (wp + 1) % WP.length; else if (Math.abs(diff) < 1) { wx += dx / dd * .9 * dt; wz += dz / dd * .9 * dt; } }
        witchBox.x0 = wx - .5; witchBox.x1 = wx + .5; witchBox.z0 = wz - .5; witchBox.z1 = wz + .5; witchBox.y0 = Y; witchBox.y1 = Y + 3.3;
    }
    void drawWitch() {
        if (!witchAlive || Math.hypot(wx - px, wz - pz) > R) return; double bob = Math.sin(wt * 2.2) * .025;
        for (double[] q : WPARTS) rbox(wx, Y + .04 + bob, wz, wr, q[0], q[1], q[2], q[3], q[4], q[5], rgb((int) q[6], (int) q[7], (int) q[8]));
    }
    void rbox(double cx, double cy, double cz, double r, double ox, double oy, double oz, double sx, double sy, double sz, int col) {
        double hx = sx / 2, hz = sz / 2, c = Math.cos(r), s = Math.sin(r); double[][] k = new double[8][];
        for (int i = 0; i < 8; i++) {
            double x = ox + ((i & 1) == 0 ? -hx : hx), y = oy + ((i & 2) == 0 ? 0 : sy), z = oz + ((i & 4) == 0 ? -hz : hz);
            k[i] = new double[]{cx + x * c + z * s, cy + y, cz - x * s + z * c};
        }
        int[][] fi = {{0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 5, 7, 6}};
        double[][] nm = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        for (int q = 0; q < 6; q++) {
            double[] p = new double[12]; double mx = 0, my = 0, mz = 0;
            for (int v = 0; v < 4; v++) { double[] a = k[fi[q][v]]; p[v * 3] = a[0]; p[v * 3 + 1] = a[1]; p[v * 3 + 2] = a[2]; mx += a[0] / 4; my += a[1] / 4; mz += a[2] / 4; }
            double nx = nm[q][0] * c + nm[q][2] * s, ny = nm[q][1], nz = -nm[q][0] * s + nm[q][2] * c;
            if (nx * (px - mx) + ny * (ey - my) + nz * (pz - mz) <= 0) continue;
            face(p, col, ny > 0 ? 1 : ny < 0 ? .45 : .62 + .14 * Math.abs(nx));
        }
    }

    // ---------- furniture, candy garden, dreamy details ----------
    void f(double x0, double y0, double z0, double x1, double y1, double z1, int c, String m) { add(x0, Y + y0, z0, x1, Y + y1, z1, c, "deco", m); }
    void chair(double x, double z, int s) {
        int c = rgb(96, 58, 52); String m = "A chocolate chair, cushioned with marzipan.";
        for (double dx : new double[]{0, .6}) for (double dz : new double[]{0, .5}) f(x + dx, 0, z + dz, x + dx + .1, .5, z + dz + .1, c, m);
        f(x, .5, z, x + .7, .62, z + .6, c, m);
        if (s < 0) f(x, .62, z - .1, x + .7, 1.4, z, c, m); else f(x, .62, z + .6, x + .7, 1.4, z + .7, c, m);
    }
    void decorate() {
        int cocoa = rgb(84, 50, 44), dark = rgb(46, 34, 40), cream = rgb(240, 226, 210), plum = rgb(112, 60, 112), rose = rgb(214, 120, 150);
        int[] jw = {rgb(140, 40, 80), rgb(90, 60, 140), rgb(40, 120, 130), rgb(200, 150, 60), rgb(170, 70, 110)};
        // floor and rug
        for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++)
            add(x, Y, z, x + 1, Y + .04, z + 1, ((x + z) & 1) == 0 ? rgb(96, 58, 52) : rgb(214, 176, 168), "flat", "Tiles of cocoa and white chocolate.");
        add(-3.2, Y + .04, -2.6, -.4, Y + .07, .6, rgb(110, 56, 104), "flat", "A plum velvet rug.");
        // table, chairs, treats
        f(-2.8, .95, -2, -.8, 1.1, 0, cocoa, "A table carved from a single slab of chocolate.");
        for (double x : new double[]{-2.8, -.9}) for (double z : new double[]{-2, -.1}) f(x, 0, z, x + .1, .95, z + .1, cocoa, "A table carved from a single slab of chocolate.");
        chair(-2.5, -2.9, -1); chair(-2.5, .2, 1);
        add(-2.4, Y + 1.1, -1.6, -1.8, Y + 1.35, -1.0, rose, "candy", "A cake iced in rose sugar. It looks untouched.");
        add(-2.25, Y + 1.35, -1.45, -1.95, Y + 1.5, -1.15, rgb(250, 235, 220), "candy", null);
        add(-1.45, Y + 1.1, -1.2, -1.3, Y + 1.45, -1.05, rgb(255, 205, 130), "lamp", "A single candle burns on the table.");
        // bed and cage
        f(2.4, 0, -2.0, 4, .4, .2, cocoa, "A bed carved from chocolate, heaped with plum velvet.");
        f(2.45, .4, -1.95, 3.95, .7, .15, cream, "White chocolate mattress, softer than it looks."); f(2.45, .7, -1.0, 3.95, .78, .15, plum, "A plum velvet blanket.");
        f(2.7, .7, -1.9, 3.7, .85, -1.25, rose, "A pillow of rose marzipan."); f(2.4, .4, -2.1, 4, 1.4, -2.0, cocoa, "A carved headboard.");
        String cm = "A small cage, built to fatten up a hungry boy.";
        f(2.2, 0, -3.8, 3.9, .1, -2.4, dark, cm); f(2.2, 1.5, -3.8, 3.9, 1.6, -2.4, dark, cm);
        for (int i = 0; i < 9; i++) { double x = 2.2 + i * .2125; f(x, .1, -2.46, x + .06, 1.5, -2.4, dark, cm); f(x, .1, -3.8, x + .06, 1.5, -3.74, dark, cm); }
        for (int j = 0; j < 7; j++) { double z = -3.8 + j * .2333; f(2.2, .1, z, 2.26, 1.5, z + .06, dark, cm); f(3.84, .1, z, 3.9, 1.5, z + .06, dark, cm); }
        add(2.4, Y + .1, -3.6, 3.7, Y + .2, -2.6, rgb(210, 180, 110), "flat", "Straw. Still warm.");
        // shelf of sugared jewels
        f(-4, 0, -3.8, -3.4, 1.9, -1, dark, "A shelf crowded with jars.");
        for (int j = 0; j < 5; j++) for (int l = 0; l < 3; l++)
            add(-3.4, Y + .3 + l * .55, -3.7 + j * .5, -3.1, Y + .6 + l * .55, -3.4 + j * .5, jw[(j + l) % 5], "candy", "A jar of sugared jewels.");
        // chandelier and fairy lights
        add(.47, Y + 3.7, -.53, .53, Y + 5, -.47, dark, "deco", null);
        for (double[] o : new double[][]{{0, 0}, {.5, 0}, {-.5, 0}, {0, .5}, {0, -.5}}) add(.3 + o[0], Y + 3.4, -.7 + o[1], .7 + o[0], Y + 3.7, -.3 + o[1], rgb(255, 205, 130), "lamp", "A chandelier of beeswax candles.");
        int[] fc = {rgb(255, 196, 120), rgb(255, 150, 190), rgb(190, 160, 255)};
        for (int i = 0; i < 8; i++) { double a = -3.8 + i; int c = fc[i % 3];
            add(a, Y + 4.5, -3.95, a + .14, Y + 4.64, -3.81, c, "lamp", "Fairy lights strung beneath the roof.");
            add(a, Y + 4.5, 3.81, a + .14, Y + 4.64, 3.95, fc[(i + 1) % 3], "lamp", null);
            add(-3.95, Y + 4.5, a, -3.81, Y + 4.64, a + .14, fc[(i + 2) % 3], "lamp", null);
            add(3.81, Y + 4.5, a, 3.95, Y + 4.64, a + .14, c, "lamp", null); }
        // candy garden
        int[] fl = {rgb(224, 120, 164), rgb(150, 114, 214), rgb(240, 172, 134), rgb(120, 200, 182), rgb(232, 192, 104)};
        add(.9, Y + .04, .4, 4, Y + .08, 4, rgb(58, 38, 54), "flat", "Cocoa-dark soil. Sugar seeds sleep in it.");
        f(.9, 0, .4, 4, .3, .55, rgb(214, 186, 150), "A border of wafer biscuit."); f(.9, 0, .55, 1.05, .3, 4, rgb(214, 186, 150), "A border of wafer biscuit.");
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
            double x = 1.4 + i * .8, z = .9 + j * .8; if (Math.hypot(x - 3.55, z - 3.55) < .9) continue;
            double ht = .6 + ((i * 7 + j * 3) % 4) * .18, y0 = Y + .06; int c = fl[(i + j * 2) % 5];
            add(x, y0, z, x + .07, y0 + ht, z + .07, rgb(92, 150, 120), "candy", "A lollipop flower on a sugar stem.");
            add(x - .15, y0 + ht, z - .15, x + .22, y0 + ht + .36, z + .22, c, "candy", "A lollipop flower, swirled and glossy.");
            add(x - .04, y0 + ht + .36, z - .04, x + .11, y0 + ht + .46, z + .11, rgb(255, 238, 200), "candy", null);
            if (i < 3 && j < 3 && (i + j) % 2 == 1) add(x + .3, y0, z + .3, x + .6, y0 + .28, z + .6, jw[(i + j) % 5], "candy", "A gumdrop shrub.");
        }
        double[][] ms = {{1.8, 1.3}, {2.6, 2.1}, {3.4, 2.9}, {1.8, 2.9}, {2.6, 3.7}}; int[] mc = {rgb(140, 170, 255), rgb(150, 255, 220), rgb(255, 150, 200)};
        for (int i = 0; i < ms.length; i++) { double[] m = ms[i];
            add(m[0] + .04, Y + .06, m[1] + .04, m[0] + .12, Y + .3, m[1] + .12, cream, "deco", null);
            add(m[0] - .12, Y + .3, m[1] - .12, m[0] + .28, Y + .5, m[1] + .28, mc[i % 3], "lamp", "A mushroom that glows like moonlight."); }
        for (int k = 0; k < 4; k++) add(3.4, Y + .06 + k * .4, 3.4, 3.7, Y + .46 + k * .4, 3.7, k % 2 == 0 ? rgb(240, 232, 230) : rgb(176, 56, 80), "candy", null);
        add(2.85, Y + 1.7, 2.85, 4, Y + 2.3, 4, rgb(238, 186, 214), "candy", "Cotton candy, impossibly soft.");
        add(3.0, Y + 2.3, 3.0, 3.9, Y + 2.8, 3.9, rgb(200, 176, 240), "candy", "Cotton candy, impossibly soft."); add(3.2, Y + 2.8, 3.2, 3.7, Y + 3.2, 3.7, rgb(252, 224, 240), "candy", null);
        Random r = new Random(3);
        for (int i = 0; i < 36; i++) { double x = 1.0 + r.nextDouble() * 2.9, z = .6 + r.nextDouble() * 3.3, hh = .15 + r.nextDouble() * .25;
            add(x, Y + .08, z, x + .04, Y + .08 + hh, z + .04, i % 2 == 0 ? rgb(250, 214, 230) : rgb(190, 236, 220), "flat", null); }
        // icing drips along the roof edge
        for (int i = -6; i < 6; i++) { double len = .5 + ((i * 5) & 3) * .22; int c = rgb(240, 226, 216);
            add(i + .3, Y + 5 - len, -6, i + .7, Y + 5, -5.85, c, "frost", null); add(i + .3, Y + 5 - len, 5.85, i + .7, Y + 5, 6, c, "frost", null);
            add(-6, Y + 5 - len, i + .3, -5.85, Y + 5, i + .7, c, "frost", null); add(5.85, Y + 5 - len, i + .3, 6, Y + 5, i + .7, c, "frost", null); }
        // chocolate fountain outside
        f(5, 0, -12, 7.4, .5, -9.6, cocoa, "A fountain of warm chocolate."); add(5.1, Y + .5, -11.9, 7.3, Y + .55, -9.7, rgb(60, 34, 30), "flat", null);
        f(5.5, .5, -11.5, 6.9, 1.1, -10.1, rgb(100, 60, 50), "Chocolate cascades from tier to tier."); f(5.95, 1.1, -11.05, 6.45, 1.5, -10.55, rgb(120, 72, 56), "Chocolate cascades from tier to tier.");
        add(6.1, Y + 1.5, -10.9, 6.3, Y + 1.8, -10.7, rgb(255, 170, 90), "lamp", "It pours endlessly, steaming into the cold air.");
    }

    void lanterns(Graphics2D g, double t) {
        for (double[] l : lan) {
            double prog = (t * .02 + l[2] / 30.0) % 1.0, y = Y + 1 + prog * 30;
            double x = Math.cos(l[0]) * l[1] + Math.sin(t * .3 + l[2]) * 1.2, z = Math.sin(l[0]) * l[1] + Math.cos(t * .25 + l[2]) * 1.2;
            double[] p = tr(x, y, z); if (p[2] < 1) continue;
            double fade = Math.min(1, Math.min(prog * 6, (1 - prog) * 6));
            int sx = (int) (w / 2 + p[0] / p[2] * F), sy = (int) (h / 2 - p[1] / p[2] * F), r = (int) Math.max(2, F * .3 / p[2]); float gr = r * 4f;
            g.setPaint(new RadialGradientPaint(sx, sy, gr, new float[]{0, 1}, new Color[]{new Color(255, 180, 100, (int) (110 * fade)), new Color(255, 180, 100, 0)}));
            g.fillOval((int) (sx - gr), (int) (sy - gr), (int) (2 * gr), (int) (2 * gr));
            g.setColor(new Color(255, 214, 150, (int) (230 * fade))); g.fillRect(sx - r / 2, sy - r, r, (int) (r * 1.4));
        }
    }

    void terrain() {
        int cx = (int) Math.floor(px), cz = (int) Math.floor(pz), N = 2 * R + 3; int[][] hg = new int[N][N];
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) hg[i][j] = hAt(cx - R - 1 + i, cz - R - 1 + j);
        double fx = Math.sin(yaw), fz = Math.cos(yaw);
        for (int i = 1; i < N - 1; i++) for (int j = 1; j < N - 1; j++) {
            int x = cx - R - 1 + i, z = cz - R - 1 + j; double dx = x + .5 - px, dz = z + .5 - pz;
            if (dx * dx + dz * dz > R * R || dx * fx + dz * fz < -2) continue;
            int hh = hg[i][j], v = ((x * 7 + z * 13) & 7) * 2; double t = Math.min(1, Math.max(0, (hh - Y) / 14.0));
            int c = rgb((int) (62 + v + t * 100), (int) (96 + v + t * 30), (int) (100 + v + t * 80)), hn;
            if (ey > hh) face(new double[]{x, hh, z, x + 1, hh, z, x + 1, hh, z + 1, x, hh, z + 1}, c, 1);
            hn = hg[i - 1][j]; if (hn < hh && px < x) face(new double[]{x, hn, z, x, hh, z, x, hh, z + 1, x, hn, z + 1}, c, .62);
            hn = hg[i + 1][j]; if (hn < hh && px > x + 1) face(new double[]{x + 1, hn, z, x + 1, hh, z, x + 1, hh, z + 1, x + 1, hn, z + 1}, c, .62);
            hn = hg[i][j - 1]; if (hn < hh && pz < z) face(new double[]{x, hn, z, x, hh, z, x + 1, hh, z, x + 1, hn, z}, c, .5);
            hn = hg[i][j + 1]; if (hn < hh && pz > z + 1) face(new double[]{x, hn, z + 1, x, hh, z + 1, x + 1, hh, z + 1, x + 1, hn, z + 1}, c, .5);
        }
    }
    void trees() {
        int s = 8; int[][][] pal = {{{150, 120, 190}, {170, 134, 206}, {196, 164, 224}}, {{176, 100, 150}, {198, 124, 172}, {222, 160, 198}}, {{96, 130, 170}, {120, 156, 196}, {160, 190, 220}}};
        for (int a = (int) Math.floor((px - R) / s); a <= (int) Math.floor((px + R) / s); a++)
            for (int b = (int) Math.floor((pz - R) / s); b <= (int) Math.floor((pz + R) / s); b++) {
                int k = a * 73856093 ^ b * 19349663; k ^= k >>> 13; k *= 0x5bd1e995; k ^= k >>> 15;
                if ((k & 3) != 0) continue;
                double tx = a * s + ((k >>> 4) & 7) * .9, tz = b * s + ((k >>> 8) & 7) * .9;
                if (Math.hypot(tx, tz) < 18 || Math.hypot(tx - px, tz - pz) > R) continue;
                int g = hAt((int) Math.floor(tx), (int) Math.floor(tz)), ht = 4 + ((k >>> 14) & 3); int[][] p = pal[((k >>> 12) & 3) % 3];
                box(tx, g - 2, tz, tx + .7, g + ht, tz + .7, rgb(52, 36, 52));
                box(tx - 1.3, g + ht - 1, tz - 1.3, tx + 2, g + ht + .8, tz + 2, rgb(p[0][0], p[0][1], p[0][2]));
                box(tx - .9, g + ht + .8, tz - .9, tx + 1.6, g + ht + 1.8, tz + 1.6, rgb(p[1][0], p[1][1], p[1][2]));
                box(tx - .4, g + ht + 1.8, tz - .4, tx + 1.1, g + ht + 2.6, tz + 1.1, rgb(p[2][0], p[2][1], p[2][2]));
            }
    }

    // ---------- physics ----------
    boolean blocked(double x, double z) {
        if (witchAlive && Math.hypot(x - wx, z - wz) < .75) return true;
        if (hAt((int) Math.floor(x), (int) Math.floor(z)) > py + 1.01) return true;
        for (Box b : boxes) if (b.solid() && x + .3 > b.x0 && x - .3 < b.x1 && z + .3 > b.z0 && z - .3 < b.z1 && py + 1.7 > b.y0 && py + .5 < b.y1) return true;
        return false;
    }
    double ground() {
        double g = hAt((int) Math.floor(px), (int) Math.floor(pz));
        for (Box b : boxes) if (b.solid() && px + .3 > b.x0 && px - .3 < b.x1 && pz + .3 > b.z0 && pz - .3 < b.z1 && b.y1 <= py + .6) g = Math.max(g, b.y1);
        return g;
    }
    void update(double dt) {
        witch(dt);
        if (keys[KeyEvent.VK_LEFT]) yaw -= 1.8 * dt; if (keys[KeyEvent.VK_RIGHT]) yaw += 1.8 * dt;
        if (keys[KeyEvent.VK_UP]) pitch = Math.min(1.5, pitch + 1.4 * dt); if (keys[KeyEvent.VK_DOWN]) pitch = Math.max(-1.5, pitch - 1.4 * dt);
        double fx = Math.sin(yaw), fz = Math.cos(yaw), rx = Math.cos(yaw), rz = -Math.sin(yaw), mx = 0, mz = 0;
        if (keys[KeyEvent.VK_W]) { mx += fx; mz += fz; } if (keys[KeyEvent.VK_S]) { mx -= fx; mz -= fz; }
        if (keys[KeyEvent.VK_D]) { mx += rx; mz += rz; } if (keys[KeyEvent.VK_A]) { mx -= rx; mz -= rz; }
        double len = Math.hypot(mx, mz);
        if (len > 0) {
            double sp = (keys[KeyEvent.VK_SHIFT] ? 10 : 5.5) * dt; mx = mx / len * sp; mz = mz / len * sp;
            if (!blocked(px + mx, pz)) px += mx; if (!blocked(px, pz + mz)) pz += mz;
        }
        if (keys[KeyEvent.VK_SPACE] && onGround) vy = 8.5;
        vy -= 24 * dt; py += vy * dt; double g = ground();
        if (py <= g) { py = g; vy = 0; onGround = true; } else onGround = false;
    }

    // ---------- interaction ----------
    double[] dir() { return new double[]{Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)}; }
    boolean cast() {
        double[] d = dir(); double ex = px, ez = pz, y0 = py + 1.6;
        for (double t = 0; t < 7; t += .04) {
            double x = ex + d[0] * t, y = y0 + d[1] * t, z = ez + d[2] * t;
            if (witchAlive && witchBox.contains(x, y, z)) { hitBox = witchBox; hitT = t; return true; }
            for (Box b : boxes) if (b.alive && !b.open && b.contains(x, y, z)) { hitBox = b; hitT = t; return true; }
            if (y < hAt((int) Math.floor(x), (int) Math.floor(z))) { hitBox = null; hitT = t; return true; }
        }
        return false;
    }
    void say(String s) { msg = s; msgT = System.nanoTime(); witchSay = false; }
    void interact() {
        if (!cast() || hitBox == null) return; Box b = hitBox;
        switch (b.type) {
            case "door": b.open = true; say(b.msg); break;
            case "lamp": b.lit = !b.lit; say(b.lit ? "The flame catches again." : "The light gutters out."); break;
            case "choc": case "frost": case "candy": b.alive = false; nibbled++;
                if (witchAlive && Math.hypot(wx - px, wz - pz) < 16) { say("The Witch: Nibble, nibble, little mouse, who is nibbling at my house?"); witchSay = true; }
                else say("You break off a piece. Bittersweet. (" + nibbled + " taken)");
                break;
            case "witch": say("The Witch: " + WL[sayIdx++ % WL.length]); witchSay = true; break;
            case "oven":
                if (witchAlive && Math.hypot(wx + 3, wz - 3) < 3.4) {
                    witchAlive = false; say("You shove her into her own oven. The fire roars, and the whole house sighs, free at last.");
                    add(-3.6, Y, .4, -2.4, Y + .6, 1.4, rgb(78, 46, 40), "deco", "The witch's hoard: pearls and jewels. Take them home to Father.");
                    add(-3.5, Y + .6, .5, -2.5, Y + .75, 1.3, rgb(255, 214, 120), "lamp", "Pearls and jewels, glowing like captured starlight.");
                } else say(b.msg);
                break;
            case "crumb": b.alive = false; crumbs++; say("A breadcrumb. Someone was leaving a trail home. (" + crumbs + "/" + TOTAL_CRUMBS + ")"); break;
            default: if (b.msg != null) say(b.msg);
        }
    }
    void place() {
        if (!cast()) return; double[] d = dir(), e = {px, py + 1.6, pz}; double t = hitT - .08;
        int x = (int) Math.floor(e[0] + d[0] * t), y = (int) Math.floor(e[1] + d[1] * t), z = (int) Math.floor(e[2] + d[2] * t);
        if (Math.abs(x + .5 - px) < .8 && Math.abs(z + .5 - pz) < .8 && y + 1 > py && y < py + 1.7) return;
        add(x, y, z, x + 1, y + 1, z + 1, rgb(88, 52, 40), "choc", null);
    }
    void capture() {
        if (robot == null) return; captured = true; setCursor(blank);
        Point p = getLocationOnScreen(); robot.mouseMove(p.x + getWidth() / 2, p.y + getHeight() / 2);
    }
    void look(MouseEvent e) {
        if (!captured) return; Point p = getLocationOnScreen(); int cx = p.x + getWidth() / 2, cy = p.y + getHeight() / 2;
        int dx = e.getXOnScreen() - cx, dy = e.getYOnScreen() - cy; if (dx == 0 && dy == 0) return;
        yaw += dx * .0025; pitch = Math.max(-1.5, Math.min(1.5, pitch - dy * .0025)); robot.mouseMove(cx, cy);
    }

    // ---------- drawing ----------
    @Override protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0; w = getWidth(); h = getHeight(); F = h / 1.5; ey = py + 1.6;
        double t = (System.nanoTime() - t0) / 1e9;
        sky(g, t); faces.clear(); terrain(); trees();
        for (Box b : boxes) {
            if (!b.alive || b.open || Math.hypot(b.x0 - px, b.z0 - pz) > R + 4) continue;
            int c = b.type.equals("lamp") && !b.lit ? rgb(70, 50, 44) : b.c; box(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, c);
        }
        drawWitch();
        faces.sort((a, b) -> Double.compare(b.d, a.d));
        for (Face f : faces) { g.setColor(f.col); g.fillPolygon(f.xs, f.ys, f.n); }
        for (Box b : boxes) if (b.alive && b.lit && b.type.equals("lamp")) {
            double[] p = tr((b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2, (b.z0 + b.z1) / 2); if (p[2] < .3 || p[2] > ((b.x1 - b.x0) < .3 ? 14 : 40)) continue;
            float r = (float) (F * Math.max(1.2, (b.x1 - b.x0) * 4.5) / p[2]) + 4; float sx = (float) (w / 2 + p[0] / p[2] * F), sy = (float) (h / 2 - p[1] / p[2] * F);
            g.setPaint(new RadialGradientPaint(sx, sy, r, new float[]{0, 1}, new Color[]{new Color(b.c >> 16 & 255, b.c >> 8 & 255, b.c & 255, 110), new Color(b.c >> 16 & 255, b.c >> 8 & 255, b.c & 255, 0)}));
            g.fillOval((int) (sx - r), (int) (sy - r), (int) (2 * r), (int) (2 * r));
        }
        flies(g, t); lanterns(g, t); hud(g);
    }
    void sky(Graphics2D g, double t) {
        double hy = h / 2.0 + Math.tan(pitch) * F;
        g.setColor(FOG); g.fillRect(0, 0, w, h);
        g.setPaint(new GradientPaint(0, (float) (hy - h * .95), new Color(14, 10, 44), 0, (float) hy, FOG));
        g.fillRect(0, 0, w, (int) Math.max(0, Math.min(h, hy)) + 1);
        for (int i = 0; i < stars.length; i++) {
            double[] p = trd(stars[i][0], stars[i][1], stars[i][2]); if (p[2] < .1) continue;
            int sx = (int) (w / 2 + p[0] / p[2] * F), sy = (int) (h / 2 - p[1] / p[2] * F); if (sy > hy) continue;
            g.setColor(new Color(255, 240, 255, (int) (140 + 110 * Math.sin(t * 2 + i)))); g.fillRect(sx, sy, i % 5 == 0 ? 2 : 1, i % 5 == 0 ? 2 : 1);
        }
        double[] m = trd(35, 42, 84);
        if (m[2] > .1) {
            float sx = (float) (w / 2 + m[0] / m[2] * F), sy = (float) (h / 2 - m[1] / m[2] * F), r = (float) (F * .05), gr = r * 5;
            g.setPaint(new RadialGradientPaint(sx, sy, gr, new float[]{0, 1}, new Color[]{new Color(255, 225, 220, 130), new Color(255, 225, 220, 0)}));
            g.fillOval((int) (sx - gr), (int) (sy - gr), (int) (2 * gr), (int) (2 * gr));
            g.setColor(new Color(248, 236, 228)); g.fillOval((int) (sx - r), (int) (sy - r), (int) (2 * r), (int) (2 * r));
        }
        for (int L = 1; L >= 0; L--) {
            Polygon p = new Polygon(); p.addPoint(0, h);
            for (int sx = 0; sx <= w; sx += 6) {
                double a = yaw + Math.atan((sx - w / 2.0) / F);
                double hh = (Math.sin(3 * a + L * 2) + .5 * Math.sin(7 * a + L) + 1.7) * h * (L == 0 ? .035 : .028);
                p.addPoint(sx, (int) (hy - hh));
            }
            p.addPoint(w, h); g.setColor(L == 0 ? new Color(126, 82, 132) : new Color(158, 104, 148)); g.fillPolygon(p);
        }
    }
    static double wrap(double v, double c) { return c + (((v - c + 20) % 40) + 40) % 40 - 20; }
    void flies(Graphics2D g, double t) {
        for (int i = 0; i < fly.length; i++) {
            double[] f = fly[i];
            double x = wrap(f[0] + Math.sin(t * .4 + f[3]) * 2, px), z = wrap(f[1] + Math.cos(t * .35 + f[3]) * 2, pz);
            double y = Math.max(hAt((int) Math.floor(x), (int) Math.floor(z)), py - 1) + .6 + f[2] * .5 + Math.sin(t + f[3]);
            double[] p = tr(x, y, z); if (p[2] < .3) continue;
            int sx = (int) (w / 2 + p[0] / p[2] * F), sy = (int) (h / 2 - p[1] / p[2] * F), r = (int) Math.max(1, F * .018 / p[2]);
            int a = (int) (110 + 100 * Math.sin(t * 2 + f[3] * 3));
            g.setColor(new Color(255, 220, 140, Math.max(10, a / 3))); g.fillOval(sx - r * 3, sy - r * 3, r * 6, r * 6);
            g.setColor(new Color(255, 236, 170, Math.max(10, Math.min(255, a)))); g.fillOval(sx - r, sy - r, r * 2, r * 2);
        }
    }
    void shadowText(Graphics2D g, String s, int x, int y) { g.setColor(new Color(0, 0, 0, 150)); g.drawString(s, x + 1, y + 1); g.setColor(new Color(255, 240, 232)); g.drawString(s, x, y); }
    void hud(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(255, 255, 255, 190)); g.drawOval(w / 2 - 4, h / 2 - 4, 8, 8);
        g.setFont(new Font("Serif", Font.ITALIC, 16));
        String[] dn = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"}; int di = (int) Math.round((((yaw / (2 * Math.PI)) % 1) + 1) % 1 * 8) % 8;
        shadowText(g, "Heading " + dn[di] + "   x " + (int) px + "  z " + (int) pz + "   Nibbled " + nibbled + "   Breadcrumbs " + crumbs + "/" + TOTAL_CRUMBS, 18, 28);
        double age = (System.nanoTime() - msgT) / 1e9;
        if (age < 5) { g.setFont(new Font("Serif", Font.ITALIC, 22)); int tw = g.getFontMetrics().stringWidth(msg); if (witchSay) { g.setColor(new Color(0, 0, 0, 150)); g.drawString(msg, (w - tw) / 2 + 1, h - 59); g.setColor(new Color(244, 176, 232)); g.drawString(msg, (w - tw) / 2, h - 60); }
            else shadowText(g, msg, (w - tw) / 2, h - 60); }
        if (!captured) {
            g.setColor(new Color(10, 6, 24, 175)); g.fillRect(0, 0, w, h);
            g.setFont(new Font("Serif", Font.BOLD, 56)); String s = "THE CHOCOLATE COTTAGE"; shadowText(g, s, (w - g.getFontMetrics().stringWidth(s)) / 2, h / 2 - 60);
            g.setFont(new Font("Serif", Font.ITALIC, 20));
            String[] l = {"Click anywhere to step into the dream", "W A S D walk   |   SPACE jump   |   SHIFT sprint   |   ESC free the mouse",
                    "Left click: open, nibble, light   |   Right click: place chocolate"};
            for (int i = 0; i < l.length; i++) shadowText(g, l[i], (w - g.getFontMetrics().stringWidth(l[i])) / 2, h / 2 + i * 32);
        }
    }

    public ChocolateHouseVR() {
        setPreferredSize(new Dimension(1280, 720)); setFocusable(true); setBackground(Color.BLACK);
        Random rnd = new Random(7);
        for (double[] s : stars) { double a = rnd.nextDouble() * 6.283, e = rnd.nextDouble() * 1.4 + .05; s[0] = Math.cos(a) * Math.cos(e); s[1] = Math.sin(e); s[2] = Math.sin(a) * Math.cos(e); }
        for (double[] f : fly) { f[0] = rnd.nextDouble() * 40; f[1] = rnd.nextDouble() * 40; f[2] = rnd.nextDouble() * 6; f[3] = rnd.nextDouble() * 6.28; }
        for (double[] l : lan) { l[0] = rnd.nextDouble() * 6.28; l[1] = 8 + rnd.nextDouble() * 16; l[2] = rnd.nextDouble() * 30; }
        blank = Toolkit.getDefaultToolkit().createCustomCursor(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new Point(0, 0), "blank");
        try { robot = new Robot(); } catch (AWTException ex) { robot = null; }
        build(); decorate(); py = hAt((int) Math.floor(px), (int) Math.floor(pz));
        addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) { keys[e.getKeyCode() & 511] = true; if (e.getKeyCode() == KeyEvent.VK_ESCAPE) { captured = false; setCursor(Cursor.getDefaultCursor()); } }
            public void keyReleased(KeyEvent e) { keys[e.getKeyCode() & 511] = false; }
        });
        addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) { requestFocusInWindow(); if (!captured) { capture(); return; } if (e.getButton() == MouseEvent.BUTTON1) interact(); else if (e.getButton() == MouseEvent.BUTTON3) place(); }
        });
        addMouseMotionListener(new MouseMotionAdapter() { public void mouseMoved(MouseEvent e) { look(e); } public void mouseDragged(MouseEvent e) { look(e); } });
        new javax.swing.Timer(12, e -> {
            long n = System.nanoTime(); double dt = Math.min(.05, (n - last) / 1e9); last = n; update(dt); repaint();
        }).start();
    }

    public static void main(String[] a) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("The Chocolate Cottage"); ChocolateHouseVR p = new ChocolateHouseVR();
            f.add(p); f.pack(); f.setLocationRelativeTo(null); f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); f.setVisible(true); p.requestFocusInWindow();
        });
    }
}
