package whisper.app.livesubtitle;

import android.view.View;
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
