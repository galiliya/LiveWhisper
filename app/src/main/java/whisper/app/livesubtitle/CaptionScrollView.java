package whisper.app.livesubtitle;

import android.content.Context;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/** Direct swipes scroll history. A stationary hold hands this gesture to the window. */
public final class CaptionScrollView extends ScrollView {
    private static final int HOLD_MS = 350;
    private final int slop;
    private OnTouchListener windowDrag;
    private MotionEvent down;
    private boolean moving;
    private Runnable toolbarToggle;
    private float tapX, tapY;
    private boolean waiting, second;
    private View pendingRow;
    private final Runnable singleTap = () -> {
        View row = pendingRow;
        resetTap();
        if (row != null && row.isShown() && row.getParent() == getChildAt(0)) row.performClick();
    };

    void setToolbarToggle(Runnable toggle) { toolbarToggle = toggle; }

    private void resetTap() {
        removeCallbacks(singleTap);
        pendingRow = null;
        waiting = second = false;
    }

    private void tap(MotionEvent event) {
        if (second) {
            resetTap();
            toolbarToggle.run();
            return;
        }
        tapX = event.getRawX();
        tapY = event.getRawY();
        waiting = true;
        ViewGroup list = (ViewGroup) getChildAt(0);
        float y = event.getY() + getScrollY() - list.getTop();
        for (int i = list.getChildCount() - 1; i >= 0; i--) {
            View row = list.getChildAt(i);
            if (row.isClickable() && row.getVisibility() == VISIBLE && y >= row.getTop() && y < row.getBottom()) {
                pendingRow = row;
                break;
            }
        }
        postDelayed(singleTap, ViewConfiguration.getDoubleTapTimeout());
    }

    private void cancelChild(MotionEvent event) {
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
    }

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
        resetTap();
        cancelChild(down);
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
            boolean nearby = waiting && Math.hypot(event.getRawX() - tapX, event.getRawY() - tapY)
                    <= ViewConfiguration.get(getContext()).getScaledDoubleTapSlop();
            resetTap();
            second = nearby;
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
        if (action == MotionEvent.ACTION_CANCEL) resetTap();
        if (down != null) {
            boolean still = Math.hypot(event.getRawX() - down.getRawX(), event.getRawY() - down.getRawY()) <= slop;
            if (action == MotionEvent.ACTION_UP && still && toolbarToggle != null) {
                cancelChild(event);
                clearHold();
                tap(event);
                return true;
            }
            if (action != MotionEvent.ACTION_MOVE || !still) {
                clearHold();
                resetTap();
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override protected void onDetachedFromWindow() {
        clearHold();
        moving = false;
        resetTap();
        super.onDetachedFromWindow();
    }
}
