package whisper.app.livesubtitle;

import java.util.Arrays;

/** Audio-clock decisions; pitch changes are only a veto on joining, never speaker identity. */
final class LiveSpeech {
    static final String PREVIEW = "thai_live_preview";
    static final int RATE = 16000;
    static final long MAX_AGE = 4000;
    private long end = -1;
    private String last = "";
    private int pitch;

    void reset() { end = -1; last = ""; pitch = 0; }

    boolean duplicate(String text, long start, long stop) {
        boolean repeat = text.equalsIgnoreCase(last) && start < end && stop <= end + 1600;
        if (!repeat) { end = stop; last = text; }
        return repeat;
    }

    boolean turn(float[] pcm, long gap) {
        int before = pitch;
        pitch = pitchHz(pcm);
        return gap >= 180 && before > 0 && pitch > 0
                && Math.max(before, pitch) > Math.min(before, pitch) * 1.45;
    }

    // Median autocorrelation estimate from five voiced windows.
    static int pitchHz(float[] pcm) {
        if (pcm.length < 1600) return 0;
        int[] hz = new int[5];
        int n = 0;
        for (int i = 1; i <= 5; i++) {
            int at = (pcm.length - 960) * i / 6;
            double best = .65;
            int lag = 0;
            for (int k = 48; k <= 210; k += 2) {
                double a = 0, b = 0, cross = 0;
                for (int j = at; j < at + 720; j += 2) {
                    double x = pcm[j], y = pcm[j+k];
                    a += x*x; b += y*y; cross += x*y;
                }
                double score = cross / Math.sqrt(a*b + 1e-10);
                if (a > .01 && score > best) { best = score + .01; lag = k; }
            }
            if (lag > 0) hz[n++] = RATE / lag;
        }
        Arrays.sort(hz, 0, n);
        return n < 3 ? 0 : hz[n/2];
    }

    static String stable(String first, String second) {
        if (first.length() < 12 || !second.startsWith(first) || !SpeechJoiner.thai(first)
                || SpeechJoiner.incomplete(first, "th")
                || second.matches(".*(?:พี่|น้อง|คุณ|ไม่|ไม่ได้|เปล่า|ของ|ฝาก|ยืม|ให้|หรือ|แต่|[0-9๐-๙a-zA-Z]).*"))
            return "";
        return first;
    }
}
