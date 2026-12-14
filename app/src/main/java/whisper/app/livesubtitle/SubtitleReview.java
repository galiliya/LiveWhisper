package whisper.app.livesubtitle;

import android.app.AlertDialog;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineStream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static whisper.app.livesubtitle.create_overlay_translation_text.HISTORY;

/** Only dialogs and user selections run on main. No native handle shared with live ASR. */
final class SubtitleReview {
    private static final String CACHE = "review_audio";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> new Thread(() -> {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        r.run();
    }, "subtitle-review"));
    private static ReviewAudio audio;
    private static AlertDialog dialog, list;
    private static Context owner;
    private static ArrayAdapter<SubtitleHistory.Entry> adapter;
    private static volatile int generation;

    static void begin(Context c) {
        if (LLMTranslate.prefs(c).getBoolean(CACHE, true)) audio = new ReviewAudio(c.getCacheDir());
    }
    static ReviewAudio.Range range() { return audio == null ? null : audio.new Range(); }
    static void dismiss(Context c) {
        if (owner != c) return;
        generation++;
        if (dialog != null) dialog.dismiss();
        if (list != null) list.dismiss();
        dialog = list = null;
        adapter = null;
        owner = null;
    }
    static void reset() {
        dismiss(owner);
        if (audio != null) audio.close();
        audio = null;
    }
    private static AlertDialog.Builder panel(Context c) {
        if (owner != c) dismiss(owner);
        owner = c;
        return new AlertDialog.Builder(c, android.R.style.Theme_Material_Dialog_Alert);
    }
    private static void show(Context c, AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        AlertDialog next = builder.create();
        if (c instanceof Service) next.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        dialog = next;
        next.setOnDismissListener(d -> {
            if (dialog == next) {
                dialog = null;
                if (list == null) owner = null;
            }
        });
        try { next.show(); }
        catch (WindowManager.BadTokenException denied) { dismiss(c); }
    }
    static void settings(Context c) {
        boolean enabled = LLMTranslate.prefs(c).getBoolean(CACHE, true);
        show(c, panel(c).setTitle(enabled ? "原声缓存已开启" : "原声缓存已关闭")
                .setMessage("监听时在应用内临时保存播放音频，滚动保留最近约 30 分钟（约 58 MB），过期后仅保留文本。停止后可回听，开始新会话或进程退出即清除。关闭后仅能重译文字。手动重译会向已配置的翻译服务发送当前句和前后原文，可能产生费用。")
                .setPositiveButton(enabled ? "关闭并清除" : "下次监听开启", (d,w) -> {
                    LLMTranslate.prefs(c).edit().putBoolean(CACHE, !enabled).apply();
                    if (enabled) reset();
                }).setNeutralButton("清除原声", (d,w) -> reset()).setNegativeButton("返回", null));
    }
    static void history(Context c) {
        dismiss(owner);
        List<SubtitleHistory.Entry> rows = HISTORY.all();
        Collections.reverse(rows);
        AlertDialog.Builder builder = panel(c).setTitle("逐句精听 · 最近在前").setNegativeButton("关闭", null);
        adapter = new ArrayAdapter<SubtitleHistory.Entry>(builder.getContext(), android.R.layout.simple_list_item_1, rows) {
            @Override public android.view.View getView(int i, android.view.View recycled, android.view.ViewGroup parent) {
                android.view.View row = super.getView(i, recycled, parent);
                int pad = (int)(10 * row.getResources().getDisplayMetrics().density);
                row.setPadding(2 * pad, pad, 2 * pad, pad);
                return row;
            }
        };
        AlertDialog window = builder.setAdapter(adapter, null).create();
        list = window;
        window.setOnDismissListener(d -> { if (list == window) dismiss(c); });
        window.show();
        window.getListView().setOnItemClickListener((parent,v,i,id) -> open(c, rows.get(i)));
    }
    static void added(SubtitleHistory.Entry entry) {
        if (adapter == null || list == null) return;
        android.widget.ListView view = list.getListView();
        int first = view.getFirstVisiblePosition();
        int top = view.getChildCount() == 0 ? 0 : view.getChildAt(0).getTop();
        adapter.insert(entry, 0);
        if (first > 0 || top < 0) view.setSelectionFromTop(first + 1, top);
    }
    static void refresh() { if (adapter != null) adapter.notifyDataSetChanged(); }
    static void open(Context c, SubtitleHistory.Entry e) {
        if (HISTORY.get(e.id) != e) return;
        boolean ready = e.clip != null && e.clip.ready();
        List<String> actions = new ArrayList<>();
        if (ready) actions.add("精听重译");
        if (ready) actions.add("查看识别候选");
        actions.add("仅重新翻译");
        String[] names = NameLexicon.names(NameLexicon.raw(c));
        if (names.length > 0 && "th".equals(e.src)) actions.add("指定人名重译");
        if (ready) actions.add("听原声");
        actions.add("复制本句");
        if (e.edited) actions.add("恢复原版");
        String preview = e.translation.isEmpty() ? e.source : e.translation;
        if (preview.length() > 42) preview = preview.substring(0, 42) + "…";
        show(c, panel(c).setTitle(preview + (ready ? "" : "\n原声过期或不可用"))
                .setItems(actions.toArray(new String[0]), (d,i) -> {
                    if (HISTORY.get(e.id) != e) return;
                    switch (actions.get(i)) {
                        case "复制本句":
                            c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("字幕", e.text()));
                            break;
                        case "恢复原版": e.restore(); changed(e); break;
                        case "指定人名重译":
                            show(c, panel(c).setTitle("确认本句提到的人名 · 仅本次使用")
                                    .setItems(names, (pick, index) -> run(c, e, false, false, names[index]))
                                    .setNegativeButton("取消", null));
                            break;
                        case "查看识别候选": candidates(c, e); break;
                        case "听原声": run(c, e, true, true, ""); break;
                        default: run(c, e, actions.get(i).equals("精听重译"), false, "");
                    }
                }).setNegativeButton("取消", null));
    }
    private static void changed(SubtitleHistory.Entry e) {
        create_overlay_translation_text.render(e);
        List<SubtitleHistory.Entry> rows = HISTORY.all();
        if (MainActivity.full_voice_text != null) {
            StringBuilder text = new StringBuilder();
            for (SubtitleHistory.Entry row : rows) text.append('\n').append(row.source);
            MainActivity.full_voice_text.setText(text);
            MainActivity.full_voice_text.setSelection(text.length());
        }
        if (rows.get(rows.size() - 1) == e && MainActivity.voice_text != null) {
            VOICE_TEXT.STRING = e.source;
            MainActivity.voice_text.setText(e.source);
        }
        refresh();
    }
    private static void run(Context c, SubtitleHistory.Entry e, boolean listen, boolean play, String name) {
        run(c, e, listen, play, name, e.source);
    }
    private static void run(Context c, SubtitleHistory.Entry e, boolean listen, boolean play, String name, String current) {
        if (HISTORY.get(e.id) != e) return;
        List<String> before = HISTORY.context(e, false), after = HISTORY.context(e, true);
        if (!name.isEmpty() && LLMTranslate.isSimplifiedChinese(e.dst)
                && TranslationQuality.voiceGuess(e.raw, before)) {
            // The listener supplies the identity. Never let this override the ASR or its context.
            compare(c, e, e.source, "是 " + name + " 的声音，对吧？", name, ++generation);
            return;
        }
        if (!play && !LLMTranslate.isEnabled(c)) {
            Toast.makeText(c, "请先配置大模型翻译", Toast.LENGTH_SHORT).show();
            return;
        }
        Context app = c.getApplicationContext();
        show(c, panel(c).setTitle(play ? "正在回放原声" : listen ? "正在精听重译" : "正在重新翻译")
                .setMessage(play ? e.text() : "参考前 " + before.size() + " 句、后 " + after.size() + " 句原文，仅发送文字。")
                .setNegativeButton(play ? "停止" : "取消", (d,w) -> generation++)
                .setOnCancelListener(d -> generation++));
        if (dialog == null) return;
        int ticket = ++generation;
        WORKER.execute(() -> {
            if (ticket != generation) return;
            String[] answer = null;
            boolean played = false;
            try {
                if (play) {
                    play(e.clip.read(), ticket);
                    played = true;
                } else {
                    List<String> candidates = new ArrayList<>();
                    candidates.add(listen ? e.raw : current);
                    if (listen) recognize(app, e, candidates, ticket);
                    if (ticket != generation) return;
                    answer = LLMTranslate.review(app, e, candidates, before, after, name);
                }
            } catch (Exception failure) {
                Log.w("SubtitleReview", "failure=" + failure.getClass().getSimpleName());
            }
            String[] result = answer;
            boolean success = played;
            MAIN.post(() -> {
                if (ticket != generation || HISTORY.get(e.id) != e || dialog == null) return;
                if (success) { dialog.dismiss(); return; }
                if (result == null) {
                    show(c, panel(c).setTitle(play ? "回放失败" : "未获得可靠结果，已保留当前字幕")
                            .setPositiveButton("知道了", null));
                    return;
                }
                compare(c, e, result[0], result[1], name, ticket);
            });
        });
    }
    private static void compare(Context c, SubtitleHistory.Entry e, String source, String translated,
                                String name, int ticket) {
        show(c, panel(c).setTitle(name.isEmpty() ? "对比字幕" : "对比字幕 · 已指定 " + name)
                .setMessage("当前\n" + e.text() + "\n\n新版\n" + source + "\n" + translated)
                .setNegativeButton("保留当前", null)
                .setPositiveButton("使用新版", (d,w) -> {
                    if (ticket != generation || HISTORY.get(e.id) != e) return;
                    e.choose(source, translated);
                    changed(e);
                }));
    }
    private static long nextTiny;
    static void tryEnglish(Context c, long id) {
        // The history insertion was posted by createPendingSubtitle immediately before this call.
        MAIN.post(() -> {
            SubtitleHistory.Entry e = HISTORY.get(id);
            long now = android.os.SystemClock.elapsedRealtime();
            if (e == null || e.clip == null || !e.clip.ready() || now < nextTiny
                    || e.clip.offset - e.clip.onset < 12000 || e.clip.offset - e.clip.onset > 128000) return;
            nextTiny = now + 15000;
            int ticket = generation;
            WORKER.execute(() -> {
                if (ticket != generation || !e.clip.ready() || android.os.SystemClock.elapsedRealtime() - now > 1500) return;
                try {
                    short[] pcm = e.clip.read();
                    float[] samples = new float[pcm.length];
                    for (int i = 0; i < pcm.length; i++) samples[i] = pcm[i] / 32768f;
                    OfflineRecognizer recognizer = AudioCaptureService.newRecognizer(c, "en", true);
                    try {
                        if (ticket != generation || !e.clip.ready()) return;
                        OfflineStream stream = recognizer.createStream();
                        try {
                            stream.acceptWaveform(AudioCaptureService.prepareSamplesForAsr(samples), 16000);
                            recognizer.decode(stream);
                            String candidate = AudioCaptureService.cleanText(recognizer.getResult(stream).getText()).trim();
                            boolean valid = ThaiScene.validEnglish(candidate);
                            Log.i("SubtitleReview", "tinyMs=" + (android.os.SystemClock.elapsedRealtime()-now) + " valid=" + valid);
                            if (valid) MAIN.post(() -> {
                                if (ticket == generation && HISTORY.get(id) == e && e.clip.ready()
                                        && LLMTranslate.prefs(c).getBoolean(ThaiScene.DUAL, false)) e.english = candidate;
                            });
                        } finally { stream.release(); }
                    } finally { recognizer.release(); }
                } catch (Exception ex) { Log.w("SubtitleReview", "tinyFailure=" + ex.getClass().getSimpleName()); }
            });
        });
    }

    private static void candidates(Context c, SubtitleHistory.Entry e) {
        show(c, panel(c).setTitle("正在本地识别")
                .setNegativeButton("取消", (d,w) -> generation++).setOnCancelListener(d -> generation++));
        int ticket = ++generation;
        Context app = c.getApplicationContext();
        WORKER.execute(() -> {
            List<String> choices = new ArrayList<>();
            choices.add(e.raw);
            try { if (ticket == generation) recognize(app, e, choices, ticket); }
            catch (Exception ex) { Log.w("SubtitleReview", "localFailure=" + ex.getClass().getSimpleName()); }
            MAIN.post(() -> {
                if (ticket != generation || HISTORY.get(e.id) != e || dialog == null) return;
                List<String> labels = new ArrayList<>();
                for (String s : choices) labels.add((s.equals(e.raw) ? "原始识别" : "扩大范围") + "\n" + s);
                if (e.english != null && LLMTranslate.prefs(c).getBoolean(ThaiScene.DUAL, false)) {
                    labels.add("Whisper Tiny · 英文实验\n" + e.english);
                    choices.add(e.english);
                }
                show(c, panel(c).setTitle("选择原文重译 · 可保留当前字幕")
                        .setItems(labels.toArray(new String[0]), (d,i) -> run(c, e, false, false, "", choices.get(i)))
                        .setNegativeButton("取消", null));
            });
        });
    }
    private static void recognize(Context c, SubtitleHistory.Entry e, List<String> choices, int ticket) throws Exception {
        short[] pcm = e.clip.read();
        float[] samples = new float[pcm.length];
        for (int i = 0; i < pcm.length; i++) samples[i] = pcm[i] / 32768f;
        float[] audio = AudioCaptureService.prepareSamplesForAsr(samples);
        String hints = "th".equals(e.src) ? NameLexicon.buildHotwords(c) : "";
        OfflineRecognizer recognizer = AudioCaptureService.newRecognizer(c, e.src, true);
        try {
            for (int pass = 0; pass < (hints.isEmpty() ? 1 : 2); pass++) {
                if (ticket != generation) return;
                OfflineStream stream = pass == 0 && !hints.isEmpty() ? recognizer.createStream(hints) : recognizer.createStream();
                try {
                    stream.acceptWaveform(audio, 16000);
                    recognizer.decode(stream);
                    String text = AudioCaptureService.cleanText(recognizer.getResult(stream).getText());
                    if (!text.isEmpty() && !choices.contains(text)) choices.add(text);
                } finally { stream.release(); }
            }
        } finally { recognizer.release(); }
        Log.i("SubtitleReview", "localReview samples=" + pcm.length + " candidates=" + choices.size());
    }
    private static void play(short[] pcm, int ticket) throws Exception {
        AudioTrack track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(2 * pcm.length).build();
        try {
            if (track.write(pcm, 0, pcm.length) != pcm.length) throw new java.io.IOException();
            if (ticket != generation) return;
            track.play();
            long deadline = android.os.SystemClock.elapsedRealtime() + pcm.length / 16 + 1000;
            while (ticket == generation && track.getPlaybackHeadPosition() < pcm.length
                    && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(40);
            Log.i("SubtitleReview", "playedFrames=" + track.getPlaybackHeadPosition());
        } finally { track.release(); }
    }
}
