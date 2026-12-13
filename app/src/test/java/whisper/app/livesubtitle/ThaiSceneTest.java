package whisper.app.livesubtitle;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;
import static whisper.app.livesubtitle.TranslationQuality.Grade.*;
import static whisper.app.livesubtitle.TranslationQuality.grade;

public class ThaiSceneTest {
    @Test public void explicitAndRecentOnly() {
        assertEquals(2, ThaiScene.resolve(2, "อ่านการ์ด", Collections.emptyList()));
        assertEquals(1, ThaiScene.resolve(0, "ครับ", Arrays.asList("เปิดไมค์", "ของขวัญ")));
        assertEquals(0, ThaiScene.resolve(0, "ครับ", Arrays.asList("ของขวัญ", "ครับ", "ครับ")));
        assertEquals(3, ThaiScene.resolve(0, "ร้องข้ามกำแพง", Collections.emptyList()));
    }
    @Test public void relevantTermsOnly() {
        String h = ThaiScene.hints(0, "ร้องข้ามกำแพง", Collections.emptyList());
        assertTrue(h.contains("The Wall Song"));
        assertFalse(h.contains("手链"));
        assertEquals(SUSPECT, grade("ร้องข้ามกำแพง", "隔着墙喊好玩吗？", true));
        assertEquals(OK, grade("ร้องข้ามกำแพง", "《The Wall Song》好玩吗？", true));
    }
    @Test public void preserveJokesAndRelations() {
        assertEquals(OK, grade("นอนแปดแก้ว", "睡八杯", true));
        assertEquals(SUSPECT, grade("นอนแปดแก้ว", "睡八小时", true));
        assertEquals(SUSPECT, grade("ของผมของพี่แบงค์", "我的是Bank哥的", true));
        assertEquals(OK, grade("ของผมของพี่แบงค์", "我的和Bank的", true));
        assertEquals(SUSPECT, grade("ไปไหน", "爸爸去哪儿了", true));
        assertEquals(OK, grade("พ่อไปไหน", "爸爸去哪儿了", true));
        assertEquals(SUSPECT, grade("ยูอิสแตค", "Yoo Is Stack", true));
    }
    @Test public void twoOwnersNeedSeparatePredicates() {
        String first = "เขาบอกว่าของผมเป็นเสื้อคอปปี้", second = "ของพี่แบงค์จะเป็นแมว";
        assertEquals(first + "，" + second, ThaiScene.separateOwners(first + second));
        assertEquals(first + "ของพี่", ThaiScene.separateOwners(first + "ของพี่"));
        assertEquals(SUSPECT, grade(first + second, "他说我的衣服是仿bank哥的，是猫的。", true));
        assertEquals(OK, grade(first + second, "他说我的是衣服，Bank的是猫。", true));
        assertEquals(SUSPECT, grade("สเตสโลสเตอาติจูด", "斯泰洛斯泰奥蒂奇", true));
    }
    @Test public void limitedEnglishCandidates() {
        assertTrue(ThaiScene.mixed("ฟรอม", Collections.emptyList()));
        assertFalse(ThaiScene.mixed("ขอบคุณครับ", Collections.singletonList("อ่านการ์ด")));
        assertTrue(ThaiScene.validEnglish("Silver bracelet"));
        assertFalse(ThaiScene.validEnglish("thanks for watching!"));
        assertFalse(ThaiScene.validEnglish("hello hello hello"));
        assertFalse(ThaiScene.validEnglish("บาท"));
    }
    @Test public void decomposedThaiModelTokens() {
        String raw = "ร้องข้ามก\u0e4d\u0e32แพงสนุกไหม";
        assertEquals(3, ThaiScene.resolve(0, raw, Collections.emptyList()));
        assertTrue(ThaiScene.hints(1, raw, Collections.emptyList()).contains("The Wall Song"));
        assertEquals(SUSPECT, grade(raw, "隔着墙喊好玩吗？好玩，但我很紧张。", true));
        assertEquals(500, SpeechJoiner.delay("ส\u0e4d\u0e32หรับ", "th"));
    }
    @Test public void adaptiveBoundaries() {
        assertEquals(320, SpeechJoiner.delay("พี่กาย", "th"));
        assertEquals(600, SpeechJoiner.delay("เขาบอกว่า", "th"));
        assertEquals(420, SpeechJoiner.delay("this is", "th"));
        assertEquals(0, SpeechJoiner.delay("โอเคครับ", "th"));
        assertFalse(SpeechJoiner.canJoin("ขอบคุณมากนะครับ", 100));
        assertFalse(SpeechJoiner.canJoin("ไปไหมครับ", 100));
    }
}
