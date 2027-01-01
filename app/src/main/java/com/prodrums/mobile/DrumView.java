package com.prodrums.mobile;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

/** Desenho do kit e multitouch. O som é disparado antes de qualquer desenho. */
public final class DrumView extends View {
    // x, y (fração da tela) e raio (fração da unidade) de cada peça, na ordem de Pads.
    private static final float[][] PORTRAIT = {
        {.590f, .844f, .273f}, {.465f, .554f, .249f}, {.355f, .313f, .205f}, {.761f, .306f, .229f}, {.783f, .681f, .215f},
        {.200f, .615f, .200f}, {.200f, .575f, .200f}, {.170f, .882f, .155f}, {.227f, .131f, .224f},
        {.802f, .118f, .198f}, {.781f, .496f, .205f}, {.505f, .100f, .135f}};
    // Posições padrão (x, y em fração da tela; raio em fração da altura). Estilo kit real visto de cima:
    // chimbais à esquerda, crash no alto à esquerda, toms no alto, caixa à esquerda do centro,
    // pedal do bumbo no meio, surdo grande à direita, china e ride na direita.
    private static final float[][] LANDSCAPE = {
        {.515f, .725f, .215f}, {.405f, .665f, .215f}, {.445f, .235f, .180f}, {.595f, .235f, .180f}, {.635f, .700f, .225f},
        {.120f, .620f, .245f}, {.120f, .580f, .245f}, {.215f, .850f, .150f}, {.255f, .180f, .260f},
        {.765f, .180f, .270f}, {.880f, .530f, .290f}, {.365f, .088f, .125f}};
    // Raios proporcionais aos pratos reais: hi-hat 14", crash 18" e 20", ride 22" (o maior prato do kit).
    /** Ordem de desenho, de baixo para cima. O toque vale para a peça de cima. */
    private static final int[] BASE_ORDER = {Pads.KICK, Pads.TOM1, Pads.TOM2, Pads.FLOOR, Pads.CRASH2,
            Pads.RIDE, Pads.HH_OPEN, Pads.HH_CLOSED, Pads.SNARE, Pads.CRASH1, Pads.BELL};
    private static final int[] EXTRA_ORDER = {Pads.KICK, Pads.TOM1, Pads.TOM2, Pads.FLOOR, Pads.CRASH2,
            Pads.RIDE, Pads.HH_OPEN, Pads.HH_CLOSED, Pads.SNARE, Pads.HH_PEDAL, Pads.CRASH1, Pads.BELL};
    /** Posição das peças extras do Piseiro (paisagem): um sino no centro e um pedal no canto. */
    private static final float[][] EXTRA_LAND = {{.529f, .478f, .105f}, {.062f, .125f, .098f}};  // [0] sem uso
    private int[] ORDER = BASE_ORDER;

    /** Peças retiradas da tela. Os sons continuam disponíveis para MIDI e gravações antigas. */
    static boolean hidden(int pad) { return pad == Pads.HH_PEDAL; }

