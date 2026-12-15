package org.questvrbridge.client;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.util.Log;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Decodifica un video H.264 de la Mac (escritorio o una ventana) directo a una superficie de la pantalla.
 * Dynamically discovers available AVC decoders (preferring Qualcomm HW without inflated operating-rate
 * reservations so concurrent VR + desktop windows never hit msm_vidc HW_OVERLOAD) and recovers cleanly
 * without ever locking onto a missing software codec name.
 */
final class StreamDecoder {
    interface Host { void requestKey(); void onSize(int w, int h); }

    private final Object lock = new Object();
    private MediaCodec codec;
    private int cw, ch;
    private Surface surface;
    private Host host;
    private volatile boolean needKey = true;
    private long pts = 0, lastAsk = 0, lastFailMs = 0;
    private int candidateIdx = 0;
    private List<String> candidates;

    void attach(Surface s, Host h) {
        synchronized (lock) {
            close();
            candidateIdx = 0;
            lastFailMs = 0;
            surface = s;
            host = h;
            askKey();
        }
    }
    void detach() { synchronized (lock) { close(); surface = null; host = null; } }
    void reset() { synchronized (lock) { close(); candidateIdx = 0; lastFailMs = 0; } }

    private void close() {
        MediaCodec old = codec;
        codec = null;
        cw = ch = 0;
        needKey = true;
        if (old != null) {
            try { old.stop(); } catch (Exception ignored) { }
            try { old.release(); } catch (Exception ignored) { }
        }
    }

    private void askKey() {
        needKey = true;
        long t = System.currentTimeMillis();
        if (t - lastAsk < 300 || host == null) return;
        lastAsk = t;
        host.requestKey();
    }

    /** Builds an ordered list of non-secure video/avc decoders actually present on this headset. */
    private List<String> getCandidates() {
        if (candidates != null) return candidates;
        List<String> omxQcom = new ArrayList<>();
        List<String> c2Qti = new ArrayList<>();
        List<String> otherHw = new ArrayList<>();
        List<String> swList = new ArrayList<>();
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                String name = info.getName();
                if (name == null || name.toLowerCase().contains(".secure")) continue;
                boolean supportsAvc = false;
                for (String t : info.getSupportedTypes()) {
                    if ("video/avc".equalsIgnoreCase(t)) { supportsAvc = true; break; }
                }
                if (!supportsAvc) continue;
                String low = name.toLowerCase();
                if (low.equals("omx.qcom.video.decoder.avc")) omxQcom.add(name);
                else if (low.equals("c2.qti.avc.decoder")) c2Qti.add(name);
                else if (low.startsWith("c2.android.") || low.startsWith("omx.google.")) swList.add(name);
                else otherHw.add(name);
            }
        } catch (Exception e) {
            Log.w("QVB2D", "MediaCodecList scan failed: " + e);
        }
        List<String> out = new ArrayList<>();
        // Prefer OMX.qcom (supports up to 8192x8192 & 7.77M MB/s), then c2.qti, then any other HW/SW decoder, then default
        out.addAll(omxQcom);
        out.addAll(c2Qti);
        out.addAll(otherHw);
        out.addAll(swList);
        out.add(""); // fallback: MediaCodec.createDecoderByType("video/avc")
        candidates = out;
        Log.i("QVB2D", "Available AVC decoders: " + out);
        return out;
    }

    private boolean openCodec(int w, int h) {
        List<String> list = getCandidates();
        int fw = Math.max(128, (w + 1) & ~1);
        int fh = Math.max(128, (h + 1) & ~1);

        for (int attempt = 0; attempt < list.size(); attempt++) {
            int idx = (candidateIdx + attempt) % list.size();
            String name = list.get(idx);
            MediaCodec c = null;
            try {
                MediaFormat f = MediaFormat.createVideoFormat("video/avc", fw, fh);
                // Keep normal priority and do NOT set inflated KEY_OPERATING_RATE or vendor low-latency keys:
                // Qualcomm msm_vidc reserves macroblocks * operating-rate against its 7.77M MB/s cap,
                // which would otherwise reject floating desktop windows with HW_OVERLOAD while VRChat runs.
                f.setInteger(MediaFormat.KEY_PRIORITY, 1);
                f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
                c = name.isEmpty() ? MediaCodec.createDecoderByType("video/avc") : MediaCodec.createByCodecName(name);
                c.configure(f, surface, null, 0);
                c.start();
                codec = c;
                cw = w;
                ch = h;
                candidateIdx = idx;
                Log.i("QVB2D", "Window decoder ready: " + (name.isEmpty() ? "default" : name) + " (" + w + "x" + h + ")");
                if (host != null) host.onSize(w, h);
                final MediaCodec started = c;
                final String startedName = name.isEmpty() ? "default" : name;
                new Thread(() -> drain(started, startedName), "qvb-video").start();
                return true;
            } catch (Exception e) {
                Log.e("QVB2D", "Decodificador (" + (name.isEmpty() ? "default" : name) + " " + fw + "x" + fh + "): " + e);
                if (c != null) { try { c.release(); } catch (Exception ignored) { } }
                codec = null;
            }
        }
        lastFailMs = System.currentTimeMillis();
        return false;
    }

    void feed(byte[] p, int off, int len, boolean key, int w, int h) {
        if (w < 64 || h < 64 || len <= 0) return;
        synchronized (lock) {
            if (surface == null) return;
            if (codec == null || w != cw || h != ch) {
                // Avoid hammering MediaCodec 60x/sec if all decoders temporarily refused
                if (codec == null && lastFailMs > 0 && System.currentTimeMillis() - lastFailMs < 500) return;
                // Wait for an IDR keyframe before spinning up a fresh codec so SPS/PPS arrive on frame 1
                if (!key) { askKey(); return; }
                close();
                if (!openCodec(w, h)) return;
            }
            if (needKey && !key) return;
            try {
                int idx = codec.dequeueInputBuffer(5000);
                if (idx < 0) { askKey(); return; }
                ByteBuffer in = codec.getInputBuffer(idx);
                if (in == null || in.capacity() < len) { codec.queueInputBuffer(idx, 0, 0, 0, 0); askKey(); return; }
                in.clear();
                in.put(p, off, len);
                codec.queueInputBuffer(idx, 0, len, ++pts * 33333L, 0);
                if (key) needKey = false;
            } catch (Exception e) {
                Log.w("QVB2D", "Decodificador feed: " + e);
                close();
                candidateIdx = (candidateIdx + 1) % Math.max(1, getCandidates().size());
                lastFailMs = System.currentTimeMillis();
                askKey();
            }
        }
    }

    private void drain(MediaCodec c, String name) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            synchronized (lock) { if (codec != c) return; }
            try {
                int idx = c.dequeueOutputBuffer(info, 10000);
                if (idx >= 0) c.releaseOutputBuffer(idx, true);
            } catch (Exception e) {
                synchronized (lock) {
                    if (codec == c) {
                        Log.w("QVB2D", "Decodificador drain (" + name + "): " + e);
                        close();
                        candidateIdx = (candidateIdx + 1) % Math.max(1, getCandidates().size());
                        lastFailMs = System.currentTimeMillis();
                        askKey();
                    }
                }
                return;
            }
        }
    }
}
