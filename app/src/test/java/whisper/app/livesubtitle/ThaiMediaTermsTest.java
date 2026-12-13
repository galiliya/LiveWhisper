package whisper.app.livesubtitle;

import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ThaiMediaTermsTest {
    private final List<String> show = Collections.singletonList("กายต้องจ่ายค่าปรับเพราะกายไม่ดูซีรีส์ไง");
    private final String heard = "ใช่ครับแต่ยังไม่ดูอีกทีวีสิบเจ็ด";

    @Test public void replay() {
        ThaiMediaTerms t = new ThaiMediaTerms(heard, show);
        assertEquals("是啊，但还没看到第17集呢", t.repair("是啊，但还没看到十七点呢"));
        assertEquals("第17集", t.repair("17小时"));
        assertEquals("第18集", t.repair("第18集"));
        assertEquals(TranslationQuality.Grade.SUSPECT, TranslationQuality.grade(heard, "还没看第18集", true, show));
        assertEquals(TranslationQuality.Grade.OK, TranslationQuality.grade(heard, "还没看第十七集", true, show));
    }

    @Test public void shortHomophoneOnlyInViewingContext() {
        String s = "ใช่ครับไงไม่ดูอีกทีสิบเจ็ด";
        ThaiMediaTerms t = new ThaiMediaTerms(s, show);
        assertEquals("ใช่ครับไงไม่ดูอีพี 17", t.translationInput);
        assertTrue(t.suspicious("是啊，不看了，十一点十七分了。"));
        assertEquals(s, new ThaiMediaTerms(s, Collections.emptyList()).translationInput);
        for (String suffix : new String[]{"ครั้ง", "นาที", "บาท", "โมง"})
            assertEquals(s + suffix, new ThaiMediaTerms(s + suffix, show).translationInput);
    }

    @Test public void numbers() {
        for (String s : new String[]{"อีพีสิบเจ็ด", "อีพี๑๗", "EP17", "ep. 17", "ตอนที่สิบเจ็ด"})
            assertTrue(s, new ThaiMediaTerms(s, show).hints.contains("第17集"));
        assertTrue(new ThaiMediaTerms("อีพีหนึ่งร้อยยี่สิบเอ็ด", show).hints.contains("第121集"));
        assertTrue(new ThaiMediaTerms("ซีซั่นสอง", show).hints.contains("第2季"));
        assertTrue(new ThaiMediaTerms("อีพีสิบเอ็ด", show).hints.contains("第11集"));
    }

    @Test public void protectsOtherUnits() {
        assertTrue(new ThaiMediaTerms(heard, Collections.emptyList()).hints.isEmpty());
        for (String s : new String[]{"อีกทีวีสิบเจ็ด", "สิบเจ็ดนาฬิกา", "17:00", "EP17 เวลา 17:00", "EP17 สองทุ่ม", "EP17 17บาท", "EP17 EP18", "ดูอีกทีวีสิบเจ็ดโมง", "EP17 ชั่วโมง", "EP1700"})
            assertEquals(s, "十七点", new ThaiMediaTerms(s, show).repair("十七点"));
        for (String output : new String[]{"十七点半", "第17集十七点", "下午五点", "117点", "十七点三十分"})
            assertEquals(output, new ThaiMediaTerms(heard, show).repair(output));
    }

    @Test public void credits() {
        assertTrue(new ThaiMediaTerms("บัตรเครดิต", show).hints.isEmpty());
        assertTrue(new ThaiMediaTerms("เครดิต", Collections.emptyList()).hints.isEmpty());
        assertTrue(new ThaiMediaTerms("เอ็นเครดิต", show).hints.contains("片尾"));
    }
}