    private final Config cfg;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] pos = new float[Pads.COUNT][3];  // pixels
    private final long[] hitAt = new long[Pads.COUNT];
    private final Bitmap[] art = new Bitmap[Pads.COUNT];
    private final RectF rect = new RectF();
    private Bitmap scenery;
    // Kit de fotos reais: fundo e peças desenhados sobre uma tela de projeto 2:1, centralizada.
    private java.util.List<PhotoKit.Pad> photo;
    private Bitmap photoBg;
    private float ox, oy, dw, dh;
    private long[] photoHitAt = new long[0];
    private Spring[] spring = new Spring[0];
    private final Spring[] stdSpring = new Spring[Pads.COUNT];
    private final Spring[] pedSpring = {new Spring(), new Spring()};  // pedal duplo: um pé de cada vez
    private final Bitmap[] pedalArt = new Bitmap[2];
    private int kickSide;
    {
        for (int k = 0; k < Pads.COUNT; k++) stdSpring[k] = new Spring();
        stdSpring[Pads.HH_OPEN].loose = true;
    }
    private long lastPhysics;
    private final android.graphics.Camera camera = new android.graphics.Camera();
    private final Matrix camM = new Matrix();
    private final Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix photoM = new Matrix();
    private int kit, safeLeft, safeRight;
    private int dragPointer = -1;
    boolean editing;
    int selected = -1;

    DrumView(Context c, Config cfg) {
        super(c);
        this.cfg = cfg;
        kit = cfg.getInt("kit", 0);
        setHapticFeedbackEnabled(false);
        setSoundEffectsEnabled(false);
    }

    private String key() { return (getWidth() > getHeight() ? "land13." : "port11.") + kit + "."; }

    /** Faixas laterais ocupadas pela câmera: o cenário cobre tudo, as peças não. */
    void setSafeArea(int left, int right) {
        if (left == safeLeft && right == safeRight) return;
        safeLeft = left;
        safeRight = right;
        relayout();
    }

    private float usable() { return Math.max(1, getWidth() - safeLeft - safeRight); }

    private float unit() {
        float w = usable(), h = getHeight();
        return w > h ? Math.min(h, w / 2.35f) : Math.min(w, h / 1.75f);
    }

    private void layoutPhoto() {
        photo = PhotoKit.pads(kit);
        Context ctx = getContext();
        String base = "photokits/" + PhotoKit.id(kit) + "/";
        if (photoBg == null || !base.equals(photoBase)) {
            photoBg = PhotoKit.decode(ctx, base + "bg.webp");
            photoBase = base;
        }
        for (PhotoKit.Pad p : photo) if (p.bmp == null) p.bmp = PhotoKit.decode(ctx, base + p.file + ".webp");
        if (photoHitAt.length != photo.size()) {
            photoHitAt = new long[photo.size()];
            spring = new Spring[photo.size()];
            for (int k = 0; k < spring.length; k++) spring[k] = new Spring();
        }
        dw = Math.min(usable(), getHeight() * PhotoKit.ASPECT);
        dh = dw / PhotoKit.ASPECT;
        ox = safeLeft + (usable() - dw) / 2;
        oy = (getHeight() - dh) / 2;
        invalidate();
    }

    private String photoBase;

    void relayout() {
        if (getWidth() == 0) return;
        if (Kits.isPhoto(kit)) { layoutPhoto(); return; }
        photo = null;
        ORDER = Kits.hasExtras(kit) ? EXTRA_ORDER : BASE_ORDER;
        float[][] def = getWidth() > getHeight() ? LANDSCAPE : PORTRAIT;
        if (Kits.hasExtras(kit) && getWidth() > getHeight()) {
            def = def.clone();
            def[Pads.HH_PEDAL] = EXTRA_LAND[1];
        }
        for (int i = 0; i < Pads.COUNT; i++) {
            String k = key() + i;
            pos[i][0] = safeLeft + cfg.get(k + ".x", def[i][0]) * usable();
            pos[i][1] = cfg.get(k + ".y", def[i][1]) * getHeight();
            pos[i][2] = cfg.get(k + ".r", def[i][2]) * unit();
            // Nenhuma peça fica cortada pela borda.
            float r = pos[i][2];
            pos[i][0] = Math.max(safeLeft + r, Math.min(safeLeft + usable() - r, pos[i][0]));
            pos[i][1] = Math.max(r, Math.min(getHeight() - r, pos[i][1]));
        }
        rebuildArt();
        invalidate();
    }

    void resetLayout() {
        for (int i = 0; i < Pads.COUNT; i++)
            for (String s : new String[]{".x", ".y", ".r"}) cfg.remove(key() + i + s);
        relayout();
    }

    /** Tamanho da peça em fração da unidade de tela (o mesmo valor que o modo de posicionar usa). */
    float radiusOf(int pad) { return pos[pad][2] / unit(); }

    void setRadius(int pad, float r) {
        cfg.put(key() + pad + ".r", Math.max(.07f, Math.min(.35f, r)));
    }

    boolean isPhotoKit() { return photo != null; }

    void resize(float factor) {
        if (selected < 0) return;
        float r = Math.max(.07f, Math.min(.35f, pos[selected][2] * factor / unit()));
        cfg.put(key() + selected + ".r", r);
        relayout();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { relayout(); }

    private void rebuildArt() {
        Look look = Look.ALL[kit];
        scenery = PadArt.background(look, getWidth(), getHeight(), pos, Kits.hasExtras(kit));
        for (int i : ORDER) art[i] = PadArt.pad(i, look, pos[i][2], cfg.getBool("names", false));
        pedalArt[0] = PadArt.extra("kickpedL", look, pos[Pads.KICK][2]);
        pedalArt[1] = PadArt.extra("kickpedR", look, pos[Pads.KICK][2]);
    }

    /** Redesenha depois de uma mudança de aparência. */
    void refresh() { relayout(); }

    /** Troca a aparência para a do kit escolhido. */
    void setKit(int k) {
        kit = k;
        relayout();
    }

    void flash(int slot) {
        if (photo != null) {
            for (int i = 0; i < photo.size(); i++)
                if (photo.get(i).slot == slot) strike(i, .8f, 0, 0);
            postInvalidateOnAnimation();
            return;
        }
        int pad = Pads.padOfSlot(slot);
        // MIDI pode tocar sons sem peça na tela: acende a peça correspondente.
        if (!Kits.hasExtras(kit)) {
            if (pad == Pads.HH_PEDAL) pad = Pads.HH_CLOSED;
        }
        hitAt[pad] = SystemClock.uptimeMillis();
        if (physicsIdle) { lastPhysics = hitAt[pad]; physicsIdle = false; }
        kick(stdSpring[pad], physClass(pad), .8f, 0, 0);
        if (pad == Pads.KICK) pedalStroke(.8f);
        hatPair(pad, .8f, 0, 0);
        postInvalidateOnAnimation();
    }

    float[] center(int pad) {
        if (photo != null) {
            PhotoKit.Pad p = photo.get(pad);
            float pw = p.w * dw, ph = p.h * dh, cx = ox + (p.x + p.w / 2) * dw, cy = oy + (p.y + p.h / 2) * dh;
            double a = Math.toRadians(p.rot), hx = (p.cx - .5f) * pw, hy = (p.cy - .5f) * ph;
            return new float[]{(float) (cx + hx * Math.cos(a) - hy * Math.sin(a)),
                    (float) (cy + hx * Math.sin(a) + hy * Math.cos(a)), p.radius * pw};
        } return new float[]{pos[pad][0], pos[pad][1], pos[pad][2]}; }

    // ---------------------------------------------------------------- toque
    /** Coordenadas do toque dentro da imagem da peça (0..1), ou null se estiver fora do quadro. */
    private float[] local(PhotoKit.Pad p, float x, float y) {
        float pw = p.w * dw, ph = p.h * dh, cx = ox + (p.x + p.w / 2) * dw, cy = oy + (p.y + p.h / 2) * dh;
        double a = Math.toRadians(p.rot), cs = Math.cos(a), sn = Math.sin(a);
        float dx = x - cx, dy = y - cy;
        float lx = (float) (dx * cs + dy * sn), ly = (float) (-dx * sn + dy * cs);
        return new float[]{lx / pw + .5f, ly / ph + .5f, lx, ly};
    }

    private boolean opaque(PhotoKit.Pad p, float u, float v) {
        if (p.bmp == null || u < 0 || v < 0 || u >= 1 || v >= 1) return false;
        int bw = p.bmp.getWidth(), bh = p.bmp.getHeight(), r = Math.max(2, bw / 60);
        int px = (int) (u * bw), py = (int) (v * bh);
        int[][] at = {{0, 0}, {r, 0}, {-r, 0}, {0, r}, {0, -r}};  // margem: dedo é maior que um pixel
        for (int[] o : at) {
            int qx = px + o[0], qy = py + o[1];
            if (qx >= 0 && qy >= 0 && qx < bw && qy < bh && (p.bmp.getPixel(qx, qy) >>> 24) > 40) return true;
        }
        return false;
    }

    /** Peça sob o dedo: a de cima que tem imagem ali; senão o pedal do bumbo pelo quadro; senão a mais próxima. */
    private int photoAt(float x, float y) {
        for (int i = photo.size() - 1; i >= 0; i--) {
            float[] l = local(photo.get(i), x, y);
            if (opaque(photo.get(i), l[0], l[1])) return i;
        }
        for (int i = photo.size() - 1; i >= 0; i--) {
            PhotoKit.Pad p = photo.get(i);
            float[] l = local(p, x, y);
            if (p.kick && l[0] >= p.bx0 && l[0] <= p.bx1 && l[1] >= p.by0 && l[1] <= p.by1) return i;
        }
        int best = -1;
        float bestD = .75f;
        for (int i = 0; i < photo.size(); i++) {
            PhotoKit.Pad p = photo.get(i);
            float[] l = local(p, x, y);
            float d = (float) Math.hypot(l[2] / (p.w * dw), l[3] / (p.h * dh)) / .5f;
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private void photoHit(MotionEvent e, int index) {
        float x = e.getX(index), y = e.getY(index);
        int i = photoAt(x, y);
        if (i < 0) return;
        PhotoKit.Pad p = photo.get(i);
        float[] l = local(p, x, y);
        float pw = p.w * dw, ph = p.h * dh;
        float d = (float) Math.hypot(l[2] - (p.cx - .5f) * pw, l[3] - (p.cy - .5f) * ph) / Math.max(1, p.radius * pw);
        float plateau = p.kick ? .5f : .25f;
        int mode = cfg.getInt("velMode", 0);
        float v;
        if (mode == 1) v = cfg.get("fixedVel", .85f);
        else if (mode == 2) v = Math.min(1, e.getSize(index) * cfg.get("sizeGain", 5f));
        else v = 1 - Math.max(0, Math.min(1, (d - plateau) / (1 - plateau))) * .85f;
        v = (float) Math.pow(v, 1f / cfg.get("sens", 1f));
        Engine.trigger(p.slot, v);
        if (p.kick) addFoot(x, Math.min(getHeight() * .82f, y + p.h * dh * .35f), p.h * dh * .28f, tapSide ^= 1); else addTap(x, y);
        float hr = Math.max(1, p.radius * pw);
        strike(i, v, (l[2] - (p.cx - .5f) * pw) / hr, (l[3] - (p.cy - .5f) * ph) / hr);
        postInvalidateOnAnimation();
    }

    /** Estado físico de uma peça: inclinação em dois eixos, giro no plano e afundamento/quique. */
    private static final class Spring {
        float ax, ay, vx, vy, yaw, vyaw, z, vz;
        boolean loose;  // chimbal solto (aberto) ou preso (fechado)
        boolean moving() {
            return Math.abs(ax) + Math.abs(ay) + Math.abs(yaw) + Math.abs(vx) * .05f + Math.abs(vy) * .05f
                    + Math.abs(z) * 30 + Math.abs(vz) * .5f > .02f;
        }
    }

    private static final int C_HAT = 0, C_SPLASH = 1, C_CHINA = 2, C_CYMBAL = 3, C_PEDAL = 4, C_DRUM = 5, C_KICK = 6;

    private static int physClass(PhotoKit.Pad p) {
        if (p.hat) return C_HAT;
        if (p.cymbal) return p.slot == Pads.S_CRASH1 ? C_SPLASH : p.slot == Pads.S_CRASH2 ? C_CHINA : C_CYMBAL;
        return p.pedal ? C_PEDAL : C_DRUM;
    }

    private static int physClass(int pad) {
        switch (pad) {
            case Pads.HH_OPEN: case Pads.HH_CLOSED: return C_HAT;
            case Pads.CRASH1: case Pads.RIDE: return C_CYMBAL;
            case Pads.CRASH2: return C_CHINA;
            case Pads.BELL: return C_SPLASH;
            case Pads.KICK: return C_KICK;
            case Pads.HH_PEDAL: return C_PEDAL;
            default: return C_DRUM;
        }
    }

    /** {frequência Hz, amortecimento, inclinação máxima em graus, giro no plano em graus, quique}. */
    private static float[] model(int cls, boolean loose) {
        switch (cls) {
            case C_HAT: return loose ? new float[]{1.3f, .085f, 38f, 10f, .8f}    // aberto: mole, largo e demorado
                                     : new float[]{6f, .20f, 5f, .6f, .1f};       // fechado: duro, tremor curto
            case C_SPLASH: return new float[]{2.1f, .06f, 28f, 8f, .25f};
            case C_CHINA: return new float[]{1.5f, .045f, 32f, 9f, .25f};
            case C_CYMBAL: return new float[]{1.7f, .05f, 32f, 9f, .25f};    // ressoa por vários segundos
            case C_PEDAL: return new float[]{8f, .28f, 14f, 0f, 1f};              // pedal: a tábua desce e volta
            case C_KICK: return new float[]{8f, .24f, 2.4f, .2f, 1.6f};          // pele do bumbo vibra
            default: return new float[]{10f, .2f, 2.6f, .25f, 1f};               // tambor: firme
        }
    }

    /** Batida na peça i com força v; (ux,uy) = onde bateu em relação ao centro, em raios (0 = centro). */
    private void strike(int i, float v, float ux, float uy) {
        if (physicsIdle) { lastPhysics = SystemClock.uptimeMillis(); physicsIdle = false; }
        PhotoKit.Pad p = photo.get(i);
        if (p.hatPedal) {  // o pedal do chimbal aberto solta o prato do chimbal
            for (int j = 0; j < photo.size(); j++)
                if (photo.get(j).hat) { spring[j].loose = true; kick(spring[j], C_HAT, v * .8f, ux, uy); }
        }
        if (p.hat) spring[i].loose = false;
        kick(spring[i], physClass(p), v, ux, uy);
    }

    private boolean physicsIdle = true;

    /** Pedal duplo: cada batida do bumbo desce um pedal, alternando os pés. */
    private void pedalStroke(float v) {
        kickSide ^= 1;
        kick(pedSpring[kickSide], C_PEDAL, v, 0, 1);
        if (photo == null) addFoot(pos[Pads.KICK][0] + (kickSide == 0 ? -1 : 1) * pos[Pads.KICK][2] * .16f, pos[Pads.KICK][1] + pos[Pads.KICK][2] * .82f, pos[Pads.KICK][2] * .95f, kickSide);
    }

    /** Dá o impulso da batida: a borda atingida afunda e a peça passa a oscilar em dois eixos. */
    private void kick(Spring s, int cls, float v, float ux, float uy) {
        if (cls == C_DRUM || cls == C_KICK) return;  // tambores e bumbo ficam parados; só pratos e pedais se mexem
        float[] m = model(cls, s.loose);
        float w = (float) (2 * Math.PI * m[0]);
        float mag = Math.min(1f, (float) Math.hypot(ux, uy));
        float k = .5f + .5f * mag;                          // batida na borda inclina mais que no centro
        float dirx = mag > .05f ? ux / mag : (float) Math.cos(photoRand), diry = mag > .05f ? uy / mag : (float) Math.sin(photoRand);
        photoRand += 2.4f;                                  // sem direção (MIDI): varia a cada batida
        float a = m[2] * (float) Math.pow(v, 1.2) * k;
        s.vx += a * w * diry;
        s.vy += a * w * 1.12f * dirx;
        s.vyaw += m[3] * w * .6f * (dirx >= 0 ? 1 : -1) * v;
        s.vz += m[4] * v * w * (cls <= C_CYMBAL ? .5f : .55f);
    }

    private float photoRand = 1f;

    /** Integra as molas até agora, em passos fixos pequenos (estável mesmo com quadros lentos). */
    private boolean stepPhysics(long now) {
        float left = Math.min(.05f, Math.max(0, (now - lastPhysics) / 1000f));
        lastPhysics = now;
        boolean any = false;
        if (photo != null) {
            for (int i = 0; i < photo.size(); i++) any |= stepSpring(spring[i], physClass(photo.get(i)), left);
        } else {
            for (int i = 0; i < Pads.COUNT; i++) any |= stepSpring(stdSpring[i], physClass(i), left);
            for (Spring s : pedSpring) any |= stepSpring(s, C_PEDAL, left);
        }
        physicsIdle = !any;
        return any;
    }

    private boolean stepSpring(Spring s, int cls, float left) {
        final float dt = 1f / 240f;
        float[] m = model(cls, s.loose);
        float w = (float) (2 * Math.PI * m[0]), wy = w * 1.12f, z = m[1];
        float wyaw = (float) (2 * Math.PI * .9f), wz = (float) (2 * Math.PI * (cls <= C_CYMBAL ? 5.5f : m[0] * 1.2f));
        float zz = cls == C_HAT && !s.loose ? .6f : cls <= C_CYMBAL ? .25f : .45f;
        for (float t = left; t > 0; t -= dt) {
            float h = Math.min(dt, t);
            s.vx += (-w * w * s.ax - 2 * z * w * s.vx) * h;
            s.vy += (-wy * wy * s.ay - 2 * z * wy * s.vy) * h;
            s.vyaw += (-wyaw * wyaw * s.yaw - 2 * .12f * wyaw * s.vyaw) * h;
            s.vz += (-wz * wz * s.z - 2 * zz * wz * s.vz) * h;
            s.ax += s.vx * h; s.ay += s.vy * h; s.yaw += s.vyaw * h; s.z += s.vz * h;
        }
        if (s.moving()) return true;
        s.ax = s.ay = s.vx = s.vy = s.yaw = s.vyaw = s.z = s.vz = 0;
        return false;
    }

    /**
     * Desenha a peça (retângulo centrado na origem) com a física aplicada: rotação 3D com perspectiva em torno do
     * ponto de apoio (hx,hy), giro no plano e quique; a luz vem de cima, então o lado que desce escurece.
     */
    private void drawSprung(Canvas c, Bitmap bmp, RectF r, Spring sp, int cls, float hx, float hy) {
        float gx = 0, gy = 0;
        boolean shaded = false;
        // Pratos dos kits normais ficam levemente inclinados para o baterista: elipse de quem olha de cima, sentado.
        float rest = photo != null || cls > C_CYMBAL ? 0f : cls == C_HAT ? 14f : 24f;
        if (sp.moving() || rest > 0) {
            {
                camera.save();
                camera.setLocation(0, 0, -Math.max(2f, r.width() * .42f / 72f));  // câmera perto: perspectiva forte
                camera.rotateX(sp.ax + rest);
                camera.rotateY(sp.ay);
                camera.getMatrix(camM);
                camera.restore();
                camM.preTranslate(-hx, -hy);
                camM.postTranslate(hx, hy);
                // Lado que vem para perto da câmera: ficou maior depois da projeção.
                float L = r.width() * .25f;
                float[] q = {hx + L, hy, hx - L, hy, hx, hy + L, hx, hy - L};
                camM.mapPoints(q);
                gx = (float) (Math.hypot(q[0] - hx, q[1] - hy) - Math.hypot(q[2] - hx, q[3] - hy)) / L;
                gy = (float) (Math.hypot(q[4] - hx, q[5] - hy) - Math.hypot(q[6] - hx, q[7] - hy)) / L;
                c.concat(camM);
                c.rotate(sp.yaw, hx, hy);
                float sc = cls <= C_CYMBAL ? 1 + .015f * sp.z : 1 - .035f * sp.z;
                c.scale(sc, sc, hx, hy);
                shaded = true;
            }
        }
        float g = (float) Math.hypot(gx, gy);
        if (shaded && g > .004f) {
            // A luz vem de cima: o lado que se afasta escurece e o que se aproxima clareia, com degradê sobre a peça.
            float k = Math.min(1f, g * 3.2f), ext = r.width() * .26f, dx = gx / g * ext, dy = gy / g * ext;
            int layer = c.saveLayer(r, null);
            c.drawBitmap(bmp, null, r, photoPaint);
            shade.setShader(new LinearGradient(hx - dx, hy - dy, hx + dx, hy + dy,
                    new int[]{Color.argb((int) (150 * k), 0, 0, 0), 0x00000000, Color.argb((int) (70 * k), 255, 255, 255)},
                    new float[]{0f, .5f, 1f}, Shader.TileMode.CLAMP));
            shade.setXfermode(srcAtop);
            c.drawRect(r, shade);
            c.restoreToCount(layer);
        } else {
            c.drawBitmap(bmp, null, r, photoPaint);
        }
    }

    private final Paint shade = new Paint();
    private final PorterDuffXfermode srcAtop = new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP);

    private void drawPhoto(Canvas c) {
        if (photoBg != null) {
            int bw = photoBg.getWidth(), bh = photoBg.getHeight();
            float cover = Math.max(getWidth() / (float) bw, getHeight() / (float) bh);
            rect.set((getWidth() - bw * cover) / 2, (getHeight() - bh * cover) / 2,
                    (getWidth() + bw * cover) / 2, (getHeight() + bh * cover) / 2);
            c.drawBitmap(photoBg, null, rect, photoPaint);
            if (dw < getWidth() - 1 || dh < getHeight() - 1) {  // sobra nas laterais: escurece e põe o quadro certo por cima
                c.drawColor(0xB0000000);
                rect.set(ox, oy, ox + dw, oy + dh);
                c.drawBitmap(photoBg, null, rect, photoPaint);
            }
        } else {
            c.drawColor(0xFF101010);
        }
        long now = SystemClock.uptimeMillis();
        boolean animating = stepPhysics(now);
        for (int i = 0; i < photo.size(); i++) {
            PhotoKit.Pad p = photo.get(i);
            if (p.bmp == null) continue;
            float pw = p.w * dw, ph = p.h * dh, cx = ox + (p.x + p.w / 2) * dw, cy = oy + (p.y + p.h / 2) * dh;
            c.save();
            c.translate(cx, cy);
            c.rotate(p.rot);
            rect.set(-pw / 2, -ph / 2, pw / 2, ph / 2);
            drawSprung(c, p.bmp, rect, spring[i], physClass(p), (p.cx - .5f) * pw, (p.cy - .5f) * ph);
            c.restore();
        }
        if (drawHands(c, now) | animating) postInvalidateOnAnimation();
    }

    private int padAt(float x, float y) {
        if (photo != null) return photoAt(x, y);
        // Primeiro a peça visível sob o dedo; fora de todas, a mais próxima.
        // O crash 1 é desenhado na frente; o toque no corpo dele (70% do raio) vale para ele, e a borda cede ao chimbal e à caixa.
        if (Math.hypot(x - pos[Pads.BELL][0], y - pos[Pads.BELL][1]) <= pos[Pads.BELL][2]) return Pads.BELL;
        if (Math.hypot(x - pos[Pads.CRASH1][0], y - pos[Pads.CRASH1][1]) <= pos[Pads.CRASH1][2] * .7f) return Pads.CRASH1;
        for (int k = ORDER.length - 1; k >= 0; k--) {
            int i = ORDER[k];
            if (i == Pads.CRASH1 || i == Pads.BELL || i == Pads.HH_CLOSED) continue;
            if (i == Pads.HH_OPEN) {  // chimbal único: metade de cima = fechado, metade de baixo = aberto
                float mid = (pos[Pads.HH_OPEN][1] + pos[Pads.HH_CLOSED][1]) / 2;
                if (Math.hypot(x - pos[Pads.HH_CLOSED][0], y - pos[Pads.HH_CLOSED][1]) <= pos[Pads.HH_CLOSED][2]
                        || Math.hypot(x - pos[i][0], y - pos[i][1]) <= pos[i][2]) return y < mid ? Pads.HH_CLOSED : Pads.HH_OPEN;
                continue;
            }
            if (Math.hypot(x - pos[i][0], y - pos[i][1]) <= pos[i][2]) return i;
        }
        if (Math.hypot(x - pos[Pads.CRASH1][0], y - pos[Pads.CRASH1][1]) <= pos[Pads.CRASH1][2]) return Pads.CRASH1;
        int best = -1;
        float bestD = 1.15f;
        for (int i : ORDER) {
            float d = (float) Math.hypot(x - pos[i][0], y - pos[i][1]) / pos[i][2];
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    int padUnder(float x, float y) { return padAt(x, y); }

    private void hit(MotionEvent e, int index) {
        if (photo != null) { photoHit(e, index); return; }
        float x = e.getX(index), y = e.getY(index);
        int pad = padAt(x, y);
        if (pad < 0) return;
        // Distância até o centro da pele (ou do prato), na mesma geometria do desenho.
        float[] g = PadArt.head(pad);
        float headY = pos[pad][1] + g[0] * pos[pad][2];
        float d = (float) Math.hypot((x - pos[pad][0]) / (g[1] * pos[pad][2]), (y - headY) / (g[2] * pos[pad][2]));
        float plateau = pad == Pads.KICK ? .5f : .25f;
        float span = pad == Pads.SNARE ? .80f - plateau : 1 - plateau;
        int mode = cfg.getInt("velMode", 0);
        float v;
        if (mode == 1) v = cfg.get("fixedVel", .85f);
        else if (mode == 2) v = Math.min(1, e.getSize(index) * cfg.get("sizeGain", 5f));
        else if (pad == Pads.SNARE) v = .9f;  // pele da caixa: mesmo volume e mesmo som em toda a pele
        else v = 1 - Math.max(0, Math.min(1, (d - plateau) / span)) * .85f;
        v = (float) Math.pow(v, 1f / cfg.get("sens", 1f));

        int slot = Pads.PAD_SLOTS[pad][0];
        if (pad == Pads.SNARE && d > .80f) {  // aro: som de aro em toda a borda
            slot = Pads.S_RIM;
            v = .85f;
        } else if (pad == Pads.HH_OPEN && d > .75f) {
            slot = Pads.S_HHH;
            v = .8f;
        }
        Engine.trigger(slot, v);
        if (pad == Pads.HH_PEDAL) addFoot(pos[pad][0], pos[pad][1] + pos[pad][2] * .30f, pos[pad][2] * .95f, 0);
        else if (pad != Pads.KICK) addTap(x, y);
        hitAt[pad] = SystemClock.uptimeMillis();
        if (physicsIdle) { lastPhysics = hitAt[pad]; physicsIdle = false; }
        float hr = Math.max(1, g[1] * pos[pad][2]);
        kick(stdSpring[pad], physClass(pad), v, (x - pos[pad][0]) / hr, (y - headY) / hr);
        if (pad == Pads.KICK) pedalStroke(v);
        hatPair(pad, v, (x - pos[pad][0]) / hr, (y - headY) / hr);
        postInvalidateOnAnimation();
    }

    private long hatOpenAt;

    /** Chimbal real: ao tocar a metade aberta, o prato de cima se solta e os dois se afastam um pouco; fechado, ficam colados. */
    private void hatPair(int pad, float v, float ux, float uy) {
        if (pad == Pads.HH_OPEN) {
            hatOpenAt = SystemClock.uptimeMillis();
            stdSpring[Pads.HH_CLOSED].loose = true;
            kick(stdSpring[Pads.HH_CLOSED], C_HAT, v * .7f, -ux, -uy);
        } else if (pad == Pads.HH_CLOSED) {
            hatOpenAt = 0;
            stdSpring[Pads.HH_CLOSED].loose = false;
        }
    }

    /** Afastamento entre os pratos do chimbal (0 = colados, 1 = máximo), logo depois de tocar o aberto. */
    private float hatGap(long now) {
        if (hatOpenAt == 0) return 0;
        float t = (now - hatOpenAt) / 1000f;
        return t > 1.6f ? 0 : Math.min(1f, t / .06f) * (float) Math.exp(-t / .35f);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked(), i = e.getActionIndex();
        if (editing) return edit(e, action, i);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                // Entrega os próximos eventos sem esperar o quadro da tela.
                requestUnbufferedDispatch(e);
                hit(e, i);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                hit(e, i);
                break;
        }
        return true;
    }

    private boolean edit(MotionEvent e, int action, int i) {
        if (photo != null) return true;  // o layout do kit de fotos é fixo
        if (action == MotionEvent.ACTION_DOWN) {
            selected = padAt(e.getX(i), e.getY(i));
            dragPointer = e.getPointerId(i);
        } else if (action == MotionEvent.ACTION_MOVE && selected >= 0) {
            int at = e.findPointerIndex(dragPointer);
            if (at >= 0) {
                pos[selected][0] = Math.max(0, Math.min(getWidth(), e.getX(at)));
                pos[selected][1] = Math.max(0, Math.min(getHeight(), e.getY(at)));
            }
        } else if (action == MotionEvent.ACTION_UP && selected >= 0) {
            cfg.put(key() + selected + ".x", (pos[selected][0] - safeLeft) / usable());
            cfg.put(key() + selected + ".y", pos[selected][1] / getHeight());
            rebuildArt();
        }
        invalidate();
        return true;
    }

    // ---------------------------------------------------------------- desenho
    @Override protected void onDraw(Canvas c) {
        if (photo != null) { drawPhoto(c); return; }
        if (scenery == null) return;
        Look look = Look.ALL[kit];
        c.drawBitmap(scenery, 0, 0, null);
        long now = SystemClock.uptimeMillis();
        boolean animating;
        paint.setFilterBitmap(true);
        animating = stepPhysics(now);
        for (int i : ORDER) {
            float x = pos[i][0], y = pos[i][1], r = pos[i][2];
            float half = r * PadArt.MARGIN;
            float gap = hatGap(now);
            if (i == Pads.HH_CLOSED) y -= gap * r * .14f;
            else if (i == Pads.HH_OPEN) y += gap * r * .06f;
            c.save();
            c.translate(x, y);
            rect.set(-half, -half, half, half);
            float[] g = PadArt.head(i);
            drawSprung(c, art[i], rect, stdSpring[i], physClass(i), 0, g[0] * r);
            if (i == Pads.KICK && pedalArt[0] != null) {  // os dois pedais ficam na frente do bumbo, cada um com a sua mola
                for (int side = 0; side < 2; side++) {
                    c.save();
                    drawSprung(c, pedalArt[side], rect, pedSpring[side], C_PEDAL, 0, r * 1.3f);
                    c.restore();
                }
            }
            c.restore();
            if (editing && selected == i) {  // só no modo de edição: contorno da peça escolhida
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(r * .04f);
                paint.setColor(look.accent);
                float gx = r * g[1] * .98f, gy = r * g[2] * (PadArt.isCymbal(i) ? .90f : .98f), oy = y + r * g[0];
                rect.set(x - gx, oy - gy, x + gx, oy + gy);
                c.drawOval(rect, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
            }
        }
        if (drawHands(c, now) | animating | hatGap(now) > .01f) postInvalidateOnAnimation();
    }

    // ---------------------------------------------------------------- mãos, baquetas e pé
    static boolean freezeHands;  // só nos testes: congela a animação no instante da batida para fotografar
    private static final int HAND_HOLD_MS = 1100, HAND_FADE_MS = 400;
    // Duas mãos que ficam no ar e se movem de um tambor para o outro (não somem e voltam a cada batida).
    private final float[] hFromX = new float[2], hFromY = new float[2], hToX = new float[2], hToY = new float[2];
    private final long[] hMove = new long[2], hHit = new long[2];
    private int tapSide;
    // Dois pés: cada um aperta o seu pedal do bumbo.
    private final float[] fX = new float[2], fY = new float[2], fR = new float[2];
    private final long[] fHit = new long[2];
    private final Paint handPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path handPath = new Path();

    private void addTap(float x, float y) {
        if (!cfg.getBool("hands", true)) return;
        int h = tapSide ^= 1;
        long now = SystemClock.uptimeMillis();
        boolean live = hHit[h] != 0 && now - hHit[h] < HAND_HOLD_MS;
        float cx = hToX[h] + (hFromX[h] - hToX[h]) * 0, cy = hToY[h];
        hFromX[h] = live ? handTipX(h, now) : x;
        hFromY[h] = live ? handTipY(h, now) : y;
        hToX[h] = x; hToY[h] = y; hMove[h] = now; hHit[h] = now;
    }

    private float ease(float t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t); }
    private float handTipX(int h, long now) { return hFromX[h] + (hToX[h] - hFromX[h]) * ease((now - hMove[h]) / 70f); }
    private float handTipY(int h, long now) { return hFromY[h] + (hToY[h] - hFromY[h]) * ease((now - hMove[h]) / 70f); }

    /** O pé aperta o pedal: desce, bate e volta. (x, y) = onde fica a tábua do pedal. */
    private void addFoot(float x, float y, float r, int side) {
        if (!cfg.getBool("hands", true)) return;
        fX[side] = x; fY[side] = y; fR[side] = r; fHit[side] = SystemClock.uptimeMillis();
    }

    private void poly(Canvas c, float x1, float y1, float x2, float y2, float w1, float w2, int color, int alpha) {
        float dx = x2 - x1, dy = y2 - y1, n = (float) Math.hypot(dx, dy);
        if (n < 1) return;
        float nx = -dy / n, ny = dx / n;
        handPath.reset();
        handPath.moveTo(x1 + nx * w1, y1 + ny * w1);
        handPath.lineTo(x2 + nx * w2, y2 + ny * w2);
        handPath.lineTo(x2 - nx * w2, y2 - ny * w2);
        handPath.lineTo(x1 - nx * w1, y1 - ny * w1);
        handPath.close();
        handPaint.setStyle(Paint.Style.FILL);
        handPaint.setShader(null);
        handPaint.setColor(color);
        handPaint.setAlpha(alpha);
        c.drawPath(handPath, handPaint);
    }

    private void blob(Canvas c, float cx, float cy, float rx, float ry, float deg, int color, int alpha) {
        c.save();
        c.rotate(deg, cx, cy);
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry);
        handPaint.setStyle(Paint.Style.FILL);
        handPaint.setShader(null);
        handPaint.setColor(color);
        handPaint.setAlpha(alpha);
        c.drawOval(rect, handPaint);
        c.restore();
    }

    /** Cápsula arredondada de (x1,y1) a (x2,y2): dedos, braço, cadarços. */
    private void capsule(Canvas c, float x1, float y1, float x2, float y2, float w1, float w2, int color, int alpha) {
        poly(c, x1, y1, x2, y2, w1, w2, color, alpha);
        blob(c, x1, y1, w1, w1, 0, color, alpha);
        blob(c, x2, y2, w2, w2, 0, color, alpha);
    }

    private static int shade(int color, float k) {
        int r = Math.min(255, (int) (((color >> 16) & 255) * k)), g = Math.min(255, (int) (((color >> 8) & 255) * k)), b = Math.min(255, (int) ((color & 255) * k));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static final int CLOTH = 0xFFF3F4F7, CLOTH_SHADE = 0xFFB9BDC8, CLOTH_LIGHT = 0xFFFFFFFF;
    private static final int SKIN = 0xFFDFA27E, SKIN_LIGHT = 0xFFF0BE9C, SKIN_DARK = 0xFFA96F52;

    /** Baqueta levemente curva (flexiona na batida), mais grossa perto da mão. */
    private void stickCurve(Canvas c, float x1, float y1, float x2, float y2, float bend, float w1, float w2, int alpha) {
        float dx = x2 - x1, dy = y2 - y1, n = (float) Math.hypot(dx, dy);
        if (n < 1) return;
        float nx = -dy / n, ny = dx / n;
        float px = x1, py = y1;
        for (int i = 1; i <= 10; i++) {
            float u = i / 10f, off = bend * 4 * u * (1 - u);
            float qx = x1 + dx * u + nx * off, qy = y1 + dy * u + ny * off;
            float w = w1 + (w2 - w1) * u;
            poly(c, px, py, qx, qy, w, w, 0xFFC9975A, alpha);
            poly(c, px, py, qx, qy, w * .35f, w * .35f, 0xFFF0D3A1, alpha);
            px = qx; py = qy;
        }
        blob(c, px, py, w2 * 1.5f, w2 * 1.5f, 0, 0xFFA87A45, alpha);
    }

    /** Braço inteiro: o ombro fica fora da tela e o cotovelo dobra para fora; o braço todo acompanha a mão. */
    private void fullArm(Canvas c, float ax, float ay, float hx, float hy, int dir, float H, int alpha) {
        float A = H * .58f, B = H * .52f;
        float vx = ax - hx, vy = ay - hy, vn = (float) Math.hypot(vx, vy);
        float reach = (A + B) * .93f;                     // o braço vem quase esticado de baixo, com o cotovelo levemente dobrado
        float sx = hx + vx / vn * reach, sy = hy + vy / vn * reach;
        float dx = hx - sx, dy = hy - sy, d = reach;
        float cosA = Math.max(-1, Math.min(1, (A * A + d * d - B * B) / (2 * A * d))), ang = (float) Math.acos(cosA);
        float base = (float) Math.atan2(dy, dx);
        float ex = sx + A * (float) Math.cos(base + dir * ang), ey = sy + A * (float) Math.sin(base + dir * ang);
        // moletom branco: braço (manga) com dobras no cotovelo, listra preta e punho canelado preto
        capsule(c, sx, sy, ex, ey, H * .040f, H * .034f, CLOTH_SHADE, alpha);
        capsule(c, sx + H * .004f, sy, ex + H * .004f, ey, H * .033f, H * .028f, CLOTH, alpha);
        capsule(c, sx + H * .012f, sy, ex + H * .012f, ey, H * .011f, H * .009f, CLOTH_LIGHT, alpha);
        capsule(c, ex, ey, hx, hy, H * .036f, H * .026f, CLOTH_SHADE, alpha);
        capsule(c, ex + H * .003f, ey, hx + H * .002f, hy, H * .030f, H * .021f, CLOTH, alpha);
        capsule(c, ex + H * .010f, ey, hx + H * .006f, hy, H * .010f, H * .007f, CLOTH_LIGHT, alpha);
        float fx = hx - ex, fy = hy - ey, fn = (float) Math.hypot(fx, fy), nx = -fy / fn, ny = fx / fn;
        poly(c, ex + fx * .18f - nx * H * .012f, ey + fy * .18f - ny * H * .012f, hx - fx * .16f - nx * H * .009f, hy - fy * .16f - ny * H * .009f, H * .0035f, H * .0035f, 0xFF15161A, alpha);  // listra
        for (int i = 0; i < 4; i++) {                                                      // dobras do tecido perto do cotovelo
            float u = .03f + i * .045f;
            float cx0 = ex + fx * u, cy0 = ey + fy * u;
            poly(c, cx0 - nx * H * .028f, cy0 - ny * H * .028f, cx0 + nx * H * .024f, cy0 + ny * H * .024f + H * .006f, H * .0025f, H * .0025f, 0x33000000, alpha);
        }
        blob(c, ex, ey, H * .034f, H * .033f, 0, CLOTH_SHADE, alpha);
        blob(c, ex, ey, H * .028f, H * .027f, 0, CLOTH, alpha);
        float cx1 = hx - fx / fn * H * .045f, cy1 = hy - fy / fn * H * .045f;              // punho de malha preta
        capsule(c, cx1, cy1, hx + fx / fn * H * .012f, hy + fy / fn * H * .012f, H * .027f, H * .027f, 0xFF16171B, alpha);
        for (int i = 0; i < 5; i++) {
            float t = cx1 + fx / fn * H * (.004f + i * .0115f), u2 = cy1 + fy / fn * H * (.004f + i * .0115f);
            poly(c, t - nx * H * .025f, u2 - ny * H * .025f, t + nx * H * .025f, u2 + ny * H * .025f, H * .0012f, H * .0012f, 0xFF3A3C44, alpha);
        }
    }

    /** Mão fechada em volta da baqueta: palma, quatro dedos enrolados com juntas e o polegar por cima. */
    private void gripHand(Canvas c, float hx, float hy, float tx, float ty, int dir, float H, int alpha) {
        float deg = (float) Math.toDegrees(Math.atan2(ty - hy, tx - hx)) + 90;  // local: a baqueta aponta para -y
        float u = H * .10f;
        c.save();
        c.translate(hx, hy);
        c.rotate(deg);
        capsule(c, 0, u * .62f, 0, u * .95f, u * .22f, u * .24f, SKIN_DARK, alpha);      // pulso saindo do punho
        capsule(c, u * .01f, u * .62f, u * .01f, u * .95f, u * .18f, u * .20f, SKIN, alpha);
        blob(c, 0, u * .25f, u * .40f, u * .52f, 0, SKIN_DARK, alpha);                  // palma (sombra)
        blob(c, 0, u * .22f, u * .36f, u * .48f, 0, SKIN, alpha);                       // palma
        blob(c, -dir * u * .12f, u * .05f, u * .18f, u * .30f, 0, SKIN_LIGHT, alpha / 2);
        poly(c, -dir * u * .22f, u * .16f, dir * u * .10f, u * .32f, u * .012f, u * .012f, SKIN_DARK, alpha);   // linha da palma
        blob(c, -dir * u * .22f, u * .42f, u * .16f, u * .12f, 0, SKIN_LIGHT, alpha / 2);                       // base do polegar
        for (int f = 0; f < 4; f++) {                                                  // dedos enrolados sobre a baqueta
            float fy = -u * .26f + f * u * .17f, len = u * (f == 0 ? .30f : f == 3 ? .26f : .32f);
            float x0 = -dir * u * .30f, x1 = dir * len;
            capsule(c, x0, fy, x1, fy, u * .085f, u * .075f, SKIN_DARK, alpha);
            capsule(c, x0, fy - u * .008f, x1, fy - u * .008f, u * .070f, u * .062f, SKIN, alpha);
            blob(c, x0 + dir * u * .10f, fy - u * .03f, u * .045f, u * .035f, 0, SKIN_LIGHT, alpha);   // junta
            poly(c, dir * len * .55f, fy - u * .06f, dir * len * .55f, fy + u * .06f, u * .008f, u * .008f, SKIN_DARK, alpha);  // dobra do dedo
            blob(c, x1, fy, u * .050f, u * .060f, 0, 0xFFF3D2BB, alpha);                               // unha
        }
        capsule(c, dir * u * .22f, u * .30f, dir * u * .04f, -u * .42f, u * .095f, u * .070f, SKIN_DARK, alpha);   // polegar
        capsule(c, dir * u * .22f, u * .28f, dir * u * .04f, -u * .42f, u * .080f, u * .058f, SKIN_LIGHT, alpha);
        blob(c, dir * u * .04f, -u * .44f, u * .050f, u * .055f, 0, 0xFFF3D2BB, alpha);
        c.restore();
    }

    /** Tênis visto de cima, com o bico para cima: sola, cabedal, biqueira, cadarço, língua e meia; e um pedaço da calça que some. */
    private void sneaker(Canvas c, float fx, float fy, float r, float press, int side, int alpha) {
        float sc = r * 1.25f * (1 - press * .04f);
        c.save();
        c.translate(fx, fy + press * r * .05f);
        c.rotate(side == 0 ? -4 : 4);
        c.scale(sc, sc);
        // calça de moletom branca: barra larga que desce do tornozelo e some para baixo, com listra preta e punho canelado
        handPaint.setStyle(Paint.Style.FILL);
        handPaint.setShader(new android.graphics.LinearGradient(0, .30f, 0, 1.10f, 0xFFF3F4F7, 0x00F3F4F7, android.graphics.Shader.TileMode.CLAMP));
        handPaint.setAlpha(alpha);
        rect.set(-.19f, .30f, .19f, 1.10f);
        c.drawRoundRect(rect, .07f, .07f, handPaint);
        handPaint.setShader(new android.graphics.LinearGradient(0, .30f, 0, .95f, 0xFF14151A, 0x0014151A, android.graphics.Shader.TileMode.CLAMP));
        handPaint.setAlpha(alpha);
        rect.set(.10f, .32f, .125f, .95f);
        c.drawRect(rect, handPaint);                                                       // listra preta lateral
        handPaint.setShader(new android.graphics.LinearGradient(-.19f, 0, .19f, 0, 0x22000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP));
        rect.set(-.19f, .32f, .19f, .95f);
        c.drawRect(rect, handPaint);                                                       // sombra de dobra
        handPaint.setShader(null);
        for (int i = 0; i < 3; i++) poly(c, -.17f, .42f + i * .12f, .17f, .44f + i * .12f, .003f, .003f, 0x22000000, alpha);  // dobras do tecido
        blob(c, .02f, .04f, .21f, .45f, 0, 0x66000000, alpha / 2);                       // sombra no pedal
        // sola branca (contorno externo)
        shoePath(1f);
        handPaint.setColor(0xFFF2F3F5); handPaint.setAlpha(alpha);
        c.drawPath(handPath, handPaint);
        // cabedal escuro, um pouco menor, com brilho
        shoePath(.86f);
        handPaint.setShader(new android.graphics.LinearGradient(-.15f, -.4f, .15f, .4f, 0xFF4A5268, 0xFF1E2230, android.graphics.Shader.TileMode.CLAMP));
        handPaint.setAlpha(alpha);
        c.drawPath(handPath, handPaint);
        handPaint.setShader(null);
        // biqueira e detalhes
        blob(c, 0, -.31f, .11f, .10f, 0, 0xFFF2F3F5, alpha);                              // biqueira branca
        blob(c, 0, -.30f, .095f, .08f, 0, 0xFF3A4156, alpha);
        poly(c, -.13f, -.17f, .13f, -.17f, .008f, .008f, 0xFFF2F3F5, alpha);              // faixa branca
        blob(c, 0, .03f, .08f, .21f, 0, 0xFF2A3042, alpha);                               // língua
        for (int i = 0; i < 5; i++) {                                                     // cadarço branco, bem visível
            float ly = -.13f + i * .075f;
            poly(c, -.095f, ly, .095f, ly, .014f, .014f, 0xFFFFFFFF, alpha);
            blob(c, -.095f, ly, .014f, .014f, 0, 0xFFFFFFFF, alpha);
            blob(c, .095f, ly, .014f, .014f, 0, 0xFFFFFFFF, alpha);
        }
        capsule(c, -.13f, .23f, .13f, .23f, .045f, .045f, 0xFF16171B, alpha);             // punho canelado preto da calça
        for (int i = 0; i < 9; i++) poly(c, -.12f + i * .03f, .19f, -.12f + i * .03f, .27f, .0018f, .0018f, 0xFF3A3C44, alpha);
        poly(c, -.08f, .35f, .08f, .35f, .030f, .030f, 0xFFF2F3F5, alpha);                // tira do calcanhar
        c.restore();
    }

    private void shoePath(float k) {
        handPath.reset();
        handPath.moveTo(0, -.46f * k);
        handPath.cubicTo(.17f * k, -.46f * k, .20f * k, -.24f * k, .17f * k, -.06f * k);
        handPath.cubicTo(.15f * k, .14f * k, .16f * k, .30f * k, .13f * k, .42f * k);
        handPath.cubicTo(.08f * k, .48f * k, -.08f * k, .48f * k, -.13f * k, .42f * k);
        handPath.cubicTo(-.16f * k, .30f * k, -.15f * k, .14f * k, -.17f * k, -.06f * k);
        handPath.cubicTo(-.20f * k, -.24f * k, -.17f * k, -.46f * k, 0, -.46f * k);
        handPath.close();
        handPaint.setStyle(Paint.Style.FILL);
    }

    /** Mãos, baquetas e pés: o braço inteiro acompanha cada batida; o pé e um pedaço da perna aparecem no bumbo e no pedal do chimbal. */
    private boolean drawHands(Canvas c, long now) {
        boolean any = false;
        float H = getHeight(), W = getWidth();
        for (int h = 0; h < 2; h++) {
            if (hHit[h] == 0) continue;
            long idle = freezeHands ? 0 : now - hHit[h];
            if (idle >= HAND_HOLD_MS + HAND_FADE_MS) continue;
            any = true;
            int alpha = (int) (255 * (idle < HAND_HOLD_MS ? 1f : 1 - (idle - HAND_HOLD_MS) / (float) HAND_FADE_MS));
            float age = freezeHands ? 40 : idle;
            float lift = age < 40 ? .5f * (1 - age / 40f) : age < 160 ? .6f * (age - 40) / 120f : .6f;
            float flex = age < 90 ? (float) Math.sin(age / 90f * Math.PI) * (1 - age / 180f) : 0;   // a baqueta dobra na batida
            float tx = freezeHands ? hToX[h] : handTipX(h, now), ty = (freezeHands ? hToY[h] : handTipY(h, now)) - lift * H * .075f;
            int dir = h == 0 ? -1 : 1;
            float L = H * .36f;
            float swing = (tx / W - .5f) * H * .10f;                       // o pulso gira conforme o lado do kit
            float hx = tx + dir * L * .20f - swing, hy = ty + L * .97f + lift * H * .02f;
            float shx = W * (h == 0 ? .40f : .60f), shy = H * 1.60f;        // rumo do ombro (fora da tela)
            // sombra da baqueta e do braço no instrumento
            poly(c, tx + H * .014f, ty + H * .024f, hx + H * .014f, hy + H * .024f, H * .006f, H * .011f, 0xFF000000, alpha / 4);
            fullArm(c, shx, shy, hx, hy, dir, H, alpha);
            gripHandBack(c, hx, hy, H, alpha);
            stickCurve(c, hx - (tx - hx) * .10f, hy - (ty - hy) * .10f, tx, ty, dir * flex * H * .022f, H * .0105f, H * .0052f, alpha);
            gripHand(c, hx, hy, tx, ty, dir, H, alpha);
        }
        for (int sd = 0; sd < 2; sd++) {
            if (fHit[sd] == 0) continue;
            long idle = freezeHands ? 0 : now - fHit[sd];
            if (idle >= HAND_HOLD_MS + HAND_FADE_MS) continue;
            any = true;
            int alpha = (int) (255 * (idle < HAND_HOLD_MS ? 1f : 1 - (idle - HAND_HOLD_MS) / (float) HAND_FADE_MS));
            float age = freezeHands ? 50 : idle;
            float press = age < 60 ? age / 60f : age < 220 ? 1 - (age - 60) / 160f : 0;
            sneaker(c, fX[sd], fY[sd], fR[sd] * 1.05f, press, sd, alpha);
        }
        return any;
    }

    private void gripHandBack(Canvas c, float hx, float hy, float H, int alpha) {
        blob(c, hx, hy + H * .02f, H * .040f, H * .050f, 0, SKIN_DARK, alpha);   // pulso
    }
}
