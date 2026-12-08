package com.mux.horror3d;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Vibrator;
import android.view.MotionEvent;
import android.view.View;

/** Прозрачный слой поверх 3D: загрузка, меню, HUD, миникарта, инвентарь, управление. */
public class HudView extends View {
    static final String[] TIPS = {
            "Оно слышит бег. Ходи шагом, когда оно рядом.",
            "Свет видно издалека. Без фонаря тебя заметят позже.",
            "Приманка уводит его на звук, вспышка ослепляет на 4 секунды.",
            "Золотые ключи светятся в темноте.",
            "В онлайне ключи общие для всех игроков.",
            "Сердцебиение быстрее — значит оно близко.",
            "Следи за миникартой: тупики — плохая идея.",
            "Если оно потеряло тебя, оно всё равно ищет."
    };

    final Game g;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();
    final Path path = new Path();
    Vibrator vb;
    int W, H;
    float u;
    int joyId = -1, lookId = -1;
    float jox, joy, kx, ky, llx, lly, jr;
    float btnX, btnY, btnR;
    String code = "";
    final long born = System.nanoTime();

    public HudView(Context ctx, Game g) {
        super(ctx);
        this.g = g;
        vb = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
    }

    void txt(Canvas c, String s, float x, float y, float size, int col) {
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(size);
        p.setColor(col);
        c.drawText(s, x, y, p);
    }

    float[] R(float cx, float cy, float w, float h) {
        return new float[]{cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2};
    }

