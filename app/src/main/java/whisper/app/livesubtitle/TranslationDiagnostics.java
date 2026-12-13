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
