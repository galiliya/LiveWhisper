package whisper.app.livesubtitle;

import java.util.List;
import java.util.regex.Pattern;

/** Local text cues only. AUTO never claims to identify a speaker. */
final class ThaiScene {
    static final String MODE = "thai_scene", DUAL = "thai_english_experiment";
    static final int AUTO = 0, SOLO = 1, GROUP = 2, SHOW = 3;
    private static final String[] GUIDE = {
        "场景未定，别假设对话人数或人物关系。",
        "单人直播。主播可能念评论、读卡片再自己回应。区分引用与自述，勿把提到的人当在场，不补说话人。",
        "多人直播。可能换人或抢话，区分自称、称呼、第三人，不把上句的主语套到本句。",
        "影视综艺。区分角色和演员，保留节目名、集数、台词语气，勿补剧情。"
    };
    private static final Pattern SOLO_CUE = Pattern.compile("ของขวัญ|แกะกล่อง|คอมเมนต์|อ่านเมนต์|อ่านการ์ด|ส่งมาให้|สวัสดีครับทุกคน|สร้อยข้อมือ");
    private static final Pattern GROUP_CUE = Pattern.compile("เปิดไมค์|ปิดไมค์|เข้าห้อง|ได้ยินกัน|ขาดใคร|ขึ้นสเปซ|คุยกันหลายคน");
    private static final Pattern SHOW_CUE = Pattern.compile("ร้องข้ามกำแพง|ซีรีส์|ซีรีย์|ละคร|ตอนจบ|อีพี|นักแสดง|เบื้องหลัง");
    private static final Pattern EN_CUE = Pattern.compile("ภาษาอังกฤษ|เขียนว่า|อ่านว่า|อ่านการ์ด|แปลว่า|อ่านภาษา|[A-Za-z]{3,}\\s+[A-Za-z]{2,}");
    private static final Pattern PHONETIC = Pattern.compile("ฟอร์ม|ฟรอม|ซิลเวอร์|แอนด์|เบรสเล|บาเซเร|เพียส|ยูอาร์|ไอเลิฟ|เอสเพส|มอลเวฟ");
    private static final String[][] TERMS = {
        {"ร้องข้ามกำแพง", "综艺《The Wall Song》，节目名保留英文，不直译"}, {"เบื้องหลัง", "幕后花絮"}, {"ตัวอย่างตอน", "下集预告"},
        {"คู่จิ้น", "荧幕CP"}, {"จิ้นกัน", "磕CP"}, {"แฟนคลับ", "粉丝"}, {"ด้อม", "粉圈"},
        {"แฟนมีต", "粉丝见面会"}, {"ฟู้ดซัพพอร์ต", "餐饮应援"}, {"คอมเมนต์", "评论"}, {"ขึ้นไลฟ์", "开播或连麦"},
        {"แกะของขวัญ", "拆礼物"}, {"การ์ด", "拆礼物时指卡片"}, {"สร้อยข้อมือ", "手链"}, {"ต่างหู", "耳环"},
        {"เจาะหู", "打耳洞"}, {"สีเงิน", "银色"}, {"ซิลเวอร์", "silver，可能是银色"}, {"ของคู่", "同款或成对物品"},
        {"แบงค์คอปเตอร์", "BankCopter"}, {"คอปเตอร์แบงค์", "CopterBank"}, {"แซว", "调侃"}, {"ขำ", "好笑"}, {"มัมหมี", "粉圈妈妈粉"}
    };

    // Zipformer emits decomposed Thai SARA AM. Normalize lookup keys, never the transcript.
    static String lookup(String text) { return text.replace("\u0e4d\u0e32", "\u0e33"); }

