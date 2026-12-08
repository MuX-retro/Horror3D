package com.mux.horror3d;

import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameRenderer implements GLSurfaceView.Renderer {
    static final String VS =
            "uniform mat4 uMVP;uniform mat4 uModel;"
            + "attribute vec3 aPos;attribute vec3 aNor;attribute vec2 aUV;"
            + "varying vec3 vW;varying vec3 vN;varying vec2 vUV;"
            + "void main(){vec4 w=uModel*vec4(aPos,1.0);vW=w.xyz;vN=mat3(uModel)*aNor;vUV=aUV;"
            + "gl_Position=uMVP*vec4(aPos,1.0);}";

    static final String FS =
            "precision mediump float;"
            + "varying vec3 vW;varying vec3 vN;varying vec2 vUV;"
            + "uniform sampler2D uTex;"
            + "uniform vec3 uCam;uniform vec3 uDir;uniform vec3 uTint;uniform vec3 uEye;"
            + "uniform float uLight;uniform float uEmis;uniform float uSpec;uniform float uAmb;uniform float uEyeI;"
            + "void main(){"
            + "vec3 alb=texture2D(uTex,vUV).rgb*uTint;"
            + "vec3 N=normalize(vN);"
            + "vec3 Lv=uCam-vW;float d=length(Lv);vec3 L=Lv/max(d,0.001);"
            + "float cd=dot(-L,uDir);"
            + "float spot=smoothstep(0.80,0.95,cd);"
            + "float att=1.0/(1.0+0.08*d+0.045*d*d);"
            + "float nl=max(dot(N,L),0.0);"
            + "float fl=uLight*spot*att;"
            + "vec3 lc=vec3(1.0,0.91,0.74)*fl*(0.30+1.6*nl);"
            + "float halo=0.30/(1.0+d*d*1.2);"
            + "lc+=vec3(0.75,0.82,1.0)*halo*(0.35+0.65*nl)*0.5;"
            + "vec3 el=uEye-vW;float ed=max(length(el),0.001);"
            + "float elig=uEyeI*max(dot(N,el/ed),0.0)/(1.0+ed*ed*0.5);"
            + "lc+=vec3(0.75,0.82,1.0)*elig*0.45;"
            + "vec3 col=alb*(lc+vec3(uAmb));"
            + "col+=vec3(pow(nl,30.0)*uSpec*fl*2.5);"
            + "col+=alb*uEmis;"
            + "col=pow(col,vec3(0.88));"
            + "gl_FragColor=vec4(col,1.0);}";

    static final String OVS =
            "attribute vec2 aP;varying vec2 vP;void main(){vP=aP*0.5+0.5;gl_Position=vec4(aP,0.0,1.0);}";

    static final String OFS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"
            + "varying vec2 vP;uniform float uT;uniform float uVig;uniform float uRed;uniform float uFade;"
            + "float h(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}"
            + "void main(){"
            + "float r=length(vP-0.5)*1.4142;"
            + "float edge=smoothstep(0.30,1.0,r);"
            + "float f=floor(uT*30.0);"
            + "float n=h(gl_FragCoord.xy+vec2(f*17.0,f*5.0));"
            + "float a=clamp(edge*uVig*0.9+uFade,0.0,1.0);"
            + "vec3 col=(vec3(n*0.05)+vec3(0.6,0.0,0.0)*uRed*edge)*(1.0-a);"
            + "gl_FragColor=vec4(col,a);}";

    final Game g;
    int prog, aPos, aNor, aUV, uMVP, uModel, uTex, uCam, uDir, uTint, uEye, uLight, uEmis, uSpec, uAmb, uEyeI;
    int oprog, oaP, ouT, ouVig, ouRed, ouFade;
    final FloatBuffer quad;

    int[] texWall = new int[3];
    int[] texFloor = new int[2];
    int texCeil, texDoor, texSign, texCloth, texWhite;
    Mesh[] lvlWall = new Mesh[3];
    Mesh[] lvlFloor = new Mesh[2];
    Mesh lvlCeil, doorM, signM, keyM, batM, beamM, flashM, rag;
    Mesh menuFloor, menuBack, menuL, menuR, menuCeil;
    Mesh torso, shoulders, pelvis, neck, head, mouth, teethUp, teethLow, eyeM, upArm, foreArm, hand, thigh, shin, foot, ball, eyeSm;
    int builtLevel = -1;
    int sw = 1, sh = 1;
    long last = 0;

    final float[] proj = new float[16], view = new float[16], vp = new float[16], mvp = new float[16], ident = new float[16];
    final float[] tmp = new float[16];
    final float[][] stack = new float[16][16];
    int sp = 0;
    final ArrayList<float[]> beams = new ArrayList<float[]>();
    final float[] handPos = {-1.0f, 1.0f, 0.9f};
    final float[] handDir = {0.1f, -0.5f, 0.85f};

    public GameRenderer(Game g) {
        this.g = g;
        quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(new float[]{-1, -1, 1, -1, -1, 1, 1, 1});
        quad.position(0);
        Matrix.setIdentityM(ident, 0);
        Matrix.setIdentityM(stack[0], 0);
    }

    static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("shader: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    static int program(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        return p;
    }

    static int upload(Bitmap b) {
        int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        b.recycle();
        return id[0];
    }

    @Override
    public void onSurfaceCreated(GL10 gl10, EGLConfig cfg) {
        prog = program(VS, FS);
        aPos = GLES20.glGetAttribLocation(prog, "aPos");
        aNor = GLES20.glGetAttribLocation(prog, "aNor");
        aUV = GLES20.glGetAttribLocation(prog, "aUV");
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP");
        uModel = GLES20.glGetUniformLocation(prog, "uModel");
        uTex = GLES20.glGetUniformLocation(prog, "uTex");
        uCam = GLES20.glGetUniformLocation(prog, "uCam");
        uDir = GLES20.glGetUniformLocation(prog, "uDir");
        uTint = GLES20.glGetUniformLocation(prog, "uTint");
        uEye = GLES20.glGetUniformLocation(prog, "uEye");
        uLight = GLES20.glGetUniformLocation(prog, "uLight");
        uEmis = GLES20.glGetUniformLocation(prog, "uEmis");
        uSpec = GLES20.glGetUniformLocation(prog, "uSpec");
        uAmb = GLES20.glGetUniformLocation(prog, "uAmb");
        uEyeI = GLES20.glGetUniformLocation(prog, "uEyeI");
        oprog = program(OVS, OFS);
        oaP = GLES20.glGetAttribLocation(oprog, "aP");
        ouT = GLES20.glGetUniformLocation(oprog, "uT");
        ouVig = GLES20.glGetUniformLocation(oprog, "uVig");
        ouRed = GLES20.glGetUniformLocation(oprog, "uRed");
        ouFade = GLES20.glGetUniformLocation(oprog, "uFade");

        g.loadP = 0.02f;
        for (int i = 0; i < 3; i++) {
            g.loadStep = "Стены " + (i + 1) + "/3";
            texWall[i] = upload(Tex.wallL(i));
            g.loadP = 0.05f + 0.13f * (i + 1);
        }
        for (int i = 0; i < 2; i++) {
            g.loadStep = "Ковёр " + (i + 1) + "/2";
            texFloor[i] = upload(Tex.floorL(i));
            g.loadP = 0.50f + 0.15f * (i + 1);
        }
        g.loadStep = "Потолок и дверь";
        texCeil = upload(Tex.ceilL());
        texDoor = upload(Tex.door());
        texSign = upload(Tex.sign());
        texCloth = upload(Tex.cloth());
        g.loadP = 0.9f;
        Bitmap w = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        w.setPixel(0, 0, 0xFFFFFFFF);
        texWhite = upload(w);

        g.loadStep = "Модели";
        buildStatic();
        buildMonster();
        buildMenuRoom();
        g.loadP = 1f;
        builtLevel = -1;
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        g.ready = true;
    }

    @Override
    public void onSurfaceChanged(GL10 gl10, int w, int h) {
        sw = w;
        sh = h;
        GLES20.glViewport(0, 0, w, h);
    }

    // ---------- меши ----------
    void buildStatic() {
        MB d = new MB();
        float zc = Game.DOORZ, xd = Game.DOORX - 0.02f;
        d.quad(xd, 2.3f, zc - 0.7f, xd, 2.3f, zc + 0.7f, xd, 0f, zc + 0.7f, xd, 0f, zc - 0.7f, -1, 0, 0, 0, 0, 1, 1);
        doorM = d.build();
        MB s = new MB();
        s.quad(xd, 2.85f, zc - 0.6f, xd, 2.85f, zc + 0.6f, xd, 2.4f, zc + 0.6f, xd, 2.4f, zc - 0.6f, -1, 0, 0, 0, 0, 1, 1);
        signM = s.build();

        MB k = new MB();
        float ks = 1.5f;
        for (int i = 0; i < 12; i++) {
            float a0 = (float) (2 * Math.PI * i / 12), a1 = (float) (2 * Math.PI * (i + 1) / 12);
            k.taper(0.09f * ks * (float) Math.cos(a0), 0.2f * ks + 0.09f * ks * (float) Math.sin(a0), 0,
                    0.09f * ks * (float) Math.cos(a1), 0.2f * ks + 0.09f * ks * (float) Math.sin(a1), 0,
                    0.014f * ks, 0.014f * ks, 5, 1, 1);
        }
        k.taper(0, 0.11f * ks, 0, 0, -0.2f * ks, 0, 0.02f * ks, 0.02f * ks, 6, 1, 1);
        k.taper(0, -0.2f * ks, 0, 0.07f * ks, -0.2f * ks, 0, 0.02f * ks, 0.02f * ks, 6, 1, 1);
        k.taper(0, -0.12f * ks, 0, 0.055f * ks, -0.12f * ks, 0, 0.02f * ks, 0.02f * ks, 6, 1, 1);
        keyM = k.build();

        MB b = new MB();
        b.taper(0, 0, 0, 0, 0.3f, 0, 0.085f, 0.085f, 12, 2, 1);
        b.taper(0, 0.3f, 0, 0, 0.36f, 0, 0.035f, 0.035f, 10, 1, 1);
        batM = b.build();

        MB bm = new MB();
        bm.taper(0, -0.05f, 0, 0, -6f, 0, 0.04f, 1.6f, 14, 1, 1);
        beamM = bm.build();
        MB fm = new MB();
        fm.taper(0, 0.06f, 0, 0, -0.30f, 0, 0.034f, 0.05f, 10, 1, 1);
        flashM = fm.build();
    }

    void buildMenuRoom() {
        MB m = new MB();
        m.quad(-6, 0, -6, 4, 0, -6, 4, 0, 6, -6, 0, 6, 0, 1, 0, 0, 0, 3.3f, 4f);
        menuFloor = m.build();
        m = new MB();
        m.quad(-6, 3, -6, 4, 3, -6, 4, 0, -6, -6, 0, -6, 0, 0, 1, 0, 0, 3.3f, 1f);
        menuBack = m.build();
        m = new MB();
        m.quad(-6, 3, -6, -6, 3, 6, -6, 0, 6, -6, 0, -6, 1, 0, 0, 0, 0, 4f, 1f);
        menuL = m.build();
        m = new MB();
        m.quad(4, 3, -6, 4, 3, 6, 4, 0, 6, 4, 0, -6, -1, 0, 0, 0, 0, 4f, 1f);
        menuR = m.build();
        m = new MB();
        m.quad(-6, 3, -6, 4, 3, -6, 4, 3, 6, -6, 3, 6, 0, -1, 0, 0, 0, 3.3f, 4f);
        menuCeil = m.build();
    }

    void buildLevel() {
        MB[] wm = {new MB(), new MB(), new MB()};
        MB[] fm = {new MB(), new MB()};
        MB cm = new MB();
        float C = Game.C, H = Game.WH;
        for (int z = 0; z < Game.N; z++) {
            for (int x = 0; x < Game.N; x++) {
                if (g.wall[z][x]) continue;
                float x0 = x * C, x1 = x0 + C, z0 = z * C, z1 = z0 + C;
                fm[Tex.hash(x, z, 11) < 0.18f ? 1 : 0].quad(x0, 0, z0, x1, 0, z0, x1, 0, z1, x0, 0, z1, 0, 1, 0, 0, 0, 1, 1);
                cm.quad(x0, H, z0, x1, H, z0, x1, H, z1, x0, H, z1, 0, -1, 0, 0, 0, 1, 1);
                if (x > 0 && g.wall[z][x - 1])
                    wm[pick(x, z, 0)].quad(x0, H, z0, x0, H, z1, x0, 0, z1, x0, 0, z0, 1, 0, 0, 0, 0, 1, 1);
                if (x < Game.N - 1 && g.wall[z][x + 1])
                    wm[pick(x, z, 1)].quad(x1, H, z0, x1, H, z1, x1, 0, z1, x1, 0, z0, -1, 0, 0, 0, 0, 1, 1);
                if (z > 0 && g.wall[z - 1][x])
                    wm[pick(x, z, 2)].quad(x0, H, z0, x1, H, z0, x1, 0, z0, x0, 0, z0, 0, 0, 1, 0, 0, 1, 1);
                if (z < Game.N - 1 && g.wall[z + 1][x])
                    wm[pick(x, z, 3)].quad(x0, H, z1, x1, H, z1, x1, 0, z1, x0, 0, z1, 0, 0, -1, 0, 0, 1, 1);
            }
        }
        for (int i = 0; i < 3; i++) lvlWall[i] = wm[i].build();
        for (int i = 0; i < 2; i++) lvlFloor[i] = fm[i].build();
        lvlCeil = cm.build();
    }

    int pick(int x, int z, int f) {
        float h = Tex.hash(x, z, f + 3);
        return h < 0.72f ? 0 : (h < 0.87f ? 1 : 2);
    }

    /** Чёрный силуэт с тонкими конечностями и маленькими белыми глазами. */
    void buildMonster() {
        MB m;
        m = new MB(); m.ellipsoid(0, 0.55f, 0, 0.21f, 0.58f, 0.14f, 18, 14, 1, 1); torso = m.build();
        m = new MB(); m.ellipsoid(0, 1.02f, 0, 0.36f, 0.12f, 0.13f, 18, 10, 1, 1); shoulders = m.build();
        m = new MB(); m.ellipsoid(0, 0, 0, 0.16f, 0.14f, 0.11f, 12, 8, 1, 1); pelvis = m.build();
        m = new MB(); m.taper(0, -0.30f, 0.05f, 0, 0.12f, -0.05f, 0.06f, 0.045f, 8, 1, 1); neck = m.build();
        m = new MB(); m.ellipsoid(0, 0.28f, -0.05f, 0.12f, 0.31f, 0.14f, 18, 14, 1, 1); head = m.build();
        m = new MB(); m.ellipsoid(0, 0.10f, -0.15f, 0.085f, 0.065f, 0.04f, 10, 8, 1, 1); mouth = m.build();
        m = new MB();
        for (int i = 0; i < 9; i++) {
            float x = -0.07f + 0.0175f * i;
            m.taper(x, 0.145f, -0.19f + 5f * x * x, x, 0.145f - (0.03f + 0.04f * Tex.hash(i, 3, 7)), -0.195f + 5f * x * x, 0.009f, 0.002f, 5, 1, 1);
        }
        teethUp = m.build();
        m = new MB();
        for (int i = 0; i < 8; i++) {
            float x = -0.062f + 0.0177f * i;
            m.taper(x, 0.06f, -0.19f + 5f * x * x, x, 0.06f + (0.03f + 0.05f * Tex.hash(i, 5, 7)), -0.19f + 5f * x * x, 0.009f, 0.002f, 5, 1, 1);
        }
        teethLow = m.build();
        m = new MB(); m.ellipsoid(0, 0, 0, 0.036f, 0.013f, 0.012f, 10, 6, 1, 1); eyeM = m.build();
        m = new MB(); m.ellipsoid(0, 0, 0, 0.024f, 0.028f, 0.022f, 8, 6, 1, 1); eyeSm = m.build();
        m = new MB(); m.taper(0, 0, 0, 0, -0.9f, 0, 0.05f, 0.036f, 8, 1, 1); upArm = m.build();
        m = new MB(); m.taper(0, 0, 0, 0, -1.0f, 0, 0.036f, 0.028f, 8, 1, 1); foreArm = m.build();
        m = new MB();
        m.ellipsoid(0, -0.06f, 0, 0.035f, 0.07f, 0.02f, 8, 6, 1, 1);
        float[] xs = {-0.03f, -0.015f, 0f, 0.015f, 0.03f};
        for (float x : xs) {
            m.taper(x, -0.11f, 0, x * 1.4f, -0.30f, -0.03f, 0.008f, 0.006f, 4, 1, 1);
            m.taper(x * 1.4f, -0.30f, -0.03f, x * 1.9f, -0.48f, -0.09f, 0.006f, 0.002f, 4, 1, 1);
        }
        hand = m.build();
        m = new MB(); m.taper(0, 0, 0, 0, -0.62f, 0, 0.075f, 0.05f, 8, 1, 1); thigh = m.build();
        m = new MB(); m.taper(0, 0, 0, 0, -0.68f, 0, 0.048f, 0.03f, 8, 1, 1); shin = m.build();
        m = new MB();
        m.ellipsoid(0, -0.02f, -0.07f, 0.045f, 0.025f, 0.11f, 8, 6, 1, 1);
        foot = m.build();
        m = new MB(); m.ellipsoid(0, 0, 0, 0.075f, 0.075f, 0.075f, 10, 8, 1, 1); ball = m.build();
        m = new MB(); m.quad(-0.05f, 0, 0, 0.05f, 0, 0, 0.035f, -0.6f, 0, -0.035f, -0.6f, 0, 0, 0, 1, 0, 0, 1, 1); rag = m.build();
    }

    // ---------- рисование ----------
    void push() { System.arraycopy(stack[sp], 0, stack[sp + 1], 0, 16); sp++; }
    void pop() { sp--; }
    void tr(float x, float y, float z) { Matrix.translateM(stack[sp], 0, x, y, z); }
    void ro(float a, float x, float y, float z) { Matrix.rotateM(stack[sp], 0, a, x, y, z); }
    void sc(float x, float y, float z) { Matrix.scaleM(stack[sp], 0, x, y, z); }

    void draw(Mesh m, int tex, float[] model, float r, float gg, float b, float emis, float spec) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
        GLES20.glUniform3f(uTint, r, gg, b);
        GLES20.glUniform1f(uEmis, emis);
        GLES20.glUniform1f(uSpec, spec);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        m.vb.position(0);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 32, m.vb);
        m.vb.position(3);
        GLES20.glVertexAttribPointer(aNor, 3, GLES20.GL_FLOAT, false, 32, m.vb);
        m.vb.position(6);
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, m.vb);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.count);
    }

    void blk(Mesh m) { draw(m, texWhite, stack[sp], 0.018f, 0.018f, 0.024f, 0f, 0f); }

    /** Чёрный монстр-силуэт. */
    void drawMonsterAt(float t, float x, float z, float yaw, float ph, float amp, float chase, boolean atk, float scale, boolean stunned) {
        float s = (float) Math.sin(ph);
        float bob = Math.abs(s) * 0.05f * amp;
        float lean = -(8f + 14f * chase + (atk ? 12f : 0f));
        float breath = 1.5f * (float) Math.sin(t * 1.6f);
        int tj = (int) (t * 10f);
        float j1 = Tex.hash(tj, 1, 9) - 0.5f, j2 = Tex.hash(tj, 2, 9) - 0.5f, j3 = Tex.hash(tj, 3, 9) - 0.5f;
        float jit = atk ? 3.5f : (0.5f + chase);
        sp = 0;
        Matrix.setIdentityM(stack[0], 0);
        tr(x, 0, z);
        ro(-(float) Math.toDegrees(yaw), 0, 1, 0);
        sc(scale, scale, scale);
        push();
        tr(0, 1.15f + bob, 0);
        blk(pelvis);
        for (int side = -1; side <= 1; side += 2) {
            float off = side > 0 ? 0f : (float) Math.PI;
            float ls = (float) Math.sin(ph + off), lc = (float) Math.cos(ph + off);
            float A = 16f + 34f * amp * ls;
            float K = 36f + 34f * amp * Math.max(0f, lc);
            push();
            tr(side * 0.12f, 0, 0);
            ro(A, 1, 0, 0);
            blk(thigh);
            tr(0, -0.62f, 0);
            blk(ball);
            ro(-K, 1, 0, 0);
            blk(shin);
            tr(0, -0.68f, 0);
            ro(-(A - K), 1, 0, 0);
            blk(foot);
            pop();
        }
        push();
        ro(lean + breath, 1, 0, 0);
        blk(torso);
        blk(shoulders);
        for (int side = -1; side <= 1; side += 2) {
            float as = (float) Math.sin(ph + (side > 0 ? Math.PI : 0.0));
            float A = 4f + 18f * amp * as + chase * 55f;
            if (atk) A = 105f + 12f * (float) Math.sin(t * 25f);
            float B = 10f + 20f * amp * Math.max(0f, as) + chase * 15f;
            push();
            tr(side * 0.36f, 1.0f, 0);
            ro(A, 1, 0, 0);
            ro(side * (8f + 10f * chase), 0, 0, 1);
            blk(ball);
            blk(upArm);
            tr(0, -0.9f, 0);
            blk(ball);
            ro(B, 1, 0, 0);
            blk(foreArm);
            tr(0, -1.0f, 0);
            blk(hand);
            pop();
        }
        push();
        tr(0, 0.98f, -0.04f);
        ro(-lean * 0.5f + 9f * jit * j1, 1, 0, 0);
        ro(16f * jit * j2, 0, 1, 0);
        ro(8f * jit * j3, 0, 0, 1);
        blk(neck);
        blk(head);
        float eb = stunned ? 0.5f + 0.5f * (float) Math.sin(t * 40f) : 2.6f;
        for (int side = -1; side <= 1; side += 2) {
            push();
            tr(side * 0.052f, 0.355f, -0.172f);
            ro(side * 18f, 0, 0, 1);
            draw(eyeM, texWhite, stack[sp], 1f, 1f, 1f, eb, 0f);
            pop();
        }
        if (atk) {
            push();
            ro((float) (-6f), 1, 0, 0);
            draw(mouth, texWhite, stack[sp], 0.28f, 0.01f, 0.01f, 0f, 0f);
            draw(teethUp, texWhite, stack[sp], 1f, 1f, 0.92f, 0.8f, 0f);
            push();
            tr(0, 0.07f, -0.04f);
            ro(-(55f + 12f * (float) Math.sin(t * 30f)), 1, 0, 0);
            draw(teethLow, texWhite, stack[sp], 1f, 1f, 0.92f, 0.8f, 0f);
            pop();
            pop();
        }
        pop();
        pop();
        pop();
    }

    /** Человек с фонариком. */
    void drawCharacterAt(float t, float x, float z, float yaw, float ph, float amp, boolean flashOn, float armA, boolean useBeam) {
        float sw2 = (float) Math.sin(ph) * amp;
        float br = 0.012f * (float) Math.sin(t * 2f);
        sp = 0;
        Matrix.setIdentityM(stack[0], 0);
        tr(x, 0, z);
        ro(-(float) Math.toDegrees(yaw), 0, 1, 0);
        for (int side = -1; side <= 1; side += 2) {
            push();
            tr(side * 0.12f, 0.93f, 0);
            ro(side * sw2 * 30f, 1, 0, 0);
            sc(0.7f, 0.7f, 0.7f);
            draw(thigh, texCloth, stack[sp], 0.16f, 0.20f, 0.34f, 0f, 0.05f);
            tr(0, -0.62f, 0);
            draw(shin, texCloth, stack[sp], 0.16f, 0.20f, 0.34f, 0f, 0.05f);
            tr(0, -0.68f, 0);
            draw(foot, texCloth, stack[sp], 0.10f, 0.08f, 0.07f, 0f, 0.1f);
            pop();
        }
        push();
        tr(0, 0.93f + br, 0);
        sc(0.7f, 0.7f, 0.7f);
        draw(torso, texCloth, stack[sp], 0.62f, 0.26f, 0.22f, 0f, 0.05f);
        pop();
        for (int side = -1; side <= 1; side += 2) {
            boolean right = side > 0;
            float A = right ? armA : 6f - sw2 * 30f;
            float B = right ? 12f : 10f;
            push();
            tr(side * 0.25f, 1.52f + br, 0);
            ro(A, 1, 0, 0);
            ro(side * 4f, 0, 0, 1);
            sc(0.7f, 0.7f, 0.7f);
            draw(upArm, texCloth, stack[sp], 0.62f, 0.26f, 0.22f, 0f, 0.05f);
            tr(0, -0.9f, 0);
            ro(B, 1, 0, 0);
            draw(foreArm, texCloth, stack[sp], 0.62f, 0.26f, 0.22f, 0f, 0.05f);
            tr(0, -1.0f, 0);
            draw(ball, texWhite, stack[sp], 0.92f, 0.70f, 0.56f, 0f, 0.1f);
            if (right) {
                float[] m = stack[sp];
                float dx = -m[4], dy = -m[5], dz = -m[6];
                float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                handDir[0] = dx / dl; handDir[1] = dy / dl; handDir[2] = dz / dl;
                handPos[0] = m[12] + handDir[0] * 0.35f; handPos[1] = m[13] + handDir[1] * 0.35f; handPos[2] = m[14] + handDir[2] * 0.35f;
                push();
                tr(0, -0.02f, 0);
                draw(flashM, texWhite, stack[sp], 0.35f, 0.35f, 0.38f, 0f, 0.3f);
                tr(0, -0.32f, 0);
                draw(ball, texWhite, stack[sp], 1f, 0.92f, 0.65f, flashOn ? 1.6f : 0.1f, 0f);
                if (flashOn && useBeam) {
                    float[] bm = new float[16];
                    System.arraycopy(stack[sp], 0, bm, 0, 16);
                    beams.add(bm);
                }
                pop();
            }
            pop();
        }
        push();
        tr(0, 1.86f + br, 0);
        ro(12f * (float) Math.sin(t * 0.7f), 0, 1, 0);
        push();
        sc(2.2f, 2.7f, 2.3f);
        draw(ball, texWhite, stack[sp], 0.92f, 0.70f, 0.56f, 0f, 0.1f);
        pop();
        push();
        tr(0, 0.07f, 0.02f);
        sc(2.35f, 1.8f, 2.45f);
        draw(ball, texWhite, stack[sp], 0.14f, 0.09f, 0.06f, 0f, 0.1f);
        pop();
        for (int side = -1; side <= 1; side += 2) {
            push();
            tr(side * 0.06f, 0.02f, -0.158f);
            draw(eyeSm, texWhite, stack[sp], 1f, 1f, 1f, 0.15f, 0f);
            tr(0, 0, -0.012f);
            sc(0.5f, 0.5f, 0.5f);
            draw(eyeSm, texWhite, stack[sp], 0.02f, 0.02f, 0.02f, 0f, 0f);
            pop();
        }
        push();
        tr(0, -0.05f, -0.17f);
        sc(0.5f, 0.5f, 0.5f);
        draw(ball, texWhite, stack[sp], 0.92f, 0.66f, 0.52f, 0f, 0.1f);
        pop();
        push();
        tr(0, -0.11f, -0.155f);
        sc(1.6f, 0.35f, 0.5f);
        draw(eyeSm, texWhite, stack[sp], 0.35f, 0.07f, 0.07f, 0f, 0f);
        pop();
        pop();
    }

    void drawBeams() {
        if (beams.isEmpty()) return;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uLight, 0f);
        GLES20.glUniform1f(uAmb, 0f);
        GLES20.glUniform1f(uEyeI, 0f);
        for (float[] bm : beams) draw(beamM, texWhite, bm, 0.085f, 0.075f, 0.05f, 1f, 0f);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        beams.clear();
    }

    @Override
    public void onDrawFrame(GL10 gl10) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        g.update(dt);
        GLES20.glClearColor(0, 0, 0, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        int st = g.state;
        float t = g.t;
        if (g.ready && st == 0) {
            drawMenuScene(t);
        } else if (st > 0 && g.levelId > 0) {
            if (builtLevel != g.levelId) { buildLevel(); builtLevel = g.levelId; }
            drawScene(t);
        }
        drawOverlay(st, t);
    }

    void beginScene() {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glUseProgram(prog);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aNor);
        GLES20.glEnableVertexAttribArray(aUV);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glUniform1i(uTex, 0);
        beams.clear();
    }

    void drawMenuScene(float t) {
        beginScene();
        float ex = 0.25f + 0.35f * (float) Math.sin(t * 0.25f), ey = 1.3f + 0.05f * (float) Math.sin(t * 0.4f), ez = 3.3f;
        Matrix.setLookAtM(view, 0, ex, ey, ez, -1.35f, 1.45f, -0.6f, 0, 1, 0);
        Matrix.perspectiveM(proj, 0, 60f, (float) sw / sh, 0.1f, 40f);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
        float fl = Tex.hash((int) (t * 12f), 1, 5) < 0.10f ? 0.25f : 1f;
        GLES20.glUniform3f(uCam, handPos[0], handPos[1], handPos[2]);
        GLES20.glUniform3f(uDir, handDir[0], handDir[1], handDir[2]);
        GLES20.glUniform1f(uLight, fl);
        GLES20.glUniform1f(uAmb, 0.20f);
        GLES20.glUniform3f(uEye, -1.65f, 2.55f, -2.1f);
        GLES20.glUniform1f(uEyeI, 1f);
        draw(menuFloor, texFloor[0], ident, 1, 1, 1, 0f, 0.1f);
        draw(menuBack, texWall[0], ident, 1, 1, 1, 0f, 0.05f);
        draw(menuL, texWall[1], ident, 1, 1, 1, 0f, 0.05f);
        draw(menuR, texWall[0], ident, 1, 1, 1, 0f, 0.05f);
        draw(menuCeil, texCeil, ident, 1, 1, 1, 0f, 0f);
        float breathe = 0.5f + 0.5f * (float) Math.sin(t * 0.8f);
        drawMonsterAt(t, -1.65f, -2.3f, (float) Math.PI + 0.12f, 0f, 0f, 0.35f + 0.25f * breathe, false, 1.12f, false);
        drawCharacterAt(t, -1.25f, 0.5f, (float) Math.PI - 0.3f, 0f, 0f, fl > 0.5f, 55f, true);
        drawBeams();
    }

    void drawScene(float t) {
        beginScene();
        float shake = g.state == 2 ? 0.05f : g.danger * 0.012f;
        float ex = g.px + shake * (float) Math.sin(t * 53f);
        float ey = g.eyeH + shake * (float) Math.sin(t * 61f);
        float ez = g.pz + shake * (float) Math.cos(t * 47f);
        float cy = (float) Math.cos(g.pitch), sy = (float) Math.sin(g.pitch);
        float fx = (float) Math.sin(g.yaw) * cy, fy = sy, fz = -(float) Math.cos(g.yaw) * cy;
        Matrix.setLookAtM(view, 0, ex, ey, ez, ex + fx, ey + fy, ez + fz, 0, 1, 0);
        Matrix.perspectiveM(proj, 0, 72f, (float) sw / sh, 0.08f, 60f);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        float fcy = (float) Math.cos(g.fpitch);
        GLES20.glUniform3f(uCam, ex, ey, ez);
        GLES20.glUniform3f(uDir, (float) Math.sin(g.fyaw) * fcy, (float) Math.sin(g.fpitch), -(float) Math.cos(g.fyaw) * fcy);
        GLES20.glUniform1f(uLight, g.lightI);
        GLES20.glUniform1f(uAmb, 0.045f);
        float dm = (float) Math.hypot(g.px - g.mx, g.pz - g.mz);
        GLES20.glUniform3f(uEye, g.mx + (float) Math.sin(g.myaw) * 0.3f, 2.3f, g.mz - (float) Math.cos(g.myaw) * 0.3f);
        GLES20.glUniform1f(uEyeI, dm < 14f ? 1f : 0f);

        for (int i = 0; i < 3; i++) draw(lvlWall[i], texWall[i], ident, 1, 1, 1, 0f, 0.05f);
        for (int i = 0; i < 2; i++) draw(lvlFloor[i], texFloor[i], ident, 1, 1, 1, 0f, 0.12f);
        draw(lvlCeil, texCeil, ident, 1, 1, 1, 0f, 0.0f);
        boolean open = g.keysGot >= Game.KEYS;
        draw(doorM, texDoor, ident, open ? 0.7f : 1f, 1f, open ? 0.7f : 1f, 0f, 0.2f);
        draw(signM, texSign, ident, open ? 0.2f : 1f, open ? 1f : 0.1f, open ? 0.3f : 0.05f, 1.1f, 0f);

        for (int i = 0; i < g.keys.size(); i++) {
            float[] k = g.keys.get(i);
            Matrix.setIdentityM(tmp, 0);
            Matrix.translateM(tmp, 0, k[0], 0.9f + 0.1f * (float) Math.sin(t * 2f + i), k[1]);
            Matrix.rotateM(tmp, 0, t * 90f, 0, 1, 0);
            draw(keyM, texWhite, tmp, 1f, 0.82f, 0.2f, 0.9f, 0.3f);
        }
        for (int i = 0; i < g.bats.size(); i++) {
            float[] b = g.bats.get(i);
            int ty = (int) b[2];
            Matrix.setIdentityM(tmp, 0);
            Matrix.translateM(tmp, 0, b[0], 0.55f + 0.06f * (float) Math.sin(t * 2f + i), b[1]);
            Matrix.rotateM(tmp, 0, t * 60f, 0, 1, 0);
            if (ty == 0) draw(batM, texWhite, tmp, 0.3f, 1f, 0.4f, 0.8f, 0.3f);
            else {
                Matrix.translateM(tmp, 0, 0, 0.15f, 0);
                Matrix.scaleM(tmp, 0, 2.2f, 2.2f, 2.2f);
                if (ty == 1) draw(ball, texWhite, tmp, 1f, 0.8f, 0.2f, 0.7f, 0.3f);
                else draw(ball, texWhite, tmp, 0.75f, 0.9f, 1f, 0.9f, 0.3f);
            }
        }
        drawMonsterAt(t, g.mx, g.mz, g.myaw, g.mphase, g.mAmp, g.chasing ? 1f : 0f, g.state == 2, 1f, g.stunT > 0);
        if (g.online) {
            for (Game.Remote r : g.remotes.values()) {
                if (!r.fresh || r.dead || !r.init) continue;
                drawCharacterAt(t, r.cx, r.cz, r.cyaw, r.phase, r.amp, r.l, 8f, true);
            }
        }
        drawBeams();
    }

    void drawOverlay(int st, float t) {
        float vig = 0.9f + g.danger * 0.4f;
        float red = g.danger * 0.7f;
        float fade = 0f;
        if (st == 0) fade = Math.max(0f, 1f - t * 0.7f);
        if (st == 1) fade = Math.max(0f, 1f - (t - g.startT) * 0.8f);
        if (st == 2) red = Math.min(1f, g.deadT * 3f);
        if (st == 3) fade = Math.min(1f, g.winT * 0.8f);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(oprog);
        GLES20.glUniform1f(ouT, t);
        GLES20.glUniform1f(ouVig, vig);
        GLES20.glUniform1f(ouRed, red);
        GLES20.glUniform1f(ouFade, fade);
        GLES20.glEnableVertexAttribArray(oaP);
        quad.position(0);
        GLES20.glVertexAttribPointer(oaP, 2, GLES20.GL_FLOAT, false, 8, quad);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(oaP);
        GLES20.glDisable(GLES20.GL_BLEND);
    }
}
