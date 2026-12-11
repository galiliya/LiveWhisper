package whisper.app.livesubtitle;

final class OverlayGeometry {
    static int fitSize(int size, int extent) {
        return Math.max(1, Math.min(size, extent));
    }

    static int fitOffset(int offset, int size, int extent) {
        return fitOffset(offset, size, 0, extent);
    }

    static int fitOffset(int offset, int size, int minimum, int extent) {
        int max = Math.max(minimum, extent - size);
        return Math.max(minimum, Math.min(offset, max));
    }

    private OverlayGeometry() {}
}