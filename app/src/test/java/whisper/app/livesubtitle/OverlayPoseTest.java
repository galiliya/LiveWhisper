package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayPoseTest {
    @Test public void pinchKeepsOffCenterFocus() {
        assertArrayEquals(new int[]{600,300,50,125},
                OverlayPose.pinch(100,200,400,200,200,350,1.5f,200,96));
    }

    @Test public void minimumSizeRespectsReadingDirection() {
        assertArrayEquals(new int[]{96,200,152,300},
                OverlayPose.pinch(100,200,200,400,200,400,.25f,96,200));
        assertArrayEquals(new int[]{200,96,200,252},
                OverlayPose.pinch(100,200,400,200,300,300,.25f,200,96));
    }

    @Test public void separatePositionsAndLegacyKeys() {
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (int angle = 0; angle < 360; angle += 90) {
            keys.add(OverlayPose.key(true, angle));
            keys.add(OverlayPose.key(false, angle));
        }
        assertEquals(8, keys.size());
        assertTrue(keys.contains("overlay_port_"));
        assertTrue(keys.contains("overlay_land_"));
    }

    @Test public void handleFollowsReadingDirection() {
        int[][] expected = {{220,130,40,50}, {180,130,60,50}, {180,70,60,80}, {220,70,40,80}};
        for (int i = 0; i < 4; i++) {
            assertEquals(i % 2 == 1, OverlayPose.sideways(i * 90));
            assertArrayEquals(expected[i], OverlayPose.resize(i * 90, 40, 50, 200, 100, 20, 30, 50, 50));
        }
    }

    @Test public void shrinkingKeepsOppositeCornerStill() {
        assertArrayEquals(new int[]{96,200,104,200},
                OverlayPose.resize(180, 0, 0, 200, 400, 600, 600, 96, 200));
    }
}
