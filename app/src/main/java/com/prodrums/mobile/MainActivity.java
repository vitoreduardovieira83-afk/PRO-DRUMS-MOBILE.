package com.prodrums.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.io.File;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    private static final int PICK_SAMPLE = 1, PICK_BACKING = 2, SAVE_MIDI = 3;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Config cfg;
    private DrumView drums;
    private Tracks tracks;
    private MidiInput midi;
    private TextView lcd, lcdSub;
    private LinearLayout header, display;
    private ImageView splash;
    private long splashSince;
    private Button recButton, playButton, metroButton;
    private LinearLayout editBar, toolbar;
    private Button kitButton, tracksButton, mixerButton, settingsButton;
    private boolean recording, loading;
    private long recordStarted;
    private int kit, importSlot;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PadArt.init(this);
        PhotoKit.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        // Ocupa também a faixa ao lado da câmera.
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams window = getWindow().getAttributes();
            window.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(window);
        }
        cfg = new Config(this);
        tracks = new Tracks(this);
        kit = cfg.getInt("kit", 0);
        drums = new DrumView(this, cfg);
        midi = new MidiInput(this, drums::flash);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B0C10);

        header = new LinearLayout(this);
        header.setPadding(dp(6), dp(4), dp(6), dp(4));
        display = new LinearLayout(this);
        display.setOrientation(LinearLayout.HORIZONTAL);
        display.setGravity(Gravity.CENTER_VERTICAL);
        display.setPadding(dp(8), dp(4), dp(10), dp(4));
        display.setOnClickListener(v -> chooseKit());
        lcd = new TextView(this);
        lcd.setTextSize(16);
        lcd.setTypeface(Typeface.DEFAULT_BOLD);
        lcd.setLetterSpacing(.08f);
        lcd.setSingleLine(true);
        lcdSub = new TextView(this);
        lcdSub.setTextSize(11);
        lcdSub.setTextColor(0xFF9AA0AD);
        lcdSub.setSingleLine(true);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.splash);
        LinearLayout.LayoutParams logoSize = new LinearLayout.LayoutParams(dp(42), dp(42), 0);
        logoSize.setMargins(0, 0, dp(10), 0);
        display.addView(logo, logoSize);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(lcd);
        texts.addView(lcdSub);
        display.addView(texts);
        header.addView(display);

        toolbar = new LinearLayout(this);
        kitButton = tool("KIT", Icon.KIT, v -> chooseKit());
        metroButton = tool("TEMPO", Icon.TEMPO, v -> metronomeDialog());
        recButton = tool("GRAVAR", Icon.REC, v -> toggleRecord());
        playButton = tool("TOCAR", Icon.PLAY, v -> togglePlay());
        tracksButton = tool("PISTAS", Icon.TRACKS, v -> tracksDialog());
        mixerButton = tool("MIXER", Icon.MIXER, v -> mixerDialog());
        settingsButton = tool("AJUSTES", Icon.SETTINGS, v -> settingsDialog());
        header.addView(toolbar);
        root.addView(header);
        arrangeHeader(getResources().getConfiguration());

        editBar = new LinearLayout(this);
        button(editBar, "MENOR", v -> drums.resize(.92f));
        button(editBar, "MAIOR", v -> drums.resize(1.08f));
        button(editBar, "PADRÃO", v -> drums.resetLayout());
        button(editBar, "CONCLUIR", v -> setEditing(false));
        editBar.setVisibility(View.GONE);
        root.addView(editBar);

        root.addView(drums, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        // Abertura com a identidade visual enquanto o primeiro kit carrega.
        splash = new ImageView(this);
        splash.setImageResource(R.drawable.splash);
        splash.setScaleType(ImageView.ScaleType.FIT_CENTER);
        splash.setBackgroundColor(0xFF000000);
        splash.setClickable(true);
        splashSince = SystemClock.uptimeMillis();
        FrameLayout frame = new FrameLayout(this);
        frame.addView(root);
        frame.addView(splash);
        // Usa a tela inteira; só os controles e as peças desviam da câmera.
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            int left = 0, right = 0;
            if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                left = insets.getDisplayCutout().getSafeInsetLeft();
                right = insets.getDisplayCutout().getSafeInsetRight();
            }
            header.setPadding(dp(6) + left, dp(4), dp(6) + right, dp(4));
            editBar.setPadding(left, 0, right, 0);
            drums.setSafeArea(left, right);
            return insets;
        });
        setContentView(frame);
        fullScreen();
        applyMetronome();
        loadKit();
    }

    @Override protected void onResume() {
        super.onResume();
        Engine.start();
        midi.open();
    }

    @Override protected void onPause() {
        if (recording) {
            Engine.record(false);
            SystemClock.sleep(60);  // o áudio precisa processar o comando
            keepTake();
        }
        Engine.stop();
        SystemClock.sleep(20);
        midi.close();
        Engine.shutdown();
        updatePlayLabels();
        super.onPause();
    }

    @Override protected void onDestroy() {
        loader.shutdown();
        super.onDestroy();
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private static GradientDrawable box(int top, int bottom, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setCornerRadius(radius);
        g.setStroke(2, stroke);
        return g;
    }

    private Button tool(String text, int icon, View.OnClickListener l) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text);
        b.setTextSize(9);
        b.setTextColor(0xFFD8DBE2);
        b.setSingleLine(true);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setStateListAnimator(null);
        b.setBackground(box(0xFF262A34, 0xFF15171E, 0x22FFFFFF, dp(12)));
        b.setPadding(0, dp(7), 0, dp(5));
        b.setCompoundDrawablePadding(dp(2));
        setIcon(b, icon, 0xFFD8DBE2);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1);
        p.setMargins(dp(2), 0, dp(2), 0);
        toolbar.addView(b, p);
        return b;
    }

    private void setIcon(Button b, int icon, int color) {
        b.setCompoundDrawables(null, new Icon(icon, color, dp(21)), null, null);
    }

    /** Vertical: painel em cima da barra. Horizontal: lado a lado, para sobrar tela. */
    private void arrangeHeader(Configuration c) {
        boolean wide = c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        header.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams d = new LinearLayout.LayoutParams(
                wide ? 0 : LinearLayout.LayoutParams.MATCH_PARENT, wide ? dp(52) : LinearLayout.LayoutParams.WRAP_CONTENT,
                wide ? 1 : 0);
        d.setMargins(dp(2), 0, dp(2), wide ? 0 : dp(4));
        display.setLayoutParams(d);
        toolbar.setLayoutParams(new LinearLayout.LayoutParams(
                wide ? 0 : LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                wide ? 2.4f : 0));
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        arrangeHeader(c);
    }

    /** Tela cheia: sobra mais espaço para as peças e evita toques na barra do sistema. */
    @SuppressWarnings("deprecation")
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) fullScreen();
    }

    @SuppressWarnings("deprecation")
    private void fullScreen() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private Button button(LinearLayout parent, String text, View.OnClickListener l) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text);
        b.setTextColor(0xFFE6E8EC);
        b.setOnClickListener(l);
        parent.addView(b);
        return b;
    }

    boolean isLoading() { return loading; }
    DrumView drumView() { return drums; }

    private void status() {
        Look look = Look.ALL[kit];
        lcd.setText(Kits.ALL[kit].name.toUpperCase());
        lcd.setTextColor(look.accent);
        lcdSub.setText((loading ? "Carregando…" : Math.round(cfg.get("bpm", 100)) + " BPM  •  "
                + tracks.list.size() + (tracks.list.size() == 1 ? " pista" : " pistas")));
        display.setBackground(box(0xFF1C1F28, 0xFF101218, (look.accent & 0x00FFFFFF) | 0x66000000, dp(12)));
    }

    boolean isSplashVisible() { return splash != null; }

    private void hideSplash() {
        if (splash == null) return;
        long left = 1500 - (SystemClock.uptimeMillis() - splashSince);
        main.postDelayed(() -> {
            if (splash == null) return;
            final View old = splash;
            splash = null;
            old.animate().alpha(0).setDuration(250).withEndAction(() -> old.setVisibility(View.GONE));
        }, Math.max(0, left));
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void loadKit() {
        loading = true;
        status();
        final int k = kit;
        cfg.applyPads(k);
        loader.execute(() -> {
            String error = null;
            try { Kits.load(this, k, cfg); }
            catch (Exception | OutOfMemoryError e) { error = String.valueOf(e.getMessage()); }
            final String err = error;
            main.post(() -> {
                loading = false;
                status();
                hideSplash();
                if (err != null) toast("Falha ao carregar o kit: " + err);
            });
        });
    }

    private void chooseKit() {
        LinearLayout l = panel();
        final AlertDialog[] dialog = new AlertDialog[1];
        final View[] cards = new View[Kits.ALL.length];
        for (int i = 0; i < Kits.ALL.length; i++) {
            final int n = i;
            Look look = Look.ALL[i];
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(10), dp(16), dp(10));
            int tint = 0xFF000000 | ((look.accent & 0xFCFCFC) >>> 2);
            card.setBackground(box(tint, 0xFF0B0C10, i == kit ? look.accent : 0x33FFFFFF, dp(14)));
            TextView name = new TextView(this);
            name.setText(Kits.ALL[i].name);
            name.setTextSize(17);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setTextColor(look.accent);
            TextView info = new TextView(this);
            info.setText(look.series + " — " + look.tagline);
            info.setTextSize(12);
            info.setTextColor(0xFFD8DBE2);
            LinearLayout swatches = new LinearLayout(this);
            swatches.setPadding(0, dp(6), 0, 0);
            for (int color : new int[]{look.shellLight, look.shellDark, look.hoop, look.accent}) {
                View dot = new View(this);
                dot.setBackground(box(color, color, 0x55FFFFFF, dp(9)));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(18), dp(18), 0);
                p.setMargins(0, 0, dp(6), 0);
                swatches.addView(dot, p);
            }
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(name);
            texts.addView(info);
            texts.addView(swatches);
            ImageView thumb = new ImageView(this);
            thumb.setImageBitmap(PadArt.thumb(look, dp(64)));
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(android.view.Gravity.CENTER_VERTICAL);
            card.addView(thumb, new LinearLayout.LayoutParams(dp(64), dp(64), 0));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            tp.setMargins(dp(12), 0, 0, 0);
            card.addView(texts, tp);
            card.setOnClickListener(v -> {
                selectKit(n);
                dialog[0].dismiss();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0);
            p.setMargins(0, dp(4), 0, dp(4));
            l.addView(card, p);
            cards[i] = card;
        }
        dialog[0] = show("Kit de bateria", l);
        // Abre já no kit que está em uso.
        View list = (View) l.getParent();
        if (list instanceof ScrollView)
            list.post(() -> ((ScrollView) list).scrollTo(0, Math.max(0, cards[kit].getTop() - dp(8))));
    }

    void selectKit(int k) {
        kit = k;
        cfg.put("kit", k);
        drums.setKit(k);
        applyMetronome();
        loadKit();
    }

    // ---------------------------------------------------------------- metrônomo e gravação
    private void applyMetronome() {
        Engine.setMetronome(cfg.getBool("metro", false), cfg.get("bpm", 100), cfg.getInt("beats", 4),
                cfg.getInt("sub", 1), cfg.get("clickVol", .5f));
        int color = cfg.getBool("metro", false) ? Look.ALL[kit].accent : 0xFFD8DBE2;
        metroButton.setTextColor(color);
        setIcon(metroButton, Icon.TEMPO, color);
        status();
    }

    private long barFrames() {
        return cfg.getBool("metro", false)
                ? Math.round(48000 * 60.0 / cfg.get("bpm", 100) * cfg.getInt("beats", 4)) : 0;
    }

    private void toggleRecord() {
        if (recording) {
            Engine.record(false);
            Engine.stop();
            main.postDelayed(() -> { keepTake(); updatePlayLabels(); }, 80);
            return;
        }
        recording = true;
        recordStarted = SystemClock.elapsedRealtime();
        // Com pistas ou acompanhamento, toca tudo junto (sobreposição).
        if (tracks.publish()) Engine.play();
        else if (cfg.getBool("metro", false)) Engine.play();  // alinha o clique ao início
        Engine.record(true);
        updatePlayLabels();
    }

    private void keepTake() {
        if (!recording) return;
        recording = false;
        tracks.add(Engine.recorded(), Engine.recordedLength(), barFrames());
        tracks.publish();
        status();
        updatePlayLabels();
        toast((SystemClock.elapsedRealtime() - recordStarted) / 1000 + " s gravados");
    }

    private void togglePlay() {
        if (recording) return;
        if (Engine.isPlaying()) Engine.stop();
        else if (tracks.publish()) Engine.play();
        else toast("Grave uma pista ou importe um acompanhamento primeiro");
        main.postDelayed(this::updatePlayLabels, 80);
    }

    private final Runnable watchPlayback = this::updatePlayLabels;

    private void updatePlayLabels() {
        boolean playing = Engine.isPlaying();
        playButton.setText(playing ? "PARAR" : "TOCAR");
        setIcon(playButton, playing ? Icon.STOP : Icon.PLAY, 0xFFD8DBE2);
        recButton.setText(recording ? "FIM" : "GRAVAR");
        recButton.setTextColor(recording ? 0xFFFF3B30 : 0xFFD8DBE2);
        setIcon(recButton, recording ? Icon.STOP : Icon.REC, 0xFFFF4A40);
        main.removeCallbacks(watchPlayback);
        if (playing) main.postDelayed(watchPlayback, 250);
    }

    // ---------------------------------------------------------------- diálogos
    private LinearLayout panel() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(40, 20, 40, 20);
        return l;
    }

    private AlertDialog show(String title, View content) {
        ScrollView s = new ScrollView(this);
        s.addView(content);
        return new AlertDialog.Builder(this).setTitle(title).setView(s).setPositiveButton("OK", null).show();
    }

    private void slider(LinearLayout into, String label, float min, float max, float value, Consumer<Float> set) {
        TextView t = new TextView(this);
        SeekBar bar = new SeekBar(this);
        bar.setMax(200);
        bar.setProgress(Math.round((value - min) / (max - min) * 200));
        t.setText(label + ": " + format(value));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                float v = min + (max - min) * p / 200f;
                t.setText(label + ": " + format(v));
                set.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        into.addView(t);
        into.addView(bar);
    }

    private static String format(float v) {
        return Math.abs(v) >= 20 ? String.valueOf(Math.round(v)) : String.format("%.2f", v);
    }

    private CheckBox check(LinearLayout into, String label, boolean value, Consumer<Boolean> set) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(value);
        c.setOnCheckedChangeListener((b, on) -> set.accept(on));
        into.addView(c);
        return c;
    }

    private void metronomeDialog() {
        LinearLayout l = panel();
        check(l, "Ligado", cfg.getBool("metro", false), on -> { cfg.put("metro", on); applyMetronome(); });
        slider(l, "BPM", 40, 260, cfg.get("bpm", 100), v -> { cfg.put("bpm", (float) Math.round(v)); applyMetronome(); });
        slider(l, "Volume do clique", 0, 1, cfg.get("clickVol", .5f), v -> { cfg.put("clickVol", v); applyMetronome(); });
        button(l, "Tempos por compasso: " + cfg.getInt("beats", 4), v -> {
            int n = cfg.getInt("beats", 4) % 9 + 1;
            cfg.put("beats", n);
            ((Button) v).setText("Tempos por compasso: " + n);
            applyMetronome();
        });
        button(l, "Subdivisões por tempo: " + cfg.getInt("sub", 1), v -> {
            int n = cfg.getInt("sub", 1) % 6 + 1;
            cfg.put("sub", n);
            ((Button) v).setText("Subdivisões por tempo: " + n);
            applyMetronome();
        });
        show("Metrônomo", l);
    }

    private void tracksDialog() {
        LinearLayout l = panel();
        final AlertDialog[] dialog = new AlertDialog[1];
        check(l, "Repetir (loop)", tracks.loop, on -> { tracks.loop = on; tracks.save(); tracks.publish(); });
        for (int i = 0; i < tracks.list.size(); i++) {
            final int n = i;
            Tracks.Track t = tracks.list.get(i);
            LinearLayout row = new LinearLayout(this);
            check(row, "Pista " + (i + 1) + " (" + t.events.size() + " batidas)", !t.muted,
                    on -> { t.muted = !on; tracks.save(); tracks.publish(); });
            button(row, "APAGAR", v -> {
                tracks.delete(n);
                tracks.publish();
                status();
                dialog[0].dismiss();
            });
            l.addView(row);
        }
        button(l, "Importar acompanhamento (MP3, WAV…)", v -> pick(PICK_BACKING, false));
        button(l, "Remover acompanhamento", v -> {
            Engine.setBacking(null, 48000, 0);
            tracks.backingLength = 0;
            tracks.publish();
        });
        button(l, "Exportar MIDI", v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("audio/midi").putExtra(Intent.EXTRA_TITLE, "vdrums.mid");
            startActivityForResult(i, SAVE_MIDI);
        });
        button(l, "Apagar todas as pistas", v -> {
            Engine.stop();
            tracks.clear();
            tracks.publish();
            status();
            dialog[0].dismiss();
        });
        dialog[0] = show("Pistas", l);
    }

    /** Cada kit tem a sua própria mistura: volume, altura (afinação), sustentação, pan e timbre. */
    private void mixerDialog() {
        LinearLayout l = panel();
        final int k = kit;
        slider(l, "Volume geral", 0, 1.5f, cfg.get("master", .8f), v -> { cfg.put("master", v); cfg.applyPads(k); });
        TextView note = new TextView(this);
        note.setText("Ajustes valem só para o kit " + Kits.ALL[k].name + ". Cada kit guarda a sua configuração.");
        note.setTextColor(0xFFB8BDC9);
        note.setTextSize(12);
        l.addView(note);
        slider(l, "Graves (dB)", -9, 9, Kits.ALL[k].bass + cfg.get("bass." + k, 0f), v -> { cfg.put("bass." + k, v - Kits.ALL[k].bass); cfg.applyPads(k); });
        slider(l, "Agudos (dB)", -9, 9, Kits.ALL[k].treble + cfg.get("treble." + k, 0f), v -> { cfg.put("treble." + k, v - Kits.ALL[k].treble); cfg.applyPads(k); });
        slider(l, "Saturação", 0, 1, Math.max(0, Math.min(1, Kits.ALL[k].drive + cfg.get("drive." + k, 0f))), v -> { cfg.put("drive." + k, v - Kits.ALL[k].drive); cfg.applyPads(k); });
        int count = Kits.isPhoto(k) ? PhotoKit.pads(k).size() : Pads.COUNT;
        for (int p = 0; p < count; p++) {
            final int pad = p;
            button(l, Kits.padName(k, p) + " ›", v -> padDialog(pad));
            slider(l, "Volume", 0, 1.5f, cfg.vol(k, p), v -> { cfg.put(Config.k("vol", k, pad), v); cfg.applyPads(k); });
        }
        button(l, "Restaurar a mistura deste kit", v -> { cfg.resetKit(k); cfg.applyPads(k); loadKit(); toast("Mistura restaurada"); });
        show("Mixer — " + Kits.ALL[k].name, l);
    }

    private void padDialog(int pad) {
        LinearLayout l = panel();
        final int k = kit;
        slider(l, "Volume", 0, 1.5f, cfg.vol(k, pad), v -> { cfg.put(Config.k("vol", k, pad), v); cfg.applyPads(k); });
        slider(l, "Altura / afinação (semitons)", -8, 8, cfg.tune(k, pad), v -> { cfg.put(Config.k("tune", k, pad), v); cfg.applyPads(k); });
        slider(l, "Sustentação", .1f, 1, cfg.decay(k, pad), v -> { cfg.put(Config.k("dec", k, pad), v); cfg.applyPads(k); });
        slider(l, "Panorama", -1, 1, cfg.pan(k, pad), v -> { cfg.put(Config.k("pan", k, pad), v); cfg.applyPads(k); });
        final boolean photoKit = Kits.isPhoto(k);
        final int[] slots = photoKit ? new int[]{PhotoKit.pads(k).get(pad).slot} : Pads.PAD_SLOTS[pad];
        if (!photoKit) {
            int src = cfg.source(k, pad);
            button(l, "Som: " + (src < 0 ? "padrão do kit" : Kits.SOURCE_NAMES[src]), v -> {
                int next = (cfg.source(k, pad) + 2) % (Kits.SOURCES.length + 1) - 1;
                cfg.put("src." + k + "." + pad, next);
                ((Button) v).setText("Som: " + (next < 0 ? "padrão do kit" : Kits.SOURCE_NAMES[next]));
                loadKit();
            });
        }
        for (int slot : slots) {
            button(l, photoKit ? "Importar sample para esta peça" : "Importar sample: " + Pads.SLOTS[slot], v -> { importSlot = slot; pick(PICK_SAMPLE, true); });
        }
        button(l, "Restaurar samples originais", v -> {
            for (int slot : slots) deleteAll(Kits.customDir(this, k, slot));
            loadKit();
        });
        show(Kits.padName(k, pad) + " — " + Kits.ALL[k].name, l);
    }

    /** Refino do som: compressor, EQ de três bandas e sala, aplicados aos samples ao recarregar o kit. */
    private void soundDialog() {
        LinearLayout l = panel();
        TextView info = new TextView(this);
        info.setText("Escolha um preset ou ajuste à mão e toque em Aplicar. O kit é recarregado com o novo som.");
        info.setTextColor(0xFFB8BDC7);
        l.addView(info);
        LinearLayout[] holder = {null};
        Runnable[] rebuild = {null};
        rebuild[0] = () -> {
            l.removeAllViews();
            l.addView(info);
            for (int i = 0; i < Fx.PRESET_NAMES.length; i++) {
                final int pi = i;
                button(l, "Preset: " + Fx.PRESET_NAMES[i], v -> {
                    for (int j = 0; j < Fx.KEYS.length; j++) cfg.put(Fx.KEYS[j], Fx.PRESETS[pi][j]);
                    rebuild[0].run();
                });
            }
            slider(l, "Compressor", 0, 1, cfg.get("fx.comp", 0f), v -> cfg.put("fx.comp", v));
            slider(l, "Graves (dB)", -6, 6, cfg.get("fx.low", 0f), v -> cfg.put("fx.low", v));
            slider(l, "Presença (dB)", -6, 6, cfg.get("fx.mid", 0f), v -> cfg.put("fx.mid", v));
            slider(l, "Brilho (dB)", -6, 6, cfg.get("fx.air", 0f), v -> cfg.put("fx.air", v));
            slider(l, "Sala", 0, 1, cfg.get("fx.room", 0f), v -> cfg.put("fx.room", v));
        };
        rebuild[0].run();
        new AlertDialog.Builder(this).setTitle("Som").setView(scroll(l))
                .setPositiveButton("Aplicar", (d, w) -> { loadKit(); toast("Som aplicado"); })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Tamanho de cada peça do kit: um controle por peça; o chimbal é um só (os dois pratos juntos). */
    private void sizeDialog() {
        if (drums.isPhotoKit()) { toast("O kit de fotos tem tamanhos fixos"); return; }
        LinearLayout l = panel();
        for (int pad = 0; pad < Pads.COUNT; pad++) {
            if (pad == Pads.HH_CLOSED || (pad == Pads.HH_PEDAL && !Kits.hasExtras(kit))) continue;
            final int pd = pad;
            String name = pad == Pads.HH_OPEN ? "Chimbal" : Pads.NAMES[pad];
            slider(l, "Tamanho: " + name, .07f, .35f, drums.radiusOf(pad), v -> {
                drums.setRadius(pd, v);
                if (pd == Pads.HH_OPEN) drums.setRadius(Pads.HH_CLOSED, v);
            });
        }
        button(l, "Restaurar tamanhos e posições", v -> { drums.resetLayout(); toast("Layout restaurado"); });
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Tamanho das peças").setView(scroll(l))
                .setPositiveButton("OK", null).create();
        d.setOnDismissListener(x -> drums.refresh());
        d.show();
    }

    private ScrollView scroll(View content) {
        ScrollView s = new ScrollView(this);
        s.addView(content);
        return s;
    }

    private void settingsDialog() {
        LinearLayout l = panel();
        slider(l, "Sensibilidade", .5f, 2, cfg.get("sens", 1f), v -> cfg.put("sens", v));
        String[] modes = {"posição (centro = forte)", "fixa", "área do dedo"};
        button(l, "Intensidade: " + modes[cfg.getInt("velMode", 0)], v -> {
            int m = (cfg.getInt("velMode", 0) + 1) % 3;
            cfg.put("velMode", m);
            ((Button) v).setText("Intensidade: " + modes[m]);
        });
        slider(l, "Intensidade fixa", .1f, 1, cfg.get("fixedVel", .85f), v -> cfg.put("fixedVel", v));
        slider(l, "Ganho do modo área", 1, 15, cfg.get("sizeGain", 5f), v -> cfg.put("sizeGain", v));
        check(l, "Mostrar nomes das peças", cfg.getBool("names", false), on -> { cfg.put("names", on); drums.refresh(); });
        button(l, "Tamanho das peças", v -> sizeDialog());
        button(l, "Som: compressor, EQ e sala", v -> soundDialog());
        check(l, "Mãos e baquetas ao tocar", cfg.getBool("hands", true), on -> cfg.put("hands", on));
        button(l, "Posicionar instrumentos", v -> setEditing(true));
        TextView info = new TextView(this);
        info.setText("Latência de saída estimada: " + Math.round(Engine.latencyMs()) + " ms\n"
                + "Dispositivos MIDI: " + midi.count() + "\n"
                + "Use fone com fio: o Bluetooth acrescenta atraso.\n"
                + "Samples: Versilian Studios e Karoryfer (CC0).");
        l.addView(info);
        show("Ajustes", l);
    }

    private void setEditing(boolean on) {
        if (on && Kits.isPhoto(kit)) { toast("Este kit de fotos tem o layout fixo."); return; }
        drums.editing = on;
        drums.selected = -1;
        editBar.setVisibility(on ? View.VISIBLE : View.GONE);
        drums.invalidate();
        if (on) toast("Arraste as peças. Toque em uma e use MENOR/MAIOR. Depois, CONCLUIR.");
    }

    // ---------------------------------------------------------------- arquivos
    private void pick(int request, boolean many) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many);
        startActivityForResult(i, request);
    }

    private static void deleteAll(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) f.delete();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (request == SAVE_MIDI) {
            try (OutputStream o = getContentResolver().openOutputStream(data.getData())) {
                tracks.writeMidi(o, cfg.get("bpm", 100));
            } catch (Exception e) { toast("Falha ao exportar: " + e.getMessage()); }
            return;
        }
        final java.util.List<Uri> uris = new java.util.ArrayList<>();
        if (data.getClipData() != null)
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        else uris.add(data.getData());
        // Vários arquivos = camadas de intensidade, em ordem alfabética (fraco → forte).
        java.util.Collections.sort(uris, (a, b) -> a.toString().compareTo(b.toString()));
        final int slot = importSlot, k = kit;
        toast("Importando…");
        loader.execute(() -> {
            try {
                if (request == PICK_BACKING) {
                    short[] pcm = AudioImport.decode(this, uris.get(0), 300);
                    Engine.setBacking(pcm, 48000, .7f);
                    main.post(() -> {
                        tracks.backingLength = pcm.length / 2;
                        tracks.publish();
                        toast("Acompanhamento pronto: toque em TOCAR ou GRAVAR");
                    });
                } else {
                    java.util.List<short[]> all = new java.util.ArrayList<>();
                    for (Uri u : uris) all.add(AudioImport.decode(this, u, 15));
                    File dir = Kits.customDir(this, k, slot);
                    dir.mkdirs();
                    deleteAll(dir);
                    for (int i = 0; i < all.size(); i++)
                        Wav.write(new File(dir, String.format("%03d.wav", i)), all.get(i));
                    main.post(this::loadKit);
                }
            } catch (Exception | OutOfMemoryError e) {
                main.post(() -> toast("Não foi possível importar: " + e.getMessage()));
            }
        });
    }
}
