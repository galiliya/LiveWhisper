package whisper.app.livesubtitle;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** An alternative is only translation evidence. Never replace the stored transcript. */
final class ThaiCandidate {
    static final String LABEL = "\n【同句备选，仅用于消歧】\n";
    private static final Pattern NAME = Pattern.compile("(?:พี่|น้อง)(?:คอป(?:เตอร์)?|ท็อป|แบงค์|แบงก์|กาย|โบนัส|ฟิล์ม|กัน)");
    private static final Pattern RISK = Pattern.compile("พี่คอป|พี่ท็อป|เหมือนกว่า|ฝาก.{1,25}ให้|ของ.{1,30}ของ");
    static final long WAIT_MS = 350;

    static long remaining(long ready, long now) {
        return Math.max(0, WAIT_MS - (now - ready));
    }

    // A native decode cannot be interrupted safely. Skip likely overruns before starting.
    static boolean fitsBudget(int firstSamples, int retrySamples, long firstMs) {
        return firstSamples > 0 && retrySamples > 0 && firstMs * retrySamples <= WAIT_MS * firstSamples;
    }

    private static final Pattern FACT = Pattern.compile("ไม่|เปลี่ยน|ยืม|ฝาก|กว่า|[0-9๐-๙]+");
    final String primary, alternative;

    private ThaiCandidate(String primary, String alternative) {
        this.primary = primary;
        this.alternative = primary.equals(alternative) ? "" : alternative;
    }

    static boolean worthRetry(String text, boolean continuous, long queueMs, long elapsedMs) {
        if (queueMs >= 200 || text.length() < 10 || text.length() > 180 || !SpeechJoiner.thai(text)) return false;
        boolean relationship = NAME.matcher(text).find() || RISK.matcher(text).find();
        if (continuous && relationship) return elapsedMs < 950;
        return elapsedMs < 650 && RISK.matcher(text).find();
    }

    // Locate a shared opening near the actual boundary, not a repeated phrase in the previous turn.
    static String align(String primary, String[] tokens, float[] seconds, int extraSamples) {
        if (tokens == null || seconds == null || tokens.length != seconds.length || primary.length() < 6) return "";
        StringBuilder full = new StringBuilder();
        int start = -1;
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i].replace('▁', ' ').trim();
            if (token.isEmpty()) continue;
            float t = seconds[i] - .15f - extraSamples / 16000f;
            if (t >= -.18f && t <= .55f && primary.startsWith(token)) {
                StringBuilder prefix = new StringBuilder(token);
                for (int j = i + 1; j < tokens.length && prefix.length() < 6; j++)
                    prefix.append(tokens[j].replace('▁', ' ').trim());
                if (prefix.length() >= 6 && primary.startsWith(prefix.substring(0, 6))) {
                    if (start >= 0) return "";
                    start = full.length();
                }
            }
            full.append(token);
        }
        return start < 0 ? "" : full.substring(start);
    }

    private static String facts(String text) {
        Matcher m = FACT.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) out.append(m.group()).append('/');
        return out.toString();
    }

    private static boolean close(String a, String b) {
        int limit = Math.max(4, Math.max(a.length(), b.length()) / 5);
        if (Math.abs(a.length() - b.length()) > limit) return false;
        int[] row = new int[b.length() + 1];
        for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0]++;
            for (int j = 1; j < row.length; j++) {
                int above = row[j];
                row[j] = Math.min(Math.min(above, row[j - 1]) + 1,
                        diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diagonal = above;
            }
        }
        return row[b.length()] <= limit;
    }

    static ThaiCandidate resolve(String a, String b) {
        ThaiCandidate original = new ThaiCandidate(a, "");
        if (b.isEmpty() || a.equals(b) || a.length() > 180 || b.length() > 180 || !SpeechJoiner.thai(b)
                || !facts(a).equals(facts(b)) || !close(a, b) || b.matches(".*(.{4,})\\1\\1.*")) return original;
        Matcher left = NAME.matcher(a), right = NAME.matcher(b);
        StringBuffer first = new StringBuffer(), second = new StringBuffer();
        while (left.find()) {
            if (!right.find()) return original;
            if (left.group().equals(right.group())) continue;
            // Do not merge a change of speaker, an explicit contrast or different titles.
            if (left.group().startsWith("พี่") != right.group().startsWith("พี่")
                    || canonical(left.group()).equals(canonical(right.group()))
                    || a.contains("ไม่ใช่") || a.contains("เปลี่ยน") || a.contains("หรือ")
                    || !around(a, left).equals(around(b, right))) return original;
            left.appendReplacement(first, "เขา");
            right.appendReplacement(second, "เขา");
        }
        if (right.find()) return original;
        return new ThaiCandidate(left.appendTail(first).toString(), right.appendTail(second).toString());
    }

    private static String canonical(String name) {
        return name.replace("คอปเตอร์", "คอป").replace("แบงค์", "แบงก์");
    }

    private static String around(String s, Matcher m) {
        return s.substring(Math.max(0, m.start() - 5), m.start()) + "/"
                + s.substring(m.end(), Math.min(s.length(), m.end() + 5));
    }

    static String hints(String text) {
        String result = "\n保留否定、换人和比较维度，像不等于好。区分动作主体、所有者、借用者、转交人和收件人。明确亲属照译，礼称不推断性别或血缘。";
        if (text.contains("พี่คอป")) result += " 称呼 พี่คอป 通常指 Copter 哥。";
        if (text.contains("พี่ท็อป")) result += " 称呼 พี่ท็อป 通常指 Top 哥。";
        return result;
    }
}
