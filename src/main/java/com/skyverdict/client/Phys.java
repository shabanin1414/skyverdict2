package com.skyverdict.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Физика без зависимостей от Minecraft: Вороной, твёрдые тела, метод Верле. */
public final class Phys {
    public static final double GRAVITY = 0.045;

    public interface World {
        boolean solid(double x, double y, double z);
    }

    /** Выпуклый осколок: грани и вершины относительно центра. */
    public static class Cell {
        public final List<double[][]> faces = new ArrayList<>();
        public final List<double[]> verts = new ArrayList<>();
        public double cx, cy, cz;
    }

    // ---------- Диаграмма Вороного ----------

    /** Режет куб [-0.5, 0.5] на n ячеек Вороного: от куба отсекаем всё, что ближе к чужому центру. */
    public static List<Cell> voronoi(int n, Random rnd) {
        double[][] seeds = new double[n][];
        for (int i = 0; i < n; i++)
            seeds[i] = new double[]{rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5};
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<double[][]> faces = cube();
            for (int j = 0; j < n && !faces.isEmpty(); j++) {
                if (i == j) continue;
                double[] a = seeds[i], b = seeds[j];
                double nx = b[0] - a[0], ny = b[1] - a[1], nz = b[2] - a[2];
                double d = nx * (a[0] + b[0]) / 2 + ny * (a[1] + b[1]) / 2 + nz * (a[2] + b[2]) / 2;
                faces = clip(faces, nx, ny, nz, d);
            }
            if (faces.size() >= 4) cells.add(finish(faces));
        }
        return cells;
    }

    public static Cell box() {
        return finish(cube());
    }

    private static List<double[][]> cube() {
        double[][] c = new double[8][];
        for (int i = 0; i < 8; i++)
            c[i] = new double[]{(i & 1) - 0.5, ((i >> 1) & 1) - 0.5, ((i >> 2) & 1) - 0.5};
        int[][] f = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}};
        List<double[][]> out = new ArrayList<>();
        for (int[] q : f) out.add(new double[][]{c[q[0]], c[q[1]], c[q[2]], c[q[3]]});
        return out;
    }

    /** Оставляет часть многогранника, где n·p <= d, и закрывает срез новой гранью. */
    private static List<double[][]> clip(List<double[][]> faces, double nx, double ny, double nz, double d) {
        List<double[][]> out = new ArrayList<>();
        List<double[]> cap = new ArrayList<>();
        boolean cut = false;
        for (double[][] f : faces) {
            List<double[]> poly = new ArrayList<>();
            for (int i = 0; i < f.length; i++) {
                double[] a = f[i], b = f[(i + 1) % f.length];
                double da = nx * a[0] + ny * a[1] + nz * a[2] - d;
                double db = nx * b[0] + ny * b[1] + nz * b[2] - d;
                if (da <= 0) poly.add(a);
                else cut = true;
                if (da < 0 && db > 0 || da > 0 && db < 0) {
                    double t = da / (da - db);
                    double[] p = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
                    poly.add(p);
                    addUnique(cap, p);
                }
            }
            if (poly.size() >= 3) out.add(poly.toArray(new double[0][]));
        }
        if (!cut) return faces;
        if (cap.size() >= 3) {
            double[] m = center(cap);
            double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
            double ax = nx / len, ay = ny / len, az = nz / len;
            double[] first = cap.get(0);
            double ux = first[0] - m[0], uy = first[1] - m[1], uz = first[2] - m[2];
            double vx = ay * uz - az * uy, vy = az * ux - ax * uz, vz = ax * uy - ay * ux;
            cap.sort((p, q) -> Double.compare(angle(p, m, ux, uy, uz, vx, vy, vz), angle(q, m, ux, uy, uz, vx, vy, vz)));
            out.add(cap.toArray(new double[0][]));
        }
        return out;
    }

    private static double angle(double[] p, double[] m, double ux, double uy, double uz, double vx, double vy, double vz) {
        double x = p[0] - m[0], y = p[1] - m[1], z = p[2] - m[2];
        return Math.atan2(x * vx + y * vy + z * vz, x * ux + y * uy + z * uz);
    }

    private static void addUnique(List<double[]> list, double[] p) {
        for (double[] q : list)
            if (Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]) + Math.abs(p[2] - q[2]) < 1e-7) return;
        list.add(p);
    }

    private static double[] center(List<double[]> list) {
        double[] m = new double[3];
        for (double[] p : list)
            for (int i = 0; i < 3; i++) m[i] += p[i] / list.size();
        return m;
    }

    private static Cell finish(List<double[][]> faces) {
        List<double[]> unique = new ArrayList<>();
        for (double[][] f : faces)
            for (double[] p : f) addUnique(unique, p);
        double[] m = center(unique);
        Cell c = new Cell();
        c.cx = m[0];
        c.cy = m[1];
        c.cz = m[2];
        for (double[] p : unique) c.verts.add(new double[]{p[0] - m[0], p[1] - m[1], p[2] - m[2]});
        for (double[][] f : faces) {
            double[][] g = new double[f.length][];
            for (int i = 0; i < f.length; i++) g[i] = new double[]{f[i][0] - m[0], f[i][1] - m[1], f[i][2] - m[2]};
            c.faces.add(g);
        }
        return c;
    }

    // ---------- Твёрдое тело ----------

    public static class Rigid {
        public final Cell cell;
        public final double size;
        public final int color;
        public double x, y, z, px, py, pz, vx, vy, vz, wx, wy, wz;
        public double qw = 1, qx, qy, qz, pqw = 1, pqx, pqy, pqz;
        private int calm;
        private boolean asleep;
        private double restX, restY, restZ;

        public Rigid(Cell cell, double size, int color, double x, double y, double z) {
            this.cell = cell;
            this.size = size;
            this.color = color;
            this.x = px = x;
            this.y = py = y;
            this.z = pz = z;
        }

        /** Поворот точки из координат тела в мировые (без сдвига). */
        public static double[] rotate(double w, double x, double y, double z, double[] v, double scale) {
            double a = v[0] * scale, b = v[1] * scale, c = v[2] * scale;
            double tx = 2 * (y * c - z * b), ty = 2 * (z * a - x * c), tz = 2 * (x * b - y * a);
            return new double[]{a + w * tx + y * tz - z * ty, b + w * ty + z * tx - x * tz, c + w * tz + x * ty - y * tx};
        }

        public void step(World world) {
            px = x;
            py = y;
            pz = z;
            pqw = qw;
            pqx = qx;
            pqy = qy;
            pqz = qz;
            if (asleep) {
                if (world.solid(restX, restY, restZ)) return;
                asleep = false; // опору взорвали - падаем дальше
                calm = 0;
            }
            vy -= GRAVITY;
            vx *= 0.99;
            vy *= 0.99;
            vz *= 0.99;
            double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (speed > 2.5) {
                vx *= 2.5 / speed;
                vy *= 2.5 / speed;
                vz *= 2.5 / speed;
            }
            x += vx;
            y += vy;
            z += vz;
            spin();
            boolean touched = false;
            for (double[] local : cell.verts) {
                double[] r = rotate(qw, qx, qy, qz, local, size);
                double ax = x + r[0], ay = y + r[1], az = z + r[2];
                if (!world.solid(ax, ay, az)) continue;
                touched = true;
                restX = ax;
                restY = ay - 0.05;
                restZ = az;
                contact(world, r, ax, ay, az);
            }
            if (touched && vx * vx + vy * vy + vz * vz < 0.006 && wx * wx + wy * wy + wz * wz < 0.02) calm++;
            else calm = 0;
            if (calm > 15) {
                asleep = true;
                vx = vy = vz = wx = wy = wz = 0;
            }
        }

        private void spin() {
            double nw = qw + 0.5 * (-wx * qx - wy * qy - wz * qz);
            double nx = qx + 0.5 * (wx * qw + wy * qz - wz * qy);
            double ny = qy + 0.5 * (wy * qw + wz * qx - wx * qz);
            double nz = qz + 0.5 * (wz * qw + wx * qy - wy * qx);
            double len = Math.sqrt(nw * nw + nx * nx + ny * ny + nz * nz);
            qw = nw / len;
            qx = nx / len;
            qy = ny / len;
            qz = nz / len;
        }

        /** Импульс в точке касания: отскок и трение. */
        private void contact(World world, double[] r, double ax, double ay, double az) {
            double nx = 0, ny = 0, nz = 0;
            if (!world.solid(ax, ay - vy, az)) ny = vy > 0 ? -1 : 1;
            else if (!world.solid(ax - vx, ay, az)) nx = vx > 0 ? -1 : 1;
            else if (!world.solid(ax, ay, az - vz)) nz = vz > 0 ? -1 : 1;
            else ny = 1;
            double ux = vx + wy * r[2] - wz * r[1];
            double uy = vy + wz * r[0] - wx * r[2];
            double uz = vz + wx * r[1] - wy * r[0];
            double un = ux * nx + uy * ny + uz * nz;
            if (un < 0) {
                double inertia = Math.max(0.02, size * size / 6);
                double cx = r[1] * nz - r[2] * ny, cy = r[2] * nx - r[0] * nz, cz = r[0] * ny - r[1] * nx;
                double j = -(un < -0.15 ? 1.3 : 1.0) * un / (1 + (cx * cx + cy * cy + cz * cz) / inertia);
                impulse(r, j * nx, j * ny, j * nz, inertia);
                double tx = ux - un * nx, ty = uy - un * ny, tz = uz - un * nz;
                double t = Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (t > 1e-6) {
                    double jt = Math.min(0.6 * j, t / (1 + (r[0] * r[0] + r[1] * r[1] + r[2] * r[2]) / inertia));
                    impulse(r, -tx / t * jt, -ty / t * jt, -tz / t * jt, inertia);
                }
                wx *= 0.95;
                wy *= 0.95;
                wz *= 0.95;
            }
            // выталкиваем из блока
            x += nx * 0.03;
            y += ny * 0.03;
            z += nz * 0.03;
        }

        private void impulse(double[] r, double jx, double jy, double jz, double inertia) {
            vx += jx;
            vy += jy;
            vz += jz;
            wx += (r[1] * jz - r[2] * jy) / inertia;
            wy += (r[2] * jx - r[0] * jz) / inertia;
            wz += (r[0] * jy - r[1] * jx) / inertia;
        }
    }

    // ---------- Метод Верле: мягкие тела и регдолл ----------

    public static class Verlet {
        /** Текущие и прошлые позиции: скорость = p - o. */
        public final double[][] p, o;
        public final List<int[]> links = new ArrayList<>();
        private final List<Double> rest = new ArrayList<>();
        /** Больше нуля - мягкое тело: точки тянутся на это расстояние от центра. */
        public double radius;

        public Verlet(double[][] points) {
            p = points;
            o = new double[points.length][];
            for (int i = 0; i < points.length; i++) o[i] = points[i].clone();
        }

        public void link(int a, int b) {
            links.add(new int[]{a, b});
            rest.add(dist(p[a], p[b]));
        }

        public void push(int i, double vx, double vy, double vz) {
            o[i][0] -= vx;
            o[i][1] -= vy;
            o[i][2] -= vz;
        }

        private static double dist(double[] a, double[] b) {
            double x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2];
            return Math.sqrt(x * x + y * y + z * z);
        }

        public void step(World world, int iterations) {
            for (int i = 0; i < p.length; i++) {
                double vx = (p[i][0] - o[i][0]) * 0.985, vy = (p[i][1] - o[i][1]) * 0.985, vz = (p[i][2] - o[i][2]) * 0.985;
                double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double k = speed > 1.5 ? 1.5 / speed : 1;
                System.arraycopy(p[i], 0, o[i], 0, 3);
                p[i][0] += vx * k;
                p[i][1] += vy * k - GRAVITY;
                p[i][2] += vz * k;
            }
            for (int it = 0; it < iterations; it++) {
                for (int n = 0; n < links.size(); n++) {
                    double[] a = p[links.get(n)[0]], b = p[links.get(n)[1]];
                    double d = dist(a, b);
                    if (d < 1e-6) continue;
                    double k = (d - rest.get(n)) / d * (radius > 0 ? 0.15 : 0.5);
                    for (int c = 0; c < 3; c++) {
                        double move = (b[c] - a[c]) * k;
                        a[c] += move;
                        b[c] -= move;
                    }
                }
                if (radius > 0) keepShape(0.12 / iterations);
                for (int i = 0; i < p.length; i++) collide(world, i);
            }
        }

        private void keepShape(double stiffness) {
            double[] m = new double[3];
            for (double[] q : p)
                for (int c = 0; c < 3; c++) m[c] += q[c] / p.length;
            for (double[] q : p) {
                double d = dist(m, q);
                if (d < 1e-6) continue;
                for (int c = 0; c < 3; c++) q[c] += (q[c] - m[c]) * (radius - d) / d * stiffness;
            }
        }

        private void collide(World world, int i) {
            double[] a = p[i], b = o[i];
            if (!world.solid(a[0], a[1], a[2])) return;
            if (!world.solid(a[0], b[1], a[2])) {
                a[1] = b[1];
                a[0] += (b[0] - a[0]) * 0.4;
                a[2] += (b[2] - a[2]) * 0.4;
            } else if (!world.solid(b[0], a[1], a[2])) a[0] = b[0];
            else if (!world.solid(a[0], a[1], b[2])) a[2] = b[2];
            else if (!world.solid(b[0], b[1], b[2])) System.arraycopy(b, 0, a, 0, 3);
            else a[1] += 0.1; // оказались внутри блока - всплываем
        }
    }
}
