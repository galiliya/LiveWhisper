package whisper.app.livesubtitle;

/** Main-thread owned history, independent of the Activity and overlay lifetimes. */
final class LiveSession {
    static final SubtitleHistory history = new SubtitleHistory();
    private static volatile long generation;
    static long begin(android.content.Context context) {
        generation++;
        LLMTranslate.beginSession();
        history.clear();
        SubtitleReview.reset();
        SubtitleReview.begin(context);
        create_overlay_translation_text.clearSubtitles();
        return generation;
    }
    static boolean current(long id) { return id != 0 && generation == id; }
}
