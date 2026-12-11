package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayGeometryTest {
    @Test public void positionsNeverLeaveVisibleBounds() {
        assertEquals(0, OverlayGeometry.fitOffset(-90, 240, 400));
        assertEquals(160, OverlayGeometry.fitOffset(999, 240, 400));
        assertEquals(0, OverlayGeometry.fitOffset(999, 500, 400));
    }

    @Test public void positionsRespectSystemBarInsetRange() {
        assertEquals(88, OverlayGeometry.fitOffset(-500, 500, 88, 2712));
        assertEquals(2137, OverlayGeometry.fitOffset(2600, 500, 88, 2637));
    }
    @Test public void sizesFitPortraitAndLandscapeExtents() {
        assertEquals(720, OverlayGeometry.fitSize(1100, 720));
        assertEquals(320, OverlayGeometry.fitSize(320, 1080));
    }
}
