package whisper.app.livesubtitle;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Thai/English name and phrase table.
 *
 * Line format:
 *   แบงก์=bank|m      -> bare name, พี่แบงก์ -> bank哥, น้องแบงก์ -> bank弟
 *   แบงก์พัน=一千铢纸币  -> explicit phrase, matched before the bare name
 *
 * The LLM sees Thai ASR text with matching hints. Only the Google fallback
 * uses direct replacements for Thai input.
 */
public final class NameLexicon {
    public static final String PREFS = LLMTranslate.PREFS;
    public static final String KEY = "name_lexicon";

    public static final String DEFAULT =
            "# 每行：泰语写法=英文名|性别(m/f)\n" +
            "# 自动生成：พี่ -> 哥，น้อง -> 弟，คุณ -> 不加\n" +
            "แบงก์=bank|m\n" +
            "แบงค์=bank|m\n" +
            "แบ็งก์=bank|m\n" +
            "คอปเตอร์=copter|m\n" +
            "กาย=guy|m\n" +
            "กาย์=guy|m\n" +
            "ไกย์=guy|m\n" +
            "\n" +
            "# 纸币说法优先于人名\n" +
            "แบงก์พัน=一千铢纸币\n" +
            "แบงก์ร้อย=一百铢纸币\n" +
            "แบงก์ห้าสิบ=五十铢纸币\n" +
            "\n" +
            "# 含 กาย 的普通词，优先于人名 กาย\n" +
            "ร่างกาย=身体\n" +
            "กายภาพ=身体的\n" +
            "กายกรรม=体操\n" +
            "กายวิภาค=解剖\n";

    private static final String[] PREFIXES = {"พี่", "น้อง", "คุณ"};

    private static final class Rule {
        final Pattern pattern;
        final String replacement;
        final int priority;

        Rule(Pattern pattern, String replacement, int priority) {
            this.pattern = pattern;
            this.replacement = replacement;
            this.priority = priority;
        }
    }

    private static final class DisplayRule {
        final Pattern pattern;
        final String display;

        DisplayRule(Pattern pattern, String display) {
            this.pattern = pattern;
            this.display = display;
        }
    }

    private static String cachedRaw;
    private static List<Rule> cachedRules;
    private static List<DisplayRule> cachedDisplay;

    private NameLexicon() {}

    public static String raw(Context c) {
        SharedPreferences p = LLMTranslate.prefs(c);
        String value = p.getString(KEY, "");
        return value == null || value.trim().isEmpty() ? DEFAULT : value;
    }

    static String[] names(String table) {
        java.util.Set<String> choices = new java.util.LinkedHashSet<>();
        for (String line : table.split("\n")) {
            if (line.trim().startsWith("#")) continue;
            int eq = line.indexOf('='), bar = line.indexOf('|');
            if (eq < 1 || bar <= eq + 1) continue;
            String name = line.substring(eq + 1, bar).trim();
            if (name.matches("[\\p{L}\\p{M}0-9 .'-]{1,40}")) choices.add(name);
        }
        return choices.toArray(new String[0]);
    }

    /** Match longest phrases first, without destroying ambiguous words in the ASR transcript. */
    static String hints(Context c, String text) {
        boolean[] used = new boolean[text.length()];
        java.util.Set<String> hits = new java.util.LinkedHashSet<>();
        for (Rule rule : rules(c)) {
            Matcher m = rule.pattern.matcher(text);
            while (m.find() && hits.size() < 12) {
                int start = m.start(), end = m.end();
                int i = start;
                while (i < end && !used[i]) i++;
                if (i != end) continue;
                java.util.Arrays.fill(used, start, end, true);
                hits.add(m.group() + "=" + rule.replacement);
            }
        }
        return hits.isEmpty() ? "" : "\n人名及词义参考（仅在符合语境时使用）：" + String.join("；", hits);
    }

    /** Rewrite Thai transcript for the non-LLM fallback. */
    public static String apply(Context c, String text) {
        if (text == null || text.isEmpty()) return text;
        String out = text;
        for (Rule rule : rules(c)) {
            try {
                out = rule.pattern.matcher(out).replaceAll(Matcher.quoteReplacement(rule.replacement));
            } catch (RuntimeException ignored) {
                // A malformed user line must never break subtitle output.
            }
        }
        return out;
    }

