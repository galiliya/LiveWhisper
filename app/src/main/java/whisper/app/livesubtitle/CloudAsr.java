package whisper.app.livesubtitle;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Optional cloud ASR (OpenAI-compatible /audio/transcriptions endpoint).
 * Supports Groq Whisper, OpenAI Whisper, or any custom compatible endpoint.
 * Falls back to local Sherpa-ONNX recognizer on disabled / missing key / cooldown / error.
 */
public final class CloudAsr {
    private static final String TAG = "CloudAsr";
    public static final String KEY_ENABLED = "cloud_asr_enabled";
    public static final String KEY_PROVIDER = "cloud_asr_provider";
    public static final String KEY_BASE_URL = "cloud_asr_base_url";
    public static final String KEY_MODEL = "cloud_asr_model";
    public static final String KEY_API_KEY = "cloud_asr_api_key";

    private static final long COOLDOWN_MS = 30_000L;
    private static volatile long cooldownUntil = 0L;

    public static final class AsrPreset {
        public final String id;
        public final String label;
        public final String endpoint;
        public final String defaultModel;

        public AsrPreset(String id, String label, String endpoint, String defaultModel) {
            this.id = id;
            this.label = label;
            this.endpoint = endpoint;
            this.defaultModel = defaultModel;
        }
    }

    public static final List<AsrPreset> PRESETS = Collections.unmodifiableList(Arrays.asList(
            new AsrPreset("groq", "Groq Whisper", "https://api.groq.com/openai/v1/audio/transcriptions", "whisper-large-v3-turbo"),
            new AsrPreset("openai", "OpenAI Whisper", "https://api.openai.com/v1/audio/transcriptions", "whisper-1"),
            new AsrPreset("custom", "自定义 (OpenAI 兼容)", "", "")
    ));

    private CloudAsr() {}

    public static AsrPreset findPreset(String id) {
        if (id != null) {
            for (AsrPreset p : PRESETS) {
                if (p.id.equals(id)) return p;
            }
        }
        return PRESETS.get(0);
    }

    public static int findPresetIndex(String id) {
        if (id != null) {
            for (int i = 0; i < PRESETS.size(); i++) {
                if (PRESETS.get(i).id.equals(id)) return i;
            }
        }
        return 0;
    }

    public static String resolveEndpoint(Context c) {
        SharedPreferences p = LLMTranslate.prefs(c);
        String prov = p.getString(KEY_PROVIDER, "groq");
        if (!"custom".equals(prov)) {
            return findPreset(prov).endpoint;
        }
        String raw = p.getString(KEY_BASE_URL, "").trim();
        if (raw.isEmpty()) return "";
        if (raw.endsWith("/audio/transcriptions")) return raw;
        return raw.replaceAll("/+$", "") + "/audio/transcriptions";
    }

    public static String resolveModel(Context c) {
        SharedPreferences p = LLMTranslate.prefs(c);
        String prov = p.getString(KEY_PROVIDER, "groq");
        String model = p.getString(KEY_MODEL, "").trim();
        return model.isEmpty() ? findPreset(prov).defaultModel : model;
    }

    public static String resolveApiKey(Context c) {
        SharedPreferences p = LLMTranslate.prefs(c);
        String key = p.getString(KEY_API_KEY, "").trim();
        if (!key.isEmpty()) return key;
        String prov = p.getString(KEY_PROVIDER, "groq");
        for (LLMTranslate.Profile prof : LLMTranslate.loadProfiles(c)) {
            if (prov.equals(prof.provider) && !prof.apiKey.isEmpty()) {
                return prof.apiKey;
            }
            if ("groq".equals(prov) && prof.baseUrl.toLowerCase(Locale.ROOT).contains("api.groq.com") && !prof.apiKey.isEmpty()) {
                return prof.apiKey;
            }
            if ("openai".equals(prov) && prof.baseUrl.toLowerCase(Locale.ROOT).contains("api.openai.com") && !prof.apiKey.isEmpty()) {
                return prof.apiKey;
            }
        }
        return "";
    }

    public static boolean isEnabled(Context c) {
        SharedPreferences p = LLMTranslate.prefs(c);
        return p.getBoolean(KEY_ENABLED, false)
                && !resolveEndpoint(c).isEmpty()
                && !resolveModel(c).isEmpty()
                && !resolveApiKey(c).isEmpty();
    }

