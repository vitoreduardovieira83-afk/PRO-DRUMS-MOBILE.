package com.prodrums.mobile;

import android.content.Context;
import android.content.pm.PackageManager;
import android.media.midi.*;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Toca o app a partir de uma bateria eletrônica ou controlador MIDI (USB ou Bluetooth pareado). */
final class MidiInput {
    private final List<MidiDevice> devices = new ArrayList<>();
    private final MidiManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final IntConsumer onSlot;
    private volatile int pedal = 127;  // CC4: 0 = aberto, 127 = fechado
    private MidiManager.DeviceCallback callback;
    int count() { return devices.size(); }

    MidiInput(Context c, IntConsumer onSlot) {
        this.onSlot = onSlot;
        manager = c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_MIDI)
                ? (MidiManager) c.getSystemService(Context.MIDI_SERVICE) : null;
    }

    @SuppressWarnings("deprecation")
    void open() {
        if (manager == null) return;
        callback = new MidiManager.DeviceCallback() {
            @Override public void onDeviceAdded(MidiDeviceInfo info) { connect(info); }
        };
        manager.registerDeviceCallback(callback, main);
        for (MidiDeviceInfo info : manager.getDevices()) connect(info);
    }

    private void connect(MidiDeviceInfo info) {
        if (info.getOutputPortCount() == 0) return;
        manager.openDevice(info, device -> {
            if (device == null) return;
            devices.add(device);
            for (int i = 0; i < info.getOutputPortCount(); i++) {
                MidiOutputPort port = device.openOutputPort(i);
                if (port != null) port.connect(new Parser());
            }
        }, main);
    }

    void close() {
        if (manager == null) return;
        if (callback != null) manager.unregisterDeviceCallback(callback);
        for (MidiDevice d : devices) try { d.close(); } catch (IOException ignored) { }
        devices.clear();
    }

    private final class Parser extends MidiReceiver {
        private int status, have;
        private final int[] data = new int[2];

        @Override public void onSend(byte[] msg, int offset, int len, long timestamp) {
            for (int i = offset; i < offset + len; i++) {
                int b = msg[i] & 255;
                if (b >= 0xF8) continue;
                if (b >= 0x80) { status = b < 0xF0 ? b : 0; have = 0; continue; }
                if (status == 0) continue;
                data[have++] = b;
                int type = status & 0xF0;
                if (have < (type == 0xC0 || type == 0xD0 ? 1 : 2)) continue;
                have = 0;
                if (type == 0xB0 && data[0] == 4) pedal = data[1];
                if (type != 0x90 || data[1] == 0) continue;
                int slot = MidiMap.slotOf(data[0]);
                if (slot < 0) continue;
                if (slot == Pads.S_HHO && pedal > 40) slot = pedal > 100 ? Pads.S_HHC : Pads.S_HHH;
                Engine.trigger(slot, data[1] / 127f);
                final int s = slot;
                main.post(() -> onSlot.accept(s));
            }
        }
    }
}
