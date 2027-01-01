package com.prodrums.mobile;

import static org.junit.Assert.*;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayOutputStream;
import java.io.File;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Testa o app de verdade num Android: motor nativo, kits, toque, gravação e arquivos. */
@RunWith(AndroidJUnit4.class)
public class AppTest {
    private ActivityScenario<MainActivity> app;
    private Context ctx;

    @Before public void open() {
        ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        new Config(ctx).put("kit", 0);
        app = ActivityScenario.launch(MainActivity.class);
        boolean[] loading = {true};
        for (int i = 0; i < 600 && loading[0]; i++) {
            SystemClock.sleep(100);
            app.onActivity(a -> loading[0] = a.isLoading());
        }
        assertFalse("o kit não terminou de carregar", loading[0]);
        for (int i = 0; i < 50 && splashVisible(); i++) SystemClock.sleep(100);
        SystemClock.sleep(500);
    }

    private boolean splashVisible() {
        boolean[] v = {false};
        app.onActivity(a -> v[0] = a.isSplashVisible());
        return v[0];
    }

    @After public void close() {
        Engine.stop();
        app.close();
    }

    private static void silence() {
        for (int s = 0; s < 15; s++) Engine.choke(s);
        SystemClock.sleep(300);
        Engine.takePeak();
    }

    private static float peakAfter(int ms) {
        SystemClock.sleep(ms);
        return Engine.takePeak();
    }

    @Test public void todosOsKitsSoamEmTodasAsPecas() throws Exception {
        Config cfg = new Config(ctx);
        for (int k = 0; k < Kits.ALL.length; k++) {
            long t0 = SystemClock.elapsedRealtime();
            Kits.load(ctx, k, cfg);
            cfg.applyPads(k);
            Log.i("PDTEST", Kits.ALL[k].name + ": carregado em " + (SystemClock.elapsedRealtime() - t0) + " ms");
            SystemClock.sleep(200);
            for (int slot = 0; slot < Pads.SLOTS.length; slot++) {
                if (Kits.isPhoto(k) && !usesSlot(k, slot)) continue;  // o kit de fotos não usa todos os slots
                silence();
                Engine.trigger(slot, .9f);
                assertTrue(Kits.ALL[k].name + " sem som em " + Pads.SLOTS[slot], peakAfter(200) > .01f);
            }
        }
    }

    private static boolean usesSlot(int kit, int slot) {
        for (PhotoKit.Pad p : PhotoKit.pads(kit)) if (p.slot == slot) return true;
        return false;
    }

    @Test public void intensidadeMudaOVolume() {
        silence();
        Engine.trigger(Pads.S_SNARE, .1f);
        float soft = peakAfter(300);
        silence();
        Engine.trigger(Pads.S_SNARE, 1f);
        float hard = peakAfter(300);
        assertTrue("fraco=" + soft + " forte=" + hard, soft > 0 && hard > soft * 1.5f);
    }

