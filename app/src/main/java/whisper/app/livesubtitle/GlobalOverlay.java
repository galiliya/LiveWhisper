package whisper.app.livesubtitle;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.graphics.Insets;
import android.graphics.Rect;
import android.view.WindowInsets;
import android.os.Build;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.graphics.Color;

import java.util.HashMap;
import java.util.Map;

public class GlobalOverlay {
    private final Context mContext;
    private final WindowManager mWindowManager;
    private final View mRemoveView;
    private final Map<View, OverlayState> mOverlayStates = new HashMap<>();

    public static int DisplayWidth;
    public static int DisplayHeight;

    private static class OverlayState {
        WindowManager.LayoutParams layoutParams;
        View.OnClickListener onClickListener;
        View.OnLongClickListener onLongClickListener;
        OnRemoveOverlayListener onRemoveOverlayListener;
        OnBoundsChangedListener onBoundsChangedListener;
        int initialX;
        int initialY;
        int initialWidth;
        int initialHeight;
        float initialTouchX;
        float initialTouchY;
        boolean isOverRemoveView;
        boolean isDragging;
    }

    public GlobalOverlay(Context context) {
        this(context, newRemoveView(context));
    }

    public GlobalOverlay(Context context, View RemoveView) {
        mContext = context;
        mWindowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        mRemoveView = RemoveView;
        setupRemoveView(mRemoveView);
    }

    @SuppressLint("InflateParams")
    private static View newRemoveView(Context context) {
        return LayoutInflater.from(context).inflate(R.layout.overlay_remove_view, null);
    }

    private void setupRemoveView(View RemoveView) {
        RemoveView.setVisibility(View.GONE);
        mWindowManager.addView(RemoveView, newWindowManagerLayoutParamsForRemoveView());
    }

    public final void addOverlayView(View view, int width, int height, int x, int y, View.OnClickListener onClickListener) {
        addOverlayView(view, width, height, x, y, onClickListener, null, null);
    }


    public final void addOverlayView(View view, int width, int height, int x, int y, View.OnClickListener onClickListener, View.OnLongClickListener onLongClickListener, OnRemoveOverlayListener onRemoveOverlayListener) {
        android.util.DisplayMetrics displayMetrics = new android.util.DisplayMetrics();
        mWindowManager.getDefaultDisplay().getMetrics(displayMetrics);
        DisplayWidth = displayMetrics.widthPixels;
        DisplayHeight = displayMetrics.heightPixels;

        OverlayState state = new OverlayState();
        state.layoutParams = newWindowManagerLayoutParams();
        state.layoutParams.width = width;
        state.layoutParams.height = height;
        state.layoutParams.x = x;
        state.layoutParams.y = y;
        state.onClickListener = onClickListener;
        state.onLongClickListener = onLongClickListener;
        state.onRemoveOverlayListener = onRemoveOverlayListener;

        clampBounds(view, state, width, height, x, y);
        if (view.findViewById(R.id.btn_overlay_close) == null) {
            add_overlay_close_handle(view);
        }

        mOverlayStates.put(view, state);
        mWindowManager.addView(view, state.layoutParams);

        View.OnTouchListener dragListener = newSimpleOnTouchListener(view, state);
        View.OnTouchListener resizeListener = newResizeTouchListener(view, state);
        setTouchListenerRecursively(view, dragListener, resizeListener);
        if (view instanceof RotatingOverlay) {
            ((RotatingOverlay) view).enableResize(this, dpToPx(200), dpToPx(96));
        }
    }

    public final void updateOverlayBounds(View view, int width, int height, int x, int y) {
        OverlayState state = mOverlayStates.get(view);
        if (state == null) {
            return;
        }
        clampBounds(view, state, width, height, x, y);
        try {
            mWindowManager.updateViewLayout(view, state.layoutParams);
        } catch (Exception ignored) {
        }
    }

