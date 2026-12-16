package whisper.app.livesubtitle;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;

final class CaptionStyle {
    private final SharedPreferences prefs;
    private final View panel;
    private final LinearLayout list;
    private final GradientDrawable surface;
    private int background, text, toolbarOpacity;
    private boolean toolbarEnabled, locked, collapsed;
    private boolean outline, shadow;
    private AlertDialog dialog;

    CaptionStyle(View panel) {
        this.panel = panel;
        list = panel.findViewById(R.id.overlay_subtitle_list);
        surface = (GradientDrawable) panel.getBackground().mutate();
        prefs = LLMTranslate.prefs(panel.getContext());
        background = prefs.getInt("caption_bg", 91);
        text = prefs.getInt("caption_text", 100);
        toolbarEnabled = prefs.getBoolean("caption_toolbar_enabled", true);
        toolbarOpacity = prefs.getInt("caption_toolbar_opacity", 100);
        outline = prefs.getBoolean("caption_outline", false);
        shadow = prefs.getBoolean("caption_shadow", false);
        apply();
    }

    void styleRow(View row) {
        if (row instanceof CaptionText) {
            ((CaptionText) row).style(outline, shadow);
            return;
        }
        CaptionText src = row.findViewById(R.id.text_subtitle_src);
        CaptionText dst = row.findViewById(R.id.text_subtitle_dst);
        if (src != null) src.style(outline, shadow);
        if (dst != null) dst.style(outline, shadow);
        View mark = row.findViewById(R.id.view_latest_indicator);
        if (mark != null) mark.setAlpha(background == 0 ? 0f : 1f);
    }

    void setCollapsed(boolean value) {
        collapsed = value;
        updateToolbar();
    }

    void setLocked(boolean value) {
        locked = value;
        updateToolbar();
    }

    void toggleToolbar() {
        toolbarEnabled = !toolbarEnabled || toolbarOpacity == 0;
        if (toolbarOpacity == 0) toolbarOpacity = 100;
        updateToolbar();
        saveToolbar();
    }

    private void saveToolbar() {
        prefs.edit().putBoolean("caption_toolbar_enabled", toolbarEnabled)
                .putInt("caption_toolbar_opacity", toolbarOpacity).apply();
    }

    private void updateToolbar() {
        View bar = panel.findViewById(R.id.overlay_top_bar);
        View divider = panel.findViewById(R.id.overlay_divider_line);
        boolean visible = toolbarEnabled && toolbarOpacity > 0 && !locked;
        boolean move = !locked && !collapsed && (!toolbarEnabled || toolbarOpacity < 100);
        panel.findViewById(R.id.overlay_move_handle).setVisibility(move ? View.VISIBLE : View.GONE);
        bar.setVisibility(visible ? View.VISIBLE : View.GONE);
        bar.setAlpha(toolbarOpacity / 100f);
        divider.setVisibility(visible && background > 0 ? View.VISIBLE : View.GONE);
        divider.setAlpha(bar.getAlpha());
    }

    private void apply() {
        surface.setColor((Math.round(background * 2.55f) << 24) | 0x1c1c1e);
        surface.setStroke(dp(1), (Math.round(background * .47f) << 24) | 0xffffff);
        updateToolbar();
        panel.findViewById(R.id.overlay_subtitle_scroll).setAlpha(text / 100f);
        for (int i = 0; i < list.getChildCount(); i++) styleRow(list.getChildAt(i));
    }

    private int dp(int v) {
        return Math.round(v * panel.getResources().getDisplayMetrics().density);
    }

    void dismiss() {
        if (dialog != null) dialog.dismiss();
    }

