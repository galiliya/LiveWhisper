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
    @Test public void liveChatErrorsTriggerReview() {
        assertEquals(SUSPECT, grade("สวัสดีครับพี่แบงค์", "hello bank哥 hello hello hello", true));
        assertEquals(SUSPECT, grade("มีปากมีเสียง", "有嘴有声音", true));
        assertEquals(SUSPECT, grade("มีตังค์", "有坦克", true));
        assertEquals(SUSPECT, grade("ไปแล้วเหรอ", "已经过去了", true));
        assertEquals(SUSPECT, grade("ตอนนี้ขาด", "现在缺货", true));
        assertEquals(SUSPECT, grade("จ่ายค่าเน็ต", "哥哥给我付网费，哥哥给我付网费", true));
        assertEquals(SUSPECT, grade("๒๐๐บาท", "泰铢", true));
        assertEquals(UNREADABLE, grade("สวัสดี", "<think>data", true));
        assertEquals(OK, grade("ไปแล้วเหรอ", "走了吗？", true));
        assertEquals(OK, grade("พี่แบงค์", "bank哥", true));
        assertEquals(OK, grade("รถถัง", "坦克", true));
    }
    @Test public void incompleteThaiOnlyJoinsNearbySpeech() {
        assertTrue(SpeechJoiner.incomplete("ตอนนี้ขาด", "auto"));
        assertTrue(SpeechJoiner.incomplete("ก็คือ", "th"));
        assertFalse(SpeechJoiner.incomplete("สวัสดีครับ", "th"));
        assertFalse(SpeechJoiner.canJoin("ไม่เป็นไร", 300));
        assertFalse(SpeechJoiner.canJoin("ใช่ครับ", 200));
        assertFalse(SpeechJoiner.canJoin("กาย", 651));
        assertTrue(SpeechJoiner.canJoin("กาย", 500));
    }
    @Test public void preserveEmphasisAndLimitLongLoops() {
        String phrase = "เขาไม่อยู่แล้ว";
        assertEquals(phrase + phrase, SpeechJoiner.forTranslation(phrase + phrase + phrase));
        assertEquals("ไม่ไม่ไม่", SpeechJoiner.forTranslation("ไม่ไม่ไม่"));
    }
    @Test public void longSpeechFlushesOnceAndNaturalBoundariesReset() {
        SpeechJoiner.SpeechLimit limit = new SpeechJoiner.SpeechLimit();
        assertFalse(limit.shouldFlush(true, false, 100000, 16000));
        assertFalse(limit.shouldFlush(true, true, 4000, 16000));
        assertFalse(limit.shouldFlush(true, false, 100000, 16000));
        assertTrue(limit.shouldFlush(true, false, 4000, 16000));
        assertFalse(limit.shouldFlush(true, false, 512, 16000));
        assertFalse(limit.shouldFlush(false, false, 104000, 16000));
    }
    @Test public void thaiTimeAndPaymentErrors() {
        assertEquals(SUSPECT, grade("ไปแล้วเหรอ", "已经走了，好吧", true));
        assertEquals(SUSPECT, grade("พี่รวย", "哥哥哥有钱", true));
        assertEquals(SUSPECT, grade("เดี๋ยวก่อน", "刚才", true));
        assertEquals(OK, grade("เดี๋ยวก่อน", "先等一下", true));
        assertEquals(SUSPECT, grade("จิ๋วอะ", "昨天来了吗", true));
        assertEquals(OK, grade("เมื่อวาน", "昨天", true));
        assertEquals(SUSPECT, grade("จ่ายค่าเน็ตให้พี่แบงค์หน่อย", "bank哥你少付点网费吧", true));
        assertEquals(SUSPECT, grade("แบงค์อาทิตย์ครับ", "bank哥，星期天", true));
        assertEquals(OK, grade("วันอาทิตย์", "星期天", true));
        assertEquals(OK, grade("เขาตายแล้ว", "他已经死了", true));
    }
    @Test public void hintsDoNotIntroduceUnrelatedNames() {
        assertEquals("", TranslationQuality.thaiHints("สวัสดีครับ"));
        assertTrue(TranslationQuality.thaiHints("เดี๋ยวก่อน").contains("等一下"));
        assertTrue(TranslationQuality.thaiHints("จ่ายค่าเน็ตให้พี่แบงค์หน่อย").contains("付款人"));
    }
    @Test public void ambiguousKinshipDependsOnConversation() {
        String src = "เมื่อกี้แทนปู่มานี่";
        assertEquals(SUSPECT, grade(src, "刚才代替爷爷来了", true, java.util.Arrays.asList("ตอนนี้ขาดใคร", "ตอนนี้ขาด")));
        assertEquals(OK, grade(src, "刚才代替爷爷来了", true, java.util.Collections.emptyList()));
        assertEquals(OK, grade(src, "刚才有人来了", true, java.util.Collections.singletonList("ตอนนี้ขาดใคร")));
        assertEquals(UNREADABLE, grade(src, null, true, java.util.Collections.emptyList()));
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
