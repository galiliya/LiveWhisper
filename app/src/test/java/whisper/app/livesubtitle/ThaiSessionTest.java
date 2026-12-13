package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class ThaiSessionTest {
    @Test public void windowWrapsAndStopsAtLastSeenSample() {
        SpeechWindow w = new SpeechWindow();
        w.append(new float[127000]);
        float[] input = new float[6000];
        for (int i=0;i<input.length;i++) input[i]=i+1;
        w.append(input);
        float[] a=w.extend(130000,new float[1000]);
        assertEquals(4584,a.length);
        assertEquals(441f,a[0],0);
        assertEquals(5024f,a[a.length-1],0);
        float[] b=w.extend(132500,new float[500]);
        assertEquals(976,b.length);
        assertEquals(5025f,b[0],0);
        assertEquals(6000f,b[b.length-1],0);
    }

    @Test public void windowFallsBackWhenAudioIsMissing() {
        SpeechWindow w = new SpeechWindow();
        float[] original=new float[512];
        assertSame(original,w.extend(100,original));
        w.append(original);
        assertArrayEquals(original,w.extend(0,original),0);
    }

    @Test public void networkFailuresAreBoundedAndProfileSpecific() {
        TranslationDiagnostics d=new TranslationDiagnostics();
        d.networkResult("a",true,0);
        d.networkResult("a",true,16000);
        assertFalse(d.preferBackup("a",16001));
        d.networkResult("a",true,17000);
        d.networkResult("b",false,17500);
        assertTrue(d.preferBackup("a",17500));
        assertFalse(d.preferBackup("b",17500));
        d.networkResult("a",true,18000);
        assertFalse(d.preferBackup("a",27000));
        d.networkResult("a",false,27100);
        d.networkResult("a",true,27200);
        assertFalse(d.preferBackup("a",27201));
    }

    @Test public void addressTermsAreConditional() {
        assertTrue(TranslationQuality.thaiHints("น้องยังไม่มา").contains("不能推断性别"));
        assertTrue(TranslationQuality.thaiHints("พี่ชาย").contains("保留亲属关系"));
        assertTrue(TranslationQuality.thaiHints("น้องโบนัส").contains("Bonus"));
        assertFalse(TranslationQuality.thaiHints("สวัสดี").contains("亲属"));
    }
}
