package com.mux.horror3d;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Random;

/** Процедурные текстуры: стены, пол, потолок, дверь, кожа монстра, зубы. */
final class Tex {
    static float sm(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    static float hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535f;
    }

    static float vn(float x, float y, int pw, int ph, int s) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        int x0 = ((xi % pw) + pw) % pw, x1 = (x0 + 1) % pw;
        int y0 = ((yi % ph) + ph) % ph, y1 = (y0 + 1) % ph;
        float a = hash(x0, y0, s), b = hash(x1, y0, s), c = hash(x0, y1, s), d = hash(x1, y1, s);
        return (a + (b - a) * fx) * (1f - fy) + (c + (d - c) * fx) * fy;
    }

    static float fbm(float u, float v, int f, int oct, int s) {
        float r = 0, a = 0.5f, tot = 0;
        for (int i = 0; i < oct; i++) {
            int ff = f << i;
            r += a * vn(u * ff, v * ff, ff, ff, s + i * 17);
            tot += a;
            a *= 0.5f;
        }
        return r / tot;
    }

    static int c8(float x) {
        return (int) (Math.max(0f, Math.min(1f, x)) * 255f + 0.5f);
    }

    static int pack(float r, float g, float b) {
        return 0xFF000000 | (c8(r) << 16) | (c8(g) << 8) | c8(b);
    }

    static Bitmap bmp(int[] px, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    static void cracks(Canvas cv, Paint p, Random r, int n, int S) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xB0101010);
        for (int k = 0; k < n; k++) {
            float x = 40 + r.nextInt(S - 80), y = 10 + r.nextInt(S / 3);
            Path pa = new Path();
            pa.moveTo(x, y);
            for (int i = 0; i < 14; i++) {
                x += (r.nextFloat() - 0.5f) * 26f;
                y += 8f + r.nextFloat() * 18f;
                pa.lineTo(x, y);
            }
            p.setStrokeWidth(1.2f + r.nextFloat() * 1.8f);
            cv.drawPath(pa, p);
        }
    }

    static void blob(Canvas cv, Paint p, float x, float y, float rad, int col) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(x, y, rad, col, col & 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawCircle(x, y, rad, p);
        p.setShader(null);
    }

    // ---------------- стены ----------------
    static Bitmap wall(int vr) {
        final int S = 512, T = 64;
        int seed = 11 + vr * 31;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float big = fbm(u, v, 4, 4, seed);
                float fine = fbm(u, v, 32, 2, seed + 5);
                float r, g, b;
                if (vr < 2) {
                    int tx = x % T, ty = y % T;
                    int e = Math.min(Math.min(tx, T - 1 - tx), Math.min(ty, T - 1 - ty));
                    if (e < 2) {
                        float k = 0.20f + 0.14f * fine;
                        r = k; g = k * 1.03f; b = k * 0.95f;
                    } else {
                        float d = (hash(x / T, y / T, seed) - 0.5f) * 0.10f;
                        if (vr == 0) { r = 0.50f + d; g = 0.63f + d; b = 0.57f + d; }
                        else { r = 0.78f + d; g = 0.77f + d; b = 0.70f + d; }
                        if (e < 6) {
                            boolean tl = Math.min(tx, ty) < Math.min(T - 1 - tx, T - 1 - ty);
                            float bv = (0.80f + 0.04f * (e - 2)) * (tl ? 1.12f : 0.86f);
                            r *= bv; g *= bv; b *= bv;
                        }
                        float sp = (fine - 0.5f) * 0.30f;
                        r += sp; g += sp; b += sp;
                    }
                } else {
                    float k = 0.38f + 0.30f * big + 0.18f * (fine - 0.5f);
                    r = k * 1.03f; g = k; b = k * 0.90f;
                    float peel = sm(0.58f, 0.66f, fbm(u, v, 6, 3, seed + 9));
                    r = r * (1 - peel) + (0.26f + 0.10f * fine) * peel;
                    g = g * (1 - peel) + (0.24f + 0.10f * fine) * peel;
                    b = b * (1 - peel) + (0.21f + 0.10f * fine) * peel;
                    if (y % 128 < 2 || x % 256 < 2) { r *= 0.55f; g *= 0.55f; b *= 0.55f; }
                }
                float dirt = sm(0.55f, 1.05f, v + 0.35f * (big - 0.5f));
                float mold = sm(0.55f, 0.80f, fbm(u, v, 8, 3, seed + 3));
                float dk = 1f - 0.62f * dirt - 0.25f * mold;
                float top = 1f - 0.35f * sm(0.18f, 0f, v);
                float st = sm(0.60f, 0.92f, vn(u * 96f, v * 3f, 96, 3, seed + 7)) * sm(0.04f, 0.5f, v);
                dk *= 1f - 0.45f * st;
                r *= dk * top;
                g *= dk * top * (1f + 0.06f * mold);
                b *= dk * top * (1f - 0.06f * mold);
                if (vr == 1) {
                    float bl = st * sm(0.45f, 0.62f, fbm(u, v, 2, 3, seed + 13));
                    r = r * (1 - bl) + 0.34f * bl;
                    g = g * (1 - bl) + 0.02f * bl;
                    b = b * (1 - bl) + 0.02f * bl;
                }
                px[y * S + x] = pack(r, g, b);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random rn = new Random(seed);
        cracks(cv, p, rn, vr == 2 ? 5 : 3, S);
        if (vr == 1) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int k = 0; k < 6; k++) {
                float x = 30 + rn.nextInt(S - 60), y0 = rn.nextInt(120), len = 80 + rn.nextInt(220);
                p.setColor(0xCC5a0505);
                p.setStrokeWidth(4 + rn.nextInt(8));
                cv.drawLine(x, y0, x + rn.nextInt(9) - 4, y0 + len, p);
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(x, y0 + len, p.getStrokeWidth() * 0.9f, p);
                p.setStyle(Paint.Style.STROKE);
            }
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(86);
            p.setColor(0xDD6a0808);
            cv.save();
            cv.rotate(-6, S / 2f, S / 2f);
            cv.drawText("БЕГИ", 90, 270, p);
            cv.restore();
        } else if (vr == 2) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xB0600808);
            p.setStrokeWidth(5);
            for (int k = 0; k < 4; k++) {
                Path pa = new Path();
                pa.moveTo(170 + k * 28, 120);
                pa.quadTo(190 + k * 28, 240, 165 + k * 30, 380);
                cv.drawPath(pa, p);
            }
        } else {
            blob(cv, p, 120 + rn.nextInt(260), 250 + rn.nextInt(150), 70, 0x66402006);
        }
        return bm;
    }

    // ---------------- пол ----------------
    static Bitmap floor() {
        final int S = 512, T = 64, seed = 77;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float big = fbm(u, v, 4, 4, seed);
                float fine = fbm(u, v, 32, 2, seed + 5);
                int tx = x % T, ty = y % T;
                int e = Math.min(Math.min(tx, T - 1 - tx), Math.min(ty, T - 1 - ty));
                boolean chk = (((x / T) + (y / T)) & 1) == 0;
                float r, g, b;
                if (e < 2) {
                    float k = 0.10f + 0.06f * fine;
                    r = k; g = k; b = k;
                } else {
                    float d = (hash(x / T, y / T, seed) - 0.5f) * 0.08f;
                    if (chk) { r = 0.55f + d; g = 0.56f + d; b = 0.50f + d; }
                    else { r = 0.17f + d * 0.5f; g = 0.20f + d * 0.5f; b = 0.18f + d * 0.5f; }
                    float sp = (fine - 0.5f) * 0.22f;
                    r += sp; g += sp; b += sp;
                }
                float sc = sm(0.72f, 0.92f, vn(u * 24f, v * 5f, 24, 5, seed + 6));
                float k2 = 1f - 0.25f * sc;
                float stain = sm(0.56f, 0.70f, fbm(u, v, 3, 4, seed + 4));
                float gr = 0.70f + 0.45f * big;
                r = (r * (1 - 0.65f * stain) + 0.18f * 0.65f * stain) * gr * k2;
                g = (g * (1 - 0.65f * stain) + 0.11f * 0.65f * stain) * gr * k2;
                b = (b * (1 - 0.65f * stain) + 0.06f * 0.65f * stain) * gr * k2;
                px[y * S + x] = pack(r, g, b);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random rn = new Random(seed);
        blob(cv, p, 150, 160, 70, 0xCC4a0404);
        blob(cv, p, 380, 330, 55, 0xCC3a0303);
        blob(cv, p, 300, 90, 30, 0xAA4a0404);
        return bm;
    }

    // ---------------- потолок ----------------
    static Bitmap ceil() {
        final int S = 256, T = 64, seed = 5;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float fine = fbm(u, v, 32, 2, seed);
                int tx = x % T, ty = y % T;
                int e = Math.min(Math.min(tx, T - 1 - tx), Math.min(ty, T - 1 - ty));
                float k = e < 2 ? 0.12f : 0.58f + 0.25f * (fine - 0.5f);
                float stain = sm(0.55f, 0.70f, fbm(u, v, 2, 4, seed + 4));
                float r = k * (1 - 0.6f * stain) + 0.33f * 0.6f * stain;
                float g = k * (1 - 0.6f * stain) + 0.24f * 0.6f * stain;
                float b = k * 0.92f * (1 - 0.6f * stain) + 0.10f * 0.6f * stain;
                px[y * S + x] = pack(r, g, b);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF050505);
        cv.drawOval(new android.graphics.RectF(70, 70, 120, 112), p);
        cv.drawOval(new android.graphics.RectF(190, 150, 225, 180), p);
        return bm;
    }

    // ---------------- дверь выхода ----------------
    static Bitmap door() {
        final int S = 256, seed = 21;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float br = vn(u * 128f, v * 4f, 128, 4, seed);
                float rust = sm(0.50f, 0.70f, fbm(u, v, 4, 4, seed + 2));
                float k = 0.30f + 0.10f * br;
                float r = k * 0.9f, g = k, b = k * 0.95f;
                r = r * (1 - rust) + 0.42f * rust;
                g = g * (1 - rust) + 0.22f * rust;
                b = b * (1 - rust) + 0.08f * rust;
                px[y * S + x] = pack(r, g, b);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        p.setColor(0xFF0e0f0e);
        cv.drawRect(24, 24, S - 24, S - 24, p);
        cv.drawRect(44, 44, S - 44, S / 2f - 10, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFb8b8b0);
        cv.drawRoundRect(new android.graphics.RectF(S - 70, S / 2f + 10, S - 50, S / 2f + 80), 6, 6, p);
        return bm;
    }

    static Bitmap sign() {
        Bitmap bm = Bitmap.createBitmap(256, 128, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        cv.drawColor(0xFF000000);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(86);
        cv.drawText("ВЫХОД", 128, 95, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6);
        cv.drawRect(6, 6, 250, 122, p);
        return bm;
    }

    // ---------------- зубы ----------------
    static Bitmap teeth() {
        final int S = 128, seed = 3;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float n = fbm(u, v, 8, 3, seed);
                float root = 1f - sm(0f, 0.45f, v);
                float r = 0.86f - 0.60f * root + 0.15f * (n - 0.5f);
                float g = 0.80f - 0.64f * root + 0.15f * (n - 0.5f);
                float b = 0.60f - 0.50f * root + 0.12f * (n - 0.5f);
                px[y * S + x] = pack(r, g, b);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x90302010);
        p.setStrokeWidth(1.5f);
        cv.drawLine(30, 40, 38, 120, p);
        cv.drawLine(90, 20, 80, 100, p);
        return bm;
    }

    // ---------------- кожа монстра ----------------
    static void vein(Canvas c, Paint p, Random r, float x, float y, float ang, int len, float w, int depth) {
        Path path = new Path();
        path.moveTo(x, y);
        for (int i = 0; i < len; i++) {
            ang += (r.nextFloat() - 0.5f) * 0.7f;
            x += (float) (Math.cos(ang) * 8);
            y += (float) (Math.sin(ang) * 8);
            path.lineTo(x, y);
            if (depth > 0 && r.nextFloat() < 0.07f)
                vein(c, p, r, x, y, ang + (r.nextFloat() - 0.5f) * 2.2f, len / 2, w * 0.6f, depth - 1);
        }
        p.setStrokeWidth(w);
        c.drawPath(path, p);
    }

    static Bitmap skin() {
        final int S = 512, seed = 99;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float n1 = fbm(u, v, 4, 4, seed);
                float bl = sm(0.55f, 0.75f, fbm(u, v, 3, 3, seed + 3));
                float r = 0.46f + 0.16f * n1, g = 0.48f + 0.14f * n1, b = 0.44f + 0.14f * n1;
                r = r * (1 - 0.5f * bl) + 0.34f * 0.5f * bl;
                g = g * (1 - 0.5f * bl) + 0.26f * 0.5f * bl;
                b = b * (1 - 0.5f * bl) + 0.38f * 0.5f * bl;
                float pore = vn(u * 128f, v * 128f, 128, 128, seed + 4) - 0.5f;
                float ln = (float) Math.sin(v * 60f * 6.2832f / 6.2832f + 6f * n1);
                float wr = 1f - 0.28f * sm(0.85f, 1f, Math.abs(ln));
                float m = (1f + 0.14f * pore) * wr;
                float raw = sm(0.60f, 0.68f, fbm(u, v, 5, 3, seed + 8));
                float rr = r * m, gg = g * m, bb = b * m;
                rr = rr * (1 - raw) + (0.55f + 0.25f * pore) * raw;
                gg = gg * (1 - raw) + (0.07f + 0.05f * pore) * raw;
                bb = bb * (1 - raw) + (0.07f + 0.04f * pore) * raw;
                px[y * S + x] = pack(rr, gg, bb);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random rn = new Random(seed);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0x90301c50);
        for (int k = 0; k < 34; k++)
            vein(cv, p, rn, 30 + rn.nextInt(S - 60), 30 + rn.nextInt(S - 60), rn.nextFloat() * 6.28f, 26 + rn.nextInt(20), 1.2f + rn.nextFloat() * 2.2f, 2);
        for (int k = 0; k < 26; k++)
            blob(cv, p, 30 + rn.nextInt(S - 60), 30 + rn.nextInt(S - 60), 6 + rn.nextInt(14), 0xCC5a0c12);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0xB0201414);
        p.setStrokeWidth(2f);
        for (int k = 0; k < 4; k++) {
            float x = 40 + rn.nextInt(S - 120), y = 40 + rn.nextInt(S - 120);
            cv.drawLine(x, y, x + 70, y + 8, p);
            for (int i = 0; i < 9; i++) cv.drawLine(x + i * 8, y - 6 + i, x + i * 8, y + 8 + i, p);
        }
        return bm;
    }

    // ---------------- ткань ----------------
    static Bitmap cloth() {
        final int S = 128, seed = 41;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float n = fbm(u, v, 8, 3, seed);
                float k = 0.62f + 0.25f * (n - 0.5f);
                float st = sm(0.55f, 0.70f, fbm(u, v, 3, 3, seed + 2));
                float wv = 0.92f + 0.08f * ((((x + y) & 1) == 0) ? 1f : -1f);
                float r = (k * (1 - 0.5f * st) + 0.30f * 0.5f * st) * wv;
                float g = (k * (1 - 0.5f * st) + 0.03f * 0.5f * st) * wv;
                float b = (k * (1 - 0.5f * st) + 0.03f * 0.5f * st) * wv * 0.95f;
                px[y * S + x] = pack(r, g, b);
            }
        }
        return bmp(px, S, S);
    }

    // ---------------- «лиминальный» стиль: штукатурка + плинтус ----------------
    static Bitmap wallL(int vr) {
        final int S = 512;
        int seed = 301 + vr * 17;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float big = fbm(u, v, 3, 4, seed);
                float fine = fbm(u, v, 64, 2, seed + 5);
                float r, g, b;
                if (v > 0.915f) {
                    float gr = vn(u * 220f, v * 14f, 220, 14, seed + 2);
                    float k = 0.30f + 0.30f * gr + 0.08f * (fine - 0.5f);
                    if (v < 0.925f) k += 0.18f;
                    r = k * 1.05f; g = k; b = k * 0.95f;
                } else {
                    float k = 0.66f + 0.16f * (big - 0.5f) + 0.06f * (fine - 0.5f);
                    r = k * 1.0f; g = k * 1.01f; b = k * 1.0f;
                    float st = sm(0.62f, 0.9f, vn(u * 70f, v * 3f, 70, 3, seed + 7)) * sm(0.02f, 0.6f, v);
                    float dk = 1f - 0.22f * st - 0.30f * sm(0.70f, 0.915f, v) * (0.5f + big) + 0f;
                    dk -= 0.22f * sm(0.10f, 0f, v);
                    r *= dk; g *= dk; b *= dk;
                }
                px[y * S + x] = pack(r, g, b);
            }
        }
        Bitmap bm = bmp(px, S, S);
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random rn = new Random(seed);
        if (vr == 1) {
            // картина / зеркало в раме
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF3a3a3c);
            cv.drawRect(170, 120, 340, 330, p);
            p.setColor(0xFFaeb4b8);
            cv.drawRect(184, 134, 326, 316, p);
            p.setColor(0x55ffffff);
            cv.drawRect(190, 140, 230, 310, p);
            p.setColor(0x66000000);
            cv.drawRect(184, 134, 326, 150, p);
        } else if (vr == 2) {
            // закрашенная дверь
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF4a4640);
            cv.drawRect(150, 40, 360, 440, p);
            p.setColor(0xFF3a3732);
            cv.drawRect(170, 70, 340, 230, p);
            cv.drawRect(170, 260, 340, 420, p);
            p.setColor(0xFFb9b4a6);
            cv.drawCircle(335, 260, 9, p);
        }
        cracks(cv, p, rn, vr == 0 ? 1 : 2, 380);
        return bm;
    }

    static Bitmap floorL(int vr) {
        final int S = 512;
        int seed = 401 + vr;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float big = fbm(u, v, 3, 4, seed);
                float sp = hash(x, y, seed) - 0.5f;
                float sp2 = vn(u * 256f, v * 256f, 256, 256, seed + 3) - 0.5f;
                float k = 0.34f + 0.14f * (big - 0.5f) + 0.20f * sp + 0.10f * sp2;
                float stain = sm(0.60f, 0.75f, fbm(u, v, 3, 3, seed + 4));
                k *= 1f - 0.35f * stain;
                px[y * S + x] = pack(k * 0.97f, k, k * 1.05f);
            }
        }
        Bitmap bm = bmp(px, S, S);
        if (vr == 1) {
            Canvas cv = new Canvas(bm);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Random rn = new Random(seed);
            for (int i = 0; i < 5; i++) {
                cv.save();
                cv.rotate(rn.nextInt(90) - 45, 80 + rn.nextInt(350), 80 + rn.nextInt(350));
                float x = 40 + rn.nextInt(380), y = 40 + rn.nextInt(380);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFe9e9e4);
                cv.drawRect(x, y, x + 70, y + 92, p);
                p.setColor(0x55303030);
                for (int l = 0; l < 6; l++) cv.drawRect(x + 8, y + 10 + l * 13, x + 62 - rn.nextInt(18), y + 12 + l * 13, p);
                cv.restore();
            }
        }
        return bm;
    }

    static Bitmap ceilL() {
        final int S = 256, T = 64, seed = 9;
        int[] px = new int[S * S];
        for (int y = 0; y < S; y++) {
            float v = y / (float) S;
            for (int x = 0; x < S; x++) {
                float u = x / (float) S;
                float fine = fbm(u, v, 32, 2, seed);
                int tx = x % T, ty = y % T;
                int e = Math.min(Math.min(tx, T - 1 - tx), Math.min(ty, T - 1 - ty));
                float k = e < 2 ? 0.30f : 0.74f + 0.14f * (fine - 0.5f);
                float stain = sm(0.62f, 0.76f, fbm(u, v, 2, 4, seed + 4));
                k *= 1f - 0.25f * stain;
                px[y * S + x] = pack(k, k, k * 0.96f);
            }
        }
        return bmp(px, S, S);
    }
}
