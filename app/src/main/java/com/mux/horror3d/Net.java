package com.mux.horror3d;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Онлайн через Firebase Realtime Database (REST, без SDK). */
public class Net {
    static final String DB = "https://hhhh-10c42-default-rtdb.firebaseio.com";
    static final String TS = "{\".sv\":\"timestamp\"}";

    static String http(String method, String path, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(DB + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            OutputStream o = c.getOutputStream();
            o.write(body.getBytes("UTF-8"));
            o.close();
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
        }
        if (code >= 400) throw new IOException("HTTP " + code + " " + sb);
        return sb.toString();
    }

    static String err(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (m.contains("401") || m.contains("403") || m.contains("Permission"))
            return "База закрыта: в Firebase открой Rules (read/write = true)";
        return "Нет связи: " + (m.length() > 60 ? m.substring(0, 60) : m);
    }

    static void createRoom(final Game g) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Random r = new Random();
                    String code = null;
                    for (int i = 0; i < 6 && code == null; i++) {
                        String c = String.valueOf(1000 + r.nextInt(9000));
                        String ex = http("GET", "/rooms/" + c + "/meta.json", null).trim();
                        if (ex.equals("null")) code = c;
                    }
                    if (code == null) throw new IOException("нет свободных кодов");
                    int seed = 1 + r.nextInt(1000000);
                    http("PUT", "/rooms/" + code + "/meta.json",
                            "{\"seed\":" + seed + ",\"host\":\"" + g.myId + "\",\"ts\":" + TS + "}");
                    if (g.menuPage != 3) return;
                    g.room = code;
                    g.pendingSeed = seed;
                    g.pendingHost = true;
                    g.wantOnlineStart = true;
                } catch (Exception e) {
                    g.netMsg = err(e);
                    g.menuPage = 1;
                }
            }
        }).start();
    }

    static void joinRoom(final Game g, final String code) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String m = http("GET", "/rooms/" + code + "/meta.json", null).trim();
                    if (m.equals("null")) {
                        g.netMsg = "Комната " + code + " не найдена";
                        g.menuPage = 2;
                        return;
                    }
                    int seed = new JSONObject(m).getInt("seed");
                    if (g.menuPage != 3) return;
                    g.room = code;
                    g.pendingSeed = seed;
                    g.pendingHost = false;
                    g.wantOnlineStart = true;
                } catch (Exception e) {
                    g.netMsg = err(e);
                    g.menuPage = 2;
                }
            }
        }).start();
    }

    // ---------------- сессия ----------------
    final Game g;
    final String room;
    volatile boolean run = true;
    long endBase = 0;
    boolean first = true, firstEv = true;
    final Map<String, Long> lastEv = new HashMap<String, Long>();

    Net(Game g, String room) {
        this.g = g;
        this.room = room;
    }

    void start() {
        Thread w = new Thread(new Runnable() { public void run() { writeLoop(); } });
        Thread r = new Thread(new Runnable() { public void run() { readLoop(); } });
        w.setDaemon(true);
        r.setDaemon(true);
        w.start();
        r.start();
    }

    void stop() {
        run = false;
        final String path = "/rooms/" + room + "/p/" + g.myId + ".json";
        new Thread(new Runnable() {
            public void run() {
                try { http("DELETE", path, null); } catch (Exception e) { }
            }
        }).start();
    }

    void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { }
    }

    void writeLoop() {
        String pp = "/rooms/" + room + "/p/" + g.myId + ".json";
        while (run) {
            try {
                String me = "{\"x\":" + g.px + ",\"z\":" + g.pz + ",\"y\":" + g.yaw
                        + ",\"l\":" + ((g.light && g.lightI > 0.3f) ? 1 : 0)
                        + ",\"s\":" + (g.sprinting ? 1 : 0)
                        + ",\"k\":" + g.keyMask
                        + ",\"d\":" + (g.state == 2 ? 1 : 0)
                        + ",\"t\":" + TS + "}";
                http("PUT", pp, me);
                if (g.isHost) {
                    String m = "{\"x\":" + g.mx + ",\"z\":" + g.mz + ",\"y\":" + g.myaw
                            + ",\"c\":" + (g.chasing ? 1 : 0) + ",\"a\":" + g.mAmp + ",\"t\":" + TS + "}";
                    http("PUT", "/rooms/" + room + "/m.json", m);
                }
                if (g.evPending) {
                    http("PUT", "/rooms/" + room + "/ev/" + g.myId + ".json",
                            "{\"ty\":" + g.evType + ",\"x\":" + g.evX + ",\"z\":" + g.evZ + ",\"y\":" + g.evY + ",\"t\":" + TS + "}");
                    g.evPending = false;
                }
                if (g.endReq) {
                    http("PUT", "/rooms/" + room + "/end.json", "{\"by\":\"" + g.myId + "\",\"t\":" + TS + "}");
                    g.endReq = false;
                }
                g.netWarn = false;
            } catch (Exception e) {
                g.netWarn = true;
            }
            sleep(90);
        }
    }

    void readLoop() {
        while (run) {
            try {
                String txt = http("GET", "/rooms/" + room + ".json", null).trim();
                if (!txt.equals("null")) parse(new JSONObject(txt));
                g.netWarn = false;
            } catch (Exception e) {
                g.netWarn = true;
            }
            sleep(90);
        }
    }

    void parse(JSONObject o) {
        JSONObject p = o.optJSONObject("p");
        long maxT = 0;
        if (p != null) {
            Iterator<String> it = p.keys();
            while (it.hasNext()) {
                JSONObject j = p.optJSONObject(it.next());
                if (j != null) maxT = Math.max(maxT, j.optLong("t", 0));
            }
        }
        String host = g.myId;
        int cnt = 1;
        Set<String> seen = new HashSet<String>();
        if (p != null) {
            Iterator<String> it = p.keys();
            while (it.hasNext()) {
                String id = it.next();
                if (id.equals(g.myId)) continue;
                JSONObject j = p.optJSONObject(id);
                if (j == null) continue;
                seen.add(id);
                Game.Remote r = g.remotes.get(id);
                if (r == null) { r = new Game.Remote(); g.remotes.put(id, r); }
                r.x = (float) j.optDouble("x", r.x);
                r.z = (float) j.optDouble("z", r.z);
                r.yaw = (float) j.optDouble("y", r.yaw);
                r.l = j.optInt("l", 0) == 1;
                r.s = j.optInt("s", 0) == 1;
                r.dead = j.optInt("d", 0) == 1;
                r.k = j.optInt("k", 0);
                r.fresh = (maxT - j.optLong("t", 0)) < 6000;
                if (r.fresh) {
                    cnt++;
                    if (id.compareTo(host) < 0) host = id;
                    g.addKeys(r.k);
                }
            }
        }
        for (String id : g.remotes.keySet()) if (!seen.contains(id)) g.remotes.remove(id);
        g.playerCount = cnt;
        g.isHost = host.equals(g.myId);
        JSONObject m = o.optJSONObject("m");
        if (m != null && !g.isHost) {
            g.netMx = (float) m.optDouble("x", 0);
            g.netMz = (float) m.optDouble("z", 0);
            g.netMy = (float) m.optDouble("y", 0);
            g.netChase = m.optInt("c", 0) == 1;
            g.netAmp = (float) m.optDouble("a", 0);
            g.netHasM = true;
        }
        JSONObject e = o.optJSONObject("end");
        long et = e != null ? e.optLong("t", 0) : -1;
        if (first) { endBase = et; first = false; }
        else if (e != null && et != endBase) g.ended = true;
        JSONObject ev = o.optJSONObject("ev");
        if (ev != null) {
            Iterator<String> it2 = ev.keys();
            while (it2.hasNext()) {
                String id = it2.next();
                JSONObject j = ev.optJSONObject(id);
                if (j == null) continue;
                long et2 = j.optLong("t", 0);
                Long prev = lastEv.get(id);
                if (prev == null || prev.longValue() != et2) {
                    lastEv.put(id, et2);
                    if (!firstEv && g.isHost)
                        g.applyEvent(j.optInt("ty", 0), (float) j.optDouble("x", 0), (float) j.optDouble("z", 0), (float) j.optDouble("y", 0));
                }
            }
        }
        firstEv = false;
    }
}
