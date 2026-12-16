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

    // Bounds are in display coordinates. Keep the point under the initial midpoint stationary.
    static int[] pinch(int x, int y, int w, int h, float focusX, float focusY,
                       float scale, int minW, int minH) {
        int width = Math.max(minW, Math.round(w * scale));
        int height = Math.max(minH, Math.round(h * scale));
        int left = x + Math.round((focusX - x) * (1f - (float) width / w));
        int top = y + Math.round((focusY - y) * (1f - (float) height / h));
        return new int[]{width, height, left, top};
    }

    private OverlayPose() {}
}
