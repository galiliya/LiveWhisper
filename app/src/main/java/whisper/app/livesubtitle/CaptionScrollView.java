package whisper.app.livesubtitle;

import android.content.Context;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/** Direct swipes scroll history. A stationary hold hands this gesture to the window. */
public final class CaptionScrollView extends ScrollView {
    private static final int HOLD_MS = 350;
    private final int slop;
    private OnTouchListener windowDrag;
    private MotionEvent down;
    private boolean moving;

    public CaptionScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    void setWindowDragListener(OnTouchListener listener) {
        windowDrag = listener;
    }

    private final Runnable beginDrag = () -> {
        if (down == null) return;
        // Cancel the row's pending click before taking over, even if the finger just lifts.
        MotionEvent cancel = MotionEvent.obtain(down);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        moving = windowDrag.onTouch(this, down);
        clearHold();
        if (moving) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    };

    private void clearHold() {
        removeCallbacks(beginDrag);
        if (down != null) down.recycle();
        down = null;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (windowDrag == null) return super.dispatchTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            clearHold();
            moving = false;
            down = MotionEvent.obtain(event);
            postDelayed(beginDrag, HOLD_MS);
            super.dispatchTouchEvent(event);
            return true;
        }
        if (moving) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) moving = false;
            windowDrag.onTouch(this, event);
            return true;
        }
        if (down != null && (action != MotionEvent.ACTION_MOVE ||
                Math.hypot(event.getRawX() - down.getRawX(), event.getRawY() - down.getRawY()) > slop)) {
            clearHold();
        }
        return super.dispatchTouchEvent(event);
    }

    @Override protected void onDetachedFromWindow() {
        clearHold();
        moving = false;
        super.onDetachedFromWindow();
    }
}
