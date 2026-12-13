package whisper.app.livesubtitle;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/** Entries and user selections belong to the main thread. */
final class SubtitleHistory {
    static final class Entry {
        final long id;
        final String raw, src, dst;
        final ReviewAudio.Clip clip;
        String original = "", source, translation = "";
        String english;
        boolean edited;
        Entry(long id, String raw, String src, String dst, ReviewAudio.Clip clip) {
            this.id = id;
            this.raw = source = raw;
            this.src = src;
            this.dst = dst;
            this.clip = clip;
        }
        void choose(String text, String result) {
            source = text;
            translation = result;
            edited = true;
        }
        void restore() {
            source = raw;
            translation = original;
            edited = false;
        }
        String text() {
            if (source.isEmpty()) return translation;
            return source + (translation.isEmpty() || translation.equals(source) ? "" : "\n" + translation);
        }
        @Override public String toString() { return (edited ? "✓  " : "") + text(); }
    }
    private final Map<Long, Entry> entries = new LinkedHashMap<>();
    void add(long id, String source) { add(new Entry(id, source, "", "", null)); }
    void add(Entry e) { entries.put(e.id, e); }
    Entry get(long id) { return entries.get(id); }
    List<Entry> all() { return new ArrayList<>(entries.values()); }

    List<String> context(Entry e, boolean after) {
        List<String> result = new ArrayList<>();
        int step = after ? 1 : -1;
        for (long i = e.id + step; result.size() < (after ? 4 : 6); i += step) {
            Entry line = get(i);
            if (line == null || !java.util.Objects.equals(e.src, line.src)) break;
            result.add(after ? result.size() : 0, line.raw);
        }
        return result;
    }
    boolean translate(long id, String translation) {
        Entry e = get(id);
        if (e == null) return false;
        e.original = translation;
        if (e.edited) return false;
        e.translation = translation;
        return true;
    }
    void clear() { entries.clear(); }
    String toText() {
        StringBuilder out = new StringBuilder();
        for (Entry entry : entries.values()) {
            String text = entry.text();
            if (text.isEmpty()) continue;
            if (out.length() != 0) out.append("\n\n");
            out.append(text);
        }
        return out.toString();
    }
}
