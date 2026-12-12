package whisper.app.livesubtitle;

import java.util.ArrayDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative checks only. No semantic scoring, network or stored subtitle content. */
final class TranslationQuality {
    enum Grade { OK, SUSPECT, UNREADABLE }
    private static final Pattern THAI = Pattern.compile("[ก-ฮะ-ฺเ-๎]");
    private static final Pattern HAN = Pattern.compile("\\p{IsHan}");
    private static final Pattern COUNT = Pattern.compile("(?<![0-9.,:])([0-9]+)\\s*(ชั่วโมง|小时|บาท|泰铢|นาที|分钟|อีพี|集|%)");

    static String digits(String input) {
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            out.append(c >= '๐' && c <= '๙' ? (char) ('0' + c - '๐') : c);
        }
        return out.toString();
    }

    private static String singleCount(String text) {
        Matcher m = COUNT.matcher(digits(text));
        if (!m.find()) return "";
        String value = m.group(1) + m.group(2).replace("ชั่วโมง", "小时").replace("บาท", "泰铢")
                .replace("นาที", "分钟").replace("อีพี", "集");
        return m.find() ? "" : value;
    }

    private static final Pattern LOOP = Pattern.compile("([\\p{IsHan}a-zA-Z]{6,32})[，,。！？\\s]+\\1");
    private static final Pattern ENGLISH = Pattern.compile("(?i)\\b(?:hello|hi|thanks|please|sorry|okay|yes|goodbye)\\b");

    static boolean suspiciousThai(String source, String text) {
        if (ENGLISH.matcher(text).find() && !ENGLISH.matcher(source).find()) return true;
        if (text.matches("(?i).*(?:[a-z]{2,}\\s+){4,}[a-z]{2,}.*") && !source.matches(".*[A-Za-z].*")) return true;
        Matcher loop = LOOP.matcher(text);
        if (loop.find() && !source.matches(".*([ก-๎]{6,}).*\\1.*")) return true;
        if (source.contains("มีปากมีเสียง") && text.contains("有嘴")) return true;
        if (source.contains("มีตังค์") && text.contains("坦克") && !source.contains("รถถัง")) return true;
        if (source.contains("เมื่อกี้") && text.contains("已经之前")) return true;
        if (source.endsWith("เหรอ") && !text.matches(".*[吗么呢啊呀？?吧].*")) return true;
        if (source.equals("ตอนนี้ขาด") && text.contains("缺货")) return true;
        return text.length() > Math.max(24, source.length() * 3);
    }

    static Grade grade(String source, String text, boolean chinese) {
        if (text == null || text.trim().isEmpty() || text.matches("(?is)^(?:as an ai|i (?:cannot|can't) (?:translate|assist)|作为(?:一个)?AI|抱歉[，, ]*我无法翻译|无法提供翻译).*"))
            return Grade.UNREADABLE;
        if (!chinese) return Grade.OK;
        if (text.matches("(?is)^(?:<think>|```|【上文参考|【当前句|以下是翻译|这句话的意思是).*")) return Grade.UNREADABLE;
        boolean han = HAN.matcher(text).find();
        if (THAI.matcher(text).find()) return han ? Grade.SUSPECT : Grade.UNREADABLE;
        if (!han && text.equalsIgnoreCase(source) && source.matches(".*[ぁ-ヿ가-힣А-я].*")) return Grade.UNREADABLE;
        // Single names, CP tags, short acronyms and numbers are legitimate subtitles.
        if (!han && text.matches("(?i)(?:[a-z']+\\s+){3,}[a-z']+[.!?]*")
                && text.matches("(?i).*(?:^|\\s)(?:the|you|this|that|are|is|have|will|was|my|we)\\s+.*"))
            return Grade.SUSPECT;
        if (SpeechJoiner.thai(source) && suspiciousThai(source, text)) return Grade.SUSPECT;
        String a = singleCount(source), b = singleCount(text);
        if (a.endsWith("泰铢") && b.isEmpty() && !text.matches(".*[0-9零一二三四五六七八九十百千万两].*")) return Grade.SUSPECT;
        if (!a.isEmpty() && !b.isEmpty() && a.replaceAll("[0-9]", "").equals(b.replaceAll("[0-9]", ""))
                && !a.equals(b)) return Grade.SUSPECT;
        return Grade.OK;
    }

    /** Reserve before queueing. Count actual starts in a rolling minute, even across sessions. */
    static final class Budget {
        private final ArrayDeque<Long> starts = new ArrayDeque<>();
        private boolean reserved;
        synchronized boolean reserve() {
            if (reserved) return false;
            reserved = true;
            return true;
        }
        synchronized boolean start(long now) {
            while (!starts.isEmpty() && now - starts.peekFirst() >= 60000) starts.removeFirst();
            if (starts.size() >= 4) return false;
            starts.addLast(now);
            return true;
        }
        synchronized void release() { reserved = false; }
    }
}
