package whisper.app.livesubtitle;

/** Capture-thread only. Keep one bounded window of 16 kHz audio, never wait for future samples. */
final class SpeechWindow {
    private final float[] ring = new float[8 * 16000];
    private long written, consumed;

    void append(float[] chunk) {
        int at = (int) (written % ring.length);
        int first = Math.min(chunk.length, ring.length - at);
        System.arraycopy(chunk, 0, ring, at, first);
        System.arraycopy(chunk, first, ring, 0, chunk.length - first);
        written += chunk.length;
    }

    float[] extend(long start, float[] original) {
        long end = start + original.length;
        long from = Math.max(consumed, start - 2560);
        long to = Math.min(written, end + 1024);
        if (from < written - ring.length || from > start || end > written) return original;
        consumed = to;
        float[] audio = new float[(int) (to - from)];
        int at = (int) (from % ring.length);
        int first = Math.min(audio.length, ring.length - at);
        System.arraycopy(ring, at, audio, 0, first);
        System.arraycopy(ring, 0, audio, first, audio.length - first);
        return audio;
    }
}
