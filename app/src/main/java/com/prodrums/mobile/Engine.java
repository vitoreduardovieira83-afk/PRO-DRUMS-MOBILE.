package com.prodrums.mobile;

/** Ponte para o motor nativo. Tempos sempre em quadros de 48 kHz. */
final class Engine {
    static { System.loadLibrary("prodrums"); }
    static native void start();
    static native void shutdown();
    static native void trigger(int slot, float velocity);
    static native void choke(int slot);
    static native void beginBank();
    static native void addSample(int slot, int layer, short[] stereo, int rate);
    static native void commitBank();
    static native void setPad(int slot, float volume, float pan, float tune, float decay);
    static native void setTone(float master, float bass, float treble, float drive);
    static native void setMetronome(boolean on, float bpm, int beats, int subdivision, float volume);
    static native void setSequence(long[] times, int[] slots, float[] velocities, long length, boolean loop);
    static native void setBacking(short[] stereo, int rate, float volume);
    static native void play();
    static native void stop();
    static native boolean isPlaying();
    static native void record(boolean on);
    static native long recordedLength();
    static native long[] recorded();
    static native float takePeak();
    static native int activeVoices();
    static native float latencyMs();
}
