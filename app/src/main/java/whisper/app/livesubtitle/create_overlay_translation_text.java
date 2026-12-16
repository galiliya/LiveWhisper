package whisper.app.livesubtitle;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class create_overlay_translation_text extends Service {
    public create_overlay_translation_text() {
    }

    @SuppressLint("StaticFieldLeak")
    public static GlobalOverlay mGlobalOverlay_overlay_translation_text;

    @SuppressLint("StaticFieldLeak")
    public static View overlay_subtitle_container;
    @SuppressLint("StaticFieldLeak")
    public static ScrollView overlay_subtitle_scroll;
    @SuppressLint("StaticFieldLeak")
    public static LinearLayout overlay_subtitle_list;
    @SuppressLint("StaticFieldLeak")
    public static TextView overlay_bilingual_toggle;
    @SuppressLint("StaticFieldLeak")
    public static TextView overlay_scroll_bottom;
    @SuppressLint("StaticFieldLeak")
    private static View overlay_pause_toggle;
    @SuppressLint("StaticFieldLeak")
    private static View overlay_status_dot;
    @SuppressLint("StaticFieldLeak")
    private static TextView overlay_pause_label;
    @SuppressLint("StaticFieldLeak")
    private static TextView overlay_placeholder;
    @SuppressLint("StaticFieldLeak")
    private static View overlay_top_bar;
    @SuppressLint("StaticFieldLeak")
    private static View overlay_resize_handle;
    @SuppressLint("StaticFieldLeak")
    private static View unlock_pill_view;
    private boolean collapsed;
    private int angle;
    private CaptionStyle appearance;
    private ForegroundFilter filter;
    private boolean allowed = true, requested = true;

    private void refreshVisibility() {
        boolean show = allowed && requested;
        int visibility = show ? View.VISIBLE : View.GONE;
        if (overlay_subtitle_container == null) return;
        if (!show) appearance.dismiss();
        if (unlock_pill_view != null) unlock_pill_view.setVisibility(visibility);
        if (overlay_subtitle_container.getVisibility() == visibility) return;
        overlay_subtitle_container.setVisibility(visibility);
        if (show && !collapsed) followLatest();
    }

    private void followLatest() {
        autoFollow = true;
        overlay_scroll_bottom.setVisibility(View.GONE);
        ScrollView scroll = overlay_subtitle_scroll;
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void rotatePanel() {
        angle = (angle + 90) % 360;
        LLMTranslate.prefs(this).edit().putInt("caption_rotation", angle).apply();
        ((RotatingOverlay) overlay_subtitle_container).turn(angle);
        int[] bounds = computeOverlayBounds();
        mGlobalOverlay_overlay_translation_text.updateOverlayBounds(overlay_subtitle_container,
                bounds[0], bounds[1], bounds[2], bounds[3]);
        followLatest();
    }
    private static boolean isLocked = false;

    // Legacy fields kept for compile compatibility.
    @SuppressLint("StaticFieldLeak")
    public static View overlay_translation_text_container;
    @SuppressLint("StaticFieldLeak")
    public static EditText overlay_translation_text;
    @SuppressLint("StaticFieldLeak")
    public static View overlay_full_translation_text_container;
    @SuppressLint("StaticFieldLeak")
    public static EditText overlay_full_translation_text;

    private static boolean bilingual = true;
    private static boolean autoFollow = true;
    private static View previewRow;
    static final SubtitleHistory HISTORY = LiveSession.history;
    private static final int MAX_ITEMS = 60;
    public static final String KEY_FONT_SIZE = "overlay_font_size"; // 0=小, 1=标准, 2=大
    private static final java.util.concurrent.atomic.AtomicLong NEXT_SUBTITLE_ID = new java.util.concurrent.atomic.AtomicLong(1L);

    @SuppressLint("StaticFieldLeak")
    private static create_overlay_translation_text instance;
    private static boolean creatingWindow = false;

    @Override
    public IBinder onBind(Intent intent) {
        throw new UnsupportedOperationException("Not yet implemented");
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        create_translation_text_window();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (mGlobalOverlay_overlay_translation_text != null && overlay_subtitle_container != null) {
            if (collapsed) {
                layoutCollapsedWindow();
                return;
            }
            int[] bounds = computeOverlayBounds();
            mGlobalOverlay_overlay_translation_text.updateOverlayBounds(
                    overlay_subtitle_container,
                    bounds[0],
                    bounds[1],
                    bounds[2],
                    bounds[3]
            );
            if (isLocked) showUnlockPill();
        }
    }

    @Override
    public void onDestroy() {
        clearPreview();
        if (filter != null) filter.stop();
        if (appearance != null) appearance.dismiss();
        super.onDestroy();
        removeUnlockPill();
        isLocked = false;
        if (mGlobalOverlay_overlay_translation_text != null) {
            if (overlay_subtitle_container != null) {
                mGlobalOverlay_overlay_translation_text.removeOverlayView(overlay_subtitle_container);
            }
            mGlobalOverlay_overlay_translation_text.destroy();
            mGlobalOverlay_overlay_translation_text = null;
        }
        SubtitleReview.dismiss(this);
        instance = null;
        overlay_subtitle_container = null;
        overlay_subtitle_scroll = null;
        overlay_subtitle_list = null;
        overlay_bilingual_toggle = null;
        overlay_scroll_bottom = null;
        overlay_pause_toggle = null;
        overlay_status_dot = null;
        overlay_pause_label = null;
        overlay_placeholder = null;
        overlay_top_bar = null;
        overlay_resize_handle = null;
    }

    private int[] computeOverlayBounds() {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getMetrics(dm);
        } else {
            dm = getResources().getDisplayMetrics();
        }
        int curW = dm.widthPixels;
        int curH = dm.heightPixels;
        DISPLAY_METRIC.DISPLAY_WIDTH = curW;
        DISPLAY_METRIC.DISPLAY_HEIGHT = curH;
        DISPLAY_METRIC.DISPLAY_DENSITY = dm.density;

        boolean landscape = curW > curH;
        String prefix = OverlayPose.key(landscape, angle);
        SharedPreferences prefs = LLMTranslate.prefs(this);

        int defaultW;
        int defaultH;
        int defaultY;
        if (landscape) {
            defaultW = Math.min((int) (0.68 * curW), dp(560));
            defaultH = Math.min(dp(118), (int) (0.30 * curH));
            defaultY = Math.max(dp(12), curH - defaultH - dp(24));
        } else {
            defaultW = (int) (0.92 * curW);
            defaultH = Math.min(dp(160), (int) (0.24 * curH));
            defaultY = Math.max(dp(48), curH - defaultH - dp(96));
        }
        int defaultX = Math.max(0, (curW - defaultW) / 2);

        boolean swap = OverlayPose.sideways(angle);
        if (swap) {
            defaultW = Math.min(dp(156), (int) (curW * .38));
            defaultH = (int) (curH * .82);
            defaultX = angle == 90 ? dp(18) : curW - defaultW - dp(18);
            defaultY = (curH - defaultH) / 2;
        } else if (angle == 180) {
            defaultY = dp(52);
        }

        int savedW = prefs.getInt(prefix + "w", -1);
        int savedH = prefs.getInt(prefix + "h", -1);
        int savedX = prefs.getInt(prefix + "x", Integer.MIN_VALUE);
        int savedY = prefs.getInt(prefix + "y", Integer.MIN_VALUE);

        int overlayWidth = (savedW >= dp(swap ? 96 : 200) && savedW <= curW) ? savedW : defaultW;
        int overlayHeight = (savedH >= dp(swap ? 200 : 96) && savedH <= curH) ? savedH : defaultH;
        int maxX = Math.max(0, curW - overlayWidth);
        int maxY = Math.max(0, curH - overlayHeight);
        int x = (savedX != Integer.MIN_VALUE) ? Math.max(0, Math.min(maxX, savedX)) : defaultX;
        int y = (savedY != Integer.MIN_VALUE) ? Math.max(0, Math.min(maxY, savedY)) : defaultY;
        return new int[]{overlayWidth, overlayHeight, x, y};
    }

    private void saveOverlayBounds(int x, int y, int width, int height) {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getMetrics(dm);
        } else {
            dm = getResources().getDisplayMetrics();
        }
        String prefix = OverlayPose.key(dm.widthPixels > dm.heightPixels, angle);
        LLMTranslate.prefs(this).edit()
                .putInt(prefix + "x", x)
                .putInt(prefix + "y", y)
                .putInt(prefix + "w", width)
                .putInt(prefix + "h", height)
                .apply();
    }

    @SuppressLint("InflateParams")
    private void create_translation_text_window() {
        if (creatingWindow) {
            return;
        }
        creatingWindow = true;
        try {
            if (mGlobalOverlay_overlay_translation_text != null) {
                mGlobalOverlay_overlay_translation_text.destroy();
            }
            create_translation_text_windowInternal();
        } finally {
            creatingWindow = false;
        }
    }

    @SuppressLint("InflateParams")
    private void create_translation_text_windowInternal() {
        if (filter != null) filter.stop();
        if (appearance != null) appearance.dismiss();
        mGlobalOverlay_overlay_translation_text = new GlobalOverlay(this);
        LayoutInflater layoutInflater = (LayoutInflater) this.getSystemService(Context.LAYOUT_INFLATER_SERVICE);

        angle = LLMTranslate.prefs(this).getInt("caption_rotation", 0);
        View panel = layoutInflater.inflate(R.layout.overlay_subtitle_window, null);
        overlay_subtitle_container = new RotatingOverlay(panel, angle);
        appearance = new CaptionStyle(panel);
        panel.findViewById(R.id.btn_caption_rotate).setOnClickListener(v -> rotatePanel());
        panel.findViewById(R.id.btn_caption_style).setOnClickListener(v -> appearance.show());
        overlay_subtitle_scroll = overlay_subtitle_container.findViewById(R.id.overlay_subtitle_scroll);
        overlay_subtitle_list = overlay_subtitle_container.findViewById(R.id.overlay_subtitle_list);
        overlay_bilingual_toggle = overlay_subtitle_container.findViewById(R.id.btn_overlay_bilingual_toggle);
        overlay_scroll_bottom = overlay_subtitle_container.findViewById(R.id.btn_overlay_scroll_bottom);
        overlay_pause_toggle = overlay_subtitle_container.findViewById(R.id.btn_overlay_pause_toggle);
        overlay_status_dot = overlay_subtitle_container.findViewById(R.id.view_overlay_status_dot);
        overlay_pause_label = overlay_subtitle_container.findViewById(R.id.text_overlay_pause_label);
        overlay_placeholder = overlay_subtitle_container.findViewById(R.id.text_overlay_placeholder);
        overlay_top_bar = overlay_subtitle_container.findViewById(R.id.overlay_top_bar);
        overlay_resize_handle = overlay_subtitle_container.findViewById(R.id.overlay_resize_handle);
        View lockBtn = overlay_subtitle_container.findViewById(R.id.btn_overlay_lock);
        overlay_subtitle_container.findViewById(R.id.btn_overlay_collapse)
                .setOnClickListener(v -> setCollapsed(true));
        overlay_subtitle_container.findViewById(R.id.btn_overlay_expand)
                .setOnClickListener(v -> setCollapsed(false));
        View closeBtn = overlay_subtitle_container.findViewById(R.id.btn_overlay_close);

        overlay_bilingual_toggle.setText(bilingual ? R.string.overlay_mode_bilingual : R.string.overlay_mode_zh_only);
        overlay_bilingual_toggle.setOnClickListener(v -> {
            bilingual = !bilingual;
            overlay_bilingual_toggle.setText(bilingual ? R.string.overlay_mode_bilingual : R.string.overlay_mode_zh_only);
            applyBilingualMode();
        });

        overlay_pause_toggle.setOnClickListener(v -> togglePauseResume());

        if (lockBtn != null) {
            lockBtn.setOnClickListener(v -> setClickThroughLocked(true));
        }

        if (closeBtn != null) {
            closeBtn.setOnClickListener(v -> stopOverlayAndCapture());
        }

        overlay_scroll_bottom.setOnClickListener(v -> {
            autoFollow = true;
            overlay_scroll_bottom.setVisibility(View.GONE);
            if (overlay_subtitle_scroll != null) {
                ScrollView scroll = overlay_subtitle_scroll;
                scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
            }
        });

        overlay_subtitle_scroll.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            if (overlay_subtitle_list == null) return;
            View content = overlay_subtitle_scroll.getChildAt(0);
            if (content == null) return;
            boolean scrollable = content.getMeasuredHeight() > overlay_subtitle_scroll.getHeight() + dp(8);
            if (!scrollable) {
                autoFollow = true;
                if (overlay_scroll_bottom != null) overlay_scroll_bottom.setVisibility(View.GONE);
                return;
            }
            boolean atBottom = scrollY + overlay_subtitle_scroll.getHeight() >= content.getMeasuredHeight() - dp(16);
            autoFollow = atBottom;
            if (overlay_scroll_bottom != null) {
                overlay_scroll_bottom.setVisibility(atBottom || isLocked || collapsed ? View.GONE : View.VISIBLE);
            }
        });

        int[] bounds = computeOverlayBounds();
        mGlobalOverlay_overlay_translation_text.addOverlayView(
                overlay_subtitle_container,
                bounds[0],
                bounds[1],
                bounds[2],
                bounds[3],
                null,
                null,
                new GlobalOverlay.OnRemoveOverlayListener() {
                    @Override
                    public void onRemoveOverlay(View v, boolean isRemovedByUser) {
                        if (v == overlay_subtitle_container) {
                            overlay_subtitle_container = null;
                            overlay_subtitle_scroll = null;
                            overlay_subtitle_list = null;
                            overlay_bilingual_toggle = null;
                            overlay_scroll_bottom = null;
                            overlay_pause_toggle = null;
                            overlay_status_dot = null;
                            overlay_pause_label = null;
                            overlay_placeholder = null;
                            if (isRemovedByUser) {
                                stopOverlayAndCapture();
                            }
                        }
                    }
                }
        );

        mGlobalOverlay_overlay_translation_text.setOnBoundsChangedListener(
                overlay_subtitle_container,
                (v, x, y, w, h) -> { if (!collapsed) saveOverlayBounds(x, y, w, h); }
        );

        filter = new ForegroundFilter(this, visible -> {
            allowed = visible;
            refreshVisibility();
        });
        refreshPauseStateInternal();
    }

    private void setCollapsed(boolean value) {
        collapsed = value;
        ((RotatingOverlay) overlay_subtitle_container).turn(value ? 0 : angle);
        overlay_subtitle_container.findViewById(R.id.overlay_panel).setVisibility(value ? View.GONE : View.VISIBLE);
        overlay_subtitle_container.findViewById(R.id.overlay_resize_handle).setVisibility(value ? View.GONE : View.VISIBLE);
        overlay_subtitle_container.findViewById(R.id.btn_overlay_expand).setVisibility(value ? View.VISIBLE : View.GONE);
        if (value) {
            overlay_scroll_bottom.setVisibility(View.GONE);
            layoutCollapsedWindow();
        } else {
            int[] bounds = computeOverlayBounds();
            mGlobalOverlay_overlay_translation_text.updateOverlayBounds(overlay_subtitle_container,
                    bounds[0], bounds[1], bounds[2], bounds[3]);
            followLatest();
        }
    }

    private void layoutCollapsedWindow() {
        int[] bounds = computeOverlayBounds();
        mGlobalOverlay_overlay_translation_text.updateOverlayBounds(overlay_subtitle_container,
                dp(48), dp(48), Integer.MAX_VALUE, bounds[3]);
    }

    private void togglePauseResume() {
        if (RECOGNIZING_STATUS.IS_RECOGNIZING) {
            RECOGNIZING_STATUS.IS_RECOGNIZING = false;
            Intent intent = new Intent(this, AudioCaptureService.class);
            intent.setAction(AudioCaptureService.ACTION_STOP_CAPTURE);
            startService(intent);
            MainActivity.setNotifVolume(MainActivity.mStreamVolume, 0);
        } else {
            RECOGNIZING_STATUS.IS_RECOGNIZING = true;
            MainActivity.setNotifVolume(0, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
            Intent intent = new Intent(this, AudioCaptureService.class);
            intent.setAction(AudioCaptureService.ACTION_START_CAPTURE);
            startService(intent);
        }
        RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
        if (MainActivity.textview_recognizing != null) {
            MainActivity.textview_recognizing.setText(RECOGNIZING_STATUS.STRING);
        }
        refreshPauseStateInternal();
        MainActivity.updateStatusSummary();
    }

    private void setClickThroughLocked(boolean locked) {
        if (mGlobalOverlay_overlay_translation_text == null || overlay_subtitle_container == null) return;
        isLocked = locked;
        mGlobalOverlay_overlay_translation_text.setTouchable(overlay_subtitle_container, !locked);
        if (overlay_top_bar != null) {
            overlay_top_bar.setVisibility(locked ? View.GONE : View.VISIBLE);
        }
        if (overlay_resize_handle != null) {
            overlay_resize_handle.setVisibility(locked ? View.GONE : View.VISIBLE);
        }
        if (locked) {
            if (overlay_scroll_bottom != null) overlay_scroll_bottom.setVisibility(View.GONE);
            showUnlockPill();
        } else {
            removeUnlockPill();
        }
    }

    private void showUnlockPill() {
        removeUnlockPill();
        if (mGlobalOverlay_overlay_translation_text == null) return;
        TextView pill = new TextView(this);
        pill.setText(R.string.overlay_unlock_label);
        pill.setTextColor(getColor(R.color.text_primary));
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pill.setBackgroundResource(R.drawable.bg_overlay_chip);
        int padH = dp(12);
        int padV = dp(6);
        pill.setPadding(padH, padV, padH, padV);
        pill.setGravity(android.view.Gravity.CENTER);
        pill.setAlpha(0.75f);

        int[] bounds = mGlobalOverlay_overlay_translation_text.getOverlayBounds(overlay_subtitle_container);
        int pillW = dp(82);
        int pillH = dp(30);
        int pillX = bounds != null ? Math.max(dp(8), bounds[0] + bounds[2] - pillW) : dp(16);
        int pillY = bounds != null ? Math.max(dp(32), bounds[1] - pillH - dp(6)) : dp(64);

        unlock_pill_view = pill;
        if (!allowed || !requested) pill.setVisibility(View.GONE);
        mGlobalOverlay_overlay_translation_text.addOverlayView(
                pill,
                pillW,
                pillH,
                pillX,
                pillY,
                v -> setClickThroughLocked(false),
                null,
                null
        );
    }

    private void removeUnlockPill() {
        if (unlock_pill_view != null && mGlobalOverlay_overlay_translation_text != null) {
            mGlobalOverlay_overlay_translation_text.removeOverlayView(unlock_pill_view);
        }
        unlock_pill_view = null;
    }

    private void stopOverlayAndCapture() {
        removeUnlockPill();
        isLocked = false;
        RECOGNIZING_STATUS.IS_RECOGNIZING = false;
        MIC_BUTTON_STATUS.IS_OVERLAYING = false;
        stopService(new Intent(this, AudioCaptureService.class));
        stopService(new Intent(this, create_overlay_mic_button.class));
        MainActivity.setNotifVolume(MainActivity.mStreamVolume, 0);
        VOICE_TEXT.STRING = "";
        TRANSLATION_TEXT.STRING = "";
        new Handler(Looper.getMainLooper()).post(() -> {
            if (MainActivity.voice_text != null) {
                MainActivity.voice_text.setText("");
                MainActivity.voice_text.setHint(R.string.recognized_words);
            }
            if (MainActivity.full_voice_text != null) {
                MainActivity.full_voice_text.setText("");
                MainActivity.full_voice_text.setHint(R.string.recognized_sentences);
            }
            MainActivity.updateStatusSummary();
        });
        stopSelf();
    }

    public static void refreshPauseState() {
        new Handler(Looper.getMainLooper()).post(create_overlay_translation_text::refreshPauseStateInternal);
    }

    private static void refreshPauseStateInternal() {
        if (overlay_pause_toggle == null || overlay_pause_label == null || overlay_status_dot == null) {
            return;
        }
        Context ctx = overlay_pause_toggle.getContext();
        boolean active = RECOGNIZING_STATUS.IS_RECOGNIZING;
        overlay_pause_toggle.setBackgroundResource(
                active ? R.drawable.bg_overlay_pause_active : R.drawable.bg_overlay_chip);
        overlay_pause_label.setText(active ? R.string.overlay_status_listening : R.string.overlay_status_paused);
        overlay_pause_label.setTextColor(ctx.getColor(active ? R.color.text_primary : R.color.text_secondary));
        if (overlay_status_dot.getBackground() != null) {
            overlay_status_dot.getBackground().setTint(
                    ctx.getColor(active ? R.color.status_active : R.color.status_paused));
        }
        if (overlay_placeholder != null && overlay_placeholder.getVisibility() == View.VISIBLE) {
            overlay_placeholder.setText(active ? R.string.overlay_listening_hint : R.string.overlay_paused_hint);
        }
    }

    private static int dp(int value) {
        return (int) (value * android.content.res.Resources.getSystem().getDisplayMetrics().density);
    }

    private static void ensureWindow() {
        if (instance == null || creatingWindow) {
            return;
        }
        if (overlay_subtitle_container == null || !overlay_subtitle_container.isAttachedToWindow()) {
            instance.create_translation_text_window();
        }
    }

    private static float[] fontSizes(Context ctx) {
        int mode = LLMTranslate.prefs(ctx).getInt(KEY_FONT_SIZE, 1);
        if (mode == 0) {
            return new float[]{16f, 13.5f, 11f, 10f}; // latestDst, histDst, latestSrc, histSrc
        } else if (mode == 2) {
            return new float[]{22f, 17.5f, 14.5f, 13f};
        }
        return new float[]{18.5f, 15f, 12.5f, 11.5f};
    }

    public static void refreshFontSizes() {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (overlay_subtitle_list == null) return;
            Context context = overlay_subtitle_list.getContext();
            float[] sz = fontSizes(context);
            int count = overlay_subtitle_list.getChildCount();
            for (int i = 0; i < count; i++) {
                View child = overlay_subtitle_list.getChildAt(i);
                if (child == overlay_placeholder) continue;
                boolean isLatest = (i == count - 1);
                TextView src = child.findViewById(R.id.text_subtitle_src);
                TextView dst = child.findViewById(R.id.text_subtitle_dst);
                if (dst != null) dst.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLatest ? sz[0] : sz[1]);
                if (src != null) src.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLatest ? sz[2] : sz[3]);
            }
        });
    }

    static boolean current(long id) { return LiveSession.current(id); }

    static void clearPreview() {
        if (previewRow != null && previewRow.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup) previewRow.getParent()).removeView(previewRow);
        previewRow = null;
        if (overlay_placeholder != null && overlay_subtitle_list != null
                && overlay_subtitle_list.getChildCount() == 1) overlay_placeholder.setVisibility(View.VISIBLE);
    }

    private static int previewEpoch;
    static boolean hasPreview(int epoch) {
        return previewRow != null && previewEpoch == epoch;
    }

    static void preview(int epoch, String text) {
        if (overlay_subtitle_list == null) return;
        clearPreview();
        Context c = overlay_subtitle_list.getContext();
        previewEpoch = epoch;
        previewRow = LayoutInflater.from(c).inflate(R.layout.item_overlay_subtitle, overlay_subtitle_list, false);
        previewRow.findViewById(R.id.text_subtitle_src).setVisibility(View.GONE);
        TextView dst = previewRow.findViewById(R.id.text_subtitle_dst);
        dst.setText("≈ " + text + "…");
        dst.setTextColor(c.getColor(R.color.text_muted));
        dst.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizes(c)[0]);
        overlay_placeholder.setVisibility(View.GONE);
        instance.appearance.styleRow(previewRow);
        overlay_subtitle_list.addView(previewRow);
        View pending = previewRow;
        pending.postDelayed(() -> {
            if (pending == previewRow) clearPreview();
        }, 6000);
        scrollOrShowPill();
    }

    static long createPendingSubtitle(long session, String source, ReviewAudio.Clip clip, int previewId) {
        final long id = NEXT_SUBTITLE_ID.getAndIncrement();
        final String src = source == null ? "" : source;
        SubtitleHistory.Entry entry = new SubtitleHistory.Entry(id, src, LANGUAGE.SRC, LANGUAGE.DST, clip);
        new Handler(Looper.getMainLooper()).post(() -> {
            if (!current(session)) return;
            // Promote only the matching temporary row; never copy its text into history.
            View existing = hasPreview(previewId) ? previewRow : null;
            if (existing != null) {
                previewRow = null;
                overlay_subtitle_list.removeView(existing);
            }
            HISTORY.add(entry);
            SubtitleReview.added(entry);
            if (instance == null) return;
            ensureWindow();
            if (overlay_subtitle_list == null || overlay_subtitle_container == null) return;
            if (overlay_placeholder != null && overlay_placeholder.getVisibility() != View.GONE) {
                overlay_placeholder.setVisibility(View.GONE);
            }
            Context context = overlay_subtitle_list.getContext();
            float[] sz = fontSizes(context);

            downgradeExistingItems(context, sz);

            View item = existing != null ? existing : LayoutInflater.from(context).inflate(R.layout.item_overlay_subtitle, overlay_subtitle_list, false);
            item.setTag(id);
            item.setOnClickListener(v -> SubtitleReview.open(context, entry));
            TextView srcView = item.findViewById(R.id.text_subtitle_src);
            TextView dstView = item.findViewById(R.id.text_subtitle_dst);
            srcView.setText(src);
            srcView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sz[2]);
            srcView.setVisibility(bilingual && !src.isEmpty() ? View.VISIBLE : View.GONE);
            if (existing == null) dstView.setText("…");
            dstView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sz[0]);
            dstView.setTextColor(context.getColor(R.color.text_muted));

            if (!instance.requested) {
                instance.requested = true;
                instance.refreshVisibility();
            }
            instance.appearance.styleRow(item);
            overlay_subtitle_list.addView(item);
            trimSubtitleList();
            scrollOrShowPill();
        });
        return id;
    }

    public static void updateSubtitle(long id, String source, String translation) {
        if (translation == null || translation.isEmpty()) return;
        new Handler(Looper.getMainLooper()).post(() -> {
            if (!HISTORY.translate(id, translation)) return;
            SubtitleReview.refresh();
            render(HISTORY.get(id));
        });
    }

    static void render(SubtitleHistory.Entry entry) {
        if (overlay_subtitle_list == null) return;
        View item = overlay_subtitle_list.findViewWithTag(entry.id);
        if (item == null) return;
        TextView src = item.findViewById(R.id.text_subtitle_src);
        TextView dst = item.findViewById(R.id.text_subtitle_dst);
        src.setText(entry.source);
        dst.setText(entry.translation.isEmpty() ? "…" : (entry.edited ? "✓  " : "") + entry.translation);
        boolean latest = overlay_subtitle_list.indexOfChild(item) == overlay_subtitle_list.getChildCount() - 1;
        dst.setTextColor(item.getContext().getColor(latest ? R.color.subtitle_dst_latest : R.color.subtitle_dst_history));
        dst.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizes(item.getContext())[latest ? 0 : 1]);
        if (latest) scrollOrShowPill();
    }

    public static void markSubtitleFailed(long id) {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (overlay_subtitle_list == null) return;
            Context context = overlay_subtitle_list.getContext();
            int count = overlay_subtitle_list.getChildCount();
            for (int i = count - 1; i >= 0; i--) {
                View child = overlay_subtitle_list.getChildAt(i);
                Object tag = child.getTag();
                if (tag instanceof Long && ((Long) tag) == id) {
                    TextView dstView = child.findViewById(R.id.text_subtitle_dst);
                    if (dstView != null && ("…".contentEquals(dstView.getText()) || dstView.getText().toString().startsWith("≈ "))) {
                        dstView.setText(R.string.overlay_translate_failed);
                        dstView.setTextColor(context.getColor(R.color.text_muted));
                        dstView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    }
                    return;
                }
            }
        });
    }

    private static void downgradeExistingItems(Context context, float[] sz) {
        for (int i = 0; i < overlay_subtitle_list.getChildCount(); i++) {
            View child = overlay_subtitle_list.getChildAt(i);
            if (child == overlay_placeholder) continue;
            View indicator = child.findViewById(R.id.view_latest_indicator);
            if (indicator != null) indicator.setVisibility(View.INVISIBLE);
            TextView oldSrc = child.findViewById(R.id.text_subtitle_src);
            TextView oldDst = child.findViewById(R.id.text_subtitle_dst);
            if (oldDst != null) {
                oldDst.setTextColor(context.getColor(R.color.subtitle_dst_history));
                oldDst.setTextSize(TypedValue.COMPLEX_UNIT_SP, sz[1]);
                oldDst.setTypeface(Typeface.DEFAULT);
            }
            if (oldSrc != null) {
                oldSrc.setTextColor(context.getColor(R.color.subtitle_src_history));
                oldSrc.setTextSize(TypedValue.COMPLEX_UNIT_SP, sz[3]);
            }
        }
    }

    private static void trimSubtitleList() {
        int maxChildren = MAX_ITEMS + (overlay_placeholder != null ? 1 : 0);
        while (overlay_subtitle_list.getChildCount() > maxChildren) {
            int removeIdx = (overlay_subtitle_list.getChildAt(0) == overlay_placeholder) ? 1 : 0;
            int height = overlay_subtitle_list.getChildAt(removeIdx).getHeight();
            overlay_subtitle_list.removeViewAt(removeIdx);
            if (!autoFollow) overlay_subtitle_scroll.scrollBy(0, -height);
        }
    }

    private static void scrollOrShowPill() {
        if (instance != null && instance.collapsed) return;
        if ((isLocked || autoFollow) && overlay_subtitle_scroll != null) {
            ScrollView scroll = overlay_subtitle_scroll;
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        } else if (overlay_scroll_bottom != null) {
            overlay_scroll_bottom.setVisibility(View.VISIBLE);
        }
    }

    static String exportSubtitleHistory() {
        return HISTORY.toText();
    }

    public static void clearSubtitles() {
        Runnable clear = () -> {
            clearPreview();
            if (overlay_subtitle_list != null) {
                overlay_subtitle_list.removeAllViews();
                if (overlay_placeholder != null) {
                    overlay_subtitle_list.addView(overlay_placeholder);
                    overlay_placeholder.setVisibility(View.VISIBLE);
                }
            }
            autoFollow = true;
            if (overlay_scroll_bottom != null) overlay_scroll_bottom.setVisibility(View.GONE);
            refreshPauseStateInternal();
        };
        if (Looper.myLooper() == Looper.getMainLooper()) clear.run();
        else new Handler(Looper.getMainLooper()).post(clear);
    }

    public static void setSubtitlesVisible(boolean visible) {
        if (visible) {
            ensureWindow();
        }
        if (overlay_subtitle_container != null) {
            instance.requested = visible;
            instance.refreshVisibility();
        }
    }

    private static void applyBilingualMode() {
        if (overlay_subtitle_list == null) return;
        for (int i = 0; i < overlay_subtitle_list.getChildCount(); i++) {
            View child = overlay_subtitle_list.getChildAt(i);
            if (child == overlay_placeholder) continue;
            TextView src = child.findViewById(R.id.text_subtitle_src);
            if (src != null) {
                src.setVisibility(bilingual && src.getText().length() > 0 ? View.VISIBLE : View.GONE);
            }
        }
    }
}
