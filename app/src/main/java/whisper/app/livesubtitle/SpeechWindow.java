package whisper.app.livesubtitle;

/** Capture-thread only. Keep one bounded window of 16 kHz audio, never wait for future samples. */
final class SpeechWindow {
    private final float[] ring = new float[15 * 16000];
    private long written, consumed, previousCut = -1, previousStart, audioStart;

    // Snapshot on the capture thread before the ring wraps. Do not consume the overlap twice.
    float[] continuation(long onset, boolean forced) {
        float[] joined = null;
        if (previousCut >= 0 && onset >= previousCut && onset - previousCut <= 6400
                && previousStart >= written - ring.length && consumed > previousCut
                && consumed - previousStart <= 14 * 16000 && audioStart >= previousCut)
            joined = copy(previousStart, consumed);
        previousCut = forced && audioStart >= 0 ? written : -1;
        previousStart = audioStart;
        return joined;
    }

    float[] recent(int count) {
        return copy(Math.max(consumed, written - count), written);
    }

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
        if (from < written - ring.length || from > start || end > written) {
            previousCut = -1;
            audioStart = -1;
            return original;
        }
        consumed = to;
        audioStart = from;
        return copy(from, to);
    }

    private float[] copy(long from, long to) {
        float[] audio = new float[(int) (to - from)];
        int at = (int) (from % ring.length);
        int first = Math.min(audio.length, ring.length - at);
        System.arraycopy(ring, at, audio, 0, first);
        System.arraycopy(ring, 0, audio, first, audio.length - first);
        return audio;
    }
}