    boolean hit(float[] r, float x, float y) {
        return x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3];
    }

    void button(Canvas c, float[] r, String label, int fill, float ts) {
        rf.set(r[0], r[1], r[2], r[3]);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawRoundRect(rf, u * 1.5f, u * 1.5f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(0xFF8a1010);
        c.drawRoundRect(rf, u * 1.5f, u * 1.5f, p);
        txt(c, label, (r[0] + r[2]) / 2f, (r[1] + r[3]) / 2f + ts * 0.35f, ts, 0xFFffffff);
    }

    // раскладка меню (правая колонка, слева — 3D-сцена)
    float cx() { return W * 0.78f; }
    float[] bMain1() { return R(cx(), u * 52, u * 56, u * 11); }
    float[] bMain2() { return R(cx(), u * 67, u * 56, u * 11); }
    float[] bCreate() { return R(cx(), u * 46, u * 56, u * 11); }
    float[] bJoin() { return R(cx(), u * 61, u * 56, u * 11); }
    float[] bBack() { return R(cx(), u * 80, u * 40, u * 9); }
    float[] bBackTop() { return R(W * 0.60f, u * 8, u * 26, u * 8); }
    float[] bCancel() { return R(cx(), u * 80, u * 40, u * 9); }
    float[] bMenu() { return R(W / 2f, u * 5, u * 18, u * 6.5f); }
    float[] bKey(int i) { return R(cx() + (i % 3 - 1) * u * 22, u * 38 + (i / 3) * u * 14, u * 20, u * 12); }
    float[] bSlot(int i) { return R(W / 2f + (i - 1) * u * 15f, H - u * 9f, u * 13f, u * 13f); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        W = w;
        H = h;
        u = h / 100f;
        jr = u * 14f;
        btnR = u * 9f;
        btnX = w - u * 16f;
        btnY = h - u * 22f;
    }

    void drawLoading(Canvas c) {
        float time = (System.nanoTime() - born) / 1e9f;
        c.drawColor(0xFF050505);
        int a = ((int) (time * 9f) % 13 == 0) ? 80 : 255;
        txt(c, "ТИХИЕ ХОЛМЫ 3D", W / 2f, H * 0.30f, u * 13f, Color.argb(a, 200, 20, 20));
        float bw = u * 70f, bx = W / 2f - bw / 2f, by = H * 0.62f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(0xFF8a1010);
        c.drawRect(bx, by, bx + bw, by + u * 3f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFb01515);
        c.drawRect(bx + 3, by + 3, bx + 3 + (bw - 6) * Math.max(0.03f, g.loadP), by + u * 3f - 3, p);
        txt(c, "Загрузка... " + (int) (g.loadP * 100) + "%", W / 2f, by + u * 8f, u * 4.5f, 0xFFaaaaaa);
        txt(c, g.loadStep, W / 2f, by + u * 13f, u * 3.6f, 0xFF666666);
        txt(c, TIPS[((int) (time / 3.2f)) % TIPS.length], W / 2f, H * 0.90f, u * 4.2f, 0xFF999999);
        int sd = (int) (time * 1.7f);
        if (Tex.hash(sd, 7, 1) < 0.35f) {
            float ex = W * (0.1f + 0.8f * Tex.hash(sd, 3, 2)), ey = H * (0.1f + 0.35f * Tex.hash(sd, 5, 3));
            p.setColor(0xFFffffff);
            c.drawCircle(ex, ey, u * 0.7f, p);
            c.drawCircle(ex + u * 4f, ey, u * 0.7f, p);
        }
    }

    void drawMenu(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x99000000);
        c.drawRect(W * 0.56f, 0, W, H, p);
        int a = ((int) (g.t * 7f) % 11 == 0) ? 90 : 255;
        int pg = g.menuPage;
        if (pg == 0) {
            txt(c, "ТИХИЕ ХОЛМЫ 3D", cx(), u * 26, u * 9f, Color.argb(a, 220, 220, 220));
            txt(c, "Выбери режим", cx(), u * 39, u * 4.6f, 0xFF999999);
            button(c, bMain1(), "ОДИНОЧНАЯ ИГРА", 0xFF151515, u * 5f);
            button(c, bMain2(), "ОНЛАЙН  (КООП)", 0xFF151515, u * 5f);
        } else if (pg == 1) {
            txt(c, "ОНЛАЙН", cx(), u * 24, u * 10f, Color.argb(a, 220, 220, 220));
            button(c, bCreate(), "СОЗДАТЬ КОМНАТУ", 0xFF151515, u * 5f);
            button(c, bJoin(), "ВОЙТИ ПО КОДУ", 0xFF151515, u * 5f);
            button(c, bBack(), "НАЗАД", 0xFF0d0d0d, u * 4.6f);
            if (g.netMsg.length() > 0) txt(c, g.netMsg, cx(), u * 93, u * 3.4f, 0xFFe05050);
        } else if (pg == 2) {
            button(c, bBackTop(), "НАЗАД", 0xFF0d0d0d, u * 4.2f);
            txt(c, "Код комнаты", cx(), u * 12, u * 4.6f, 0xFF999999);
            String d = "";
            for (int i = 0; i < 4; i++) d += (i < code.length() ? String.valueOf(code.charAt(i)) : "_") + " ";
            txt(c, d, cx(), u * 27, u * 10f, 0xFFffffff);
            String[] lab = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "<", "0", "OK"};
            for (int i = 0; i < 12; i++)
                button(c, bKey(i), lab[i], i == 11 ? 0xFF3a0a0a : 0xFF151515, u * 5.5f);
            if (g.netMsg.length() > 0) txt(c, g.netMsg, cx(), u * 97, u * 3.4f, 0xFFe05050);
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 1.2f);
            p.setColor(0xFFdddddd);
            rf.set(cx() - u * 7, u * 28, cx() + u * 7, u * 28 + u * 14);
            c.drawArc(rf, (System.nanoTime() / 4000000L) % 360, 270, false, p);
            txt(c, g.netMsg, cx(), u * 58, u * 4.6f, 0xFFcccccc);
            button(c, bCancel(), "ОТМЕНА", 0xFF0d0d0d, u * 4.6f);
        }
    }

    void drawMap(Canvas c) {
        float size = u * 34f, ox = u * 3f, oy = u * 12f;
        int R = 7;
        float cs = size / (2 * R + 1);
        float cxp = g.px / Game.C, czp = g.pz / Game.C;
        int pcx = (int) Math.floor(cxp), pcz = (int) Math.floor(czp);
        float mcx = ox + size / 2f, mcy = oy + size / 2f;
        rf.set(ox, oy, ox + size, oy + size);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xAA000000);
        c.drawRoundRect(rf, u, u, p);
        c.save();
        c.clipRect(ox, oy, ox + size, oy + size);
        for (int dz = -R - 1; dz <= R + 1; dz++) {
            for (int dx = -R - 1; dx <= R + 1; dx++) {
                int cx = pcx + dx, cz = pcz + dz;
                if (cx < 0 || cz < 0 || cx >= Game.N || cz >= Game.N || !g.explored[cz][cx]) continue;
                float l = mcx + (cx - cxp) * cs, t = mcy + (cz - czp) * cs;
                p.setColor(g.wall[cz][cx] ? 0xFF6a6a74 : 0xFF2a2a30);
                c.drawRect(l, t, l + cs + 0.5f, t + cs + 0.5f, p);
            }
        }
        if (g.explored[Game.N - 2][Game.N - 2]) {
            float l = mcx + ((Game.N - 2) - cxp) * cs, t = mcy + ((Game.N - 2) - czp) * cs;
            p.setColor(g.keysGot >= Game.KEYS ? 0xFF2fbf71 : 0xFFb02020);
            c.drawRect(l + cs * 0.55f, t + cs * 0.2f, l + cs, t + cs * 0.8f, p);
        }
        p.setColor(0xFFffd23c);
        for (float[] k : g.keys) {
            int cx = (int) Math.floor(k[0] / Game.C), cz = (int) Math.floor(k[1] / Game.C);
            if (!g.explored[cz][cx]) continue;
            c.drawCircle(mcx + (k[0] / Game.C - cxp) * cs, mcy + (k[1] / Game.C - czp) * cs, cs * 0.42f, p);
        }
        p.setColor(0xFF4cd964);
        for (float[] b : g.bats) {
            int cx = (int) Math.floor(b[0] / Game.C), cz = (int) Math.floor(b[1] / Game.C);
            if (!g.explored[cz][cx]) continue;
            c.drawCircle(mcx + (b[0] / Game.C - cxp) * cs, mcy + (b[1] / Game.C - czp) * cs, cs * 0.28f, p);
        }
        if (g.online) {
            p.setColor(0xFF4aa8ff);
            for (Game.Remote r : g.remotes.values()) {
                if (!r.fresh || !r.init || r.dead) continue;
                c.drawCircle(mcx + (r.cx / Game.C - cxp) * cs, mcy + (r.cz / Game.C - czp) * cs, cs * 0.45f, p);
            }
        }
        float dm = (float) Math.hypot(g.px - g.mx, g.pz - g.mz);
        if (dm < 9f || (g.chasing && dm < 18f)) {
            float pul = 0.6f + 0.4f * (float) Math.sin(g.t * 9f);
            p.setColor(Color.argb((int) (255 * pul), 255, 40, 30));
            c.drawCircle(mcx + (g.mx / Game.C - cxp) * cs, mcy + (g.mz / Game.C - czp) * cs, cs * 0.6f, p);
        }
        float fx = (float) Math.sin(g.yaw), fz = -(float) Math.cos(g.yaw);
        path.reset();
        path.moveTo(mcx + fx * cs * 1.2f, mcy + fz * cs * 1.2f);
        path.lineTo(mcx - fz * cs * 0.6f - fx * cs * 0.6f, mcy + fx * cs * 0.6f - fz * cs * 0.6f);
        path.lineTo(mcx + fz * cs * 0.6f - fx * cs * 0.6f, mcy - fx * cs * 0.6f - fz * cs * 0.6f);
        path.close();
        p.setColor(0xFFffffff);
        c.drawPath(path, p);
        c.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(0xFF9a9aa4);
        c.drawRoundRect(rf, u, u, p);
    }

    void drawSlots(Canvas c) {
        String[] lab = {"БАТ", "ПРИМАНКА", "ВСПЫШКА"};
        int[] col = {0xFF4cd964, 0xFFffd23c, 0xFFbfe0ff};
        int[] cnt = {g.invBat, g.invDecoy, g.invFlash};
        for (int i = 0; i < 3; i++) {
            float[] r = bSlot(i);
            rf.set(r[0], r[1], r[2], r[3]);
            p.setStyle(Paint.Style.FILL);
            p.setColor(cnt[i] > 0 ? 0xAA101010 : 0x66000000);
            c.drawRoundRect(rf, u, u, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setColor(cnt[i] > 0 ? col[i] : 0xFF444444);
            c.drawRoundRect(rf, u, u, p);
            float mx = (r[0] + r[2]) / 2f, my = (r[1] + r[3]) / 2f - u * 1.2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(cnt[i] > 0 ? col[i] : 0xFF444444);
            if (i == 0) c.drawRect(mx - u * 1.6f, my - u * 2.6f, mx + u * 1.6f, my + u * 2.6f, p);
            else c.drawCircle(mx, my, u * 2.4f, p);
            txt(c, "x" + cnt[i], r[2] - u * 2.6f, r[1] + u * 3.4f, u * 3.2f, 0xFFffffff);
            txt(c, lab[i], mx, r[3] - u * 1.2f, u * 2.4f, 0xFFcccccc);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int st = g.state;
        if (!g.ready) {
            drawLoading(c);
        } else if (st == 0) {
            drawMenu(c);
        } else if (st == 1) {
            p.setTextAlign(Paint.Align.LEFT);
            txt(c, "КЛЮЧИ " + g.keysGot + "/" + Game.KEYS, u * 4f, u * 8f, u * 5f, 0xFFffd23c);
            p.setTextAlign(Paint.Align.CENTER);
            float bw = u * 26f, bx = W - u * 4f - bw, by = u * 4f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setColor(0xFFcccccc);
            c.drawRect(bx, by, bx + bw, by + u * 4f, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(g.battery > 25 ? 0xFF4cd964 : 0xFFe03030);
            c.drawRect(bx + 2, by + 2, bx + bw * g.battery / 100f - 2, by + u * 4f - 2, p);
            p.setColor(0xFF4aa8ff);
            c.drawRect(bx, by + u * 5f, bx + bw * g.stamina / 100f, by + u * 6.5f, p);
            button(c, bMenu(), "МЕНЮ", 0x88000000, u * 3.6f);
            drawMap(c);
            drawSlots(c);
            if (g.online) {
                txt(c, "КОМНАТА " + g.room + "  ·  игроков: " + g.playerCount + (g.isHost ? "  ·  хост" : ""),
                        W / 2f, u * 14f, u * 3.6f, 0xFF9ad0ff);
                if (g.netWarn) txt(c, "связь нестабильна...", W / 2f, u * 19f, u * 3.4f, 0xFFe05050);
            }
            if (g.msgT > 0)
                txt(c, g.msg, W / 2f, u * 26f, u * 4.4f, Color.argb((int) (255 * Math.min(1f, g.msgT)), 255, 255, 255));
            p.setColor(0x99ffffff);
            c.drawCircle(W / 2f, H / 2f, 3f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4f);
            if (joyId != -1) {
                p.setColor(0x66ffffff);
                c.drawCircle(jox, joy, jr, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x88ffffff);
                c.drawCircle(kx, ky, jr * 0.4f, p);
            } else {
                p.setColor(0x33ffffff);
                c.drawCircle(u * 24f, H - u * 26f, jr, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(g.light ? 0xCCffd23c : 0x66ffffff);
            c.drawCircle(btnX, btnY, btnR, p);
            txt(c, "СВЕТ", btnX, btnY + u * 1.8f, u * 4.6f, 0xFF000000);
        } else if (st == 2) {
            float a = Math.max(0f, Math.min(1f, (g.deadT - 1.6f) / 1.4f));
            c.drawColor(Color.argb((int) (a * 215), 0, 0, 0));
            if (g.deadT > 1.8f) {
                txt(c, "ОНО НАШЛО ТЕБЯ", W / 2f, H * 0.42f, u * 11f, 0xFFcc1010);
                txt(c, "Ключей: " + g.keysGot + "/" + Game.KEYS, W / 2f, H * 0.54f, u * 5f, 0xFFbbbbbb);
            }
            if (g.deadT > 2.6f && ((int) (g.t * 1.5f) & 1) == 0)
                txt(c, g.online ? "Коснись — вернуться в игру" : "Коснись — попробовать снова", W / 2f, H * 0.78f, u * 5.5f, 0xFFffffff);
        } else if (st == 3) {
            c.drawColor(Color.argb((int) (Math.min(1f, g.winT * 0.8f) * 235), 0, 0, 0));
            if (g.winT > 1.2f) {
                txt(c, "ТЫ ВЫБРАЛСЯ", W / 2f, H * 0.42f, u * 12f, 0xFF2fbf71);
                txt(c, "Но за спиной снова скрипнула дверь...", W / 2f, H * 0.54f, u * 5f, 0xFFbbbbbb);
            }
            if (g.winT > 2.5f && ((int) (g.t * 1.5f) & 1) == 0)
                txt(c, "Коснись — в меню", W / 2f, H * 0.78f, u * 5.5f, 0xFFffffff);
        }
        if (g.flashT > 0 && st == 1) c.drawColor(Color.argb((int) (255 * Math.min(1f, g.flashT * 1.6f)), 255, 255, 255));
        int vm = g.vibMs;
        if (vm > 0) {
            g.vibMs = 0;
            try { if (vb != null) vb.vibrate(vm); } catch (Exception e) { }
        }
        postInvalidateOnAnimation();
    }

    void menuTouch(float x, float y) {
        int pg = g.menuPage;
        if (pg == 0) {
            if (hit(bMain1(), x, y)) { g.online = false; g.wantStart = true; }
            else if (hit(bMain2(), x, y)) { g.netMsg = ""; g.menuPage = 1; }
        } else if (pg == 1) {
            if (hit(bCreate(), x, y)) {
                g.netMsg = "Создаю комнату...";
                g.menuPage = 3;
                Net.createRoom(g);
            } else if (hit(bJoin(), x, y)) { code = ""; g.netMsg = ""; g.menuPage = 2; }
            else if (hit(bBack(), x, y)) { g.netMsg = ""; g.menuPage = 0; }
        } else if (pg == 2) {
            if (hit(bBackTop(), x, y)) { g.netMsg = ""; g.menuPage = 1; return; }
            for (int i = 0; i < 12; i++) {
                if (!hit(bKey(i), x, y)) continue;
                if (i == 9) { if (code.length() > 0) code = code.substring(0, code.length() - 1); }
                else if (i == 11) {
                    if (code.length() == 4) {
                        g.netMsg = "Подключаюсь к комнате " + code + "...";
                        g.menuPage = 3;
                        Net.joinRoom(g, code);
                    } else g.netMsg = "Введи 4 цифры";
                } else if (code.length() < 4) {
                    code += (i == 10) ? "0" : String.valueOf(i + 1);
                    g.netMsg = "";
                }
                break;
            }
        } else {
            if (hit(bCancel(), x, y)) { g.netMsg = ""; g.menuPage = 1; }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        int idx = e.getActionIndex();
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
            int id = e.getPointerId(idx);
            float x = e.getX(idx), y = e.getY(idx);
            int st = g.state;
            if (!g.ready) return true;
            if (st == 0) menuTouch(x, y);
            else if (st == 2) { if (g.deadT > 2.6f) g.wantStart = true; }
            else if (st == 3) { if (g.winT > 2.5f) g.wantMenu = true; }
            else if (st == 1) {
                if (hit(bMenu(), x, y)) { g.wantMenu = true; return true; }
                for (int i = 0; i < 3; i++) if (hit(bSlot(i), x, y)) { g.useSlot = i; return true; }
                if (Math.hypot(x - btnX, y - btnY) < btnR * 1.5f) g.toggleLight++;
                else if (joyId == -1 && x < W * 0.45f) {
                    joyId = id; jox = x; joy = y; kx = x; ky = y; g.jx = 0; g.jy = 0;
                } else if (lookId == -1 && x >= W * 0.45f) {
                    lookId = id; llx = x; lly = y;
                }
            }
        } else if (a == MotionEvent.ACTION_MOVE) {
            if (joyId != -1) {
                int i = e.findPointerIndex(joyId);
                if (i >= 0) {
                    float dx = e.getX(i) - jox, dy = e.getY(i) - joy;
                    float m = (float) Math.hypot(dx, dy);
                    if (m > jr) { dx *= jr / m; dy *= jr / m; }
                    kx = jox + dx; ky = joy + dy;
                    g.jx = dx / jr; g.jy = dy / jr;
                }
            }
            if (lookId != -1) {
                int i = e.findPointerIndex(lookId);
                if (i >= 0) {
                    float x = e.getX(i), y = e.getY(i);
                    synchronized (g.lock) { g.lookDX += x - llx; g.lookDY += y - lly; }
                    llx = x; lly = y;
                }
            }
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP || a == MotionEvent.ACTION_CANCEL) {
            int id = e.getPointerId(idx);
            if (a == MotionEvent.ACTION_CANCEL || id == joyId) { joyId = -1; g.jx = 0; g.jy = 0; }
            if (a == MotionEvent.ACTION_CANCEL || id == lookId) lookId = -1;
        }
        return true;
    }
}
