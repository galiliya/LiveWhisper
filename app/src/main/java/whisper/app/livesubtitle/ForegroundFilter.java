package whisper.app.livesubtitle;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Optional local foreground check. No usage history is stored or sent to the translator. */
final class ForegroundFilter {
    private static final String KEY = "caption_allowed_apps";
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Consumer<Boolean> show;
    private final SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (p, key) -> { if (KEY.equals(key)) restart(); };
    private ScheduledExecutorService worker;
    private int generation;

    ForegroundFilter(Context context, Consumer<Boolean> show) {
        this.context = context;
        this.show = show;
        prefs = LLMTranslate.prefs(context);
        prefs.registerOnSharedPreferenceChangeListener(listener);
        restart();
    }

    private static boolean granted(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(),
                c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    void stop() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        cancel();
    }

    private void cancel() {
        generation++;
        if (worker != null) worker.shutdownNow();
        worker = null;
    }

    private void restart() {
        cancel();
        Set<String> apps = prefs.getStringSet(KEY, Collections.emptySet());
        if (apps.isEmpty()) {
            show.accept(true);
            return;
        }
        show.accept(false);
        int token = generation;
        worker = Executors.newSingleThreadScheduledExecutor();
        worker.scheduleWithFixedDelay(new Runnable() {
            private long since = System.currentTimeMillis() - 60000;
            private String front = "";

            @Override public void run() {
                boolean visible = false;
                try {
                    if (granted(context)) {
                        long now = System.currentTimeMillis();
                        UsageEvents events = context.getSystemService(UsageStatsManager.class)
                                .queryEvents(Math.min(since, now - 2000), now);
                        UsageEvents.Event event = new UsageEvents.Event();
                        while (events != null && events.hasNextEvent()) {
                            events.getNextEvent(event);
                            if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED)
                                front = event.getPackageName();
                            else if (event.getEventType() == UsageEvents.Event.ACTIVITY_PAUSED
                                    && front.equals(event.getPackageName())) front = "";
                        }
                        since = now;
                        visible = events != null && apps.contains(front);
                    } else front = "";
                } catch (RuntimeException ignored) {
                    front = "";
                }
                boolean result = visible;
                main.post(() -> { if (token == generation) show.accept(result); });
            }
        }, 0, 700, TimeUnit.MILLISECONDS);
    }

    static void choose(Activity activity) {
        SharedPreferences p = LLMTranslate.prefs(activity);
        Set<String> selected = new HashSet<>(p.getStringSet(KEY, Collections.emptySet()));
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setNegativeButton("取消", null)
                .setNeutralButton("所有应用", (d, i) -> p.edit().remove(KEY).apply());
        if (!granted(activity)) {
            builder.setTitle("仅在指定应用显示")
                    .setMessage("需开启使用情况访问权限，授权后请返回重选。仅在本机判断前台应用。切换应用会隐藏字幕，录音与翻译继续。小窗可能无法区分。")
                    .setPositiveButton("前往授权", (d, i) -> {
                        try { activity.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                        catch (android.content.ActivityNotFoundException e) {
                            Toast.makeText(activity, "请在系统设置中打开使用情况访问权限", Toast.LENGTH_LONG).show();
                        }
                    }).show();
            return;
        }
        android.content.pm.PackageManager pm = activity.getPackageManager();
        Map<String, String> labels = new HashMap<>();
        for (ResolveInfo app : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            labels.put(app.activityInfo.packageName, app.loadLabel(pm).toString());
        }
        List<String> names = new ArrayList<>(labels.keySet());
        names.sort(Comparator.comparing(labels::get, java.text.Collator.getInstance()));
        selected.retainAll(names);
        String[] rows = new String[names.size()];
        boolean[] checked = new boolean[names.size()];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = labels.get(names.get(i));
            checked[i] = selected.contains(names.get(i));
        }
        builder.setTitle("仅在所选应用显示 · 隐藏时仍翻译")
                .setMultiChoiceItems(rows, checked, (d, i, on) -> {
                    if (on) selected.add(names.get(i)); else selected.remove(names.get(i));
                })
                .setPositiveButton("立即应用", (d, i) -> {
                    p.edit().putStringSet(KEY, selected).apply();
                    Toast.makeText(activity, selected.isEmpty() ? "所有应用显示" :
                            "已选择 " + selected.size() + " 个应用", Toast.LENGTH_SHORT).show();
                }).show();
    }
}
