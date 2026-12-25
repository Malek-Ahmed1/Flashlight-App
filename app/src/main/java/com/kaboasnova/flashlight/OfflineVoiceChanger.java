package com.kaboasnova.flashlight;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

/** Offline AAC-to-PCM decoder and lightweight voice effects. No network access. */
final class OfflineVoiceChanger {
    private OfflineVoiceChanger() {}

    static File createEffect(File input, File output, int effect) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        ArrayList<byte[]> chunks = new ArrayList<>();
        int total = 0, sampleRate = 22050, channels = 1;
        try {
            extractor.setDataSource(input.getAbsolutePath());
            int track = -1;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    extractor.selectTrack(i);
                    decoder = MediaCodec.createDecoderByType(mime);
                    decoder.configure(f, null, null, 0);
                    decoder.start();
                    break;
                }
            }
            if (track < 0 || decoder == null) throw new IllegalArgumentException("No audio track found");
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            while (!outputDone) {
                if (!inputDone) {
                    int inIndex = decoder.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer in = decoder.getInputBuffer(inIndex);
                        int size = extractor.readSampleData(in, 0);
                        if (size < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIndex = decoder.dequeueOutputBuffer(info, 10000);
                if (outIndex >= 0) {
                    ByteBuffer out = decoder.getOutputBuffer(outIndex);
                    if (out != null && info.size > 0) {
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        byte[] b = new byte[info.size];
                        out.get(b);
                        chunks.add(b);
                        total += b.length;
                    }
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                    decoder.releaseOutputBuffer(outIndex, false);
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat fmt = decoder.getOutputFormat();
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
        } finally {
            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) {}
                decoder.release();
            }
            extractor.release();
        }
        if (total < 2) throw new IllegalStateException("The recording contains no audio");
        byte[] pcm = new byte[total];
        int at = 0;
        for (byte[] b : chunks) { System.arraycopy(b, 0, pcm, at, b.length); at += b.length; }
        if (channels < 1 || channels > 2) channels = 1;
        short[] source = new short[pcm.length / 2];
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(source);
        short[] changed = transform(source, channels, effect);
        writeWav(output, changed, sampleRate, channels);
        return output;
    }

    private static short[] transform(short[] src, int channels, int effect) {
        // Pitch factors: lower than 1 = deeper, higher than 1 = brighter.
        float pitch = 1f;
        if (effect == 0) pitch = 0.72f;       // Deep
        else if (effect == 1) pitch = 1.42f;  // Helium
        else if (effect == 4) pitch = 1.65f;  // Chipmunk
        else if (effect == 5) pitch = 0.82f;  // Slow/deeper
        else if (effect == 6) pitch = 0.58f;  // Demon
        else if (effect == 8) pitch = 0.88f;  // Male
        else if (effect == 9) pitch = 1.22f;  // Female
        int frames = src.length / channels;
        int outFrames = Math.max(1, (int)(frames / pitch));
        short[] out = new short[outFrames * channels];
        for (int i = 0; i < outFrames; i++) {
            float pos = i * pitch;
            int p0 = Math.min(frames - 1, (int)pos);
            int p1 = Math.min(frames - 1, p0 + 1);
            float frac = pos - p0;
            for (int c = 0; c < channels; c++) {
                float a = src[p0 * channels + c];
                float b = src[p1 * channels + c];
                float v = a + (b - a) * frac;
                if (effect == 2) { // Robot: ring modulation
                    v *= (float)Math.sin(2.0 * Math.PI * 34.0 * i / 22050.0);
                } else if (effect == 3) { // Echo
                    int delay = Math.min(i, 6500);
                    if (delay > 0) v += out[(i - delay) * channels + c] * 0.42f;
                } else if (effect == 6) { // Demon: distortion
                    v = (float)(Math.tanh(v / 8500.0) * 17000.0);
                } else if (effect == 7) { // Hacker: metallic ring + mild distortion
                    v *= (float)(0.65 + 0.35 * Math.sin(2.0 * Math.PI * 72.0 * i / 22050.0));
                    v = Math.max(-24000, Math.min(24000, v * 1.25f));
                }
                out[i * channels + c] = (short)Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v));
            }
        }
        return out;
    }

    private static void writeWav(File file, short[] pcm, int rate, int channels) throws Exception {
        long dataSize = pcm.length * 2L;
        try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(file))) {
            out.write(new byte[]{'R','I','F','F'}); le32(out, (int)(36 + dataSize));
            out.write(new byte[]{'W','A','V','E','f','m','t',' '}); le32(out, 16);
            le16(out, 1); le16(out, channels); le32(out, rate);
            le32(out, rate * channels * 2); le16(out, channels * 2); le16(out, 16);
            out.write(new byte[]{'d','a','t','a'}); le32(out, (int)dataSize);
            for (short s : pcm) { out.write(s & 255); out.write((s >> 8) & 255); }
        }
    }
    private static void le16(BufferedOutputStream o, int v) throws Exception { o.write(v & 255); o.write((v >> 8) & 255); }
    private static void le32(BufferedOutputStream o, int v) throws Exception {
        o.write(v & 255); o.write((v >> 8) & 255); o.write((v >> 16) & 255); o.write((v >> 24) & 255);
    }
}
