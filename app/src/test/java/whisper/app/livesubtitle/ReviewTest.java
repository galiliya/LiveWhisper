package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;

public class ReviewTest {
    @Test public void manualChoiceSurvivesLateCorrectionAndExports() {
        SubtitleHistory h = new SubtitleHistory();
        h.add(1, "original");
        h.translate(1, "first");
        SubtitleHistory.Entry e = h.get(1);
        e.choose("new", "selected");
        assertFalse(h.translate(1, "late"));
        assertEquals("new\nselected", h.toText());
        e.restore();
        assertEquals("original\nlate", h.toText());
        h.clear();
        assertNull(h.get(1));
    }
    @Test public void contextIsBoundedRawAndChronological() {
        SubtitleHistory h = new SubtitleHistory();
        for (int i = 1; i <= 15; i++) {
            h.add(i, "r" + i);
            h.translate(i, "translation");
            h.get(i).choose("edited", "selected");
        }
        assertEquals(Arrays.asList("r2", "r3", "r4", "r5", "r6", "r7"), h.context(h.get(8), false));
        assertEquals(Arrays.asList("r9", "r10", "r11", "r12"), h.context(h.get(8), true));
        assertTrue(h.context(h.get(15), true).isEmpty());
        assertTrue(h.context(h.get(1), false).isEmpty());
    }
    @Test public void rangesDoNotCrossPauseAndClearInvalidatesClips() throws Exception {
        ReviewAudio audio = new ReviewAudio(new java.io.File(System.getProperty("java.io.tmpdir")));
        ReviewAudio.Range first = audio.new Range();
        first.append(new short[]{1,2,3,4}, 4);
        ReviewAudio.Clip a = first.clip(1, 3);
        ReviewAudio.Range second = audio.new Range();
        second.append(new short[]{-5,6,7}, 3);
        ReviewAudio.Clip b = second.clip(0, 2);
        assertNull(second.clip(2, 4));
        for (int i = 0; i < 100 && !b.ready(); i++) Thread.sleep(10);
        assertArrayEquals(new short[]{1,2,3,4}, a.read());
        assertArrayEquals(new short[]{-5,6,7}, b.read());
        audio.close();
        assertFalse(a.ready());
        assertFalse(b.ready());
    }
    @Test public void trimLoudNeighborsWithoutCuttingSpeech() throws Exception {
        ReviewAudio audio = new ReviewAudio(new java.io.File(System.getProperty("java.io.tmpdir")));
        ReviewAudio.Range range = audio.new Range();
        short[] pcm = new short[16000];
        Arrays.fill(pcm, (short)900);
        Arrays.fill(pcm, 1500, 5000, (short)0);
        Arrays.fill(pcm, 10000, 14500, (short)0);
        range.append(pcm, pcm.length);
        ReviewAudio.Clip clip = range.clip(5000, 10000);
        for (int i = 0; i < 100 && !clip.ready(); i++) Thread.sleep(10);
        short[] trimmed = clip.read();
        assertTrue(trimmed.length < pcm.length);
        int count = 0;
        for (short sample : trimmed) if (sample == 900) count++;
        assertEquals(5000, count);
        audio.close();
    }
    @Test public void voiceGuessRequiresImmediateQuestionAndNeverInfersIdentity() {
        String question = "ให้ทุกคนทายว่าเสียงใคร";
        for (String line : Arrays.asList("เออเอาโทรตอนปืนเจาะใช่ไหม", "เออเอาโทรตอนปืนจ่อใช่ไหม")) {
            assertTrue(TranslationQuality.voiceGuess(line, Arrays.asList(question)));
            assertFalse(TranslationQuality.voiceGuess(line, Arrays.asList(question, "ตอนเครดิต")));
            assertEquals(TranslationQuality.Grade.UNREADABLE,
                    TranslationQuality.grade(line, "拿枪指着的那段对吧？", true, Arrays.asList(question)));
            assertEquals(TranslationQuality.Grade.OK,
                    TranslationQuality.grade(line, "是 Guy 的声音，对吧？", true, Arrays.asList(question)));
        }
        assertFalse(TranslationQuality.voiceGuess("เสียงกายใช่ไหม", Arrays.asList(question)));
        assertArrayEquals(new String[]{"guy", "bank"}, NameLexicon.names("กาย=guy|m\nกาย์=guy|m\n#ignored=skip|m\nแบงค์=bank|m\nคำ=词"));
    }
}
