package com.prodrums.mobile;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** WAV canônico (cabeçalho de 44 bytes, 16 bits, estéreo, 48 kHz), o formato interno do app. */
final class Wav {
    static short[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 18);
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        byte[] b = out.toByteArray();
        if (b.length < 44) throw new IOException("WAV inválido");
        short[] s = new short[(b.length - 44) / 4 * 2];
        ByteBuffer.wrap(b, 44, s.length * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        return s;
    }

    static void write(File file, short[] stereo) throws IOException {
        int bytes = stereo.length * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + bytes).put("WAVEfmt ".getBytes()).putInt(16)
         .putShort((short) 1).putShort((short) 2).putInt(48000).putInt(192000)
         .putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(bytes);
        for (short v : stereo) b.putShort(v);
        try (OutputStream o = new FileOutputStream(file)) { o.write(b.array()); }
    }
}
