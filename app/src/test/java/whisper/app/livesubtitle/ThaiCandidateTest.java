package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class ThaiCandidateTest {
    @Test public void onlyDisputedReferenceIsNeutral() {
        String prefix = "เขาบอกพี่คอปทําเหมือนกว่าไม่รู้ว่าตอนนั้น";
        ThaiCandidate result = ThaiCandidate.resolve(prefix + "พี่ท็อปทํายังไงขอลองฟังก็ได้",
                prefix + "พี่คอปทํายังไงขอลองฟังหน่อย");
        assertEquals(prefix + "เขาทํายังไงขอลองฟังก็ได้", result.primary);
        assertEquals(prefix + "เขาทํายังไงขอลองฟังหน่อย", result.alternative);
        result = ThaiCandidate.resolve("พี่ท็อปมาถึงแล้วครับ", "พี่คอปมาถึงแล้วครับ");
        assertEquals("เขามาถึงแล้วครับ", result.primary);
        assertEquals("", result.alternative);
    }

    @Test public void preserveContrastNumbersAndNegation() {
        for (String a : new String[]{"เปลี่ยนเป็นพี่ท็อปนะไม่ใช่พี่คอป", "พี่ท็อปหรือพี่คอปครับ"})
            assertEquals(a, ThaiCandidate.resolve(a, a.replace("ท็อป", "คอป")).primary);
        assertEquals("", ThaiCandidate.resolve("วันนี้มีไลฟ์ครับ", "วันนี้ไม่มีไลฟ์ครับ").alternative);
        assertEquals("", ThaiCandidate.resolve("ดูตอน17กันนะ", "ดูตอน18กันนะ").alternative);
        assertEquals("", ThaiCandidate.resolve("พี่คอปมาแล้ว", "พี่มาแล้ว").alternative);
        assertEquals("กายร้องเหมือนกว่าพี่แบงค์นะ", ThaiCandidate.resolve("กายร้องเหมือนกว่าพี่แบงค์", "กายร้องเหมือนกว่าพี่แบงค์นะ").alternative);
    }

    @Test public void spellingVariantsAreNotDifferentPeople() {
        String name = "พี่แบงค์มาถึงแล้วครับ";
        assertEquals(name, ThaiCandidate.resolve(name, name.replace("แบงค์", "แบงก์")).primary);
    }

    @Test public void alignmentUsesTimingAndRejectsAmbiguity() {
        String s = "ก็เลยแบบไม่รู้ว่าตอนนั้นพี่ท็อป";
        String[] tok = {"ก็เลย", "แบบ", "ก็เลย", "แบบ", "ไม่รู้ว่า", "ตอนนั้น", "พี่คอป"};
        float[] ts = {0, .2f, 7.1f, 7.4f, 7.6f, 7.8f, 8};
        assertEquals("ก็เลยแบบไม่รู้ว่าตอนนั้นพี่คอป", ThaiCandidate.align(s, tok, ts, 112000));
        ts[0] = 7; ts[1] = 7.05f;
        assertEquals("", ThaiCandidate.align(s, tok, ts, 112000));
        assertEquals("", ThaiCandidate.align(s, tok, new float[0], 0));
    }

    @Test public void onlyAdjacentForcedCutsReuseHistory() {
        SpeechWindow w = new SpeechWindow();
        w.append(new float[245000]);
        w.extend(140000, new float[105000]);
        assertNull(w.continuation(140000, true));
        w.append(new float[72000]);
        w.extend(248000, new float[68000]);
        assertEquals(179560, w.continuation(248000, false).length);
        assertNull(w.continuation(248000, false));
        w.append(new float[32000]);
        w.extend(318000, new float[31000]);
        w.continuation(318000, true);
        w.append(new float[32000]);
        w.extend(370000, new float[11000]);
        assertNull(w.continuation(370000, false));
    }

    @Test public void retryDeadlineAndNativeCost() {
        assertEquals(350, ThaiCandidate.remaining(1000, 1000));
        assertEquals(1, ThaiCandidate.remaining(1000, 1349));
        assertEquals(0, ThaiCandidate.remaining(1000, 1350));
        assertEquals(0, ThaiCandidate.remaining(1000, 2000));
        assertTrue(ThaiCandidate.fitsBudget(32000, 64000, 175));
        assertFalse(ThaiCandidate.fitsBudget(32000, 64000, 176));
        assertFalse(ThaiCandidate.fitsBudget(81216, 192000, 861));
        assertFalse(ThaiCandidate.fitsBudget(0, 0, 0));
        assertFalse(ThaiCandidate.worthRetry("อันนี้ของผมเองครับ", true, 0, 100));
    }

    @Test public void skipSlowAndOrdinarySegments() {
        String s = "วันนี้อากาศดีมากครับ";
        assertFalse(ThaiCandidate.worthRetry(s,false,0,100));
        assertFalse(ThaiCandidate.worthRetry(s,true,0,100));
        s = "ก็เลยแบบไม่รู้ว่าตอนนั้นพี่ท็อปทํายังไงขอลองฟังก็ได้";
        assertTrue(ThaiCandidate.worthRetry(s,true,0,671));
        assertFalse(ThaiCandidate.worthRetry(s,true,0,950));
        assertTrue(ThaiCandidate.worthRetry("พี่คอปทํายังไง",false,0,100));
        assertFalse(ThaiCandidate.worthRetry(s,true,210,100));
        assertFalse(ThaiCandidate.worthRetry(s,false,0,670));
    }
}
