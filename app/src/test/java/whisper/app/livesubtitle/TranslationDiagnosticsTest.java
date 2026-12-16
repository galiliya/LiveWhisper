package whisper.app.livesubtitle;

import java.net.URL;
import org.junit.Test;
import static org.junit.Assert.*;

public class TranslationDiagnosticsTest {
    @Test public void exactOfficialHostIncludingCustomAndLegacyPaths() throws Exception {
        for (String base : new String[]{"https://api.deepseek.com", "https://API.DEEPSEEK.COM:443/v1/chat/completions"})
            assertTrue(TranslationDiagnostics.officialDeepSeek(new URL(base)));
        for (String base : new String[]{"https://aihub.top/v1", "https://api.deepseek.com.example.org", "https://example.org/api.deepseek.com", "http://api.deepseek.com", "https://api.deepseek.com:444"})
            assertFalse(TranslationDiagnostics.officialDeepSeek(new URL(base)));
    }

    @Test public void finishReasonDoesNotEchoArbitraryText() {
        assertEquals("length", TranslationDiagnostics.finish("length"));
        assertEquals("unknown", TranslationDiagnostics.finish("unexpected private text"));
    }

    @Test public void separateDenominatorsAndSessions() {
        TranslationDiagnostics d = new TranslationDiagnostics();
        d.response(false);
        assertEquals("responses=2 empty=1 emptyPct=50", d.response(true));
        d.subtitle(2);
        d.subtitle(0);
        assertEquals("subtitles=3 backupUsed=1 noLlmText=1 backupPct=33", d.subtitle(-1));
        assertEquals("responses=1 empty=0 emptyPct=0", new TranslationDiagnostics().response(true));
    }
}
