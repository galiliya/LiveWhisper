package whisper.app.livesubtitle;

import java.util.LinkedHashMap;
import java.util.Map;

/** Main-thread session history, independent of the trimmed overlay view list. */
final class SubtitleHistory {
    private final Map<Long, String[]> entries = new LinkedHashMap<>();

    void add(long id, String source) {
        entries.put(id, new String[]{source, ""});
    }

    boolean translate(long id, String translation) {
        String[] entry = entries.get(id);
        if (entry == null) return false;
        entry[1] = translation;
        return true;
    }

    void clear() {
        entries.clear();
    }

    String toText() {
        StringBuilder out = new StringBuilder();
        for (String[] entry : entries.values()) {
            if (entry[0].isEmpty() && entry[1].isEmpty()) continue;
            if (out.length() != 0) out.append("\n\n");
            out.append(entry[0]);
            if (!entry[1].isEmpty() && !entry[1].equals(entry[0])) {
                if (!entry[0].isEmpty()) out.append('\n');
                out.append(entry[1]);
            }
        }
        return out.toString();
    }
}
