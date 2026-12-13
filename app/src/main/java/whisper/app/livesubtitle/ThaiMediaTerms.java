package whisper.app.livesubtitle;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only use the two original context lines for disambiguation. Never rewrite ASR history. */
final class ThaiMediaTerms {
    private static final String[] WORDS = {"", "หนึ่ง", "สอง", "สาม", "สี่", "ห้า", "หก", "เจ็ด", "แปด", "เก้า"};
    private static final String UNIT = "(?:หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า)";
    private static final String NUMBER = "([0-9]{1,3}|(?:" + UNIT + "ร้อย)?(?:(?:ยี่|" + UNIT + ")?สิบ)?(?:เอ็ด|" + UNIT + ")?)"
            + "(?![0-9]|[.:][0-9]|สิบ|ร้อย|พัน|หมื่น|แสน|ล้าน|" + UNIT + ")";
    private static final Pattern TERM = Pattern.compile("(?i)(อีพี|(?<![a-z])ep|ตอนที่|อีกทีวี|อีกที|ซีซั่น|ซีซัน)\\s*\\.?\\s*" + NUMBER);
    private static final Pattern DRAMA = Pattern.compile("ซีรีส์|ซีรีย์|ละคร|อีพี|ตอนที่[0-9๐-๙]|(?i:EP\\.?\\s*[0-9])");
    private static final Pattern OTHER = Pattern.compile("นาฬิกา|โมง|ทุ่ม|ชั่วโมง|นาที|เวลา|บาท|ช่อง|[0-9]|สิบ|ร้อย|" + UNIT);
    private static final Pattern OUTPUT = Pattern.compile("第?([0-9]+|[零一二三四五六七八九十百两]+)(点|小时|集|季)");
    private static final Pattern EXTRA = Pattern.compile("[0-9零一二三四五六七八九十百两:：]|早上|上午|下午|晚上|凌晨|中午|分钟|半点|泰铢");
    private static final String ZH = "零一二三四五六七八九";

    private static int unit(String word) {
        if (word.equals("เอ็ด")) return 1;
        if (word.equals("ยี่")) return 2;
        for (int i = 1; i < WORDS.length; i++) if (WORDS[i].equals(word)) return i;
        return 0;
    }

    private static int number(String word) {
        if (Character.isDigit(word.charAt(0))) return Integer.parseInt(word);
        int hundred = word.indexOf("ร้อย"), n = 0;
        if (hundred >= 0) {
            n = 100 * unit(word.substring(0, hundred));
            word = word.substring(hundred + "ร้อย".length());
        }
        int ten = word.indexOf("สิบ");
        if (ten >= 0) {
            n += 10 * (ten == 0 ? 1 : unit(word.substring(0, ten)));
            word = word.substring(ten + "สิบ".length());
        }
        return n + unit(word);
    }

    private static String chinese(int n) {
        if (n < 10) return ZH.substring(n, n + 1);
        if (n < 100) return (n < 20 ? "" : chinese(n / 10)) + "十" + (n % 10 == 0 ? "" : chinese(n % 10));
        int rest = n % 100;
        return chinese(n / 100) + "百" + (rest == 0 ? "" : (rest < 10 ? "零" : rest < 20 ? "一" : "") + chinese(rest));
    }

    final String hints;
    final String translationInput;
    private final int episode;

    ThaiMediaTerms(String source, List<String> previous) {
        String s = TranslationQuality.digits(source);
        boolean drama = DRAMA.matcher(s).find() || (previous != null && previous.stream().anyMatch(x -> DRAMA.matcher(x).find()));
        StringBuilder h = new StringBuilder();
        Matcher m = TERM.matcher(s);
        int candidate = 0, count = 0;
        String normalized = source;
        while (m.find()) {
            if (m.group(2).isEmpty()) continue;
            boolean ambiguous = m.group(1).startsWith("อีกที");
            boolean mixed = OTHER.matcher(s.substring(0, m.start()) + s.substring(m.end())).find();
            // อีกที also means “again”. Accept only a narrow viewing phrase with no other unit.
            if (ambiguous && (!drama || mixed || !s.substring(0, m.start()).trim().endsWith("ไม่ดู")
                    || !s.substring(m.end()).matches("(?:ครับ|ค่ะ|นะ|เลย|แล้ว|ยัง|[ .!?])*"))) continue;
            if (m.group(1).equals("ตอนที่") && !drama && !s.contains("ดู")) continue;
            int n = number(m.group(2));
            if (n == 0) continue;
            if (ambiguous) normalized = source.substring(0, m.start()) + "อีพี " + n + source.substring(m.end());
            boolean season = m.group(1).startsWith("ซี");
            h.append(m.group()).append("指第").append(n).append(season ? "季。" : "集。");
            count++;
            if (!season && !mixed) candidate = n;
        }
        episode = count == 1 ? candidate : 0;
        if (s.contains("เอ็นเครดิต")) h.append("เอ็นเครดิต指片尾字幕或片尾彩蛋。");
        else if (s.contains("เครดิต") && drama && !s.contains("บัตร")) h.append("影视语境เครดิต可指片尾字幕或署名。");
        if (s.contains("สปอย")) h.append("สปอย指剧透。");
        if (s.contains("แฟนมีต")) h.append("แฟนมีต指粉丝见面会。");
        if (s.contains("คู่จิ้น")) h.append("คู่จิ้น指粉丝嗑的CP。");
        if (drama && s.contains("ตัวอย่าง")) h.append("剧集ตัวอย่าง可指预告片。");
        if (drama && s.contains("เบื้องหลัง")) h.append("拍摄เบื้องหลัง可指幕后花絮。");
        translationInput = episode == 0 ? source : normalized;
        hints = h.toString();
    }

    // A different number must go through the existing review budget, never silently change it.
    String repair(String text) {
        if (episode == 0) return text;
        Matcher m = OUTPUT.matcher(text);
        if (!m.find() || !(m.group(2).equals("点") || m.group(2).equals("小时"))) return text;
        String rest = text.substring(0, m.start()) + text.substring(m.end());
        if (EXTRA.matcher(rest).find() || text.substring(m.end()).matches("^(半|钟|多|左右|分|整|几|儿).*")) return text;
        return same(m.group(1)) ? m.replaceFirst("第" + episode + "集") : text;
    }

    boolean suspicious(String text) {
        if (episode == 0) return false;
        Matcher m = OUTPUT.matcher(text);
        return m.find() && (!m.group(2).equals("集") || !same(m.group(1)));
    }

    private boolean same(String value) {
        return value.equals(String.valueOf(episode)) || value.equals(chinese(episode));
    }
}