    private static int cue(String text) {
        text = lookup(text);
        if (SOLO_CUE.matcher(text).find()) return SOLO;
        if (GROUP_CUE.matcher(text).find()) return GROUP;
        if (SHOW_CUE.matcher(text).find()) return SHOW;
        return AUTO;
    }
    static int resolve(int mode, String raw, List<String> previous) {
        if (mode > AUTO && mode <= SHOW) return mode;
        int kind = cue(raw);
        for (int i = previous.size()-1; kind == AUTO && i >= Math.max(0, previous.size()-2); i--)
            kind = cue(previous.get(i));
        return kind;
    }
    static boolean mixed(String raw, List<String> previous) {
        if (raw.length() < 4 || raw.matches("(?:ขอบคุณ|สวัสดี|โอเค|ใช่|ไม่ใช่)(?:นะ)?(?:ครับ|ค่ะ)?")) return false;
        if (EN_CUE.matcher(raw).find() || PHONETIC.matcher(raw).find()) return true;
        for (int i = previous.size()-1; i >= Math.max(0, previous.size()-2); i--)
            if (EN_CUE.matcher(previous.get(i)).find()) return true;
        return false;
    }
    static boolean validEnglish(String text) {
        return text.length() <= 120 && text.matches("[A-Za-z ,.!?'’-]+")
                && text.matches(".*[a-zA-Z]{2,} [a-zA-Z]{2,}.*")
                && !text.matches("(?i).*(?:thank you for watching|subscribe|thanks for watching|([a-z]{2,}) \\1 \\1).*");
    }
    // Mark a parallel pair only if both owners introduce a predicate. Keep raw history intact.
    static String separateOwners(String raw) {
        int mine = raw.indexOf("ของผม");
        if (mine < 0) return raw;
        int other = raw.indexOf("ของพี่", mine + 5);
        if (other < 0 || !raw.substring(mine, other).matches("ของผม(?:นะ)?(?:จะ)?เป็น.+")
                || !raw.substring(other).matches("ของพี่.{1,15}(?:จะ)?เป็น.+")) return raw;
        return raw.substring(0, other) + "，" + raw.substring(other);
    }
    // Accept a venue across one boundary only when both pieces are present.
    // Never complete a truncated name from a branch prefix alone.
    private static final String[][] BRANCHES = {
            {"ปิ่นเกล้า", "Pinklao"}, {"ลาดพร้าว", "Ladprao"},
            {"บางนา", "Bangna"}, {"พระรามเก้า", "Rama 9"}, {"เวิลด์", "World"}
    };

    static String venue(String current, String last) {
        String brand = "เซ็นทรัล";
        if (!current.contains(brand) && !last.contains(brand)) return "";
        for (String[] pair : BRANCHES) {
            String name = brand + pair[0];
            if (current.contains(name)) return pair[1];
            int at = last.lastIndexOf(brand);
            if (at < 0) continue;
            String prefix = last.substring(at);
            if (prefix.length() >= name.length() || !name.startsWith(prefix)) continue;
            // ASR can repeat the start of the branch name on the new segment.
            for (int i = prefix.length(); i >= brand.length(); i--)
                if (current.startsWith(name.substring(i))) return pair[1];
        }
        return "";
    }

    static String hints(int mode, String raw, List<String> before) {
        return hints(mode, raw, before, true);
    }

    static String hints(int mode, String raw, List<String> before, boolean adjacent) {
        raw = lookup(raw);
        StringBuilder out = new StringBuilder("\n").append(GUIDE[resolve(mode, raw, before)]);
        if (raw.contains("สร้อยข้อมือ") && raw.matches(".*(?:บาเซเร|เบรสเล).*"))
            out.append("与手链同时出现的近似英语音节可能是 bracelet，若在询问词义，保留英文原词，不译成人名。");
        if (mixed(raw, before)) out.append("可能在念英文，泰文音节可能是外语误听。只译可确认含义，不编造人名和亲属。");
        if (!separateOwners(raw).equals(raw))
            out.append("两人各有一件物品，按‘我的是…，某某的是…’分两部分译。动物可能指图案或款式，不推断仿制或变身。");
        else if (raw.contains("ของผม") || raw.contains("ของพี่"))
            out.append("分别保留各物品归属。ของผม=我的，ของพี่+名字=该人的；จะเป็น 列举时表示‘是’，不要把两件物品合成一件。");
        if (raw.contains("แก้ว") && (raw.contains("นอน") || before.stream().anyMatch(x -> x.contains("นอน") && x.contains("แก้ว"))))
            out.append("可能故意混用量词，保留玩笑，用引号标出异常量词，不随意换成喝水或小时。");
        String last = !adjacent || before.isEmpty() ? "" : lookup(before.get(before.size() - 1));
        if (raw.contains("พิมพ์") && raw.matches(".*(?:พิมพ์ว่า|พิมพ์บอก|คอมเมนต์|แชต|แชท).*"))
            out.append(" 直播读评论时 พิมพ์ 通常是打字，不默认是人名。若提到画面或网络，ค้าง 指卡住。");
        if (raw.contains("เล่น") && !raw.contains("เกม")
                && (raw.matches(".*(?:เพลง|กีตาร์|เปียโน|ดนตรี).*")
                || last.matches(".*(?:กีตาร์|เปียโน|เล่นดนตรี).*")))
            out.append(" 说自己会不会演奏时 เล่น 指弹奏，未说明乐器则不补乐器名。");
        if (raw.contains("เซ็นทรัล") && (raw.contains("ที่เซ็นทรัล") || raw.contains("อีเวนต์")))
            out.append(" 活动场地 เซ็นทรัล 是 Central，分店名不清则保留 Central，不猜地点或日期。");
        String branch = venue(raw, last);
        if (!branch.isEmpty())
            out.append(" 当前句含商场名或其后半部分，保留完整地名 Central ").append(branch).append("。");
        for (String[] pair : TERMS) if (raw.contains(pair[0])) out.append(' ').append(pair[0]).append('=').append(pair[1]);
        return out.toString();
    }
}
