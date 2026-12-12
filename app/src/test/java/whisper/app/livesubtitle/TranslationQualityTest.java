package whisper.app.livesubtitle;

import org.junit.Test;
import java.util.PriorityQueue;
import static org.junit.Assert.*;
import static whisper.app.livesubtitle.TranslationQuality.Grade.*;
import static whisper.app.livesubtitle.TranslationQuality.grade;

public class TranslationQualityTest {
    @Test public void detectsResidueWithoutBreakingNames() {
        assertEquals(SUSPECT, grade("อ๋อเออเป็นไปได้ครับผม", "哦 对 有可能ครับ", true));
        assertEquals(UNREADABLE, grade("ไมโอเมรุปิกเกม", "mioเมรุปิกgame", true));
        assertEquals(UNREADABLE, grade("ทดสอบ", "ทดสอบ", true));
        assertEquals(OK, grade("ทดสอบ", "ทดสอบ", false));
        assertEquals(OK, grade("กาย", "Guy", true));
        assertEquals(OK, grade("ชื่อ", "YouTube EP17", true));
        assertEquals(SUSPECT, grade("อะไร", "This is a test", true));
        assertEquals(UNREADABLE, grade("hello", null, true));
    }
    @Test public void numbersRequireMatchingUnits() {
        assertEquals("EP17", TranslationQuality.digits("EP๑๗"));
        assertEquals(SUSPECT, grade("นอนไป๓ชั่วโมงแล้วเนี่ย", "睡了1小时", true));
        assertEquals(OK, grade("๓ชั่วโมง", "180分钟", true));
        assertEquals(OK, grade("๓ชั่วโมง", "睡了3小时", true));
        assertEquals(OK, grade("๑๕บาท", "15泰铢", true));
    }
    @Test public void correctionHasOneSlotAndRollingLimit() {
        TranslationQuality.Budget b = new TranslationQuality.Budget();
        for (int i=0; i<4; i++) {
            assertTrue(b.reserve()); assertFalse(b.reserve()); assertTrue(b.start(i*1000)); b.release();
        }
        assertTrue(b.reserve()); assertFalse(b.start(59999)); assertTrue(b.start(60000)); b.release();
    }
    @Test public void firstPassHasPriorityAndIsFifo() {
        PriorityQueue<TranslationTask> q = new PriorityQueue<>();
        TranslationTask retry = new TranslationTask(true, () -> {});
        TranslationTask a = new TranslationTask(false, () -> {});
        TranslationTask b = new TranslationTask(false, () -> {});
        q.add(retry); q.add(b); q.add(a);
        assertSame(a,q.remove()); assertSame(b,q.remove()); assertSame(retry,q.remove());
    }
    @Test public void standaloneRepliesAreImmediate() {
        assertTrue(SpeechJoiner.incomplete("เพราะว่า", "th"));
        assertFalse(SpeechJoiner.incomplete("ใช่", "th"));
        assertFalse(SpeechJoiner.canJoin("จริงเหรอ", 300));
        assertTrue(SpeechJoiner.canJoin("ไม่รู้ว่า", 400));
        assertFalse(SpeechJoiner.canJoin("ไม่รู้ว่า", 1500));
    }
    @Test public void lateCorrectionReplacesOnlyItsOwnRow() {
        SubtitleHistory h = new SubtitleHistory(); h.add(1,"a"); h.translate(1,"draft"); h.add(2,"b");
        h.translate(2,"second"); h.translate(1,"first");
        assertEquals("a\nfirst\n\nb\nsecond", h.toText());
        h.clear(); h.add(3,"c"); assertFalse(h.translate(1,"late")); assertEquals("c", h.toText());
    }
}