    /** Force translated names back to the spelling configured in the table. */
    public static String fixDisplay(Context c, String translation) {
        if (translation == null || translation.isEmpty()) return translation;
        String out = translation;
        for (DisplayRule rule : displayRules(c)) {
            try {
                out = rule.pattern.matcher(out).replaceAll(Matcher.quoteReplacement(rule.display) + "$1");
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    /**
     * Build Sherpa-ONNX hotwords string (newline-separated Thai phrases/names)
     * for local Zipformer modified_beam_search biasing.
     */
    public static String buildHotwords(Context c) {
        String text = raw(c);
        if (text == null || text.trim().isEmpty()) return "";
        java.util.LinkedHashSet<String> terms = new java.util.LinkedHashSet<>();
        for (String line : text.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            int eq = trimmed.indexOf('=');
            if (eq <= 0) continue;
            String thai = trimmed.substring(0, eq).trim();
            String rhs = trimmed.substring(eq + 1).trim();
            if (thai.isEmpty()) continue;
            terms.add(thai);
            if (rhs.contains("|")) {
                terms.add("พี่" + thai);
                terms.add("น้อง" + thai);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String t : terms) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(t);
        }
        return sb.toString();
    }

    private static synchronized List<Rule> rules(Context c) {
        parse(c);
        return cachedRules;
    }

    private static synchronized List<DisplayRule> displayRules(Context c) {
        parse(c);
        return cachedDisplay;
    }

    private static void parse(Context c) {
        String raw = raw(c);
        if (raw.equals(cachedRaw) && cachedRules != null) return;

        Map<String, Rule> byPattern = new LinkedHashMap<>();
        List<DisplayRule> displays = new ArrayList<>();
        String[] lines = raw.split("\\r?\\n");

        // Pass 1: base entries with a gender marker. Generates prefix forms.
        for (String line : lines) {
            String[] parsed = parseLine(line);
            if (parsed == null || parsed[2] == null) continue;
            String left = parsed[0];
            String right = parsed[1];
            boolean male = "m".equals(parsed[2]);
            for (String variant : left.split("[,;]")) {
                variant = variant.trim();
                if (variant.isEmpty()) continue;
                add(byPattern, Pattern.quote(variant), right, variant.length());
                add(byPattern, prefixPattern("พี่", variant), right + (male ? "哥" : "姐"), variant.length() + 3);
                add(byPattern, prefixPattern("น้อง", variant), right + (male ? "弟" : "妹"), variant.length() + 4);
                add(byPattern, prefixPattern("คุณ", variant), right, variant.length() + 3);
            }
            // Also match Latin / mixed-script forms from Whisper (e.g., P'Bank, P Bank, pbank, พี่ Bank)
            String qRight = Pattern.quote(right);
            addCaseInsensitive(byPattern, "(?:พี่\\s*|(?<![A-Za-z])p['’\\s]*)" + qRight + "(?![A-Za-z])",
                    right + (male ? "哥" : "姐"), right.length() + 4);
            addCaseInsensitive(byPattern, "(?:น้อง\\s*|(?<![A-Za-z])n['’\\s]+)" + qRight + "(?![A-Za-z])",
                    right + (male ? "弟" : "妹"), right.length() + 4);
            addDisplay(displays, right);
        }

        // Pass 2: explicit phrases/overrides. These win over generated forms.
        for (String line : lines) {
            String[] parsed = parseLine(line);
            if (parsed == null || parsed[2] != null) continue;
            String left = parsed[0];
            String right = parsed[1];
            for (String variant : left.split("[,;]")) {
                variant = variant.trim();
                if (variant.isEmpty()) continue;
                add(byPattern, phrasePattern(variant), right, variant.length());
            }
            addDisplay(displays, right);
        }

        List<Rule> rules = new ArrayList<>(byPattern.values());
        rules.sort(Comparator.comparingInt((Rule r) -> r.priority).reversed());
        displays.sort(Comparator.comparingInt((DisplayRule r) -> r.display.length()).reversed());

        cachedRaw = raw;
        cachedRules = rules;
        cachedDisplay = displays;
    }

    /**
     * @return {left, display, genderOrNull}
     */
    private static String[] parseLine(String line) {
        if (line == null) return null;
        line = line.trim();
        if (line.isEmpty() || line.startsWith("#")) return null;
        int eq = line.indexOf('=');
        if (eq <= 0) return null;
        String left = line.substring(0, eq).trim();
        String right = line.substring(eq + 1).trim();
        if (left.isEmpty() || right.isEmpty()) return null;

        String gender = null;
        String lower = right.toLowerCase(Locale.ROOT);
        if (lower.endsWith("|m") || lower.endsWith("|f")) {
            gender = lower.substring(lower.length() - 1);
            right = right.substring(0, right.length() - 2).trim();
        }
        if (right.isEmpty()) return null;
        return new String[]{left, right, gender};
    }

    private static void add(Map<String, Rule> map, String pattern, String replacement, int priority) {
        map.put(pattern, new Rule(Pattern.compile(pattern), replacement, priority));
    }

    private static void addCaseInsensitive(Map<String, Rule> map, String pattern, String replacement, int priority) {
        map.put(pattern, new Rule(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), replacement, priority));
    }

    private static String prefixPattern(String prefix, String variant) {
        return Pattern.quote(prefix) + "\\s*" + Pattern.quote(variant);
    }

    /** Allow ASR to insert a space after พี่/น้อง/คุณ in explicit phrases too. */
    private static String phrasePattern(String phrase) {
        for (String prefix : PREFIXES) {
            if (phrase.startsWith(prefix) && phrase.length() > prefix.length()) {
                return Pattern.quote(prefix) + "\\s*" + Pattern.quote(phrase.substring(prefix.length()));
            }
        }
        return Pattern.quote(phrase);
    }

    private static void addDisplay(List<DisplayRule> displays, String value) {
        if (!isLatinDisplay(value)) return;
        for (DisplayRule existing : displays) {
            if (existing.display.equals(value)) return;
        }
        // Allow Google/LLM to insert a space between the name and 哥/弟/姐/妹.
        String pattern = "(?i)(?<![A-Za-z])" + Pattern.quote(value)
                + "(?![A-Za-z])\\s*(哥|弟|姐|妹)?";
        displays.add(new DisplayRule(Pattern.compile(pattern), value));
    }

    private static boolean isLatinDisplay(String value) {
        if (value == null || value.isEmpty()) return false;
        return value.matches("[A-Za-z][A-Za-z0-9'’._ -]*");
    }
}