    public final void setOnBoundsChangedListener(View view, OnBoundsChangedListener listener) {
        OverlayState state = mOverlayStates.get(view);
        if (state != null) {
            state.onBoundsChangedListener = listener;
        }
    }

    public final void setTouchable(View view, boolean touchable) {
        OverlayState state = mOverlayStates.get(view);
        if (state == null) return;
        if (Build.VERSION.SDK_INT >= 31) {
            state.layoutParams.alpha = touchable ? 1f : mContext
                    .getSystemService(android.hardware.input.InputManager.class)
                    .getMaximumObscuringOpacityForTouch();
        }
        if (touchable) {
            state.layoutParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            state.layoutParams.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        try {
            mWindowManager.updateViewLayout(view, state.layoutParams);
        } catch (Exception ignored) {
        }
    }

    public final int[] getOverlayBounds(View view) {
        OverlayState state = mOverlayStates.get(view);
        if (state == null) return null;
        return new int[]{state.layoutParams.x, state.layoutParams.y, state.layoutParams.width, state.layoutParams.height};
    }

    void saveResizeBounds(View view) {
        OverlayState state = mOverlayStates.get(view);
        if (state == null || state.onBoundsChangedListener == null) return;
        WindowManager.LayoutParams lp = state.layoutParams;
        state.onBoundsChangedListener.onBoundsChanged(view, lp.x, lp.y, lp.width, lp.height);
    }

    private int dimension(String name) {
        int id = mContext.getResources().getIdentifier(name, "dimen", "android");
        return id != 0 ? mContext.getResources().getDimensionPixelSize(id) : 0;
    }

    Rect safeFrame() {
        int screenW;
        int screenH;
        int insetLeft = 0;
        int insetTop = 0;
        int insetRight = 0;
        int insetBottom = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowMetrics metrics = mWindowManager.getMaximumWindowMetrics();
            Rect bounds = metrics.getBounds();
            Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets gestures = metrics.getWindowInsets().getInsets(
                    WindowInsets.Type.mandatorySystemGestures());
            screenW = bounds.width();
            screenH = bounds.height();
            insetLeft = Math.max(insets.left, gestures.left);
            insetTop = Math.max(insets.top, gestures.top);
            insetRight = Math.max(insets.right, gestures.right);
            insetBottom = Math.max(insets.bottom, gestures.bottom);
        } else {
            android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
            mWindowManager.getDefaultDisplay().getRealMetrics(dm);
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
        }

        // Some OEMs (including MIUI) report zero insets for TYPE_APPLICATION_OVERLAY.
        // Add resource-based system bar dimensions so the actual window never enters them.
        insetTop = Math.max(insetTop, dimension("status_bar_height"));
        if (screenW > screenH) {
            int navWidth = dimension("navigation_bar_width");
            insetLeft = Math.max(insetLeft, navWidth);
            insetRight = Math.max(insetRight, navWidth);
            insetBottom = Math.max(insetBottom, dimension("navigation_bar_height_landscape"));
        } else {
            insetBottom = Math.max(insetBottom, dimension("navigation_bar_height"));
        }
        // Gesture navigation may have no navigation-bar inset (e.g. hidden indicator on MIUI).
        insetBottom = Math.max(insetBottom, dpToPx(28));
        return new Rect(insetLeft, insetTop, Math.max(insetLeft + 1, screenW - insetRight),
                Math.max(insetTop + 1, screenH - insetBottom));
    }

