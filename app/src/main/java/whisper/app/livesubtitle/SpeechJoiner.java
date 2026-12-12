package whisper.app.livesubtitle;

/** Hold only unfinished connectives. Never join a standalone answer or name. */
final class SpeechJoiner {
    static final int WAIT_MS = 240;
    static boolean incomplete(String text, String language) {
        if ("th".equals(language)) return text.matches("เพราะว่า|แต่ว่า|แล้วก็|หมายถึง|คือว่า");
        return "en".equals(language) && text.matches("(?i)because|and then|so that");
    }
    static boolean canJoin(String next, long gapMs) {
        return gapMs >= 0 && gapMs <= 650 && next.length() <= 72
                && !next.matches("(?i)ใช่|ไม่|จริงเหรอ|โอเค|ขอบคุณครับ|yes|no|ok|okay");
    }
}
