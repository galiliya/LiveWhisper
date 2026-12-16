package whisper.app.livesubtitle;

final class OverlayPose {
    static boolean sideways(int degrees) { return degrees == 90 || degrees == 270; }

    static String key(boolean landscape, int degrees) {
        return (landscape ? "overlay_land_" : "overlay_port_")
                + (degrees == 0 ? "" : degrees + "_");
    }

    // The logical bottom-right grip rotates with the panel. Keep its opposite corner fixed.
    static int[] resize(int angle, int x, int y, int width, int height,
                        int dx, int dy, int minW, int minH) {
        boolean left = angle == 90 || angle == 180;
        boolean top = angle == 180 || angle == 270;
        int w = Math.max(minW, width + (left ? -dx : dx));
        int h = Math.max(minH, height + (top ? -dy : dy));
        return new int[]{w, h, left ? x + width - w : x, top ? y + height - h : y};
    }

    private OverlayPose() {}
}
