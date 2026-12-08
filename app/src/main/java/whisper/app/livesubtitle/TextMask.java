package whisper.app.livesubtitle;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hides Latin names/words from the Google fallback, which otherwise translates
 * "bank" to "银行". Tokens are plain ASCII and survive Google's translator.
 */
public final class TextMask {
    private static final Pattern LATIN =
            Pattern.compile("[A-Za-z][A-Za-z0-9'’._\\-]*(?:哥|弟|姐|妹)?");

    private TextMask() {}

    public static final class Masked {
        final String text;
        private final List<String> values;

        Masked(String text, List<String> values) {
            this.text = text;
            this.values = values;
        }

        public String restore(String translated) {
            if (translated == null) return null;
            String out = translated;
            for (int i = 0; i < values.size(); i++) {
                out = out.replace("zzq" + i + "zz", values.get(i));
            }
            return out;
        }
    }

    public static Masked mask(String text) {
        if (text == null || text.isEmpty()) return new Masked(text, new ArrayList<>());
        Matcher m = LATIN.matcher(text);
        StringBuffer sb = new StringBuffer();
        List<String> values = new ArrayList<>();
        while (m.find()) {
            String value = m.group();
            int index = values.size();
            values.add(value);
            m.appendReplacement(sb, Matcher.quoteReplacement("zzq" + index + "zz"));
        }
        m.appendTail(sb);
        return new Masked(sb.toString(), values);
    }
}
