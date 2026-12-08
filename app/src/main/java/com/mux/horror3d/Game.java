package com.mux.horror3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Логика игры (без OpenGL). Обновляется в потоке рендера. */
public class Game {
    static class Remote {
        volatile float x, z, yaw;
        volatile boolean l, s, dead, fresh = true;
        volatile int k;
        float cx, cz, cyaw, phase, amp;
        boolean init;
    }

    static final int N = 23, KEYS = 5;
    static final float C = 3f, WH = 3f, PI = (float) Math.PI;
    static final float DOORX = (N - 1) * C, DOORZ = (N - 2) * C + C / 2;

    final boolean[][] wall = new boolean[N][N];
    final boolean[][] explored = new boolean[N][N];
    final Random rnd = new Random();
    final Object lock = new Object(), kLock = new Object();
    volatile Snd snd = new Snd();
    final String myId = "p" + (100000 + new Random().nextInt(900000));

    // состояние / ввод
    volatile boolean ready, wantStart, wantMenu, light = true, chasing;
    volatile int state, levelId, keysGot, vibMs, toggleLight, menuPage, useSlot = -1;
    volatile float battery = 100, stamina = 100, msgT, deadT, winT, danger, lightI = 1, jx, jy, t, startT, flashT;
    volatile String msg = "", netMsg = "", room = "", loadStep = "";
    volatile float loadP;
    float lookDX, lookDY;
    int lastToggle;

    // инвентарь
    volatile int invBat, invDecoy, invFlash;

    // онлайн
    volatile boolean online, isHost = true, ended, endReq, wantOnlineStart, pendingHost, netWarn, netHasM, netChase;
    volatile int pendingSeed, playerCount = 1, keyMask;
    volatile float netMx, netMz, netMy, netAmp;
    volatile boolean evPending;
    volatile int evType;
    volatile float evX, evZ, evY;
    final ConcurrentHashMap<String, Remote> remotes = new ConcurrentHashMap<String, Remote>();
    Net net;

    // монстр
    volatile float stunT, lureT, lureX, lureZ;
    float graceT, lose, repath, huntT, huntUntil, exploreT;
    float px, pz, yaw, pitch, fyaw, fpitch, bobPh, prevSb, eyeH = 1.6f;
    volatile boolean exhausted, sprinting;
    float mx, mz, myaw, mphase, mAmp, nxw, nzw, chaseX, chaseZ;
    int wx, wz, seed;
    final List<float[]> keys = new CopyOnWriteArrayList<float[]>();
    final List<float[]> bats = new CopyOnWriteArrayList<float[]>();   // предметы: [x, z, тип] 0 батарейка 1 приманка 2 вспышка

    void say(String s) { msg = s; msgT = 4f; }

    void addKeys(int m) {
        synchronized (kLock) { keyMask |= m; }
    }

    static float wrap(float a) {
        while (a > PI) a -= 2 * PI;
        while (a < -PI) a += 2 * PI;
        return a;
    }

