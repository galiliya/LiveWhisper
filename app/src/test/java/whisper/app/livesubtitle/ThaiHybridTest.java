package whisper.app.livesubtitle;

import java.util.Collections;

import org.junit.Test;

import static org.junit.Assert.*;

public class ThaiHybridTest {
    @Test public void repliesKeepTheirOwnRows() {
        for (String s : new String[]{"ครับ", "ค่ะ", "อืม", "ใช่ค่ะ", "ไม่ใช่ครับ", "โอเค", "ขอบคุณค่ะ"}) {
            assertNotNull(SpeechJoiner.reply(s));
            assertFalse(SpeechJoiner.canJoin(s, 250));
            assertEquals(0, SpeechJoiner.delay(s, "th"));
        }
        assertEquals("不是。", SpeechJoiner.reply("ไม่ใช่ครับ"));
        assertEquals("是的。", SpeechJoiner.reply("ใช่ครับ"));
    }

    @Test public void noLocalGuessForQuestionsAndLongerPhrases() {
        for (String text : new String[]{"ครับ?", "คะ", "ใครครับ", "ทำไมครับ", "โอเคไหม", "ครับผม", "ค่ะไม่ค่ะ"})
            assertNull(SpeechJoiner.reply(text));
        assertFalse(SpeechJoiner.canJoin("คะ", 50));
        assertTrue(SpeechJoiner.canJoin("เขาพูดอะไรครับ", 200));
    }

    private static String hints(String text, String last) {
        return ThaiScene.hints(ThaiScene.AUTO, text, Collections.singletonList(last));
    }

    @Test public void venueNeedsEvidence() {
        assertTrue(hints("อีเวนต์ที่เซ็นทรัล", "").contains("Central"));
        assertFalse(hints("อีเวนต์ที่เซ็นทรัล", "").contains("Pinklao"));
        assertTrue(hints("ปิ่นเกล้าครับ", "ไปที่เซ็นทรัล").contains("Pinklao"));
        assertFalse(hints("เปลี่ยนปีแล้ว", "ไปที่เซ็นทรัล").contains("Pinklao"));
    }

    @Test public void venueRequiresAdjacentEvidenceEvenWhenThePrefixRepeats() {
        assertFalse(ThaiScene.hints(0, "พร้าวครับ", Collections.singletonList("ไปเซ็นทรัลลาด"), false).contains("Ladprao"));
        assertEquals("Ladprao", ThaiScene.venue("พร้าวครับ", "ไปเซ็นทรัลลาด"));
        assertEquals("Pinklao", ThaiScene.venue("ปิ่นเกล้าใช่", "ที่เซ็นทรัลปิ่น"));
        assertEquals("", ThaiScene.venue("ลาดพร้าว", "เซ็นทรัลแล้วไป"));
        assertEquals("", ThaiScene.venue("ไปกินข้าว", "เซ็นทรัลบาง"));
        assertEquals("", ThaiScene.venue("มีงานวันนี้", "เซ็นทรัลบางนา"));
    }

    @Test public void musicCueDoesNotOverrideGames() {
        assertTrue(hints("เพลงนี้ผมเล่นไม่ได้", "").contains("弹奏"));
        assertTrue(hints("เล่นไม่เป็น", "เปียโน").contains("弹奏"));
        assertFalse(hints("เล่นเกม", "กีตาร์").contains("弹奏"));
        assertFalse(hints("เล่นไม่เป็น", "").contains("弹奏"));
    }

    @Test public void chatVerbDoesNotOverrideUnrelatedNames() {
        assertTrue(hints("พิมพ์ว่าอะไร", "").contains("打字"));
        assertFalse(hints("พี่พิมพ์มาแล้ว", "").contains("打字"));
    }
}
