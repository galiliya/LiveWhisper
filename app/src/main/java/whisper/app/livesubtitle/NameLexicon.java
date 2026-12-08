package whisper.app.livesubtitle;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Universal custom proper-noun / term replacement table.
 * Format: one entry per line as "source=replacement" (lines starting with # are comments).
 */
public final class NameLexicon {
    public static final String PREFS = LLMTranslate.PREFS;
    public static final String KEY = "name_lexicon";
    public static final String DEFAULT = "";

    private static final class Rule {
        final Pattern pattern;
        final String replacement;
        final int length;

        Rule(Pattern pattern, String replacement, int length) {
            this.pattern = pattern;
            this.replacement = replacement;
            this.length = length;
        }
    }

    private static String cachedRaw;
    private static List<Rule> cachedRules;

    private NameLexicon() {}

    public static String raw(Context c) {
        SharedPreferences p = LLMTranslate.prefs(c);
        String value = p.getString(KEY, DEFAULT);
        return value == null ? "" : value;
    }

    public static String apply(Context c, String text) {
        if (text == null || text.isEmpty()) return text;
        List<Rule> list = rules(c);
        if (list.isEmpty()) return text;
        String out = text;
        for (Rule rule : list) {
            try {
                out = rule.pattern.matcher(out).replaceAll(Matcher.quoteReplacement(rule.replacement));
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    public static String fixDisplay(Context c, String translation) {
        return translation;
    }

    private static synchronized List<Rule> rules(Context c) {
        String text = raw(c);
        if (text.equals(cachedRaw) && cachedRules != null) {
            return cachedRules;
        }
        List<Rule> list = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            int eq = trimmed.indexOf('=');
            if (eq <= 0 || eq >= trimmed.length() - 1) continue;
            String src = trimmed.substring(0, eq).trim();
            String dst = trimmed.substring(eq + 1).trim();
            if (src.isEmpty() || dst.isEmpty()) continue;
            Pattern p = Pattern.compile(Pattern.quote(src), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            list.add(new Rule(p, dst, src.length()));
        }
        list.sort(Comparator.comparingInt((Rule r) -> r.length).reversed());
        cachedRaw = text;
        cachedRules = list;
        return cachedRules;
    }
}
