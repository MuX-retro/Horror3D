package com.mux.horror3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

final class Mesh {
    FloatBuffer vb;
    int count;
}

/** Строитель мешей: вершина = pos(3) normal(3) uv(2). */
final class MB {
    float[] a = new float[8192];
    int n = 0;

    void v(float x, float y, float z, float nx, float ny, float nz, float u, float w) {
        if (n + 8 > a.length) a = Arrays.copyOf(a, a.length * 2);
        a[n++] = x; a[n++] = y; a[n++] = z;
        a[n++] = nx; a[n++] = ny; a[n++] = nz;
        a[n++] = u; a[n++] = w;
    }

    void vn(float x, float y, float z, float nx, float ny, float nz, float u, float w) {
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-6f) l = 1f;
        v(x, y, z, nx / l, ny / l, nz / l, u, w);
    }

    Mesh build() {
        Mesh m = new Mesh();
        m.count = n / 8;
        m.vb = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        m.vb.put(a, 0, n);
        m.vb.position(0);
        return m;
    }

    void quad(float x0, float y0, float z0, float x1, float y1, float z1,
              float x2, float y2, float z2, float x3, float y3, float z3,
              float nx, float ny, float nz, float u0, float v0, float u1, float v1) {
        v(x0, y0, z0, nx, ny, nz, u0, v0);
        v(x1, y1, z1, nx, ny, nz, u1, v0);
        v(x2, y2, z2, nx, ny, nz, u1, v1);
        v(x0, y0, z0, nx, ny, nz, u0, v0);
        v(x2, y2, z2, nx, ny, nz, u1, v1);
        v(x3, y3, z3, nx, ny, nz, u0, v1);
    }

    void box(float cx, float cy, float cz, float hx, float hy, float hz) {
        quad(cx + hx, cy + hy, cz - hz, cx + hx, cy + hy, cz + hz, cx + hx, cy - hy, cz + hz, cx + hx, cy - hy, cz - hz, 1, 0, 0, 0, 0, 1, 1);
        quad(cx - hx, cy + hy, cz + hz, cx - hx, cy + hy, cz - hz, cx - hx, cy - hy, cz - hz, cx - hx, cy - hy, cz + hz, -1, 0, 0, 0, 0, 1, 1);
        quad(cx - hx, cy + hy, cz - hz, cx + hx, cy + hy, cz - hz, cx + hx, cy + hy, cz + hz, cx - hx, cy + hy, cz + hz, 0, 1, 0, 0, 0, 1, 1);
        quad(cx - hx, cy - hy, cz + hz, cx + hx, cy - hy, cz + hz, cx + hx, cy - hy, cz - hz, cx - hx, cy - hy, cz - hz, 0, -1, 0, 0, 0, 1, 1);
        quad(cx + hx, cy + hy, cz + hz, cx - hx, cy + hy, cz + hz, cx - hx, cy - hy, cz + hz, cx + hx, cy - hy, cz + hz, 0, 0, 1, 0, 0, 1, 1);
        quad(cx - hx, cy + hy, cz - hz, cx + hx, cy + hy, cz - hz, cx + hx, cy - hy, cz - hz, cx - hx, cy - hy, cz - hz, 0, 0, -1, 0, 0, 1, 1);
    }

    private void ep(float cx, float cy, float cz, float rx, float ry, float rz,
                    float t, float p, float u, float w) {
        float sx = (float) (Math.sin(t) * Math.cos(p));
        float sy = (float) Math.cos(t);
        float sz = (float) (Math.sin(t) * Math.sin(p));
        vn(cx + rx * sx, cy + ry * sy, cz + rz * sz, sx / rx, sy / ry, sz / rz, u, w);
    }

    void ellipsoid(float cx, float cy, float cz, float rx, float ry, float rz,
                   int seg, int ring, float urep, float vrep) {
        for (int j = 0; j < ring; j++) {
            float t0 = (float) (Math.PI * j / ring), t1 = (float) (Math.PI * (j + 1) / ring);
            float v0 = vrep * j / ring, v1 = vrep * (j + 1) / ring;
            for (int i = 0; i < seg; i++) {
                float p0 = (float) (2 * Math.PI * i / seg), p1 = (float) (2 * Math.PI * (i + 1) / seg);
                float u0 = urep * i / seg, u1 = urep * (i + 1) / seg;
                ep(cx, cy, cz, rx, ry, rz, t0, p0, u0, v0);
                ep(cx, cy, cz, rx, ry, rz, t0, p1, u1, v0);
                ep(cx, cy, cz, rx, ry, rz, t1, p1, u1, v1);
                ep(cx, cy, cz, rx, ry, rz, t0, p0, u0, v0);
                ep(cx, cy, cz, rx, ry, rz, t1, p1, u1, v1);
                ep(cx, cy, cz, rx, ry, rz, t1, p0, u0, v1);
            }
        }
    }

    /** Усечённый конус от точки p0 (радиус r0) до p1 (радиус r1). */
    void taper(float x0, float y0, float z0, float x1, float y1, float z1,
               float r0, float r1, int seg, float urep, float vrep) {
        float ax = x1 - x0, ay = y1 - y0, az = z1 - z0;
        float len = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (len < 1e-6f) return;
        ax /= len; ay /= len; az /= len;
        float tx = 0, ty = 1, tz = 0;
        if (Math.abs(ay) > 0.9f) { tx = 1; ty = 0; }
        float ux = ay * tz - az * ty, uy = az * tx - ax * tz, uz = ax * ty - ay * tx;
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = ay * uz - az * uy, vy = az * ux - ax * uz, vz = ax * uy - ay * ux;
        float sl = (r0 - r1) / len;
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (2 * Math.PI * i / seg), a1 = (float) (2 * Math.PI * (i + 1) / seg);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float d0x = ux * c0 + vx * s0, d0y = uy * c0 + vy * s0, d0z = uz * c0 + vz * s0;
            float d1x = ux * c1 + vx * s1, d1y = uy * c1 + vy * s1, d1z = uz * c1 + vz * s1;
            float n0x = d0x + ax * sl, n0y = d0y + ay * sl, n0z = d0z + az * sl;
            float n1x = d1x + ax * sl, n1y = d1y + ay * sl, n1z = d1z + az * sl;
            float u0 = urep * i / seg, u1 = urep * (i + 1) / seg;
            vn(x0 + d0x * r0, y0 + d0y * r0, z0 + d0z * r0, n0x, n0y, n0z, u0, 0);
            vn(x0 + d1x * r0, y0 + d1y * r0, z0 + d1z * r0, n1x, n1y, n1z, u1, 0);
            vn(x1 + d1x * r1, y1 + d1y * r1, z1 + d1z * r1, n1x, n1y, n1z, u1, vrep);
            vn(x0 + d0x * r0, y0 + d0y * r0, z0 + d0z * r0, n0x, n0y, n0z, u0, 0);
            vn(x1 + d1x * r1, y1 + d1y * r1, z1 + d1z * r1, n1x, n1y, n1z, u1, vrep);
            vn(x1 + d0x * r1, y1 + d0y * r1, z1 + d0z * r1, n0x, n0y, n0z, u0, vrep);
        }
    }
}
