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

    static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8;

    // Physical edges: rotation changes minimum dimensions, never the direction of a drag.
    static int hit(float x, float y, int w, int h, int edge, int corner) {
        int horizontal = x <= corner ? LEFT : x >= w - corner ? RIGHT : 0;
        int vertical = y <= corner ? TOP : y >= h - corner ? BOTTOM : 0;
        if (horizontal != 0 && vertical != 0) return horizontal | vertical;
        if (x <= edge || x >= w - edge) return horizontal;
        if (y <= edge || y >= h - edge) return vertical;
        return 0;
    }

    static int[] stretch(int edges, int[] bounds, int dx, int dy, int minW, int minH,
                         int left, int top, int right, int bottom) {
        int x = bounds[0], y = bounds[1], r = x + bounds[2], b = y + bounds[3];
        if ((edges & LEFT) != 0) x = Math.max(left, Math.min(x + dx, r - minW));
        if ((edges & RIGHT) != 0) r = Math.min(right, Math.max(r + dx, x + minW));
        if ((edges & TOP) != 0) y = Math.max(top, Math.min(y + dy, b - minH));
        if ((edges & BOTTOM) != 0) b = Math.min(bottom, Math.max(b + dy, y + minH));
        return new int[]{r - x, b - y, x, y};
    }

    private OverlayPose() {}
}
