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

    static String thaiHints(String source) {
        StringBuilder hints = new StringBuilder();
        if (source.contains("พี่") || source.contains("น้อง"))
            hints.append("พี่、น้อง 单独用是称呼或自称，不能推断性别或亲属。无明确证据时用我、你、对方或省略；จ่ายให้น้องแล้ว→已经帮对方付了。明确的น้องสาว、พี่ชาย等保留亲属关系。姓名前沿用词典，不补亲属。 ");
        if (source.contains("โบนัส"))
            hints.append("称呼、表演或互动中 โบนัส 可能是演员 Bonus，工资福利中指奖金。 ");
        if (source.contains("เครดิต"))
            hints.append("影视场景 เครดิต 指片尾字幕或署名，บัตรเครดิต 是信用卡，ให้เครดิต 可指注明出处。 ");
        if (source.endsWith("เหรอ")) hints.append("必须保留疑问并以问号结尾，去向场景 ไปแล้วเหรอ→走了吗？ ");
        if (source.contains("มีตังค์")) hints.append("มีตังค์→有钱。 ");
        if (source.contains("เดี๋ยวก่อน")) hints.append("เดี๋ยวก่อน 表示等一下、先等等。 ");
        if (source.contains("เดี๋ยวนี้")) hints.append("เดี๋ยวนี้ 表示现在、如今。 ");
        if (source.contains("เมื่อกี้")) hints.append("เมื่อกี้ 指刚才，不是昨天。 ");
        if (source.contains("ตายแล้ว")) hints.append("惊叹或慌张时 ตายแล้ว 是天哪、糟了，只有明确谈论死亡时才直译。 ");
        if (source.contains("มีปากมีเสียง")) hints.append("调侃时 มีปากมีเสียง→会顶嘴了。只取一种含义。 ");
        if (source.contains("จ่าย") && source.contains("ให้"))
            hints.append("甲 จ่าย…ให้ 乙 หน่อย 是请甲帮乙付费，หน่อย 表示请求，不能颠倒付款人与受益人。 ");
        if (source.contains("แทนปู่") || source.contains("แทนบุ"))
            hints.append("若上文在点名，连读部分疑似昵称，无法确定时只译成“刚才有人来了”一类表述，不推断是谁替谁来的。 ");
        if (source.length() <= 12 && source.endsWith("อะ")) hints.append("短称呼加อะ可译成‘…呢’，不要补时间或动作。 ");
        return hints.toString();
    }

    static boolean suspiciousThai(String source, String text) {
        source = ThaiScene.lookup(source);
        if (source.contains("ร้องข้ามกำแพง") && text.matches(".*(?:隔墙|隔着墙|翻墙|跨墙).*[喊叫唱].*")) return true;
        if (source.contains("ของผม") && source.contains("ของพี่") && text.matches(".*我的[^，。！？,]{0,5}是[^，。！？,]{1,14}的[，。！？,]?.*")
                && !text.matches(".*[，,。].{1,15}的是.+")) return true;
        if (text.matches(".*(?:爸爸|妈妈|爷爷|奶奶|姨妈|阿姨|叔叔).*")
                && !source.matches(".*(?:พ่อ|แม่|ป๊า|ม๊า|ปู่|ย่า|ตา|ยาย|ป้า|น้า|ลุง|อา|มัมหมี).*")) return true;
        if (source.contains("นอน") && source.contains("แก้ว") && !source.contains("ชั่วโมง")
                && text.contains("小时") && !text.contains("杯")) return true;
        if (text.matches(".*(?:睡|走|等)了?[一二三四五六七八九十0-9]+杯.*") && !source.contains("แก้ว")) return true;
        if (text.matches("[斯泰洛奥蒂奇亚拉克尔卡尼塔纳雷塞巴米特伊德维马安迪沙利]{6,}[。！？]?")
                && !source.matches(".*(?:ชื่อ|คุณ|พี่|น้อง|[A-Za-z]).*")) return true;
        if (text.matches(".*[\\p{IsHan}]{1,5}·[\\p{IsHan}]{2,}.*") && !source.matches(".*(?:ชื่อ|คุณ|พี่|น้อง|[A-Za-z]).*")) return true;
        if (text.matches("(?i).*[a-z]+\\s+(?:is|are|was|the|of)\\s+[a-z]+.*") && !source.matches(".*[A-Za-z].*")) return true;
        if (source.length() >= 18 && text.matches("(?:因为|但是|我的|他的|就是|然后|所以)[，。…]*")) return true;
        if (text.contains("哥哥哥") || text.contains("弟弟弟")) return true;
        if (source.matches("เดี๋ยวก่อน(?:นะ|ครับ|ค่ะ|ๆ)*") && !text.matches(".*[等慢稍停].*")) return true;
        if (source.length() <= 14 && text.contains("昨天") && !source.contains("เมื่อวาน")) return true;
        if (source.contains("โอ๊ยตายแล้ว") && text.contains("死了") && !text.contains("笑死")) return true;
        if (source.contains("จ่ายค่าเน็ตให้") && (text.contains("少付") || text.contains("少交"))) return true;
        if (source.contains("แบงค์อาทิตย์ครับ") && text.contains("星期天")) return true;
        if (ENGLISH.matcher(text).find() && !ENGLISH.matcher(source).find()) return true;
        if (text.matches("(?i).*(?:[a-z]{2,}\\s+){4,}[a-z]{2,}.*") && !source.matches(".*[A-Za-z].*")) return true;
        Matcher loop = LOOP.matcher(text);
        if (loop.find() && !source.matches(".*([ก-๎]{6,}).*\\1.*")) return true;
        if (source.contains("มีปากมีเสียง") && text.contains("有嘴")) return true;
        if (source.contains("มีตังค์") && text.contains("坦克") && !source.contains("รถถัง")) return true;
        if (source.contains("เมื่อกี้") && text.contains("已经之前")) return true;
        if (source.endsWith("เหรอ") && !text.matches(".*[吗么呢啊呀？?].*")) return true;
        if (source.equals("ตอนนี้ขาด") && text.contains("缺货")) return true;
        return text.length() > Math.max(24, source.length() * 3);
    }

    // A voice guessing question followed by a short, ambiguous ASR confirmation.
    // No identity can be inferred just from the preceding question.
    static boolean voiceGuess(String source, java.util.List<String> previous) {
        if (previous == null || previous.isEmpty() || source.length() > 48) return false;
        String question = previous.get(previous.size() - 1).replace(" ", "");
        String current = source.replace(" ", "");
        return question.contains("ทาย") && question.contains("เสียงใคร")
                && current.endsWith("ใช่ไหม") && (current.contains("ปืนจ่อ") || current.contains("ปืนเจาะ"))
                && !question.contains("ปืน") && !current.contains("ยิง");
    }

    static boolean offTopic(String text) {
        return text.contains("枪") || text.contains("电话") || text.matches("(?i).*\\bgun\\b.*");
    }

    static Grade grade(String source, String text, boolean chinese, java.util.List<String> previous) {
        Grade initial = grade(source, text, chinese);
        if (chinese && initial != Grade.UNREADABLE && voiceGuess(source, previous) && offTopic(text))
            return Grade.UNREADABLE;
        if (initial == Grade.OK && chinese && new ThaiMediaTerms(source, previous).suspicious(text))
            return Grade.SUSPECT;
        if (initial == Grade.OK && chinese && (source.contains("แทนปู่") || source.contains("แทนบุ"))
                && previous.stream().anyMatch(line -> line.contains("ขาดใคร"))
                && (text.contains("代替") || text.contains("爷爷"))) return Grade.SUSPECT;
        return initial;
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
