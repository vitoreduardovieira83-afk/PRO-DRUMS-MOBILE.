package com.prodrums.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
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
    private TextView lcd;
    private Button recButton, playButton, metroButton;
    private LinearLayout editBar, toolbar;
    private boolean recording, loading;
    private long recordStarted;
    private int kit, importSlot;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        cfg = new Config(this);
        tracks = new Tracks(this);
        kit = cfg.getInt("kit", 0);
        drums = new DrumView(this, cfg);
        midi = new MidiInput(this, drums::flash);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B0C0F);
        root.setFitsSystemWindows(true);

        lcd = new TextView(this);
        lcd.setTextColor(0xFFFF7A5C);
        lcd.setBackgroundColor(0xFF15181E);
        lcd.setPadding(24, 12, 24, 12);
        lcd.setTextSize(13);
        root.addView(lcd);

        // Duas fileiras na vertical, uma na horizontal: todos os botões ficam visíveis.
        toolbar = new LinearLayout(this);
        LinearLayout first = new LinearLayout(this), second = new LinearLayout(this);
        button(first, "KIT", v -> chooseKit());
        metroButton = button(first, "METRÔNOMO", v -> metronomeDialog());
        recButton = button(first, "● GRAVAR", v -> toggleRecord());
        playButton = button(first, "▶ TOCAR", v -> togglePlay());
        button(second, "PISTAS", v -> tracksDialog());
        button(second, "MIXER", v -> mixerDialog());
        button(second, "AJUSTES", v -> settingsDialog());
        toolbar.addView(first);
        toolbar.addView(second);
        arrangeToolbar(getResources().getConfiguration());
        root.addView(toolbar);

        editBar = new LinearLayout(this);
        button(editBar, "MENOR", v -> drums.resize(.92f));
        button(editBar, "MAIOR", v -> drums.resize(1.08f));
        button(editBar, "PADRÃO", v -> drums.resetLayout());
        button(editBar, "CONCLUIR", v -> setEditing(false));
        editBar.setVisibility(View.GONE);
        root.addView(editBar);

        root.addView(drums, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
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

    private void arrangeToolbar(Configuration c) {
        boolean wide = c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        toolbar.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int r = 0; r < toolbar.getChildCount(); r++) {
            LinearLayout row = (LinearLayout) toolbar.getChildAt(r);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    wide ? 0 : LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, wide ? row.getChildCount() : 0));
            for (int i = 0; i < row.getChildCount(); i++) {
                Button b = (Button) row.getChildAt(i);
                // Largura proporcional ao texto, para nenhum rótulo ser cortado.
                b.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, b.getText().length() + 4));
                b.setMinWidth(0);
                b.setMinimumWidth(0);
                b.setPadding(4, 0, 4, 0);
                b.setTextSize(13);
                b.setSingleLine(true);
            }
        }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        arrangeToolbar(c);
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
        String s = loading ? "CARREGANDO…" : Kits.ALL[kit].name.toUpperCase();
        lcd.setText("PRO DRUMS  |  " + s + "  |  " + Math.round(cfg.get("bpm", 100)) + " BPM  |  "
                + tracks.list.size() + " pista(s)");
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
                if (err != null) toast("Falha ao carregar o kit: " + err);
            });
        });
    }

    private void chooseKit() {
        String[] names = new String[Kits.ALL.length];
        for (int i = 0; i < names.length; i++) names[i] = Kits.ALL[i].name;
        new AlertDialog.Builder(this).setTitle("Kit de bateria")
                .setSingleChoiceItems(names, kit, (d, i) -> {
                    kit = i;
                    cfg.put("kit", i);
                    loadKit();
                    d.dismiss();
                }).show();
    }

    // ---------------------------------------------------------------- metrônomo e gravação
    private void applyMetronome() {
        Engine.setMetronome(cfg.getBool("metro", false), cfg.get("bpm", 100), cfg.getInt("beats", 4),
                cfg.getInt("sub", 1), cfg.get("clickVol", .5f));
        metroButton.setTextColor(cfg.getBool("metro", false) ? 0xFFFF7A5C : 0xFFE6E8EC);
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
        playButton.setText(playing ? "■ PARAR" : "▶ TOCAR");
        recButton.setText(recording ? "■ PARAR GRAVAÇÃO" : "● GRAVAR");
        recButton.setTextColor(recording ? 0xFFFF3B30 : 0xFFE6E8EC);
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
                    .setType("audio/midi").putExtra(Intent.EXTRA_TITLE, "prodrums.mid");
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

    private void mixerDialog() {
        LinearLayout l = panel();
        slider(l, "Volume geral", 0, 1.5f, cfg.get("master", .8f), v -> { cfg.put("master", v); cfg.applyPads(kit); });
        for (int p = 0; p < Pads.COUNT; p++) {
            final int pad = p;
            button(l, Pads.NAMES[p] + " ›", v -> padDialog(pad));
            slider(l, "Volume", 0, 1.5f, cfg.get("vol." + p, 1f), v -> { cfg.put("vol." + pad, v); cfg.applyPads(kit); });
        }
        show("Mixer", l);
    }

    private void padDialog(int pad) {
        LinearLayout l = panel();
        slider(l, "Afinação (semitons)", -6, 6, cfg.get("tune." + pad, 0f), v -> { cfg.put("tune." + pad, v); cfg.applyPads(kit); });
        slider(l, "Sustentação", .1f, 1, cfg.get("dec." + pad, 1f), v -> { cfg.put("dec." + pad, v); cfg.applyPads(kit); });
        slider(l, "Panorama", -1, 1, cfg.get("pan." + pad, Config.defaultPan(pad)), v -> { cfg.put("pan." + pad, v); cfg.applyPads(kit); });
        int src = cfg.source(kit, pad);
        button(l, "Som: " + (src < 0 ? "padrão do kit" : Kits.SOURCE_NAMES[src]), v -> {
            int next = (cfg.source(kit, pad) + 2) % (Kits.SOURCES.length + 1) - 1;
            cfg.put("src." + kit + "." + pad, next);
            ((Button) v).setText("Som: " + (next < 0 ? "padrão do kit" : Kits.SOURCE_NAMES[next]));
            loadKit();
        });
        for (int slot : Pads.PAD_SLOTS[pad]) {
            button(l, "Importar sample: " + Pads.SLOTS[slot], v -> { importSlot = slot; pick(PICK_SAMPLE, true); });
        }
        button(l, "Restaurar samples originais", v -> {
            for (int slot : Pads.PAD_SLOTS[pad]) deleteAll(Kits.customDir(this, kit, slot));
            loadKit();
        });
        show(Pads.NAMES[pad] + " — " + Kits.ALL[kit].name, l);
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