    private void clampBounds(View view, OverlayState state, int width, int height, int x, int y) {
        Rect frame = safeFrame();
        int insetLeft = frame.left, insetTop = frame.top;
        int safeW = frame.width(), safeH = frame.height();
        int fittedW = width > 0 ? OverlayGeometry.fitSize(width, safeW)
                : Math.min(view.getWidth(), safeW);
        int fittedH = height > 0 ? OverlayGeometry.fitSize(height, safeH)
                : Math.min(view.getHeight(), safeH);
        if (width > 0) state.layoutParams.width = fittedW;
        if (height > 0) state.layoutParams.height = fittedH;
        state.layoutParams.x = OverlayGeometry.fitOffset(x - insetLeft, fittedW, 0, safeW) + insetLeft;
        state.layoutParams.y = OverlayGeometry.fitOffset(y - insetTop, fittedH, 0, safeH) + insetTop;
    }
    private void add_overlay_close_handle(final View overlayView) {
        if (!(overlayView instanceof FrameLayout)) {
            return;
        }

        FrameLayout container = (FrameLayout) overlayView;

        TextView overlay_close_handle = new TextView(mContext);
        overlay_close_handle.setText("×");
        overlay_close_handle.setTextColor(Color.parseColor("#80FFFFFF"));
        overlay_close_handle.setTextSize(24);
        overlay_close_handle.setGravity(Gravity.CENTER);
        overlay_close_handle.setIncludeFontPadding(false);
        overlay_close_handle.setContentDescription("Close overlay");

        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setColor(Color.TRANSPARENT);
        overlay_close_handle.setBackground(background);

        int size = dpToPx(28);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                size,
                size,
                Gravity.TOP | Gravity.RIGHT);

        overlay_close_handle.setLayoutParams(params);

        overlay_close_handle.setOnClickListener(v -> {
            closeOverlayWindow(overlayView);
        });

