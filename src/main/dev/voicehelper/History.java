package dev.voicehelper;

import java.util.Arrays;
import java.util.UUID;
import java.util.WeakHashMap;

/** One slot per 20 ms of real time. Silence has no sample allocation. */
final class History {
    static final int RATE = 16_000, SAMPLES = RATE / 50, LIMIT = 60 * 60 * 50;
    private final long origin = System.nanoTime();
    record Frame(UUID player, short[] samples, Frame next) {}
    private final Frame[] ring = new Frame[LIMIT + 5];
    private final WeakHashMap<Object, Long> nextSlot = new WeakHashMap<>();
    private long oldest;
    private long now() { return (System.nanoTime() - origin) / 20_000_000L; }

    synchronized long mark() { return now() + 1; }

    synchronized void expire() { expire(now()); }

    private void expire(long tick) {
        long first = Math.max(0, tick + 1 - LIMIT);
        if (first - oldest >= ring.length) Arrays.fill(ring, null);
        else for (long i = oldest; i < first; i++) ring[(int)(i % ring.length)] = null;
        oldest = first;
    }

    synchronized int available(long end) {
        expire(now());
        return (int)Math.max(0, end - oldest);
    }

    synchronized void append(UUID player, Object channel, short[] pcm, int channels) {
        if (pcm == null || pcm.length < 3 * channels) return;
        long tick = now();
        expire(tick);
        // Packet arrival can straddle timer boundaries. Keep adjacent packets contiguous.
        long next = nextSlot.getOrDefault(channel, tick);
        long slot = Math.abs(tick - next) <= 3 ? next : tick;
        int stride = channels * 3; // 48 kHz mono/stereo to 16 kHz mono
        int offset = 0;
        while (offset + stride <= pcm.length) {
            if (slot < oldest || slot > tick + 4) break;
            int index = (int)(slot % ring.length);
            short[] samples = new short[SAMPLES];
            for (int i = 0; i < SAMPLES && offset + stride <= pcm.length; i++) {
                int sum = 0;
                for (int n = 0; n < stride; n++) sum += pcm[offset++];
                samples[i] = (short)(sum / stride);
            }
            ring[index] = new Frame(player, samples, ring[index]);
            slot++;
        }
        nextSlot.put(channel, slot);
    }

    synchronized Frame[] snapshot(long end, int minutes) {
        int count = Math.min(available(end), minutes * 60 * 50);
        Frame[] result = new Frame[count];
        for (int i = 0; i < count; i++) result[i] = ring[(int)((end - count + i) % ring.length)];
        return result; // Published slots are immutable while the writer uses them.
    }
}