    public static void resetCooldown() {
        cooldownUntil = 0L;
    }

    public static String transcribeSync(Context c, float[] samples, String lang) {
        if (samples == null || samples.length < 3200) return null; // < 0.2s
        if (System.currentTimeMillis() < cooldownUntil) return null;

        String endpoint = resolveEndpoint(c);
        String model = resolveModel(c);
        String apiKey = resolveApiKey(c);
        if (endpoint.isEmpty() || model.isEmpty() || apiKey.isEmpty()) return null;

        HttpURLConnection conn = null;
        long t0 = System.currentTimeMillis();
        try {
            byte[] wav = encodeWav16kMono(samples);
            String boundary = "----WhispersBoundary" + System.nanoTime();
            ByteArrayOutputStream body = new ByteArrayOutputStream(wav.length + 1024);

            writeFormField(body, boundary, "model", model);
            if (lang != null && !lang.isEmpty()) {
                writeFormField(body, boundary, "language", lang);
            }
            writeFormField(body, boundary, "response_format", "json");
            writeFormField(body, boundary, "temperature", "0");
            writeFormFile(body, boundary, "file", "speech.wav", "audio/wav", wav);
            body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

            conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(1200);
            conn.setReadTimeout(2200);
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            byte[] payload = body.toByteArray();
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int code = conn.getResponseCode();
            String raw = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            long elapsed = System.currentTimeMillis() - t0;
            if (code != 200) {
                Log.w(TAG, "Cloud ASR HTTP " + code + " (" + elapsed + "ms)");
                if (code == 429 || code == 402 || code == 403) {
                    cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS;
                }
                return null;
            }

            JSONObject json = new JSONObject(raw);
            String text = json.optString("text", "").trim();
            Log.i(TAG, "Cloud ASR [" + model + "] OK (" + elapsed + "ms)");
            return text.isEmpty() ? null : text;
        } catch (Exception e) {
            cooldownUntil = System.currentTimeMillis() + COOLDOWN_MS;
            Log.w(TAG, "Cloud ASR failed: " + e.getClass().getSimpleName());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void writeFormField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
        String part = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n";
        out.write(part.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeFormFile(ByteArrayOutputStream out, String boundary, String name,
                                      String filename, String mime, byte[] data) throws Exception {
        String header = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + mime + "\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] encodeWav16kMono(float[] samples) {
        int sampleRate = 16000;
        int dataSize = samples.length * 2;
        byte[] wav = new byte[44 + dataSize];

        wav[0] = 'R'; wav[1] = 'I'; wav[2] = 'F'; wav[3] = 'F';
        writeIntLE(wav, 4, 36 + dataSize);
        wav[8] = 'W'; wav[9] = 'A'; wav[10] = 'V'; wav[11] = 'E';
        wav[12] = 'f'; wav[13] = 'm'; wav[14] = 't'; wav[15] = ' ';
        writeIntLE(wav, 16, 16);
        writeShortLE(wav, 20, (short) 1);
        writeShortLE(wav, 22, (short) 1);
        writeIntLE(wav, 24, sampleRate);
        writeIntLE(wav, 28, sampleRate * 2);
        writeShortLE(wav, 32, (short) 2);
        writeShortLE(wav, 34, (short) 16);
        wav[36] = 'd'; wav[37] = 'a'; wav[38] = 't'; wav[39] = 'a';
        writeIntLE(wav, 40, dataSize);

        int idx = 44;
        for (float s : samples) {
            float clamped = Math.max(-1.0f, Math.min(1.0f, s));
            short pcm = (short) Math.round(clamped * 32767.0f);
            wav[idx++] = (byte) (pcm & 0xFF);
            wav[idx++] = (byte) ((pcm >> 8) & 0xFF);
        }
        return wav;
    }

    private static void writeIntLE(byte[] buf, int offset, int v) {
        buf[offset] = (byte) (v & 0xFF);
        buf[offset + 1] = (byte) ((v >> 8) & 0xFF);
        buf[offset + 2] = (byte) ((v >> 16) & 0xFF);
        buf[offset + 3] = (byte) ((v >> 24) & 0xFF);
    }

    private static void writeShortLE(byte[] buf, int offset, short v) {
        buf[offset] = (byte) (v & 0xFF);
        buf[offset + 1] = (byte) ((v >> 8) & 0xFF);
    }

    private static String readStream(InputStream is) {
        if (is == null) return "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
