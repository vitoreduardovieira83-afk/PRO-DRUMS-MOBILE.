package com.prodrums.mobile;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Gravação multipista: cada tomada é uma pista de eventos {tempo, slot, velocidade x 1000}. */
final class Tracks {
    static final class Track {
        boolean muted;
        final List<long[]> events = new ArrayList<>();
    }

    final List<Track> list = new ArrayList<>();
    long length;          // quadros a 48 kHz, definido pela primeira pista
    boolean loop = true;
    long backingLength;
    private final File file;

    Tracks(Context c) { file = new File(c.getFilesDir(), "session.json"); load(); }

    void add(long[] flat, long recordedLength, long barFrames) {
        if (list.isEmpty()) {
            length = backingLength > 0 ? backingLength : barFrames > 0
                    ? Math.max(1, (recordedLength + barFrames - barFrames / 8) / barFrames) * barFrames
                    : recordedLength;
        }
        Track t = new Track();
        for (int i = 0; i + 2 < flat.length; i += 3)
            t.events.add(new long[]{length > 0 ? flat[i] % length : flat[i], flat[i + 1], flat[i + 2]});
        if (!t.events.isEmpty()) list.add(t);
        if (list.isEmpty()) length = 0;
        save();
    }

    private List<long[]> merged() {
        List<long[]> all = new ArrayList<>();
        for (Track t : list) if (!t.muted) all.addAll(t.events);
        Collections.sort(all, (a, b) -> Long.compare(a[0], b[0]));
        return all;
    }

    /** Envia a mistura das pistas ao motor. Retorna false se não há o que tocar. */
    boolean publish() {
        List<long[]> all = merged();
        long[] times = new long[all.size()];
        int[] slots = new int[all.size()];
        float[] vels = new float[all.size()];
        for (int i = 0; i < all.size(); i++) {
            times[i] = all.get(i)[0];
            slots[i] = (int) all.get(i)[1];
            vels[i] = all.get(i)[2] / 1000f;
        }
        long len = length > 0 ? length : backingLength;
        Engine.setSequence(times, slots, vels, len, loop);
        return len > 0;
    }

    void delete(int i) {
        list.remove(i);
        if (list.isEmpty()) length = 0;
        save();
    }

    void clear() { list.clear(); length = 0; save(); }

    void save() {
        try {
            JSONObject o = new JSONObject();
            o.put("length", length);
            o.put("loop", loop);
            JSONArray tracks = new JSONArray();
            for (Track t : list) {
                JSONArray ev = new JSONArray();
                for (long[] e : t.events) ev.put(e[0]).put(e[1]).put(e[2]);
                tracks.put(new JSONObject().put("muted", t.muted).put("events", ev));
            }
            o.put("tracks", tracks);
            try (Writer w = new FileWriter(file)) { w.write(o.toString()); }
        } catch (Exception e) {
            android.util.Log.e("ProDrums", "Falha ao salvar", e);
        }
    }

    private void load() {
        if (!file.exists()) return;
        try (BufferedReader r = new BufferedReader(new FileReader(file))) {
            JSONObject o = new JSONObject(r.readLine());
            length = o.getLong("length");
            loop = o.getBoolean("loop");
            JSONArray tracks = o.getJSONArray("tracks");
            for (int i = 0; i < tracks.length(); i++) {
                JSONObject j = tracks.getJSONObject(i);
                Track t = new Track();
                t.muted = j.getBoolean("muted");
                JSONArray ev = j.getJSONArray("events");
                for (int k = 0; k + 2 < ev.length(); k += 3)
                    t.events.add(new long[]{ev.getLong(k), ev.getLong(k + 1), ev.getLong(k + 2)});
                list.add(t);
            }
        } catch (Exception e) {
            android.util.Log.e("ProDrums", "Falha ao abrir sessão", e);
        }
    }

    /** Arquivo MIDI (canal 10, mapa General MIDI) para usar em qualquer DAW. */
    void writeMidi(OutputStream out, float bpm) throws IOException {
        ByteArrayOutputStream tr = new ByteArrayOutputStream();
        int tempo = Math.round(60_000_000f / bpm);
        tr.write(new byte[]{0, (byte) 0xFF, 0x51, 3, (byte) (tempo >> 16), (byte) (tempo >> 8), (byte) tempo});
        double ticksPerFrame = 480.0 * bpm / 60 / 48000;
        long last = 0;
        for (long[] e : merged()) {
            long tick = Math.round(e[0] * ticksPerFrame);
            int note = MidiMap.NOTE_OF_SLOT[(int) e[1]];
            varLen(tr, tick - last);
            tr.write(new byte[]{(byte) 0x99, (byte) note, (byte) Math.max(1, e[2] * 127 / 1000)});
            tr.write(new byte[]{0, (byte) 0x89, (byte) note, 0});
            last = tick;
        }
        tr.write(new byte[]{0, (byte) 0xFF, 0x2F, 0});
        DataOutputStream d = new DataOutputStream(out);
        d.writeBytes("MThd"); d.writeInt(6); d.writeShort(0); d.writeShort(1); d.writeShort(480);
        d.writeBytes("MTrk"); d.writeInt(tr.size()); d.write(tr.toByteArray());
        d.flush();
    }

    private static void varLen(OutputStream o, long v) throws IOException {
        for (int shift = 21; shift > 0; shift -= 7)
            if (v >= (1L << shift)) o.write((int) (((v >> shift) & 127) | 128));
        o.write((int) (v & 127));
    }
}
