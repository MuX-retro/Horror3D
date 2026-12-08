package com.mux.horror3d;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import java.util.Random;

/** Процедурный звук: дрон, ветер, сердцебиение, рык, скример, случайные страшные звуки. */
public class Snd extends Thread {
    volatile boolean running = true;
    volatile float danger;
    volatile boolean chase;
    volatile int evScare, evPick, evStep, evClick, evNotice, evBell, evFlash;

    @Override
    public void run() {
        try {
            loop();
        } catch (Throwable e) {
            // звук не должен ронять игру
        }
    }

    void loop() {
        final int SR = 22050;
        int min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack at = new AudioTrack(AudioManager.STREAM_MUSIC, SR, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8192), AudioTrack.MODE_STREAM);
        at.play();
        short[] buf = new short[512];
        Random r = new Random(7);
        double t = 0;
        final float dt = 1f / SR;
        float lp = 0, dang = 0, hb = 5f, scare = -1, pick = -1, step = -1, click = -1, notice = -1, bell = -1, flash = -1;
        float amb = -1, ambNext = 12f;
        int ambType = 0;
        int sS = 0, sP = 0, sT = 0, sC = 0, sN = 0, sB = 0, sF = 0;
        while (running) {
            if (evScare != sS) { sS = evScare; scare = 0; }
            if (evPick != sP) { sP = evPick; pick = 0; }
            if (evStep != sT) { sT = evStep; step = 0; }
            if (evClick != sC) { sC = evClick; click = 0; }
            if (evNotice != sN) { sN = evNotice; notice = 0; }
            if (evBell != sB) { sB = evBell; bell = 0; }
            if (evFlash != sF) { sF = evFlash; flash = 0; }
            boolean ch = chase;
            float dgt = danger;
            for (int i = 0; i < buf.length; i++) {
                t += dt;
                float n = r.nextFloat() * 2f - 1f;
                lp += (n - lp) * 0.015f;
                dang += (dgt - dang) * 0.0003f;
                float s = 0.14f * (float) Math.sin(6.2832 * 43 * t)
                        + 0.10f * (float) Math.sin(6.2832 * 45.3 * t)
                        + 0.04f * (float) Math.sin(6.2832 * 86.5 * t + Math.sin(t * 0.4) * 2)
                        + lp * (3.0f + 1.5f * (float) Math.sin(t * 0.23));
                float per = 1.15f - 0.65f * dang;
                hb += dt;
                if (hb > per) hb -= per;
                float hv = Math.min(1f, dang * 3f);
                if (hv > 0.02f) {
                    float a = hb < 0.16f ? (float) Math.exp(-hb * 30f) * (float) Math.sin(6.2832f * 55f * hb) : 0f;
                    float b2 = (hb > 0.22f && hb < 0.42f)
                            ? 0.7f * (float) Math.exp(-(hb - 0.22f) * 30f) * (float) Math.sin(6.2832f * 48f * (hb - 0.22f)) : 0f;
                    s += (a + b2) * 0.9f * hv;
                }
                if (ch) {
                    s += 0.12f * (float) Math.sin(6.2832 * (70 + 10 * Math.sin(t * 5)) * t) * (0.6f + 0.4f * (float) Math.sin(t * 9))
                            + n * 0.04f;
                }
                ambNext -= dt;
                if (ambNext <= 0 && amb < 0) { ambNext = 14f + r.nextFloat() * 22f; amb = 0; ambType = r.nextInt(3); }
                if (amb >= 0) {
                    amb += dt;
                    if (ambType == 0) {
                        if (amb > 1.0f) amb = -1;
                        else {
                            float tau = amb % 0.35f;
                            if (amb < 0.9f && tau < 0.2f)
                                s += (float) Math.exp(-tau * 35f) * (0.5f * (float) Math.sin(6.2832f * 85f * tau) + 0.1f * n);
                        }
                    } else if (ambType == 1) {
                        if (amb > 2.2f) amb = -1;
                        else {
                            float env = (float) Math.sin(3.1416f * amb / 2.2f) * (0.6f + 0.4f * (float) Math.sin(amb * 17f));
                            s += 0.35f * (n - lp * 6f) * env * 0.35f;
                        }
                    } else {
                        if (amb > 1.6f) amb = -1;
                        else s += (float) Math.exp(-amb * 1.2f) * (0.12f * (float) Math.sin(6.2832f * (520f + 260f * (float) Math.sin(amb * 9f)) * amb) + 0.03f * n);
                    }
                }
                if (scare >= 0) {
                    scare += dt;
                    if (scare > 2.4f) scare = -1;
                    else {
                        float e = (float) Math.exp(-scare * 1.1f);
                        float f = 700f + 900f * scare + 300f * (float) Math.sin(scare * 40f);
                        s += e * (0.45f * (float) Math.sin(6.2832f * f * scare) + 0.55f * n
                                + 0.35f * (float) Math.sin(6.2832f * 90f * scare));
                    }
                }
                if (notice >= 0) {
                    notice += dt;
                    if (notice > 0.9f) notice = -1;
                    else {
                        float e = (float) Math.exp(-notice * 2.5f);
                        s += e * (0.25f * (float) Math.sin(6.2832f * (260f + 400f * notice) * notice) + 0.25f * n);
                    }
                }
                if (pick >= 0) {
                    pick += dt;
                    if (pick > 0.8f) pick = -1;
                    else s += (float) Math.exp(-pick * 6f) * 0.25f
                            * ((float) Math.sin(6.2832f * 880f * pick) + 0.6f * (float) Math.sin(6.2832f * 1320f * pick));
                }
                if (bell >= 0) {
                    bell += dt;
                    if (bell > 1.6f) bell = -1;
                    else s += (float) Math.exp(-bell * 3f) * 0.3f
                            * ((float) Math.sin(6.2832f * 1400f * bell) + 0.5f * (float) Math.sin(6.2832f * 2100f * bell));
                }
                if (flash >= 0) {
                    flash += dt;
                    if (flash > 0.4f) flash = -1;
                    else s += (float) Math.exp(-flash * 10f) * (0.5f * n + 0.4f * (float) Math.sin(6.2832f * 3000f * flash));
                }
                if (step >= 0) {
                    step += dt;
                    if (step > 0.15f) step = -1;
                    else s += (float) Math.exp(-step * 40f) * (0.5f * (float) Math.sin(6.2832f * 60f * step) + 0.15f * n);
                }
                if (click >= 0) {
                    click += dt;
                    if (click > 0.05f) click = -1;
                    else s += 0.3f * n * (float) Math.exp(-click * 80f);
                }
                buf[i] = (short) (Math.tanh(s * 1.2f) * 30000);
            }
            at.write(buf, 0, buf.length);
        }
        try {
            at.stop();
            at.release();
        } catch (Throwable e) {
        }
    }
}
