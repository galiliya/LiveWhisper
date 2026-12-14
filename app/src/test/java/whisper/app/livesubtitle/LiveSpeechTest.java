package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveSpeechTest {
    @Test public void onlyOverlappingRepeatsAreLost() {
        LiveSpeech s = new LiveSpeech();
        assertFalse(s.duplicate("ครับ", 100, 3000));
        assertTrue(s.duplicate("ครับ", 200, 3000));
        assertFalse(s.duplicate("ครับ", 3100, 5200));
        s.reset();
        assertFalse(s.duplicate("ครับ", 100, 3000));
    }
    @Test public void stableAndGuarded() {
        String text = "วันนี้อากาศดีมาก";
        assertEquals(text, LiveSpeech.stable(text, text + "นะครับ"));
        assertEquals("", LiveSpeech.stable(text, text + "แต่ไม่ร้อน"));
        assertEquals("", LiveSpeech.stable(text, "อากาศดี"));
        assertEquals("", LiveSpeech.stable(text, text + "พี่กาย"));
    }
    private float[] tone(int period) {
        float[] pcm = new float[3200];
        for (int i = 0; i < pcm.length; i++) pcm[i] = (float)Math.sin(2*Math.PI*i/period);
        return pcm;
    }
    @Test public void turnNeedsPitchAndPause() {
        LiveSpeech s = new LiveSpeech();
        assertFalse(s.turn(tone(120), -1));
        assertFalse(s.turn(tone(64), 50));
        assertTrue(s.turn(tone(120), 400));
        assertFalse(s.turn(new float[3200], 400));
    }
    @Test public void ringExpiresOnlyOverwrittenClips() throws Exception {
        ReviewAudio store = new ReviewAudio(new java.io.File(System.getProperty("java.io.tmpdir")), 6);
        try {
            ReviewAudio.Range a = store.new Range();
            a.append(new short[]{1,2,3,4},4);
            ReviewAudio.Clip old = a.clip(0,4);
            ReviewAudio.Range b = store.new Range();
            b.append(new short[]{5,6,7,8},4);
            ReviewAudio.Clip recent = b.clip(0,4);
            for(int i=0; i<100 && !recent.ready(); i++) Thread.sleep(10);
            assertFalse(old.ready());
            assertArrayEquals(new short[]{5,6,7,8}, recent.read());
        } finally { store.close(); }
    }
}
