package com.prodrums.mobile;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Converte WAV/MP3/OGG/FLAC/AAC em PCM estéreo de 16 bits a 48 kHz. */
final class AudioImport {
    static short[] decode(Context ctx, Uri uri, int maxSeconds) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(ctx, uri, null);
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount() && fmt == null; i++) {
                MediaFormat f = ex.getTrackFormat(i);
                if (f.getString(MediaFormat.KEY_MIME).startsWith("audio/")) { ex.selectTrack(i); fmt = f; }
            }
            if (fmt == null) throw new IOException("O arquivo não contém áudio");
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            int rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            int enc = fmt.containsKey("pcm-encoding") ? fmt.getInteger("pcm-encoding") : 2;
            long limit = (long) maxSeconds * rate * ch * 4;
            ByteArrayOutputStream pcm = new ByteArrayOutputStream();

            if (mime.equals("audio/raw")) {
                ByteBuffer b = ByteBuffer.allocate(1 << 18);
                for (int n; (n = ex.readSampleData(b, 0)) > 0 && pcm.size() < limit; ex.advance()) {
                    pcm.write(b.array(), b.arrayOffset(), n);
                    b.clear();
                }
            } else {
                codec = MediaCodec.createDecoderByType(mime);
                codec.configure(fmt, null, null, 0);
                codec.start();
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean inputDone = false;
                int idle = 0;
                while (pcm.size() < limit && idle < 500) {
                    if (!inputDone) {
                        int in = codec.dequeueInputBuffer(5000);
                        if (in >= 0) {
                            int n = ex.readSampleData(codec.getInputBuffer(in), 0);
                            if (n < 0) {
                                codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                codec.queueInputBuffer(in, 0, n, ex.getSampleTime(), 0);
                                ex.advance();
                            }
                        }
                    }
                    int out = codec.dequeueOutputBuffer(info, 5000);
                    if (out >= 0) {
                        byte[] chunk = new byte[info.size];
                        ByteBuffer o = codec.getOutputBuffer(out);
                        o.position(info.offset);
                        o.get(chunk);
                        pcm.write(chunk, 0, chunk.length);
                        codec.releaseOutputBuffer(out, false);
                        idle = 0;
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                    } else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat f = codec.getOutputFormat();
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        if (f.containsKey("pcm-encoding")) enc = f.getInteger("pcm-encoding");
                    } else idle++;
                }
            }
            return convert(pcm.toByteArray(), rate, ch, enc);
        } finally {
            if (codec != null) codec.release();
            ex.release();
        }
    }

    /** enc segue AudioFormat: 2 = 16 bits, 4 = float, 21 = 24 bits, 22 = 32 bits. */
    private static short[] convert(byte[] raw, int rate, int ch, int enc) throws IOException {
        int size = enc == 2 ? 2 : enc == 21 ? 3 : (enc == 4 || enc == 22) ? 4 : 0;
        if (size == 0) throw new IOException("Formato PCM não suportado");
        ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int frames = raw.length / (size * ch);
        if (frames < 2) throw new IOException("Áudio vazio");
        int outFrames = (int) ((long) frames * 48000 / rate);
        short[] out = new short[outFrames * 2];
        for (int i = 0; i < outFrames; i++) {
            double pos = (double) i * rate / 48000;
            int j = Math.min((int) pos, frames - 2);
            float f = (float) (pos - j);
            for (int c = 0; c < 2; c++) {
                int src = Math.min(c, ch - 1);
                float a = sample(b, (j * ch + src) * size, enc);
                float n = sample(b, ((j + 1) * ch + src) * size, enc);
                float v = a + (n - a) * f;
                out[2 * i + c] = (short) Math.max(-32768, Math.min(32767, v * 32767));
            }
        }
        return out;
    }

    private static float sample(ByteBuffer b, int at, int enc) {
        if (enc == 2) return b.getShort(at) / 32768f;
        if (enc == 4) return b.getFloat(at);
        if (enc == 22) return b.getInt(at) / 2147483648f;
        return ((b.get(at) & 255) | (b.get(at + 1) & 255) << 8 | b.get(at + 2) << 16) / 8388608f;
    }
}
