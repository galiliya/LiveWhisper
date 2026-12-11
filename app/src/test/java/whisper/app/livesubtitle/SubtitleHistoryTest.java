package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class SubtitleHistoryTest {
    @Test public void translatedEntriesKeepSourceOrderAndOmitPendingText() {
        SubtitleHistory history = new SubtitleHistory();
        history.add(1, "Thai one");
        history.add(2, "Thai two");
        history.translate(2, "Chinese two");
        history.translate(1, "Chinese one");
        assertEquals("Thai one\nChinese one\n\nThai two\nChinese two", history.toText());
    }

    @Test public void clearRemovesSessionAndRejectsLateTranslation() {
        SubtitleHistory history = new SubtitleHistory();
        history.add(1, "source");
        history.clear();
        assertFalse(history.translate(1, "late"));
        assertEquals("", history.toText());
    }
}
