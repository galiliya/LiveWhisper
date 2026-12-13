package whisper.app.livesubtitle;

import java.util.regex.Pattern;

/** Only merge adjacent unfinished phrases. Leave standalone replies intact. */
final class SpeechJoiner {
    private static final Pattern THAI = Pattern.compile("[ก-ฮ]");
    private static final Pattern LOOP = Pattern.compile("([ก-๎]{9,48}?)\\1{2,}");

    // Measure active speech in samples, independent of device speed or translation latency.
    static final class SpeechLimit {
        private int active;
        boolean shouldFlush(boolean speaking, boolean ended, int samples, int rate) {
            if (!speaking || ended) {
                active = 0;
                return false;
            }
            active += samples;
            if (active < rate * 13 / 2) return false;
            active = 0;
            return true;
        }
    }

    static boolean thai(String text) { return THAI.matcher(text).find(); }

    static boolean incomplete(String text, String language) {
        if (thai(text)) return text.matches("เพราะว่า|แต่ว่า|แล้วก็|หมายถึง|คือว่า|ก็คือ|ตอนนี้ขาด|ตอนนี้ยังขาด|แต่ตอนนี้ขาด");
        return "en".equals(language) && text.matches("(?i)because|and then|so that");
    }

    static boolean canJoin(String next, long gapMs) {
        return gapMs >= 0 && gapMs <= 650 && next.length() <= 72
                && !next.matches("(?i)(?:ใช่|ไม่|จริงเหรอ|โอเค|ขอบคุณ|สวัสดี|ไม่เป็นไร|ได้|เปล่า|อ๋อ)(?:ครับ|ค่ะ|นะ)?[!?]*|yes|no|ok|okay");
    }

    // Keep the transcript intact. Compress only long, verbatim ASR loops in model input.
    static String forTranslation(String text) {
        return text.length() >= 27 && thai(text) ? LOOP.matcher(text).replaceAll("$1$1") : text;
    }
}
