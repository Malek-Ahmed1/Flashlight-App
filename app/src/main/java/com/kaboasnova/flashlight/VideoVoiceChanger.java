package com.kaboasnova.flashlight;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

/** Replaces only the audio track of an MP4. Video samples are copied without re-encoding. */
final class VideoVoiceChanger {
    private VideoVoiceChanger() {}

    private static final class Encoded {
        final byte[] data; final long pts; final int flags;
        Encoded(byte[] d, long p, int f) { data=d; pts=p; flags=f; }
    }

    static File replaceAudio(File video, File wav, File output) throws Exception {
        MediaExtractor source = new MediaExtractor();
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        ArrayList<Encoded> audio = new ArrayList<>();
        MediaFormat audioFormat = null;
        int sampleRate, channels, dataOffset, dataLength;
        try (RandomAccessFile in = new RandomAccessFile(wav, "r")) {
            in.seek(22); channels = readU16(in);
            in.seek(24); sampleRate = readIntLE(in);
            in.seek(40); dataLength = readIntLE(in); dataOffset = 44;
            if (channels < 1 || channels > 2 || sampleRate < 8000 || dataLength <= 0)
                throw new IllegalArgumentException("Unsupported processed audio format");
            encoder = MediaCodec.createEncoderByType("audio/mp4a-latm");
            MediaFormat fmt = MediaFormat.createAudioFormat("audio/mp4a-latm", sampleRate, channels);
            fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            fmt.setInteger(MediaFormat.KEY_BIT_RATE, 96000);
            fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            encoder.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();

            long totalFrames = dataLength / (channels * 2L);
            long submittedFrames = 0;
            boolean inputDone = false, outputDone = false;
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            byte[] pcm = new byte[16384];
            while (!outputDone) {
                if (!inputDone) {
                    int idx = encoder.dequeueInputBuffer(10000);
                    if (idx >= 0) {
                        ByteBuffer buffer = encoder.getInputBuffer(idx);
                        buffer.clear();
                        int remaining = (int)Math.min(buffer.capacity(), dataLength - submittedFrames * channels * 2L);
                        remaining -= remaining % (channels * 2);
                        if (remaining > 0) {
                            in.seek(dataOffset + submittedFrames * channels * 2L);
                            in.readFully(pcm, 0, remaining);
                            buffer.put(pcm, 0, remaining);
                            long pts = submittedFrames * 1000000L / sampleRate;
                            encoder.queueInputBuffer(idx, 0, remaining, pts, 0);
                            submittedFrames += remaining / (channels * 2L);
                            if (submittedFrames >= totalFrames) inputDone = true;
                        } else {
                            encoder.queueInputBuffer(idx, 0, 0, submittedFrames * 1000000L / sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        }
                    }
                }
                int out = encoder.dequeueOutputBuffer(bi, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) audioFormat = encoder.getOutputFormat();
                else if (out >= 0) {
                    ByteBuffer b = encoder.getOutputBuffer(out);
                    if (b != null && bi.size > 0 && (bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        b.position(bi.offset); b.limit(bi.offset + bi.size);
                        byte[] bytes = new byte[bi.size]; b.get(bytes);
                        audio.add(new Encoded(bytes, bi.presentationTimeUs, bi.flags));
                    }
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                    encoder.releaseOutputBuffer(out, false);
                }
            }
        } finally {
            if (encoder != null) { try { encoder.stop(); } catch (Exception ignored) {} encoder.release(); }
        }
        if (audioFormat == null || audio.isEmpty()) throw new IllegalStateException("Could not encode the new audio");

        source.setDataSource(video.getAbsolutePath());
        int videoTrack = -1;
        for (int i=0; i<source.getTrackCount(); i++) {
            MediaFormat f = source.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) { videoTrack=i; break; }
        }
        if (videoTrack < 0) throw new IllegalArgumentException("No video track found in this MP4");
        MediaFormat videoFormat = source.getTrackFormat(videoTrack);
        source.selectTrack(videoTrack);
        muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int vOut = muxer.addTrack(videoFormat);
        int aOut = muxer.addTrack(audioFormat);
        muxer.start();
        try {
            ByteBuffer sample = ByteBuffer.allocate(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                sample.clear();
                int size = source.readSampleData(sample, 0);
                if (size < 0) break;
                info.offset=0; info.size=size; info.presentationTimeUs=source.getSampleTime();
                info.flags=source.getSampleFlags();
                muxer.writeSampleData(vOut, sample, info);
                source.advance();
            }
            for (Encoded e : audio) {
                ByteBuffer b = ByteBuffer.wrap(e.data);
                info.offset=0; info.size=e.data.length; info.presentationTimeUs=e.pts; info.flags=e.flags;
                muxer.writeSampleData(aOut, b, info);
            }
        } finally {
            try { muxer.stop(); } catch (Exception ignored) {}
            muxer.release(); source.release();
        }
        return output;
    }

    private static int readU16(RandomAccessFile f) throws Exception {
        int a=f.read(), b=f.read(); return a | (b << 8);
    }
    private static int readIntLE(RandomAccessFile f) throws Exception {
        int a=f.read(), b=f.read(), c=f.read(), d=f.read();
        return a | (b<<8) | (c<<16) | (d<<24);
    }
}