    void gen(Random r) {
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) wall[y][x] = true;
        Deque<int[]> st = new ArrayDeque<int[]>();
        wall[1][1] = false;
        st.push(new int[]{1, 1});
        int[][] dirs = {{0, 2}, {2, 0}, {0, -2}, {-2, 0}};
        while (!st.isEmpty()) {
            int[] c = st.peek();
            List<int[]> opts = new ArrayList<int[]>();
            for (int[] d : dirs) {
                int x = c[0] + d[0], y = c[1] + d[1];
                if (x > 0 && y > 0 && x < N - 1 && y < N - 1 && wall[y][x]) opts.add(d);
            }
            if (opts.isEmpty()) { st.pop(); continue; }
            int[] d = opts.get(r.nextInt(opts.size()));
            wall[c[1] + d[1] / 2][c[0] + d[0] / 2] = false;
            wall[c[1] + d[1]][c[0] + d[0]] = false;
            st.push(new int[]{c[0] + d[0], c[1] + d[1]});
        }
        for (int i = 0; i < N * 2; i++) {
            int x = 1 + r.nextInt(N - 2), y = 1 + r.nextInt(N - 2);
            if (wall[y][x] && ((x % 2 == 1) != (y % 2 == 1))) wall[y][x] = false;
        }
        for (int k = 0; k < 4; k++) {
            int cx = 3 + 2 * r.nextInt((N - 6) / 2), cz = 3 + 2 * r.nextInt((N - 6) / 2);
            for (int z = cz - 1; z <= cz + 1; z++)
                for (int x = cx - 1; x <= cx + 1; x++)
                    if (x > 0 && z > 0 && x < N - 1 && z < N - 1) wall[z][x] = false;
        }
    }

    float startYaw() { return !wall[1][2] ? PI / 2 : PI; }

    void startGame(int sd, boolean netMode, boolean host) {
        seed = sd;
        Random lr = new Random(sd);
        gen(lr);
        levelId++;
        for (int z = 0; z < N; z++) Arrays.fill(explored[z], false);
        px = 1.5f * C; pz = 1.5f * C;
        yaw = startYaw();
        pitch = 0; fyaw = yaw; fpitch = 0;
        mx = (N - 1.5f) * C; mz = 1.5f * C; myaw = 0; mphase = 0; mAmp = 0;
        nxw = mx; nzw = mz; wx = N - 2; wz = 1; chaseX = mx; chaseZ = mz;
        battery = 100; stamina = 100; light = true; lightI = 1; exhausted = false;
        keysGot = 0; keyMask = 0; chasing = false; lose = 0; repath = 0; graceT = 8f; danger = 0;
        stunT = 0; lureT = 0; huntT = 50f + rnd.nextFloat() * 20f; huntUntil = 0; flashT = 0; exploreT = 0;
        invBat = 1; invDecoy = 1; invFlash = 1; useSlot = -1;
        deadT = 0; winT = 0; startT = t; jx = 0; jy = 0;
        online = netMode; isHost = host; ended = false; endReq = false; netHasM = false; netWarn = false;
        evPending = false;
        remotes.clear();
        playerCount = 1;
        lastToggle = toggleLight;
        keys.clear(); bats.clear();
        List<int[]> cells = new ArrayList<int[]>();
        for (int z = 1; z < N - 1; z += 2)
            for (int x = 1; x < N - 1; x += 2)
                if (!wall[z][x] && Math.abs(x - 1) + Math.abs(z - 1) > 6
                        && !(x == N - 2 && z == N - 2) && !(x == N - 2 && z == 1))
                    cells.add(new int[]{x, z});
        Collections.shuffle(cells, lr);
        for (int i = 0; i < KEYS; i++)
            keys.add(new float[]{(cells.get(i)[0] + 0.5f) * C, (cells.get(i)[1] + 0.5f) * C, i});
        for (int i = 0; i < 9; i++) {
            int[] c = cells.get(KEYS + i);
            bats.add(new float[]{(c[0] + 0.5f) * C, (c[1] + 0.5f) * C, i % 3});
        }
        state = 1;
        say("Найди 5 ключей. Слева — идти, справа — смотреть.");
    }

    void respawn() {
        px = 1.5f * C; pz = 1.5f * C;
        yaw = startYaw(); pitch = 0; fyaw = yaw; fpitch = 0;
        battery = Math.max(battery, 60f); stamina = 100; light = true; lightI = 1; exhausted = false;
        state = 1; deadT = 0; jx = 0; jy = 0; startT = t;
        say("Ты вернулся. Ключи общие.");
    }

    void leaveOnline() {
        if (net != null) { net.stop(); net = null; }
        online = false;
        isHost = true;
        remotes.clear();
        playerCount = 1;
        ended = false;
    }

    void die() {
        state = 2;
        deadT = 0;
        jx = 0; jy = 0;
        chasing = true;
        snd.evScare++;
        vibMs = 800;
    }

    boolean solid(float x, float z) {
        int cx = (int) Math.floor(x / C), cz = (int) Math.floor(z / C);
        if (cx < 0 || cz < 0 || cx >= N || cz >= N) return true;
        return wall[cz][cx];
    }

    boolean blocked(float x, float z) {
        float r = 0.35f;
        return solid(x - r, z - r) || solid(x + r, z - r) || solid(x - r, z + r) || solid(x + r, z + r);
    }

    void move(float dx, float dz) {
        if (!blocked(px + dx, pz + dz)) { px += dx; pz += dz; }
    }

    boolean los(float ax, float az, float bx, float bz) {
        float dx = bx - ax, dz = bz - az;
        float d = (float) Math.hypot(dx, dz);
        int n = (int) (d / 0.4f) + 1;
        for (int i = 1; i < n; i++) {
            float f = (float) i / n;
            if (solid(ax + dx * f, az + dz * f)) return false;
        }
        return true;
    }

    int[] nextStep(int sx, int sz, int tx, int tz) {
        if (sx == tx && sz == tz) return new int[]{sx, sz};
        int[] par = new int[N * N];
        Arrays.fill(par, -1);
        int start = sz * N + sx, target = tz * N + tx;
        par[start] = start;
        ArrayDeque<Integer> q = new ArrayDeque<Integer>();
        q.add(start);
        int[] ddx = {1, -1, 0, 0}, ddz = {0, 0, 1, -1};
        while (!q.isEmpty() && par[target] == -1) {
            int cur = q.poll();
            int cx = cur % N, cz = cur / N;
            for (int i = 0; i < 4; i++) {
                int ax = cx + ddx[i], az = cz + ddz[i];
                if (ax < 0 || az < 0 || ax >= N || az >= N || wall[az][ax]) continue;
                int id = az * N + ax;
                if (par[id] != -1) continue;
                par[id] = cur;
                q.add(id);
            }
        }
        if (par[target] == -1) return new int[]{sx, sz};
        int cur = target;
        while (par[cur] != start) cur = par[cur];
        return new int[]{cur % N, cur / N};
    }

    void pickWander() {
        do {
            wx = 1 + rnd.nextInt(N - 2);
            wz = 1 + rnd.nextInt(N - 2);
        } while (wall[wz][wx]);
    }

    void update(float dt) {
        if (!ready) return;
        t += dt;
        if (wantMenu) {
            wantMenu = false;
            if (state != 0) {
                state = 0;
                menuPage = 0;
                snd.danger = 0;
                snd.chase = false;
            }
        }
        if (state == 0 && net != null) leaveOnline();
        if (wantStart) {
            wantStart = false;
            if (online && state == 2) respawn();
            else startGame(rnd.nextInt(1000000) + 1, false, true);
        }
        if (wantOnlineStart) {
            wantOnlineStart = false;
            startGame(pendingSeed, true, pendingHost);
            net = new Net(this, room);
            net.start();
            menuPage = 0;
            say("Комната " + room + " — назови код другу!");
        }
        float ldx, ldy;
        synchronized (lock) { ldx = lookDX; ldy = lookDY; lookDX = 0; lookDY = 0; }
        if (msgT > 0) msgT -= dt;
        if (flashT > 0) flashT -= dt;
        if (online) updateRemotes(dt);
        if (online && ended && state == 1) {
            state = 3; winT = 0; vibMs = 200;
            snd.danger = 0; snd.chase = false;
        }
        if (state == 1) play(dt, ldx, ldy);
        else if (state == 2) dead(dt);
        else if (state == 3) winT += dt;
        float k = Math.min(1f, dt * 9f);
        fyaw += (yaw - fyaw) * k;
        fpitch += (pitch - fpitch) * k;
    }

    void updateRemotes(float dt) {
        float k = Math.min(1f, dt * 9f);
        for (Remote r : remotes.values()) {
            if (!r.init || Math.hypot(r.x - r.cx, r.z - r.cz) > 8.0) {
                r.cx = r.x; r.cz = r.z; r.cyaw = r.yaw; r.init = true;
                continue;
            }
            float ox = r.cx, oz = r.cz;
            r.cx += (r.x - r.cx) * k;
            r.cz += (r.z - r.cz) * k;
            r.cyaw += wrap(r.yaw - r.cyaw) * k;
            float sp = (float) Math.hypot(r.cx - ox, r.cz - oz) / Math.max(dt, 0.001f);
            r.amp += (Math.min(1f, sp / 2.5f) - r.amp) * 0.2f;
            if (r.amp > 0.05f) r.phase += dt * (6f + sp * 1.2f);
        }
    }

    void explore() {
        int pcx = (int) Math.floor(px / C), pcz = (int) Math.floor(pz / C);
        for (int dz = -4; dz <= 4; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                int cx = pcx + dx, cz = pcz + dz;
                if (cx < 0 || cz < 0 || cx >= N || cz >= N || wall[cz][cx]) continue;
                boolean vis = (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) || los(px, pz, (cx + 0.5f) * C, (cz + 0.5f) * C);
                if (!vis) continue;
                explored[cz][cx] = true;
                for (int nz = -1; nz <= 1; nz++)
                    for (int nx = -1; nx <= 1; nx++) {
                        int ax = cx + nx, az = cz + nz;
                        if (ax >= 0 && az >= 0 && ax < N && az < N && wall[az][ax]) explored[az][ax] = true;
                    }
            }
        }
    }

    void useItem(int slot) {
        if (slot == 0) {
            if (invBat > 0 && battery < 99f) {
                invBat--;
                battery = Math.min(100f, battery + 50f);
                snd.evClick++;
                say("Батарейка +50%");
            } else if (invBat <= 0) say("Нет батареек");
        } else if (slot == 1) {
            if (invDecoy > 0) {
                invDecoy--;
                float dx = (float) Math.sin(yaw), dz = -(float) Math.cos(yaw);
                float tx = px, tz = pz;
                for (int i = 0; i < 18; i++) {
                    float nx2 = tx + dx * 0.5f, nz2 = tz + dz * 0.5f;
                    if (solid(nx2, nz2)) break;
                    tx = nx2; tz = nz2;
                }
                snd.evBell++;
                say("Приманка брошена — оно пойдёт на звук");
                fireEvent(1, tx, tz, yaw);
            } else say("Нет приманок");
        } else {
            if (invFlash > 0) {
                invFlash--;
                flashT = 0.8f;
                vibMs = 60;
                snd.evFlash++;
                say("Вспышка!");
                fireEvent(2, px, pz, yaw);
            } else say("Нет вспышек");
        }
    }

    void fireEvent(int ty, float x, float z, float y) {
        if (online) { evType = ty; evX = x; evZ = z; evY = y; evPending = true; }
        else applyEvent(ty, x, z, y);
    }

    /** Выполняется у хоста (в одиночной игре — у игрока). */
    void applyEvent(int ty, float x, float z, float y) {
        if (ty == 1) {
            lureX = x; lureZ = z; lureT = 9f;
        } else if (ty == 2) {
            float d = (float) Math.hypot(mx - x, mz - z);
            if (d < 10f && los(x, z, mx, mz)) {
                float fx = (float) Math.sin(y), fz = -(float) Math.cos(y);
                float dot = ((mx - x) * fx + (mz - z) * fz) / Math.max(d, 0.01f);
                if (dot > 0.35f) stunT = 4.5f;
            }
        }
    }

    void play(float dt, float ldx, float ldy) {
        yaw += ldx * 0.0042f;
        pitch -= ldy * 0.0042f;
        pitch = Math.max(-1.1f, Math.min(1.1f, pitch));
        if (toggleLight != lastToggle) {
            lastToggle = toggleLight;
            if (battery > 0) { light = !light; snd.evClick++; }
        }
        int us = useSlot;
        if (us >= 0) { useSlot = -1; useItem(us); }
        exploreT -= dt;
        if (exploreT <= 0) { exploreT = 0.25f; explore(); }

        float ax = jx, ay = jy;
        float mag = (float) Math.hypot(ax, ay);
        if (mag > 1f) { ax /= mag; ay /= mag; mag = 1f; }
        boolean moving = mag > 0.15f;
        boolean sprint = mag > 0.92f && !exhausted;
        float base = sprint ? 4.3f : 3.0f;
        float fx = (float) Math.sin(yaw), fz = -(float) Math.cos(yaw);
        float rx = (float) Math.cos(yaw), rz = (float) Math.sin(yaw);
        if (moving) {
            move((fx * -ay + rx * ax) * base * dt, 0);
            move(0, (fz * -ay + rz * ax) * base * dt);
        }
        sprinting = sprint && moving;
        if (sprinting) {
            stamina -= 24f * dt;
            if (stamina <= 0) { stamina = 0; exhausted = true; }
        } else {
            stamina = Math.min(100f, stamina + 13f * dt);
            if (exhausted && stamina > 30f) exhausted = false;
        }
        if (moving) bobPh += dt * (sprint ? 12f : 8f);
        float sb = (float) Math.sin(bobPh);
        if (moving && prevSb < 0 && sb >= 0) snd.evStep++;
        prevSb = sb;
        eyeH = 1.62f + (moving ? 0.045f * (float) Math.sin(bobPh * 2f) : 0f);

        if (light) {
            battery -= 0.9f * dt;
            if (battery <= 0) { battery = 0; light = false; say("Фонарь сдох... Тьма."); }
        }
        float tgt = light ? 1f : 0f;
        if (light && battery < 20f) tgt *= (rnd.nextFloat() < 0.08f ? 0.15f : 1f) * (0.45f + battery / 36f);
        if (light && danger > 0.4f && rnd.nextFloat() < danger * 0.12f) tgt *= 0.2f;
        lightI += (tgt - lightI) * Math.min(1f, dt * 25f);

        boolean localPick = false;
        for (int i = keys.size() - 1; i >= 0; i--) {
            float[] k = keys.get(i);
            int idx = (int) k[2];
            if (((keyMask >> idx) & 1) != 0) { keys.remove(i); continue; }
            if (Math.hypot(px - k[0], pz - k[1]) < 1.0) {
                addKeys(1 << idx);
                keys.remove(i);
                localPick = true;
                snd.evPick++;
                vibMs = 90;
                int n = Integer.bitCount(keyMask);
                say("Ключ " + n + "/" + KEYS + (n >= KEYS ? " — беги к выходу!" : ""));
            }
        }
        int nk = Integer.bitCount(keyMask);
        if (nk > keysGot && !localPick) {
            snd.evPick++;
            say("Напарник нашёл ключ " + nk + "/" + KEYS + (nk >= KEYS ? " — к выходу!" : ""));
        }
        keysGot = nk;
        for (int i = bats.size() - 1; i >= 0; i--) {
            float[] b = bats.get(i);
            if (Math.hypot(px - b[0], pz - b[1]) >= 1.0) continue;
            int ty = (int) b[2];
            if (ty == 0 && invBat < 4) { invBat++; say("Батарейка в рюкзаке"); }
            else if (ty == 1 && invDecoy < 3) { invDecoy++; say("Приманка в рюкзаке"); }
            else if (ty == 2 && invFlash < 3) { invFlash++; say("Вспышка в рюкзаке"); }
            else continue;
            bats.remove(i);
            snd.evPick++;
        }
        if (Math.hypot(px - (DOORX - 0.6f), pz - DOORZ) < 1.5) {
            if (keysGot >= KEYS) {
                state = 3; winT = 0; vibMs = 200;
                if (online) endReq = true;
                snd.danger = 0; snd.chase = false;
                return;
            } else if (msgT <= 0) say("Дверь заперта. Нужны все ключи.");
        }
        monster(dt);
    }

    void monster(float dt) {
        if (online && !isHost) monsterClient(dt);
        else monsterSim(dt);
        float d = (float) Math.hypot(px - mx, pz - mz);
        if (d < 0.95f) { die(); return; }
        danger = Math.max(0f, Math.min(1f, (14f - d) / 14f)) * (chasing ? 1f : 0.7f);
        if (graceT > 0 && !online) danger = 0;
        snd.danger = danger;
        snd.chase = chasing;
        if (d < 8f && chasing && rnd.nextFloat() < 0.02f) vibMs = 40;
    }

    void monsterClient(float dt) {
        if (!netHasM) { mAmp = 0; return; }
        float k = Math.min(1f, dt * 8f);
        mx += (netMx - mx) * k;
        mz += (netMz - mz) * k;
        myaw += wrap(netMy - myaw) * k;
        boolean c = netChase;
        if (c && !chasing) { snd.evNotice++; vibMs = 200; }
        chasing = c;
        mAmp = netAmp;
        if (mAmp > 0) mphase += dt * (c ? 10f : 5.5f);
    }

    void monsterSim(float dt) {
        if (graceT > 0) { graceT -= dt; mAmp = 0; return; }
        if (stunT > 0) { stunT -= dt; mAmp = 0; return; }
        List<float[]> tg = new ArrayList<float[]>();
        if (state == 1) tg.add(new float[]{px, pz, light ? 1 : 0, sprinting ? 1 : 0});
        if (online) {
            for (Remote r : remotes.values())
                if (r.fresh && !r.dead && r.init) tg.add(new float[]{r.cx, r.cz, r.l ? 1 : 0, r.s ? 1 : 0});
        }
        if (tg.isEmpty()) { mAmp = 0; return; }
        float bd = 1e9f, bx = 0, bz = 0, nd = 1e9f, nx = 0, nz = 0;
        boolean any = false;
        for (float[] a : tg) {
            float d = (float) Math.hypot(a[0] - mx, a[1] - mz);
            boolean see = (d < (a[2] > 0 ? 16f : 7f) && los(a[0], a[1], mx, mz)) || d < 3.5f || (a[3] > 0 && d < 10f);
            if (see && d < bd) { bd = d; bx = a[0]; bz = a[1]; any = true; }
            if (d < nd) { nd = d; nx = a[0]; nz = a[1]; }
        }
        if (lureT > 0 && any && bd < 5f) lureT = 0;
        boolean lured = lureT > 0;
        huntT -= dt;
        if (lured) {
            lureT -= dt;
            chasing = false;
            if (Math.hypot(mx - lureX, mz - lureZ) < 1.6f) lureT = Math.min(lureT, 2f);
        } else if (any) {
            if (!chasing) { chasing = true; snd.evNotice++; vibMs = 200; }
            lose = 0;
            chaseX = bx; chaseZ = bz;
        } else if (chasing) {
            lose += dt;
            if (lose > 7f && t > huntUntil) chasing = false;
            chaseX = nx; chaseZ = nz;
        } else if (huntT <= 0) {
            huntT = 50f + rnd.nextFloat() * 30f;
            chasing = true; lose = 0; huntUntil = t + 9f;
            float[] a = tg.get(rnd.nextInt(tg.size()));
            chaseX = a[0]; chaseZ = a[1];
            snd.evNotice++; vibMs = 120;
            say("Оно почуяло тебя!");
        }
        repath -= dt;
        int sx = (int) Math.floor(mx / C), sz = (int) Math.floor(mz / C);
        if (repath <= 0) {
            repath = 0.25f;
            int tx, tz;
            if (lured) { tx = (int) Math.floor(lureX / C); tz = (int) Math.floor(lureZ / C); }
            else if (chasing) { tx = (int) Math.floor(chaseX / C); tz = (int) Math.floor(chaseZ / C); }
            else {
                if ((sx == wx && sz == wz) || rnd.nextFloat() < 0.002f) pickWander();
                tx = wx; tz = wz;
            }
            int[] s = nextStep(sx, sz, tx, tz);
            nxw = (s[0] + 0.5f) * C; nzw = (s[1] + 0.5f) * C;
        }
        float gx = nxw, gz = nzw;
        if (chasing && !lured && sx == (int) Math.floor(chaseX / C) && sz == (int) Math.floor(chaseZ / C)) { gx = chaseX; gz = chaseZ; }
        float spd = lured ? 2.6f : (chasing ? 2.5f + 0.12f * keysGot : 1.9f);
        float ddx = gx - mx, ddz = gz - mz;
        float m = (float) Math.hypot(ddx, ddz);
        if (m > 0.02f) {
            float step = Math.min(m, spd * dt);
            mx += ddx / m * step;
            mz += ddz / m * step;
            float ty = (float) Math.atan2(ddx, -ddz);
            myaw += wrap(ty - myaw) * Math.min(1f, dt * 6f);
            mAmp = 1f;
            mphase += dt * (chasing ? 10f : 5.5f);
        } else mAmp = 0;
    }

    void dead(float dt) {
        deadT += dt;
        float tx = mx - px, tz = mz - pz;
        float dist = (float) Math.hypot(tx, tz);
        yaw += wrap((float) Math.atan2(tx, -tz) - yaw) * Math.min(1f, dt * 14f);
        pitch += ((float) Math.atan2(2.2f - eyeH, Math.max(dist, 0.1f)) - pitch) * Math.min(1f, dt * 10f);
        if (online && isHost && deadT > 1.2f) {
            monsterSim(dt);
        } else {
            myaw += wrap((float) Math.atan2(px - mx, -(pz - mz)) - myaw) * Math.min(1f, dt * 12f);
            if (dist > 0.7f) { mx -= tx / dist * 2.5f * dt; mz -= tz / dist * 2.5f * dt; }
            mphase += dt * 14f;
            mAmp = 0.3f;
        }
        danger = 1f;
        snd.danger = 0.5f;
    }
}