    void show() {
        if (dialog != null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(panel.getContext(),
                android.R.style.Theme_Material_Dialog_Alert);
        Context c = builder.getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), 0);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        CaptionText sample = new CaptionText(c, null);
        sample.setText("Aa   字幕预览   สวัสดี");
        sample.setTextSize(19);
        sample.setTextColor(0xffffffff);
        GradientDrawable sampleSurface = new GradientDrawable();
        sample.setGravity(android.view.Gravity.CENTER);
        sample.setPadding(0, dp(12), 0, dp(12));
        FrameLayout preview = new FrameLayout(c);
        preview.setBackgroundColor(0xff718ca2);
        FrameLayout card = new FrameLayout(c);
        card.setBackground(sampleSurface);
        card.addView(sample);
        preview.addView(card);
        box.addView(preview);
        LinearLayout presets = new LinearLayout(c);
        box.addView(presets);
        TextView bgLabel = new TextView(c), textLabel = new TextView(c);
        SeekBar bg = slider(c, box, bgLabel, background);
        SeekBar fg = slider(c, box, textLabel, text);
        CheckBox toolbar = new CheckBox(c);
        toolbar.setText("显示顶部工具栏（识别中一行）");
        toolbar.setChecked(toolbarEnabled && toolbarOpacity > 0);
        box.addView(toolbar);
        TextView toolbarLabel = new TextView(c);
        SeekBar opacity = slider(c, box, toolbarLabel, toolbarOpacity);
        TextView hint = new TextView(c);
        hint.setText("工具栏隐藏或半透明时，拖动左下角可移动字幕。右下角 ⤡ 轻点切换工具栏，拖动缩放。");
        hint.setTextSize(13);
        box.addView(hint);
        Runnable previewToolbar = () -> {
            toolbarOpacity = opacity.getProgress();
            toolbarEnabled = toolbar.isChecked();
            toolbarLabel.setText("工具栏不透明度    " + toolbarOpacity + "%");
            updateToolbar();
        };
        toolbar.setOnCheckedChangeListener((v, checked) -> {
            if (checked && opacity.getProgress() == 0) opacity.setProgress(100);
            previewToolbar.run();
        });
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                toolbar.setChecked(value > 0);
                previewToolbar.run();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        previewToolbar.run();
        LinearLayout effects = new LinearLayout(c);
        box.addView(effects);
        CheckBox stroke = new CheckBox(c), shade = new CheckBox(c);
        stroke.setText("描边");
        shade.setText("阴影");
        stroke.setChecked(outline);
        shade.setChecked(shadow);
        effects.addView(stroke, weight());
        effects.addView(shade, weight());
        Runnable refresh = () -> {
            background = bg.getProgress();
            text = fg.getProgress();
            outline = stroke.isChecked();
            shadow = shade.isChecked();
            bgLabel.setText("背景不透明度    " + background + "%");
            textLabel.setText("文字不透明度    " + text + "%");
            sampleSurface.setColor((Math.round(background * 2.55f) << 24) | 0x1c1c1e);
            sample.setAlpha(text / 100f);
            sample.style(outline && text > 0, shadow && text > 0);
            apply();
        };
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int i, boolean user) { refresh.run(); }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        };
        bg.setOnSeekBarChangeListener(listener);
        fg.setOnSeekBarChangeListener(listener);
        stroke.setOnCheckedChangeListener((v, on) -> refresh.run());
        shade.setOnCheckedChangeListener((v, on) -> refresh.run());
        String[] labels = {"清晰", "均衡", "沉浸", "纯字幕"};
        int[] levels = {80, 45, 15, 0};
        for (int i = 0; i < levels.length; i++) {
            int level = levels[i];
            Button btn = new Button(c);
            btn.setText(labels[i]);
            btn.setTextSize(13);
            btn.setPadding(0, 0, 0, 0);
            btn.setOnClickListener(v -> {
                bg.setProgress(level);
                fg.setProgress(100);
                stroke.setChecked(level <= 15);
                shade.setChecked(level <= 45);
            });
            presets.addView(btn, weight());
        }
        refresh.run();
        dialog = builder.setTitle("字幕外观").setView(scroll)
                .setNeutralButton("恢复默认", null).setPositiveButton("完成", null).create();
        dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        dialog.setOnDismissListener(d -> {
            saveToolbar();
            prefs.edit().putInt("caption_bg", background).putInt("caption_text", text)
                    .putBoolean("caption_outline", outline).putBoolean("caption_shadow", shadow).apply();
            dialog = null;
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            toolbar.setChecked(true);
            opacity.setProgress(100);
            bg.setProgress(91);
            fg.setProgress(100);
            stroke.setChecked(false);
            shade.setChecked(false);
        });
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private SeekBar slider(Context c, LinearLayout box, TextView label, int value) {
        label.setPadding(0, dp(8), 0, 0);
        box.addView(label);
        SeekBar bar = new SeekBar(c);
        bar.setMax(100);
        bar.setProgress(value);
        box.addView(bar, -1, dp(40));
        return bar;
    }
}
