package whisper.app.livesubtitle;

import java.net.URL;

/** Request options and per-session counters. Never retain prompts, responses or credentials. */
final class TranslationDiagnostics {
    static boolean officialDeepSeek(URL url) {
        return "https".equalsIgnoreCase(url.getProtocol()) && "api.deepseek.com".equalsIgnoreCase(url.getHost())
                && url.getUserInfo() == null && (url.getPort() == -1 || url.getPort() == 443);
    }

    static String finish(String reason) {
        switch (reason) {
            case "stop": case "length": case "content_filter": case "tool_calls":
            case "insufficient_system_resource": return reason;
            default: return "unknown";
        }
    }

    // Session-local. Count only successive transport failures for the same official profile.
    private String failingProfile;
    private long lastFailure, retryAt;

    synchronized void networkResult(String profile, boolean failed, long now) {
        if (!failed) {
            if (profile.equals(failingProfile)) failingProfile = null;
            return;
        }
        boolean repeated = profile.equals(failingProfile) && now - lastFailure <= 15000;
        if (repeated && now < retryAt) return;
        failingProfile = profile;
        lastFailure = now;
        retryAt = repeated ? now + 10000 : 0;
    }

    synchronized boolean preferBackup(String profile, long now) {
        return profile.equals(failingProfile) && now < retryAt;
    }

    private int completed, backups, failed, responses, empty;

    // Count each subtitle once, including when a provider was skipped during cooldown.
    synchronized String subtitle(int index) {
        completed++;
        if (index > 0) backups++;
        if (index < 0) failed++;
        return "subtitles=" + completed + " backupUsed=" + backups + " noLlmText=" + failed
                + " backupPct=" + percent(backups, completed);
    }

    synchronized String response(boolean hasText) {
        responses++;
        if (!hasText) empty++;
        return "responses=" + responses + " empty=" + empty + " emptyPct=" + percent(empty, responses);
    }

    private static int percent(int n, int total) {
        return (int) Math.round(100.0 * n / total);
    }
}