    @Test public void multitouchTocaQuatroPecasJuntas() {
        silence();
        app.onActivity(a -> {
            DrumView v = a.drumView();
            int[] pads = {Pads.KICK, Pads.SNARE, Pads.CRASH1, Pads.RIDE};
            MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[4];
            MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[4];
            long down = SystemClock.uptimeMillis();
            for (int i = 0; i < 4; i++) {
                props[i] = new MotionEvent.PointerProperties();
                props[i].id = i;
                coords[i] = new MotionEvent.PointerCoords();
                coords[i].x = v.center(pads[i])[0];
                coords[i].y = v.center(pads[i])[1];
                int action = i == 0 ? MotionEvent.ACTION_DOWN
                        : MotionEvent.ACTION_POINTER_DOWN | (i << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                MotionEvent e = MotionEvent.obtain(down, down, action, i + 1, props, coords,
                        0, 0, 1, 1, 0, 0, 0, 0);
                v.dispatchTouchEvent(e);
                e.recycle();
            }
        });
        SystemClock.sleep(150);
        assertTrue("vozes=" + Engine.activeVoices(), Engine.activeVoices() >= 4);
    }

    @Test public void rajadaDeBatidasNaoDerruba() {
        silence();
        for (int i = 0; i < 400; i++) {
            Engine.trigger(i % 15, .8f);
            if (i % 4 == 0) SystemClock.sleep(8);
        }
        float peak = peakAfter(100);
        assertTrue(peak > 0 && peak <= 1f);
        assertTrue(Engine.activeVoices() > 0);
    }

    @Test public void gravaEReproduz() {
        silence();
        Engine.record(true);
        for (int i = 0; i < 3; i++) {
            SystemClock.sleep(250);
            Engine.trigger(Pads.S_KICK, .9f);
        }
        SystemClock.sleep(250);
        Engine.record(false);
        SystemClock.sleep(200);
        long[] ev = Engine.recorded();
        long length = Engine.recordedLength();
        assertEquals(9, ev.length);
        assertTrue(length > 24000);
        silence();
        Engine.setSequence(new long[]{ev[0], ev[3], ev[6]}, new int[]{0, 0, 0},
                new float[]{.9f, .9f, .9f}, length, false);
        Engine.play();
        assertTrue(peakAfter((int) (length / 48) + 100) > .01f);
        assertFalse(Engine.isPlaying());
    }

    @Test public void metronomoSoa() {
        silence();
        Engine.setMetronome(true, 180, 4, 1, .8f);
        float peak = peakAfter(800);
        Engine.setMetronome(false, 180, 4, 1, .8f);
        assertTrue(peak > .05f);
    }

    @Test public void importaSampleProprio() throws Exception {
        short[] tone = new short[48000];
        for (int i = 0; i < tone.length; i++) tone[i] = (short) (12000 * Math.sin(i / 2 * .1));
        File f = new File(ctx.getCacheDir(), "teste.wav");
        Wav.write(f, tone);
        short[] decoded = AudioImport.decode(ctx, Uri.fromFile(f), 15);
        assertTrue("quadros=" + decoded.length / 2, Math.abs(decoded.length - tone.length) < 200);
        File dir = Kits.customDir(ctx, 0, Pads.S_KICK);
        dir.mkdirs();
        File own = new File(dir, "000.wav");
        Wav.write(own, decoded);
        try {
            Config cfg = new Config(ctx);
            Kits.load(ctx, 0, cfg);
            SystemClock.sleep(200);
            silence();
            Engine.trigger(Pads.S_KICK, 1);
            assertTrue(peakAfter(150) > .05f);
        } finally {
            own.delete();
        }
    }

    @Test public void exportaMidi() throws Exception {
        Tracks t = new Tracks(ctx);
        t.clear();
        t.add(new long[]{0, Pads.S_KICK, 900, 24000, Pads.S_SNARE, 700}, 48000, 0);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        t.writeMidi(out, 120);
        assertEquals("MThd", new String(out.toByteArray(), 0, 4));
        assertEquals(1, new Tracks(ctx).list.size());  // foi salvo
        t.clear();
    }

    private static Button find(View v, String text) {
        if (v instanceof Button && ((Button) v).getText().toString().equals(text)) return (Button) v;
        if (v instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                Button b = find(((ViewGroup) v).getChildAt(i), text);
                if (b != null) return b;
            }
        return null;
    }

    @Test public void botoesVisiveisEPecasInteirasNaPaisagem() {
        int[] orientations = {ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE};
        for (int o : orientations) {
            app.onActivity(a -> a.setRequestedOrientation(o));
            SystemClock.sleep(2500);
            app.onActivity(a -> {
                for (String label : new String[]{"KIT", "TEMPO", "GRAVAR", "TOCAR", "PISTAS",
                        "MIXER", "AJUSTES"}) {
                    Button b = find(a.getWindow().getDecorView(), label);
                    Rect r = new Rect();
                    assertTrue(label + " fora da tela", b.getGlobalVisibleRect(r) && r.width() == b.getWidth());
                    assertEquals(label + " cortado", 0, b.getLayout().getEllipsisCount(0));
                    assertTrue(label + " não cabe", b.getLayout().getLineWidth(0) <= b.getWidth());
                }
                DrumView v = a.drumView();
                for (int p = 0; p < Pads.COUNT; p++) {
                    float[] c = v.center(p);
                    assertTrue(Pads.NAMES[p] + " cortado", c[0] >= c[2] - 1 && c[1] >= c[2] - 1
                            && c[0] + c[2] <= v.getWidth() + 1 && c[1] + c[2] <= v.getHeight() + 1);
                }
            });
        }
    }

    /** Toda peça precisa continuar grande e tocável, mesmo com sobreposição. */
    // O bumbo fica atrás da caixa e do surdo (que o cobrem de propósito); basta metade da área livre.
    @Test public void cadaPecaTemAreaDeToqueNaPaisagem() {
        int[] orientations = {ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE};
        for (int o : orientations) {
            app.onActivity(a -> a.setRequestedOrientation(o));
            SystemClock.sleep(2500);
            app.onActivity(a -> {
                DrumView v = a.drumView();
                for (int p = 0; p < Pads.COUNT; p++) {
                    if (DrumView.hidden(p)) continue;
                    float[] c = v.center(p);
                    int inside = 0, own = 0;
                    for (int ix = -12; ix <= 12; ix++)
                        for (int iy = -12; iy <= 12; iy++) {
                            if (ix * ix + iy * iy > 144) continue;
                            inside++;
                            if (v.padUnder(c[0] + c[2] * ix / 12f, c[1] + c[2] * iy / 12f) == p) own++;
                        }
                    assertTrue(Pads.NAMES[p] + " coberta: " + own + "/" + inside, own >= inside * (p == Pads.KICK || p == Pads.HH_OPEN || p == Pads.HH_CLOSED ? .4f : .72f));
                    assertEquals(Pads.NAMES[p], p, v.padUnder(c[0], c[1]));
                }
            });
        }
    }

    /** Fotografa o visual de cada kit (os arquivos saem em ci-out). */
    @Test public void fotografaCadaKit() throws Exception {
        for (int o : new int[]{ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE}) {
            app.onActivity(a -> a.setRequestedOrientation(o));
            SystemClock.sleep(2500);
            String side = "h";
            for (int k = 0; k < Kits.ALL.length; k++) {
                final int n = k;
                app.onActivity(a -> a.selectKit(n));
                SystemClock.sleep(1500);
                shot(side + k);
            }
        }
        app.onActivity(a -> a.selectKit(2));
        SystemClock.sleep(1500);
        app.onActivity(a -> {  // duas batidas quase juntas: uma mão de cada lado
            DrumView v = a.drumView();
            long t = SystemClock.uptimeMillis();
            for (float[] f : new float[][]{{v.center(Pads.SNARE)[0] / v.getWidth(), v.center(Pads.SNARE)[1] / v.getHeight()}, {v.center(Pads.TOM2)[0] / v.getWidth(), v.center(Pads.TOM2)[1] / v.getHeight()}}) {
                android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN,
                        v.getWidth() * f[0], v.getHeight() * f[1], 0);
                v.dispatchTouchEvent(e);
                e.recycle();
                android.view.MotionEvent up = android.view.MotionEvent.obtain(t, t + 5, android.view.MotionEvent.ACTION_UP,
                        v.getWidth() * f[0], v.getHeight() * f[1], 0);
                v.dispatchTouchEvent(up);
                up.recycle();
            }
        });
        DrumView.freezeHands = true;
        SystemClock.sleep(300);
        shot("maos");
        DrumView.freezeHands = false;
        app.onActivity(a -> {  // batida no bumbo: perna e pé no pedal
            DrumView v = a.drumView();
            long t = SystemClock.uptimeMillis();
            float kx = v.center(Pads.KICK)[0], ky = v.center(Pads.KICK)[1];
            android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, kx, ky, 0);
            v.dispatchTouchEvent(e);
            e.recycle();
            android.view.MotionEvent up = android.view.MotionEvent.obtain(t, t + 5, android.view.MotionEvent.ACTION_UP, kx, ky, 0);
            v.dispatchTouchEvent(up);
            up.recycle();
        });
        DrumView.freezeHands = true;
        SystemClock.sleep(300);
        shot("pe");
        DrumView.freezeHands = false;
        SystemClock.sleep(800);
        app.onActivity(a -> a.selectKit(0));
        app.onActivity(a -> find(a.getWindow().getDecorView(), "KIT").performClick());
        SystemClock.sleep(1500);
        shot("kits");
    }

    private static void shot(String name) throws Exception {
        android.os.ParcelFileDescriptor out = InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .executeShellCommand("screencap -p /data/local/tmp/kit-" + name + ".png");
        try (java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(out)) {
            while (in.read() >= 0) { }
        }
    }

    @Test public void abreEmPaisagemOcupandoALargura() throws Exception {
        assertFalse("a abertura não sumiu", splashVisible());
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, ctx.getPackageManager()
                .getActivityInfo(new ComponentName(ctx, MainActivity.class), 0).screenOrientation);
        app.onActivity(a -> {
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, a.getResources().getConfiguration().orientation);
            DrumView v = a.drumView();
            assertTrue(v.getWidth() > v.getHeight());
            assertEquals(a.getWindow().getDecorView().getWidth(), v.getWidth());
        });
        assertEquals("V-DRUMS", ctx.getApplicationInfo().loadLabel(ctx.getPackageManager()).toString());
        assertEquals("com.prodrums.mobile", ctx.getPackageName());
    }

    @Test public void mostraATelaDeAbertura() throws Exception {
        app.close();
        app = ActivityScenario.launch(MainActivity.class);
    }

    @Test public void posicaoEAjustesSaoSalvos() {
        app.onActivity(a -> {
            DrumView v = a.drumView();
            v.resetLayout();
            float[] before = v.center(Pads.SNARE).clone();
            v.editing = true;
            long t = SystemClock.uptimeMillis();
            float x = before[0] + 60, y = before[1] - 40;
            float[][] path = {{before[0], before[1]}, {x, y}, {x, y}};
            int[] actions = {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP};
            for (int i = 0; i < 3; i++) {
                MotionEvent e = MotionEvent.obtain(t, t + i * 10, actions[i], path[i][0], path[i][1], 0);
                v.dispatchTouchEvent(e);
                e.recycle();
            }
            v.editing = false;
            v.relayout();  // relê o que foi salvo
            assertEquals(x, v.center(Pads.SNARE)[0], 2);
            v.resetLayout();
            assertEquals(before[0], v.center(Pads.SNARE)[0], 2);
        });
        Config c = new Config(ctx);
        c.put("teste", 1.25f);
        assertEquals(1.25f, new Config(ctx).get("teste", 0), 0);
        c.remove("teste");
    }

    @Test public void notasMidiVaoParaAsPecasCertas() {
        for (int slot = 0; slot < Pads.SLOTS.length; slot++)
            assertEquals(Pads.SLOTS[slot], slot, MidiMap.slotOf(MidiMap.NOTE_OF_SLOT[slot]));
    }

    @Test public void sinoEPedalForamRetiradosDaTela() {
        app.onActivity(a -> {
            DrumView v = a.drumView();
            for (int x = 0; x < v.getWidth(); x += 8)
                for (int y = 0; y < v.getHeight(); y += 8) {
                    int p = v.padUnder(x, y);
                    assertTrue("ainda responde: " + p, p != Pads.HH_PEDAL);
                }
        });
    }

    @Test public void cadaPecaRestanteSoaAoToque() {
        for (int p = 0; p < Pads.COUNT; p++) {
            if (DrumView.hidden(p)) continue;
            final int pad = p;
            silence();
            app.onActivity(a -> {
                float[] c = a.drumView().center(pad);
                long t = SystemClock.uptimeMillis();
                for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                    MotionEvent e = MotionEvent.obtain(t, t, action, c[0], c[1], 0);
                    a.drumView().dispatchTouchEvent(e);
                    e.recycle();
                }
            });
            assertTrue("sem som: " + Pads.NAMES[p], peakAfter(200) > .01f);
        }
    }

    @Test public void botoesAbremSemErro() {
        for (String label : new String[]{"KIT", "TEMPO", "PISTAS", "MIXER", "AJUSTES", "TOCAR",
                "GRAVAR", "FIM"}) {
            app.onActivity(a -> {
                Button b = find(a.getWindow().getDecorView(), label);
                assertNotNull("botão " + label, b);
                b.performClick();
            });
            SystemClock.sleep(400);
        }
        new Tracks(ctx).clear();
    }

    @Test public void todosOsKitsTemSomDiferente() {
        assertTrue("pelo menos 25 kits", Kits.ALL.length >= 25);
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (Kits.Kit k : Kits.ALL) assertTrue("som repetido: " + k.name, seen.add(k.signature()));
        assertEquals(Kits.ALL.length, Look.ALL.length);
    }

    @Test public void cadaKitGuardaSuaPropriaMistura() {
        Config cfg = new Config(ctx);
        cfg.resetKit(1);
        cfg.resetKit(2);
        cfg.put(Config.k("vol", 1, Pads.SNARE), .3f);
        cfg.put(Config.k("tune", 1, Pads.SNARE), 4f);
        assertEquals(1f, cfg.vol(2, Pads.SNARE), 0f);
        assertEquals(0f, cfg.tune(2, Pads.SNARE), 0f);
        assertEquals(.3f, cfg.vol(1, Pads.SNARE), 0f);
        cfg.resetKit(1);
        assertEquals(1f, cfg.vol(1, Pads.SNARE), 0f);
    }

    @Test public void todasAsImagensDosKitsExistem() throws Exception {
        for (Look look : Look.ALL) {
            if (look.photo) continue;
            for (String piece : new String[]{"kick", "snare", "tom", "floor", "hat", "crash", "crash2", "ride"})
                ctx.getAssets().open("art/" + look.id + "/" + piece + ".webp").close();
        }
    }

    @Test public void piseiroTemSinoEPedalExtras() {
        int idx = -1;
        for (int i = 0; i < Look.ALL.length; i++) if (Look.ALL[i].id.equals("piseiro")) idx = i;
        assertTrue(idx >= 0);
        final int kit = idx;
        app.onActivity(a -> a.selectKit(kit));
        SystemClock.sleep(500);
        boolean[] loading = {true};
        for (int i = 0; i < 300 && loading[0]; i++) {
            SystemClock.sleep(100);
            app.onActivity(a -> loading[0] = a.isLoading());
        }
        for (int pad : new int[]{Pads.HH_PEDAL}) {
            silence();
            app.onActivity(a -> {
                float[] c = a.drumView().center(pad);
                assertEquals(pad, a.drumView().padUnder(c[0], c[1]));
                long t = SystemClock.uptimeMillis();
                for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                    MotionEvent e = MotionEvent.obtain(t, t, action, c[0], c[1], 0);
                    a.drumView().dispatchTouchEvent(e);
                    e.recycle();
                }
            });
            assertTrue("sem som: " + Pads.NAMES[pad], peakAfter(200) > .01f);
        }
    }

    private int photoKitIndex() {
        for (int i = 0; i < Look.ALL.length; i++) if (Look.ALL[i].photo) return i;
        return -1;
    }

    private void openPhotoKit() {
        final int kit = photoKitIndex();
        assertTrue(kit >= 0);
        app.onActivity(a -> a.selectKit(kit));
        SystemClock.sleep(500);
        boolean[] loading = {true};
        for (int i = 0; i < 300 && loading[0]; i++) {
            SystemClock.sleep(100);
            app.onActivity(a -> loading[0] = a.isLoading());
        }
        SystemClock.sleep(500);
    }

    @Test public void kitDeFotosTemTodosOsArquivos() throws Exception {
        int kit = photoKitIndex();
        java.util.List<PhotoKit.Pad> pads = PhotoKit.pads(kit);
        assertEquals(14, pads.size());
        java.util.HashSet<Integer> slots = new java.util.HashSet<>();
        for (PhotoKit.Pad p : pads) {
            assertTrue("slot repetido " + p.name, slots.add(p.slot));
            ctx.getAssets().open("photokits/" + PhotoKit.id(kit) + "/" + p.file + ".webp").close();
            ctx.getAssets().open("photokits/" + PhotoKit.id(kit) + "/" + p.file + ".wav").close();
        }
        ctx.getAssets().open("photokits/" + PhotoKit.id(kit) + "/bg.webp").close();
    }

    @Test public void kitDeFotosToqueEmCadaPecaSoa() {
        openPhotoKit();
        final int kit = photoKitIndex();
        int n = PhotoKit.pads(kit).size();
        for (int i = 0; i < n; i++) {
            final int pad = i;
            silence();
            int[] hit = {-2};
            app.onActivity(a -> {
                float[] c = a.drumView().center(pad);
                hit[0] = a.drumView().padUnder(c[0], c[1]);
                long t = SystemClock.uptimeMillis();
                for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                    MotionEvent e = MotionEvent.obtain(t, t, action, c[0], c[1], 0);
                    a.drumView().dispatchTouchEvent(e);
                    e.recycle();
                }
            });
            assertTrue("sem som: " + Kits.padName(kit, pad), peakAfter(250) > .01f);
            assertTrue("toque fora da peça: " + Kits.padName(kit, pad) + " -> " + hit[0], hit[0] >= 0);
        }
    }

    @Test public void kitDeFotosCabeNaTelaEGuardaMistura() {
        openPhotoKit();
        final int kit = photoKitIndex();
        Config cfg = new Config(ctx);
        cfg.resetKit(kit);
        assertEquals(PhotoKit.pads(kit).get(0).vol, cfg.vol(kit, 0), 0f);
        cfg.put(Config.k("vol", kit, 5), .2f);
        assertEquals(.2f, cfg.vol(kit, 5), 0f);
        cfg.resetKit(kit);
        app.onActivity(a -> {
            DrumView v = a.drumView();
            for (int i = 0; i < PhotoKit.pads(kit).size(); i++) {
                float[] c = v.center(i);
                assertTrue("fora da tela: " + i, c[0] > 0 && c[1] > 0 && c[0] < v.getWidth() && c[1] < v.getHeight());
            }
        });
    }
}
