package whisper.app.livesubtitle;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayPoseTest {
    @Test public void invisibleEdgesAndLargerCorners() {
        int[][] touches = {{2,100,1},{398,100,2},{200,2,4},{200,198,8},
                {22,22,5},{378,22,6},{22,178,9},{378,178,10},{20,100,0},{200,100,0}};
        for (int[] t : touches)
            assertEquals(t[2], OverlayPose.hit(t[0],t[1],400,200,14,26));
    }

    @Test public void singleEdgesIgnoreOtherAxisAndCornersStretchBoth() {
        int[] edges = {1,2,4,8,5,6,9,10};
        int[][] expected = {{370,200,130,100},{430,200,100,100},{400,180,100,120},
                {400,220,100,100},{370,180,130,120},{430,180,100,120},
                {370,220,130,100},{430,220,100,100}};
        for (int i = 0; i < edges.length; i++)
            assertArrayEquals(expected[i], OverlayPose.stretch(edges[i],
                    new int[]{100,100,400,200},30,20,200,96,0,0,900,600));
    }

    @Test public void safeFrameAndMinimumSizeKeepOppositeCornerFixed() {
        int[] original = {100,100,200,400};
        assertArrayEquals(new int[]{290,480,10,20}, OverlayPose.stretch(5, original,
                -500,-500,96,200,10,20,600,800));
        assertArrayEquals(new int[]{96,200,204,300}, OverlayPose.stretch(5, original,
                500,500,96,200,10,20,600,800));
        assertArrayEquals(new int[]{500,700,100,100}, OverlayPose.stretch(10, original,
                800,800,96,200,10,20,600,800));
    }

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
