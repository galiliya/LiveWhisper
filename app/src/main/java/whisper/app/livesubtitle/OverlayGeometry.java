package whisper.app.livesubtitle;

final class OverlayGeometry {
    static int fitSize(int size, int extent) {
        return Math.max(1, Math.min(size, extent));
    }

    static int fitOffset(int offset, int size, int extent) {
        return Math.max(0, Math.min(offset, extent - size));
    }

    private OverlayGeometry() {}
}
