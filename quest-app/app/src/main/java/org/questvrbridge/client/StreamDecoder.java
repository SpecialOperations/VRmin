package org.questvrbridge.client;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.util.Log;
import android.view.Surface;

import java.nio.ByteBuffer;

/** Decodifica un video H.264 de la Mac (escritorio o una ventana) directo a una superficie de la pantalla. */
final class StreamDecoder {
    interface Host { void requestKey(); void onSize(int w, int h); }

    private final Object lock = new Object();
    private MediaCodec codec;
    private int cw, ch;
    private Surface surface;
    private Host host;
    private volatile boolean needKey = true;
    private boolean useSoftware = false;
    private long pts = 0, lastAsk = 0;

    void attach(Surface s, Host h) {
        synchronized (lock) {
            close();
            useSoftware = false;
            surface = s;
            host = h;
            askKey();
        }
    }
    void detach() { synchronized (lock) { close(); useSoftware = false; surface = null; host = null; } }
    void reset() { synchronized (lock) { close(); } }

    private void close() {
        if (codec != null) { try { codec.stop(); } catch (Exception ignored) { } try { codec.release(); } catch (Exception ignored) { } codec = null; }
        cw = ch = 0;
        needKey = true;
    }

    private void askKey() {
        needKey = true;
        long t = System.currentTimeMillis();
        if (t - lastAsk < 300 || host == null) return;
        lastAsk = t;
        host.requestKey();
    }

    private boolean openCodec(int w, int h, boolean sw) {
        MediaCodec c = null;
        try {
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
            if (!sw) {
                f.setInteger("low-latency", 1);
                f.setInteger("vendor.qti-ext-dec-low-latency.enable", 1);
                // Desktop/window stream is at most 60 fps and lower priority than the realtime VR game decoder
                f.setInteger(MediaFormat.KEY_OPERATING_RATE, 60);
                f.setInteger(MediaFormat.KEY_PRIORITY, 1);
                c = MediaCodec.createDecoderByType("video/avc");
            } else {
                c = MediaCodec.createByCodecName("c2.android.avc.decoder");
            }
            c.configure(f, surface, null, 0);
            c.start();
            codec = c;
            cw = w; ch = h;
            if (host != null) host.onSize(w, h);
            final MediaCodec started = c;
            final boolean isSw = sw;
            new Thread(() -> drain(started, isSw), "qvb-video").start();
            return true;
        } catch (Exception e) {
            Log.e("QVB2D", "Decodificador (" + (sw ? "sw" : "hw") + "): " + e);
            if (c != null) { try { c.release(); } catch (Exception ignored) { } }
            codec = null;
            return false;
        }
    }

    void feed(byte[] p, int off, int len, boolean key, int w, int h) {
        if (w < 64 || h < 64) return;
        synchronized (lock) {
            if (surface == null) return;
            if (codec == null || w != cw || h != ch) {
                close();
                if (!openCodec(w, h, useSoftware)) {
                    if (!useSoftware) {
                        useSoftware = true;
                        if (!openCodec(w, h, true)) return;
                    } else {
                        return;
                    }
                }
                if (!key) askKey();
            }
            if (needKey && !key) return;
            try {
                int idx = codec.dequeueInputBuffer(5000);
                if (idx < 0) { askKey(); return; }
                ByteBuffer in = codec.getInputBuffer(idx);
                if (in == null || in.capacity() < len) { codec.queueInputBuffer(idx, 0, 0, 0, 0); askKey(); return; }
                in.clear();
                in.put(p, off, len);
                codec.queueInputBuffer(idx, 0, len, ++pts * 16666, 0);
                if (key) needKey = false;
            } catch (Exception e) {
                Log.w("QVB2D", "Decodificador feed (" + (useSoftware ? "sw" : "hw") + "): " + e);
                close();
                if (!useSoftware) useSoftware = true;
                askKey();
            }
        }
    }

    private void drain(MediaCodec c, boolean sw) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            synchronized (lock) { if (codec != c) return; }
            try {
                int idx = c.dequeueOutputBuffer(info, 10000);
                if (idx >= 0) c.releaseOutputBuffer(idx, true);
            } catch (Exception e) {
                synchronized (lock) {
                    if (codec == c) {
                        Log.w("QVB2D", "Decodificador drain (" + (sw ? "sw" : "hw") + "): " + e);
                        close();
                        if (!sw) useSoftware = true;
                        askKey();
                    }
                }
                return;
            }
        }
    }
}
