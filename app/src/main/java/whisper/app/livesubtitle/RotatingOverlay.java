package whisper.app.livesubtitle;

import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Window bounds stay in display coordinates. The child lays out in reading coordinates. */
final class RotatingOverlay extends FrameLayout {
    private final View panel;
    int angle;

    RotatingOverlay(View panel, int angle) {
        super(panel.getContext());
        this.panel = panel;
        setId(panel.getId());
        panel.setId(NO_ID);
        addView(panel);
        turn(angle);
    }

    private GlobalOverlay windows;
    private int minWidth, minHeight, slop;
    private int[] start;
    private float span, focusX, focusY;
    private boolean pinching, scaled;

    void enablePinch(GlobalOverlay windows, int minWidth, int minHeight) {
        this.windows = windows;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
        slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    }

    private static float distance(MotionEvent e) {
        return (float) Math.hypot(e.getRawX(1) - e.getRawX(0), e.getRawY(1) - e.getRawY(0));
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) pinching = false;
        if (!pinching && action == MotionEvent.ACTION_POINTER_DOWN && windows != null
                && panel.findViewById(R.id.overlay_panel).getVisibility() == VISIBLE) {
            start = windows.getOverlayBounds(this);
            if (start == null) return super.dispatchTouchEvent(e);
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            pinching = true;
            scaled = false;
            span = Math.max(slop, distance(e));
            focusX = (e.getRawX(0) + e.getRawX(1)) / 2;
            focusY = (e.getRawY(0) + e.getRawY(1)) / 2;
        }
        if (!pinching) return super.dispatchTouchEvent(e);
        if (start != null && action == MotionEvent.ACTION_MOVE && e.getPointerCount() == 2) {
            float current = distance(e);
            if (!scaled && Math.abs(current - span) < slop) return true;
            scaled = true;
            boolean swap = OverlayPose.sideways(angle);
            int[] b = OverlayPose.pinch(start[0], start[1], start[2], start[3], focusX, focusY,
                    current / span, swap ? minHeight : minWidth, swap ? minWidth : minHeight);
            windows.updateOverlayBounds(this, b[0], b[1], b[2], b[3]);
        }
        // Consume the remaining finger too, so lifting it cannot click a subtitle.
        if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP
                || action == MotionEvent.ACTION_CANCEL || e.getPointerCount() > 2) {
            if (start != null && scaled) windows.savePinchBounds(this);
            start = null;
            if (action != MotionEvent.ACTION_POINTER_UP && e.getPointerCount() <= 1) pinching = false;
        }
        return true;
    }

    void turn(int degrees) {
        angle = degrees;
        panel.setRotation(degrees);
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        boolean swap = OverlayPose.sideways(angle);
        panel.measure(swap ? heightSpec : widthSpec, swap ? widthSpec : heightSpec);
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = panel.getMeasuredWidth(), h = panel.getMeasuredHeight();
        int x = (r - l - w) / 2, y = (b - t - h) / 2;
        panel.layout(x, y, x + w, y + h);
        panel.setPivotX(w / 2f);
        panel.setPivotY(h / 2f);
    }
}
