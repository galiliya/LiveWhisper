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
        return delay(text, language) > 0;
    }

    static int delay(String text, String language) {
        if (text.length() > 42 || standalone(text)) return 0;
        if (thai(text)) {
            text = ThaiScene.lookup(text);
            if (text.matches("(?:พี่|น้อง|คุณ)?(?:แบงค์?|กาย|คอปเตอร์|โบนัส|อาร์ติต)")) return 320;
            if (text.matches(".*(?:เพราะว่า|แต่ว่า|แล้วก็|หมายถึง|คือว่า|ก็คือ|ตอนนี้(?:ยัง)?ขาด|เขียนว่า|อ่านว่า|บอกว่า)")) return 600;
            if (text.matches("(?:ของ|สำหรับ|จาก|กับ|โดย|ส่วนของ|ของพี่|อันนี้ของ|อันนี้คือ)")) return 500;
        }
        if (("en".equals(language) || "th".equals(language))
                && text.matches("(?i)(?:.* )?(?:because|and then|so that|from|with|the|this is|for)")) return 420;
        return 0;
    }

    private static boolean standalone(String text) {
        return text.matches("(?i).*(?:[?？]|(?:ไหม|มั้ย|เหรอ|หรือเปล่า)(?:ครับ|ค่ะ|คะ)?)"
                + "|(?:ใช่|ไม่|จริงเหรอ|โอเค|ขอบคุณ(?:มาก)?|สวัสดี|ไม่เป็นไร|ได้|เปล่า|อ๋อ)(?:นะ)?(?:ครับ|ค่ะ|คะ)?[!?]*|yes|no|ok|okay|thanks");
    }

    static boolean canJoin(String next, long gapMs) {
        return gapMs >= 0 && gapMs <= 650 && next.length() <= 72
                && !standalone(next);
    }

    // Keep the transcript intact. Compress only long, verbatim ASR loops in model input.
    static String forTranslation(String text) {
        return text.length() >= 27 && thai(text) ? LOOP.matcher(text).replaceAll("$1$1") : text;
    }
}