        container.addView(overlay_close_handle);
    }


    private void setTouchListenerRecursively(View view, View.OnTouchListener dragListener, View.OnTouchListener resizeListener) {
        if (view.getContentDescription() != null &&
                "Close overlay".contentEquals(view.getContentDescription())) {
            view.setOnTouchListener(null);
            return;
        }

        if (view.getId() == R.id.overlay_resize_handle) {
            view.setOnTouchListener(resizeListener);
            return;
        }

        if (view instanceof CaptionScrollView) {
            ((CaptionScrollView) view).setWindowDragListener(dragListener);
            return;
        }

        // Interactive subtitle controls must keep their own touch handling.
        if (view.getId() == R.id.overlay_actions
                || view.getId() == R.id.overlay_subtitle_scroll
                || view.getId() == R.id.overlay_subtitle_list
                || view.getId() == R.id.btn_overlay_bilingual_toggle
                || view.getId() == R.id.btn_overlay_pause_toggle
                || view.getId() == R.id.btn_overlay_lock
                || view.getId() == R.id.btn_overlay_close
                || view.getId() == R.id.btn_overlay_scroll_bottom
                || view.getId() == R.id.btn_overlay_collapse
                || view.getId() == R.id.btn_overlay_expand) {
            view.setOnTouchListener(null);
            return;
        }

        view.setOnTouchListener(dragListener);

        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;

            for (int i = 0; i < group.getChildCount(); i++) {
                setTouchListenerRecursively(group.getChildAt(i), dragListener, resizeListener);
            }
        }
    }

    public final void removeOverlayView(View view) {
        removeOverlayView(view, false);
    }

    public final void removeOverlayView(View view, boolean isRemovedByUser) {
        OverlayState state = mOverlayStates.remove(view);
        if (state == null) {
            return;
        }

        try {
            mWindowManager.removeView(view);
        } catch (Exception ignored) {
        }

        if (state.onRemoveOverlayListener != null) {
            state.onRemoveOverlayListener.onRemoveOverlay(view, isRemovedByUser);
        }

        if (mOverlayStates.isEmpty()) {
            mRemoveView.setVisibility(View.GONE);
        }
    }

    public final void destroy() {
        for (View view : new HashMap<>(mOverlayStates).keySet()) {
            try {
                mWindowManager.removeView(view);
            } catch (Exception ignored) {
            }
        }

        mOverlayStates.clear();

        try {
            mWindowManager.removeView(mRemoveView);
        } catch (Exception ignored) {
        }
    }
    private View.OnTouchListener newSimpleOnTouchListener(final View overlayView, final OverlayState state) {
        return new View.OnTouchListener() {
            private final boolean canDragToClose = overlayView.getId() != R.id.overlay_subtitle_root
                    && state.onRemoveOverlayListener != null;
            private final int touchSlop = ViewConfiguration.get(mContext).getScaledTouchSlop();

            @SuppressLint("ClickableViewAccessibility")
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        state.initialX = state.layoutParams.x;
                        state.initialY = state.layoutParams.y;
                        state.initialTouchX = event.getRawX();
                        state.initialTouchY = event.getRawY();
                        state.isOverRemoveView = false;
                        state.isDragging = false;
                        if (canDragToClose) mRemoveView.setVisibility(View.VISIBLE);
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int deltaX = (int) (event.getRawX() - state.initialTouchX);
                        int deltaY = (int) (event.getRawY() - state.initialTouchY);

                        if (Math.abs(deltaX) > touchSlop || Math.abs(deltaY) > touchSlop) {
                            state.isDragging = true;
                        }

                        if (state.isDragging) {
                            clampBounds(overlayView, state, state.layoutParams.width,
                                    state.layoutParams.height, state.initialX + deltaX, state.initialY + deltaY);

                            try {
                                mWindowManager.updateViewLayout(overlayView, state.layoutParams);
                            } catch (Exception ignored) {
                            }


                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        state.isOverRemoveView = canDragToClose && state.isDragging && isOverlayTouchingRemoveView(overlayView);
                        if (state.isOverRemoveView) {
                            removeOverlayView(overlayView, true);
                        } else if (!state.isDragging && state.onClickListener != null) {
                            state.onClickListener.onClick(overlayView);
                        } else if (state.isDragging && state.onBoundsChangedListener != null) {
                            state.onBoundsChangedListener.onBoundsChanged(
                                    overlayView,
                                    state.layoutParams.x,
                                    state.layoutParams.y,
                                    state.layoutParams.width,
                                    state.layoutParams.height);
                        }

                        mRemoveView.setVisibility(View.GONE);
                        state.isOverRemoveView = false;
                        state.isDragging = false;
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        mRemoveView.setVisibility(View.GONE);
                        state.isOverRemoveView = false;
                        state.isDragging = false;
                        return true;
                }

                return false;
            }
        };
    }

    private View.OnTouchListener newResizeTouchListener(final View overlayView, final OverlayState state) {
        return new View.OnTouchListener() {
            private final int minWidth = dpToPx(120);
            private final int minHeight = dpToPx(64);
            private final int slop = ViewConfiguration.get(mContext).getScaledTouchSlop();
            private boolean resizing;
            private int startX, startY;
            private int startWidth;
            private int startHeight;
            private float startTouchX;
            private float startTouchY;

            @SuppressLint("ClickableViewAccessibility")
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        resizing = false;
                        startX = state.layoutParams.x;
                        startY = state.layoutParams.y;
                        startWidth = state.layoutParams.width > 0
                                ? state.layoutParams.width
                                : overlayView.getWidth();
                        startHeight = state.layoutParams.height > 0
                                ? state.layoutParams.height
                                : overlayView.getHeight();

                        startTouchX = event.getRawX();
                        startTouchY = event.getRawY();

                        mRemoveView.setVisibility(View.GONE);
                        state.isOverRemoveView = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int deltaX = (int) (event.getRawX() - startTouchX);
                        int deltaY = (int) (event.getRawY() - startTouchY);
                        if (!resizing && Math.hypot(deltaX, deltaY) <= slop) return true;
                        resizing = true;
                        int angle = overlayView instanceof RotatingOverlay ? ((RotatingOverlay) overlayView).angle : 0;
                        boolean swap = OverlayPose.sideways(angle);
                        int w = overlayView instanceof RotatingOverlay ? dpToPx(200) : minWidth;
                        int h = overlayView instanceof RotatingOverlay ? dpToPx(96) : minHeight;
                        int[] bounds = OverlayPose.resize(angle, startX, startY, startWidth, startHeight,
                                deltaX, deltaY, swap ? h : w, swap ? w : h);
                        clampBounds(overlayView, state, bounds[0], bounds[1], bounds[2], bounds[3]);

                        try {
                            mWindowManager.updateViewLayout(overlayView, state.layoutParams);
                        } catch (Exception ignored) {
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!resizing) {
                            if (Math.hypot(event.getRawX() - startTouchX, event.getRawY() - startTouchY) <= slop)
                                v.performClick();
                            return true;
                        }
                        if (state.onBoundsChangedListener != null) {
                            state.onBoundsChangedListener.onBoundsChanged(
                                    overlayView,
                                    state.layoutParams.x,
                                    state.layoutParams.y,
                                    state.layoutParams.width,
                                    state.layoutParams.height);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }

                return false;
            }
        };
    }

    private int dpToPx(int dp) {
        return (int) (dp * mContext.getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean isPointInArea(int x1, int y1, int x2, int y2, int radius) {
        return x1 >= x2 - radius &&
                x1 <= x2 + radius &&
                y1 >= y2 - radius &&
                y1 <= y2 + radius;
    }

    private static WindowManager.LayoutParams newWindowManagerLayoutParams() {
        WindowManager.LayoutParams params;

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
        } else {
            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);

            params.setColorMode(ActivityInfo.COLOR_MODE_DEFAULT);
        }

        // Explicit top-left origin: with gravity 0 WindowManager centers the window,
        // which put the mic button in the middle of the screen.
        params.gravity = Gravity.TOP | Gravity.LEFT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // clampBounds computes absolute screen coordinates and includes the cutout.
            params.setFitInsetsTypes(0);
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }

        return params;
    }

    private static WindowManager.LayoutParams newWindowManagerLayoutParamsForRemoveView() {
        WindowManager.LayoutParams params;

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH |
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
        } else {
            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH |
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
        }

        params.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
        params.y = 32;
        return params;
    }

    public interface OnRemoveOverlayListener {
        void onRemoveOverlay(View v, boolean isRemovedByUser);
    }

    public interface OnBoundsChangedListener {
        void onBoundsChanged(View v, int x, int y, int width, int height);
    }

    public final void closeOverlayWindow(View view) {
        OverlayState state = mOverlayStates.remove(view);
        if (state == null) {
            return;
        }

        try {
            mWindowManager.removeView(view);
        } catch (Exception ignored) {
        }

        state.isOverRemoveView = false;

        if (state.onRemoveOverlayListener != null) {
            state.onRemoveOverlayListener.onRemoveOverlay(view, true);
        }

        if (mOverlayStates.isEmpty()) {
            mRemoveView.setVisibility(View.GONE);
        }
    }

    private boolean isOverlayTouchingRemoveView(View overlayView) {
        if (overlayView == null || mRemoveView == null) {
            return false;
        }

        int[] overlayLocation = new int[2];
        int[] removeLocation = new int[2];

        overlayView.getLocationOnScreen(overlayLocation);
        mRemoveView.getLocationOnScreen(removeLocation);

        int overlayLeft = overlayLocation[0];
        int overlayTop = overlayLocation[1];
        int overlayRight = overlayLeft + overlayView.getWidth();
        int overlayBottom = overlayTop + overlayView.getHeight();

        int removeLeft = removeLocation[0];
        int removeTop = removeLocation[1];
        int removeRight = removeLeft + mRemoveView.getWidth();
        int removeBottom = removeTop + mRemoveView.getHeight();

        return overlayLeft < removeRight
                && overlayRight > removeLeft
                && overlayTop < removeBottom
                && overlayBottom > removeTop;
    }

}
