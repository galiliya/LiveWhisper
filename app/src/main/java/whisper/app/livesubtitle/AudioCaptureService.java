package whisper.app.livesubtitle;

import static com.k2fsa.sherpa.onnx.VadKt.getVadModelConfig;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.FeatureConfigKt;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizerKt;
import com.k2fsa.sherpa.onnx.OfflineRecognizerResult;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.SpeechSegment;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;

import org.apache.http.HttpResponse;
import org.apache.http.StatusLine;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.DefaultHttpClient;
import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import android.os.SystemClock;
import android.media.AudioAttributes;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.content.Context;

public class AudioCaptureService extends Service {
    private static final String TAG = "SherpaWhisperCapture";
    private AudioRecord audioRecord;
    private MediaProjection mediaProjection;
    private MediaProjection.Callback mediaProjectionCallback;
    private volatile boolean capturePrepared = false;
    private volatile boolean startPending = false;
    private Thread recordingThread;
    private static final int sampleRate = 16000;
    private ExecutorService initializationExecutor;
    private volatile ExecutorService recognitionExecutor;
    private volatile int previewEpoch;
    private volatile long activeStart = -1;
    private boolean retiringWorker;
    private final LiveSpeech liveSpeech = new LiveSpeech();
    private volatile long skipCloudUntil;
    private static final String DROP = "drop=";
    private ExecutorService translationExecutor;
    private volatile boolean serviceStopping = false;
    private OfflineRecognizer offlineRecognizer;
    private final int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
    private final int channelConfig = AudioFormat.CHANNEL_IN_MONO;
    //private final int audioSource = MediaRecorder.AudioSource.MIC;
    private Vad vad;
    private final Handler main = new Handler(Looper.getMainLooper());
    private long captureSession;
    private String pendingPrefix;
    private ReviewAudio.Clip prefixClip;
    private volatile long latestOnset = -1;
    private long prefixEnd, prefixDetected, prefixGap, lastSpeechEnd = -1;
    private final Runnable flushPrefix = () -> {
        if (pendingPrefix != null) {
            String text = pendingPrefix;
            pendingPrefix = null;
            dispatch(text, prefixDetected, prefixGap, prefixClip, CompletableFuture.completedFuture(""), -1);
        }
    };
    private long previousEnd = -1;
    //private String lastVoiceString = "";
    //private String TRANSLATION_TEXT.STRING = "";

    public static final String EXTRA_RESULT_CODE = "whisper.app.livesubtitle.MEDIA_PROJECTION_RESULT_CODE";
    public static final String EXTRA_RESULT_DATA = "whisper.app.livesubtitle.MEDIA_PROJECTION_RESULT_DATA";
    public static final String ACTION_PREPARE_CAPTURE = "whisper.app.livesubtitle.ACTION_PREPARE_CAPTURE";
    public static final String ACTION_START_CAPTURE = "whisper.app.livesubtitle.ACTION_START_CAPTURE";
    public static final String ACTION_STOP_CAPTURE = "whisper.app.livesubtitle.ACTION_STOP_CAPTURE";
    public static final String ACTION_LANGUAGE_CHANGED = "whisper.app.livesubtitle.ACTION_LANGUAGE_CHANGED";
    private static final String CAPTURE_CHANNEL_ID = "audio_playback_capture";

    @Override
    public void onCreate() {
        super.onCreate();

        translationExecutor = Executors.newFixedThreadPool(2);

        RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
        if (MainActivity.textview_recognizing != null) MainActivity.textview_recognizing.setText(RECOGNIZING_STATUS.STRING);
        MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
        if (MainActivity.textview_overlaying != null) MainActivity.textview_overlaying.setText(MIC_BUTTON_STATUS.STRING);
        // =========================================================
        // ENDPOINT TEST
        // =========================================================
        GOOGLE_TRANSLATE_ENDPOINT.CONFIG = 0;
        testGoogleTranslateEndpoints();

        serviceStopping = false;
        initializationExecutor = Executors.newSingleThreadExecutor();
        initializationExecutor.execute(() -> {
            if (serviceStopping) return;
            Log.i(TAG, "Start to initialize model");
            initVadModel();
            Log.i(TAG, "Finished initializing model");
            if (serviceStopping) return;
            Log.i(TAG, "Start to initialize non-streaming recognizer");

            initOfflineRecognizer();

            Log.i(TAG, "Finished initializing non-streaming recognizer");
            if (serviceStopping) return;
            Log.i(TAG, "VAD and Whisper initialization completed");
        });

    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            return START_NOT_STICKY;
        }

        String action = intent.getAction();

        if (ACTION_PREPARE_CAPTURE.equals(action)) {
            preparePlaybackCapture(intent);

        } else if (ACTION_START_CAPTURE.equals(action)) {
            startAudioCapture();

        } else if (ACTION_STOP_CAPTURE.equals(action)) {
            stopAudioCapture();

        } else if (ACTION_LANGUAGE_CHANGED.equals(action)) {
            restartRecognitionForLanguageChange();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "onDestroy");

        serviceStopping = true;
        previewEpoch++;
        create_overlay_translation_text.clearPreview();
        RECOGNIZING_STATUS.IS_RECOGNIZING = false;

        // =========================================================
        // STOP AUDIO RECORD
        // =========================================================
        if (audioRecord != null) {
            try {
                if (audioRecord.getRecordingState()
                        == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop();
                }
            } catch (IllegalStateException e) {
                Log.w(TAG, "AudioRecord.stop() failed", e);
            }

            audioRecord.release();
            audioRecord = null;
        }

        // =========================================================
        // STOP RECORDING THREAD
        // =========================================================
        if (recordingThread != null) {
            recordingThread.interrupt();

            try {
                recordingThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            recordingThread = null;
        }

        // =========================================================
        // Drain queued segments off the UI thread. Release native models only after their last user.
        main.removeCallbacks(flushPrefix);
        flushPrefix.run();
        ExecutorService worker = recognitionExecutor;
        if (worker != null) worker.shutdown();
        initializationExecutor.shutdown();
        new Thread(() -> {
            try {
                awaitShutdown(initializationExecutor);
                if (worker != null) awaitShutdown(worker);
                if (vad != null) vad.release();
                if (offlineRecognizer != null) offlineRecognizer.release();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                main.postDelayed(() -> translationExecutor.shutdown(), 15000);
            }
        }, "subtitle-drain").start();

        if (mediaProjection != null) {
            try {
                if (mediaProjectionCallback != null) {
                    mediaProjection.unregisterCallback(
                            mediaProjectionCallback
                    );
                }
            } catch (Exception ignored) {
            }

            try {
                mediaProjection.stop();
            } catch (Exception ignored) {
            }

            mediaProjection = null;
            mediaProjectionCallback = null;
        }

        super.onDestroy();
    }

    private static void awaitShutdown(ExecutorService pool) throws InterruptedException {
        while (!pool.awaitTermination(8, java.util.concurrent.TimeUnit.SECONDS)) pool.shutdownNow();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private void initOfflineRecognizer() {
        offlineRecognizer = newRecognizer(this, LANGUAGE.SRC, false);
    }

    static OfflineRecognizer newRecognizer(Context context, String language, boolean review) {
        // Please change getOfflineModelConfig() to add new models
        // See https://k2-fsa.github.io/sherpa/onnx/pretrained_models/index.html
        // for a list of available models

        // Thai uses the Pathumma Thai-specific RNNT model; other languages use Whisper base.
        int asrModelType = Objects.equals(language, "th") ? 200 : 100;
        String asrRuleFsts = null;
        Log.i(TAG, "Select model type " + asrModelType + " for ASR");

        FeatureConfig featConfig = FeatureConfigKt.getFeatureConfig(sampleRate, 80);

        OfflineModelConfig modelConfig =
                OfflineRecognizerKt.getOfflineModelConfig(
                        asrModelType,
                        language
                );

        OfflineRecognizerConfig config = new OfflineRecognizerConfig();
        config.setFeatConfig(featConfig);
        if (modelConfig != null) {
            if (review) modelConfig.setNumThreads(1);
            else if (asrModelType == 200) modelConfig.setNumThreads(3);
            config.setModelConfig(modelConfig);
        }
        if (asrModelType == 200) {
            config.setDecodingMethod("modified_beam_search");
            config.setMaxActivePaths(4);
            config.setHotwordsScore(1.5f);
        }

        if (asrRuleFsts != null) {
            config.setRuleFsts(asrRuleFsts);
        }

        return new OfflineRecognizer(context.getAssets(), config);
    }

    private void initVadModel() {
        int type = 0;
        Log.i(TAG, "Select VAD model type " + type);
        VadModelConfig config = getVadModelConfig(type);
        if (config != null) {
            if ("th".equals(LANGUAGE.SRC)) {
                // Zipformer only. Keep the Whisper defaults when changing languages.
                boolean cloud = CloudAsr.isEnabled(getApplicationContext());
                // Preserve short pauses inside names and clauses. SpeechLimit still caps continuous speech.
                config.getSileroVadModelConfig().setMinSilenceDuration(0.45f);
                config.getSileroVadModelConfig().setMinSpeechDuration(0.28f);
                config.getSileroVadModelConfig().setMaxSpeechDuration(cloud ? 6.0f : 4.8f);
            }
            this.vad = new Vad(getAssets(), config);
        }
    }

    private void testGoogleTranslateEndpoints() {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            boolean SELECT_ENDPOINT_1 = false;
            boolean SELECT_ENDPOINT_2 = false;
            HttpClient httpClient = null;
            // =========================================================
            // TEST ENDPOINT 1
            // https://clients5.google.com/translate_a/t
            // =========================================================
            try {
                String testSentence = URLEncoder.encode("Hello", "UTF-8");
                String url =
                        "https://clients5.google.com/translate_a/t" +
                                "?client=dict-chrome-ex" +
                                "&sl=en" +
                                "&tl=id" +
                                "&q=" + testSentence;
                Log.d("testGoogleTranslate", "Testing endpoint 1: " + url);
                httpClient = new DefaultHttpClient();
                HttpGet httpget = new HttpGet(url);
                httpget.setHeader(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                                "AppleWebKit/537.36 (KHTML, like Gecko) " +
                                "Chrome/139.0.0.0 Safari/537.36"
                );
                HttpResponse response = httpClient.execute(httpget);
                StatusLine statusLine = response.getStatusLine();
                Log.d("testGoogleTranslate", "Endpoint 1 status code: " + statusLine.getStatusCode());
                if (statusLine.getStatusCode() == 200) {
                    if (response.getEntity() != null) {
                        ByteArrayOutputStream output = new ByteArrayOutputStream();
                        response.getEntity().writeTo(output);
                        String responseString = output.toString("UTF-8");
                        output.close();
                        Log.d("testGoogleTranslate", "Endpoint 1 response: " + responseString);
                        JSONArray jsonArray = new JSONArray(responseString);
                        if (jsonArray.length() > 0) {
                            SELECT_ENDPOINT_1 = true;
                        }
                    }
                }

            } catch (Exception e) {
                Log.e("testGoogleTranslate", "Endpoint 1 FAILED",e);

            } finally {
                if (httpClient != null) {
                    httpClient.getConnectionManager().shutdown();
                }
            }

            // =========================================================
            // TEST ENDPOINT 2
            // https://translate.googleapis.com/translate_a/single
            // =========================================================
            try {
                String testSentence = URLEncoder.encode("Hello", "UTF-8");
                String url =
                        "https://translate.googleapis.com/translate_a/" +
                                "single?client=gtx" +
                                "&sl=en" +
                                "&tl=id" +
                                "&dt=t" +
                                "&q=" + testSentence;
                Log.d("testGoogleTranslate", "Testing endpoint 2: " + url);
                httpClient = new DefaultHttpClient();
                HttpGet httpget = new HttpGet(url);
                HttpResponse response = httpClient.execute(httpget);
                StatusLine statusLine = response.getStatusLine();
                Log.d("testGoogleTranslate", "Endpoint 2 status code: " + statusLine.getStatusCode());

                if (statusLine.getStatusCode() == 200) {
                    if (response.getEntity() != null) {
                        ByteArrayOutputStream output = new ByteArrayOutputStream();
                        response.getEntity().writeTo(output);
                        String responseString = output.toString("UTF-8");
                        output.close();
                        Log.d("testGoogleTranslate", "Endpoint 2 response: " +responseString);
                        JSONArray jsonArray = new JSONArray(responseString);
                        if (jsonArray.length() > 0) {
                            SELECT_ENDPOINT_2 = true;
                        }
                    }
                }

            } catch (Exception e) {
                Log.e("testGoogleTranslate", "Endpoint 2 FAILED", e);

            } finally {
                if (httpClient != null) {
                    httpClient.getConnectionManager().shutdown();
                }
            }

            // =========================================================
            // If endpoint 1 success,choose endpoint 1
            // =========================================================
            if (SELECT_ENDPOINT_1) {
                GOOGLE_TRANSLATE_ENDPOINT.CONFIG = 1;
                Log.d("testGoogleTranslate", "SELECTED ENDPOINT = 1");
                executor.shutdown();
                return;
            }

            // =========================================================
            // CHOOSE FINAL ENDPOINT
            // =========================================================
            if (SELECT_ENDPOINT_2) {
                GOOGLE_TRANSLATE_ENDPOINT.CONFIG = 2;
                Log.d("testGoogleTranslate", "SELECTED ENDPOINT = 2");
            } else {
                GOOGLE_TRANSLATE_ENDPOINT.CONFIG = -1;
                Log.e("testGoogleTranslate", "BOTH GOOGLE TRANSLATE ENDPOINTS FAILED");
            }
            executor.shutdown();
        });
    }

    private static boolean isChineseDst() {
        String d = LANGUAGE.DST;
        return d == null || d.isEmpty() || d.toLowerCase().startsWith("zh");
    }

    private void applyTranslation(long subtitleId, String displaySource, String contextSource, String translation) {
        if (translation == null || translation.trim().isEmpty()) {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
            return;
        }
        if (isChineseDst()) {
            translation = NameLexicon.fixDisplay(getApplicationContext(), translation);
            if (translation != null) {
                // Google inserts spaces around Latin words and digits; tighten mixed Chinese text.
                translation = translation.replaceAll("(?<=[\\u4E00-\\u9FFF])\\s+(?=[A-Za-z0-9])", "");
                translation = translation.replaceAll("(?<=[A-Za-z0-9])\\s+(?=[\\u4E00-\\u9FFF])", "");
            }
        }
        if (!create_overlay_translation_text.current(captureSession)) return;

        TRANSLATION_TEXT.STRING = translation;
        if (translation != null && !translation.isEmpty()) {
            create_overlay_translation_text.updateSubtitle(subtitleId, displaySource, translation);
        } else {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
        }
    }

    private void translateWithGoogle(long subtitleId, String displaySource, String sentence) {
        if (GOOGLE_TRANSLATE_ENDPOINT.CONFIG == 0) {
            Log.d("testGoogleTranslate", "Waiting for endpoint test...");
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
            return;
        }
        final TextMask.Masked masked = TextMask.mask(sentence);
        if (GOOGLE_TRANSLATE_ENDPOINT.CONFIG == 1) {
            FullGoogleTranslate1(subtitleId, masked, displaySource, LANGUAGE.SRC, LANGUAGE.DST);
        } else if (GOOGLE_TRANSLATE_ENDPOINT.CONFIG == 2) {
            FullGoogleTranslate2(subtitleId, masked, displaySource, LANGUAGE.SRC, LANGUAGE.DST);
        } else {
            Log.e("testGoogleTranslate", "No working Google Translate endpoint");
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
        }
    }

    private void FullGoogleTranslate1(long subtitleId, TextMask.Masked maskedSentence, String displaySource, String SRC, String DST) {
        if (translationExecutor == null || translationExecutor.isShutdown()) {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
            return;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        AtomicReference<String> TRANSLATION = new AtomicReference<>("");

        String SENTENCE;
        try {
            SENTENCE = URLEncoder.encode(maskedSentence.text, "utf-8");
        } catch (UnsupportedEncodingException e) {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
            return;
        }

        String finalSENTENCE = SENTENCE;

        translationExecutor.execute(() -> {
            HttpClient httpClient = null;
            try {
                String url = "https://clients5.google.com/translate_a/t";
                String params =
                        "?client=dict-chrome-ex"
                                + "&sl=" + SRC
                                + "&tl=" + DST
                                + "&q=" + finalSENTENCE;

                httpClient = new DefaultHttpClient();
                HttpGet httpget = new HttpGet(url + params);
                httpget.setHeader(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                                "AppleWebKit/537.36 (KHTML, like Gecko) " +
                                "Chrome/139.0.0.0 Safari/537.36"
                );
                HttpResponse response = httpClient.execute(httpget);
                StatusLine statusLine = response.getStatusLine();

                if (statusLine.getStatusCode() == 200) {
                    ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                    response.getEntity().writeTo(byteArrayOutputStream);
                    String responseString = byteArrayOutputStream.toString("UTF-8");
                    byteArrayOutputStream.close();
                    //Log.d("FullGoogleTranslate1", "Response: " + responseString);
                    JSONArray jsonArray = new JSONArray(responseString);
                    for (int i = 0; i < jsonArray.length(); i++) {
                        if (!jsonArray.isNull(i)) {
                            JSONArray detected = jsonArray.optJSONArray(i);
                            String translated = detected == null ? jsonArray.optString(i, "") : detected.optString(0, "");
                            TRANSLATION.set(TRANSLATION.get() + translated);
                        }
                    }
                    //Log.d("FullGoogleTranslate1", "TRANSLATION: " + TRANSLATION.get());

                } else {
                    //Log.e("FullGoogleTranslate1", "HTTP " + statusLine.getStatusCode() + ": " + statusLine.getReasonPhrase());
                    if (response.getEntity() != null) {
                        response.getEntity().getContent().close();
                    }
                    throw new IOException("http " + statusLine.getStatusCode() + ": " + statusLine.getReasonPhrase());
                }

            } catch (Exception e) {
                Log.e("FullGoogleTranslate1", "Translation error", e);

            } finally {
                if (httpClient != null) {
                    httpClient.getConnectionManager().shutdown();
                }
            }

            handler.post(() -> applyTranslation(subtitleId, displaySource,
                    maskedSentence.restore(maskedSentence.text),
                    maskedSentence.restore(TRANSLATION.get())));
        });
    }

    private String FullGoogleTranslate2(long subtitleId, TextMask.Masked maskedSentence, String displaySource, String SRC, String DST) {
        final String contextSource = maskedSentence.restore(maskedSentence.text);
        if (translationExecutor == null || translationExecutor.isShutdown()) {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
            return "";
        }
        Handler handler = new Handler(Looper.getMainLooper());
        AtomicReference<String> TRANSLATION = new AtomicReference<>("");
        String SENTENCE;
        try {
            SENTENCE = URLEncoder.encode(maskedSentence.text, "utf-8");
        } catch (UnsupportedEncodingException e) {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
            return "";
        }
        String finalSENTENCE = SENTENCE;
        if (finalSENTENCE != null) {
            translationExecutor.execute(() -> {
                HttpClient httpClient;
                try {
                    String url = "https://translate.googleapis.com/translate_a/";
                    String params = "single?client=gtx&sl=" + SRC + "&tl=" + DST + "&dt=t&q=" + finalSENTENCE;
                    httpClient = new DefaultHttpClient();
                    HttpResponse response = httpClient.execute(new HttpGet(url + params));
                    ByteArrayOutputStream byteArrayOutputStream;
                    StatusLine statusLine = response.getStatusLine();
                    JSONArray jsonArray;
                    if (statusLine.getStatusCode() == 200) {
                        byteArrayOutputStream = new ByteArrayOutputStream();
                        response.getEntity().writeTo(byteArrayOutputStream);
                        String stringOfByteArrayOutputStream = byteArrayOutputStream.toString();
                        try {
                            jsonArray = new JSONArray(Objects.requireNonNull(stringOfByteArrayOutputStream)).getJSONArray(0);
                            //Log.d("FullGoogleTranslate2", "jsonArray = " + jsonArray);
                            int length = jsonArray.length();
                            for (int i = 0; i < length; i++) {
                                TRANSLATION.set(TRANSLATION + new JSONArray(Objects.requireNonNull(stringOfByteArrayOutputStream)).getJSONArray(0).getJSONArray(i).get(0).toString());
                            }
                        }
                        catch(Exception e) {
                            //Log.e("FullGoogleTranslate2", e.getMessage());
                            e.printStackTrace();
                        }
                    } else {
                        response.getEntity().getContent().close();
                        httpClient.getConnectionManager().shutdown();
                        throw new IOException(statusLine.getReasonPhrase());
                    }
                    byteArrayOutputStream.close();
                    httpClient.getConnectionManager().shutdown();
                }

                catch (Exception e) {
                    Log.e("FullGoogleTranslate2", e.getMessage());
                    e.printStackTrace();
                }

                handler.post(() -> applyTranslation(subtitleId, displaySource, contextSource,
                        maskedSentence.restore(TRANSLATION.get())));
            });
        }
        else {
            create_overlay_translation_text.markSubtitleFailed(subtitleId);
        }
        return TRANSLATION.toString();
    }

    private void processSamples(ExecutorService worker, ReviewAudio.Range range) {
        Log.i(TAG, "processing samples");

        int bufferSize = 512;
        short[] buffer = new short[bufferSize];
        AudioRecord record = audioRecord;

        if (record == null) {
            Log.e(TAG, "AudioRecord is null");
            return;
        }

        SpeechJoiner.SpeechLimit limit = "th".equals(LANGUAGE.SRC) ? new SpeechJoiner.SpeechLimit() : null;
        SpeechWindow window = limit != null && !CloudAsr.isEnabled(getApplicationContext()) ? new SpeechWindow() : null;
        boolean previews = window != null && LLMTranslate.isSimplifiedChinese(LANGUAGE.DST)
                && LLMTranslate.isEnabled(this) && LLMTranslate.prefs(this).getBoolean(LiveSpeech.PREVIEW, false);
        int activeSamples = 0, pass = 0;
        java.util.concurrent.atomic.AtomicReference<String> first = new java.util.concurrent.atomic.AtomicReference<>("");
        long vadOffset = 0;
        long totalSamples = 0;
        while (!Thread.currentThread().isInterrupted() && RECOGNIZING_STATUS.IS_RECOGNIZING && !serviceStopping) {
            int ret = record.read(buffer, 0, buffer.length);

            if (ret <= 0) {
                continue;
            }

            float[] samples = new float[ret];

            for (int i = 0; i < ret; i++) {
                samples[i] = buffer[i] / 32768.0f;
            }

            if (range != null) range.append(buffer, ret);
            totalSamples += ret;
            if (window != null) window.append(samples);
            vad.acceptWaveform(samples);
            boolean forced = limit != null && limit.shouldFlush(vad.isSpeechDetected(), !vad.empty(), ret, sampleRate);
            if (forced) {
                vad.flush();
                Log.i(TAG, "continuousSpeechFlush");
            }
            int segmentEpoch = previewEpoch;
            if (forced || !vad.empty() || !vad.isSpeechDetected()) {
                if (activeSamples > 0) {
                    previewEpoch++;
                }
                if (previews && pass > 0) first = new java.util.concurrent.atomic.AtomicReference<>("");
                activeSamples = pass = 0;
                activeStart = -1;
            } else {
                if (activeSamples == 0) activeStart = totalSamples - ret;
                activeSamples += ret;
                if (previews && pass < 2 && activeSamples >= (pass == 0 ? 25600 : 38400)) {
                    java.util.concurrent.ThreadPoolExecutor pool = (java.util.concurrent.ThreadPoolExecutor) worker;
                    if (pool.getActiveCount() == 0 && pool.getQueue().isEmpty()) {
                        queuePreview(pool, window.recent(activeSamples + 4096), first, pass++, previewEpoch);
                    } else pass = 2;
                }
            }
            drainSegments(worker, totalSamples, vadOffset, window, range, forced, segmentEpoch);
            if (forced) {
                // Flush drains the native buffer but does not clear Silero's active speech state.
                vad.reset();
                vadOffset = totalSamples;
            }
        }
        if ((serviceStopping || !RECOGNIZING_STATUS.IS_RECOGNIZING) && !worker.isShutdown()) {
            vad.flush();
            drainSegments(worker, totalSamples, vadOffset, window, range, false, -1);
        }
        Log.i(TAG, "processSamples finished");
    }

    private void queuePreview(ExecutorService worker, float[] pcm,
            java.util.concurrent.atomic.AtomicReference<String> first, int pass, int epoch) {
        java.util.function.BooleanSupplier active = () -> previewEpoch == epoch && recognitionExecutor == worker
                && !serviceStopping && RECOGNIZING_STATUS.IS_RECOGNIZING && LiveSession.current(captureSession);
        try {
            worker.execute(() -> {
                if (!active.getAsBoolean() || (pass == 1 && first.get().isEmpty())) return;
                try {
                    OfflineRecognizerResult decoded = decodeLocal(pcm);
                    if (decoded == null || !active.getAsBoolean()) return;
                    String text = cleanText(decoded.getText());
                    if (pass == 0) first.set(text);
                    else {
                        String prefix = LiveSpeech.stable(first.get(), text);
                        Log.i(TAG, "previewStable=" + !prefix.isEmpty());
                        if (!prefix.isEmpty()) LLMTranslate.preview(this, prefix, active, result -> {
                            Log.i(TAG, "previewShown");
                            create_overlay_translation_text.preview(epoch, result);
                        });
                    }
                } catch (RuntimeException ignored) { Log.w(TAG, "previewSkipped"); }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) { }
    }

    private void drainSegments(ExecutorService worker, long totalSamples, long vadOffset, SpeechWindow window, ReviewAudio.Range range, boolean forced, int epoch) {
        while (!vad.empty() && !worker.isShutdown()) {
            SpeechSegment segment = vad.front();
            vad.pop();
            int previewId = vad.empty() ? epoch : -1;
            String language = String.valueOf(LANGUAGE.SRC);
            long queued = SystemClock.elapsedRealtime();
            long onset = vadOffset + segment.getStart();
            latestOnset = onset;
            long end = onset + segment.getSamples().length;
            ReviewAudio.Clip clip = range == null ? null : range.clip(onset, end);
            float[] audio = window == null ? segment.getSamples() : window.extend(onset, segment.getSamples());
            float[] continuation = window == null ? null : window.continuation(onset, forced && vad.empty());
            long tailMs = Math.max(0, totalSamples - end) * 1000 / sampleRate;
            try {
                worker.execute(() -> {
                    try {
                        long start = SystemClock.elapsedRealtime();
                        if (!LiveSession.current(captureSession) || !language.equals(LANGUAGE.SRC)) return;
                        if (start - queued + tailMs > LiveSpeech.MAX_AGE) {
                            Log.w(TAG, DROP + "asrExpired");
                            return;
                        }
                        String text = cleanText(runSecondPass(segment.getSamples(), audio, start - queued)).trim();
                        Log.i(TAG, "audioMs=" + segment.getSamples().length * 1000L / sampleRate + " tailMs=" + tailMs
                                + " asrQueueMs=" + (start - queued) + " asrMs=" + (SystemClock.elapsedRealtime() - start));
                        if (text.isEmpty() || shouldSkipNoiseOrDuplicate(text, onset, end)) return;
                        boolean turn = "th".equals(LANGUAGE.SRC) && liveSpeech.turn(segment.getSamples(),
                                previousEnd < 0 ? -1 : (onset - previousEnd) / 16);
                        previousEnd = end;
                        if (turn) Log.i(TAG, "possibleTurn=true");
                        long ready = SystemClock.elapsedRealtime();
                        CompletableFuture<String> candidate = new CompletableFuture<>();
                        // All completions run on main. Post the original before any optional native work.
                        main.post(() -> {
                            if ((recognitionExecutor == worker || serviceStopping) && language.equals(LANGUAGE.SRC)) {
                                acceptText(text, onset, end, queued - tailMs, clip, candidate, ready, turn, previewId);
                            }
                        });
                        String alternative = turn ? "" : retryThai(text, audio, segment.getSamples(), continuation,
                                onset, start, start - queued);
                        main.post(() -> candidate.complete(ThaiCandidate.remaining(ready,
                                SystemClock.elapsedRealtime()) > 0 ? alternative : ""));
                    } catch (Exception e) {
                        Log.e(TAG, "Final recognition error", e);
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException stopped) {
                return;
            }
        }
    }

    private void acceptText(String text, long start, long end, long detected, ReviewAudio.Clip clip,
                            CompletableFuture<String> pending, long ready, boolean turn, int previewId) {
        if (!create_overlay_translation_text.current(captureSession)) return;
        if (!pending.isDone()) main.postDelayed(() -> pending.complete(""),
                ThaiCandidate.remaining(ready, SystemClock.elapsedRealtime()));
        CompletableFuture<String> candidate = pending;
        main.removeCallbacks(flushPrefix);
        long gap = lastSpeechEnd < 0 ? -1 : (start - lastSpeechEnd) * 1000 / sampleRate;
        lastSpeechEnd = end;
        if (turn) gap = -1;
        boolean joined = false;
        if (pendingPrefix != null) {
            if (!turn && SpeechJoiner.canJoin(text, (start - prefixEnd) * 1000 / sampleRate)) {
                String prefix = pendingPrefix;
                candidate = candidate.thenApply(alt -> alt.isEmpty() ? "" : prefix + " " + alt);
                text = pendingPrefix + " " + text;
                gap = prefixGap;
                clip = prefixClip == null || clip == null || prefixClip.store != clip.store ? null
                        : new ReviewAudio.Clip(clip.store, prefixClip.start, clip.end, prefixClip.onset, clip.offset);
                joined = true;
                Log.i(TAG, "joinedPrefix");
                pendingPrefix = null;
            } else flushPrefix.run();
        }
        int delay = SpeechJoiner.delay(text, LANGUAGE.SRC);
        if (!joined && !serviceStopping && !retiringWorker && delay > 0 && !create_overlay_translation_text.hasPreview(previewId)) {
            pendingPrefix = text;
            prefixClip = clip;
            prefixEnd = end;
            prefixGap = gap;
            prefixDetected = detected;
            // Allow a short grace period only when the next adjacent clip is already decoding.
            main.postDelayed(() -> {
                if (pendingPrefix == null || prefixEnd != end || prefixDetected != detected) return;
                long next = latestOnset;
                long active = activeStart;
                if ((active >= end && active - end <= sampleRate) ||
                        (next >= end && next - end <= sampleRate * 650 / 1000))
                    main.postDelayed(flushPrefix, 1350 - delay);
                else flushPrefix.run();
            }, delay);
        } else dispatch(text, detected, gap, clip, candidate, previewId);
    }

    private void dispatch(String raw, long detected, long gap, ReviewAudio.Clip clip, CompletableFuture<String> candidate, int previewId) {
        if (!create_overlay_translation_text.current(captureSession)) return;
        String display = raw.substring(0, 1).toUpperCase() + raw.substring(1);
        if (!serviceStopping) {
            VOICE_TEXT.STRING = display;
            if (MainActivity.voice_text != null) {
                MainActivity.voice_text.setText(display);
                MainActivity.voice_text.setSelection(MainActivity.voice_text.getText().length());
            }
            if (MainActivity.full_voice_text != null) {
                MainActivity.full_voice_text.append("\n" + display);
                MainActivity.full_voice_text.setGravity(Gravity.BOTTOM);
            }
        }
        long id = create_overlay_translation_text.createPendingSubtitle(captureSession, display, clip, previewId);
        String sentence = isChineseDst() ? NameLexicon.apply(getApplicationContext(), display) : display;
        if (LLMTranslate.isEnabled(getApplicationContext())) {
            String src = LANGUAGE.SRC, dst = LANGUAGE.DST;
            long shown = SystemClock.elapsedRealtime();
            candidate.thenAccept(alternative -> {
                if (!create_overlay_translation_text.current(captureSession)) return;
                Log.i(TAG, "candidateWaitMs=" + (SystemClock.elapsedRealtime() - shown));
                LLMTranslate.translateAsync(getApplicationContext(), raw, sentence, alternative, src, dst, gap, id, result -> {
                    if (result == null) translateWithGoogle(id, display, sentence);
                    else {
                        Log.i(TAG, "endToResultMs=" + (SystemClock.elapsedRealtime() - detected));
                        applyTranslation(id, display, sentence, result);
                    }
                }, result -> applyTranslation(id, display, sentence, result));
            });
        } else translateWithGoogle(id, display, sentence);
    }

    private boolean shouldSkipNoiseOrDuplicate(String text, long onset, long end) {
        String stripped = text.replaceAll("[\\p{Punct}\\s…]+", "");
        if (stripped.isEmpty()) return true;
        return liveSpeech.duplicate(stripped, onset, end);
    }

    static String cleanText(String text) {
        if (text == null) return "";

        // 1. Change the text to all lowercase so that the filter is case-insensitive (not case sensitive)
        String cleaned = text.toLowerCase().trim();

        // 2. Delete the text inside square, round, and curly brackets, in its entirety.
        // Removing: [music sounds], (sounds of war), {laughter}
        cleaned = cleaned.replaceAll("\\[.*?\\]", "");
        cleaned = cleaned.replaceAll("\\(.*?\\)", "");
        cleaned = cleaned.replaceAll("\\{.*?\\}", "");

        // 3. CLEAN UP THE WORD 'SOUND' THAT IS LEAKING (Due to broken or uncaged brackets)
        // This logic removes the word 'voice' along with any 2 words following it behind
        // Examples: "the sound of music", "the sound of successive wars", "the sound of strong winds" will disappear completely
        cleaned = cleaned.replaceAll("suara\\s+\\w+\\s+\\w+", ""); // Hapus 'suara' + 2 kata di belakang
        cleaned = cleaned.replaceAll("suara\\s+\\w+", "");        // Hapus 'suara' + 1 kata di belakang
        cleaned = cleaned.replaceAll("\\bsuara\\b", "");          // Hapus kata 'suara' mandiri

        // 4. Clean up any remnants of broken or damaged parentheses at the beginning or end
        cleaned = cleaned.replace("[", "")
                .replace("]", "")
                .replace("(", "")
                .replace(")", "")
                .replace("{", "")
                .replace("}", "");

        // 5. Clean up double spaces in the middle of sentences resulting from the text truncation above
        cleaned = cleaned.replaceAll("\\s+", " ");

        return cleaned.trim();
    }

    static float[] prepareSamplesForAsr(float[] samples) {
        if (samples == null || samples.length == 0) return samples;
        float peak = 0f;
        for (float s : samples) {
            float a = Math.abs(s);
            if (a > peak) peak = a;
        }
        float gain = 1.0f;
        if (peak > 0.008f && peak < 0.30f) {
            gain = Math.min(4.0f, 0.65f / peak);
        }
        int pad = 2400; // 0.15s silence padding at 16kHz on both ends
        float[] out = new float[samples.length + pad * 2];
        for (int i = 0; i < samples.length; i++) {
            float v = samples[i] * gain;
            if (v > 1.0f) v = 1.0f;
            else if (v < -1.0f) v = -1.0f;
            out[pad + i] = v;
        }
        return out;
    }

    private String runSecondPass(float[] samples, float[] localAudio, long queuedMs) {
        if (Thread.currentThread().isInterrupted()) {
            return "";
        }

        // Optional cloud high-precision ASR (Groq Whisper); falls back to local on off/error.
        long now = SystemClock.elapsedRealtime();
        if (!serviceStopping && RECOGNIZING_STATUS.IS_RECOGNIZING && queuedMs < 300 && now >= skipCloudUntil && CloudAsr.isEnabled(getApplicationContext())) {
            String cloudText = CloudAsr.transcribeSync(getApplicationContext(), prepareSamplesForAsr(samples), LANGUAGE.SRC);
            if (SystemClock.elapsedRealtime() - now > 1600) skipCloudUntil = now + 15000;
            if (cloudText != null && !cloudText.isEmpty()) {
                return cloudText;
            }
        }

        if (offlineRecognizer == null) {
            return "";
        }

        OfflineRecognizerResult result = decodeLocal(localAudio);
        return result == null ? "" : result.getText();
    }

    private String retryThai(String text, float[] audio, float[] original, float[] joined,
                             long onset, long start, long queueMs) {
        long now = SystemClock.elapsedRealtime();
        if (serviceStopping || !RECOGNIZING_STATUS.IS_RECOGNIZING || latestOnset != onset || !"th".equals(LANGUAGE.SRC)
                || !LLMTranslate.isSimplifiedChinese(LANGUAGE.DST)
                || !ThaiCandidate.worthRetry(text, joined != null, queueMs, now - start)
                || (joined == null && original.length == audio.length)
                || !ThaiCandidate.fitsBudget(audio.length, joined == null ? original.length : joined.length, now - start)
                || CloudAsr.isEnabled(this) || !LLMTranslate.prefs(this).getBoolean(LLMTranslate.KEY_CORRECTION, true)
                || !LLMTranslate.isEnabled(this)) return "";
        try {
            OfflineRecognizerResult result = decodeLocal(joined == null ? original : joined);
            if (result == null) return "";
            String alt = joined == null ? cleanText(result.getText()) : ThaiCandidate.align(text,
                    result.getTokens(), result.getTimestamps(), joined.length - audio.length);
            Log.i(TAG, "localRetryMs=" + (SystemClock.elapsedRealtime() - now) + " continuous=" + (joined != null));
            return alt;
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "Skipping optional Thai candidate");
            return "";
        }
    }

    private OfflineRecognizerResult decodeLocal(float[] localAudio) {
        OfflineStream stream = null;

        try {
            if (Objects.equals(LANGUAGE.SRC, "th")) {
                String hotwords = NameLexicon.buildHotwords(getApplicationContext());
                if (!hotwords.isEmpty()) {
                    try {
                        stream = offlineRecognizer.createStream(hotwords);
                    } catch (Throwable t) {
                        Log.w(TAG, "createStream(hotwords) fallback: " + t.getMessage());
                        stream = offlineRecognizer.createStream();
                    }
                } else {
                    stream = offlineRecognizer.createStream();
                }
            } else {
                stream = offlineRecognizer.createStream();
            }

            if (Thread.currentThread().isInterrupted()) {
                return null;
            }

            stream.acceptWaveform(prepareSamplesForAsr(localAudio), sampleRate);

            if (Thread.currentThread().isInterrupted()) {
                return null;
            }

            offlineRecognizer.decode(stream);

            if (Thread.currentThread().isInterrupted()) {
                return null;
            }

            return offlineRecognizer.getResult(stream);

        } finally {
            if (stream != null) {
                stream.release();
            }
        }
    }

    private boolean initPlaybackCapture() {

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG,"RECORD_AUDIO permission not granted");
            return false;
        }

        if (mediaProjection == null) {
            Log.e(TAG, "MediaProjection is null");
            return false;
        }

        int numBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat);
        if (numBytes == AudioRecord.ERROR || numBytes == AudioRecord.ERROR_BAD_VALUE) {
            Log.e(TAG, "Invalid AudioRecord buffer size: "+ numBytes);
            return false;
        }

        Log.i(TAG, "Playback capture buffer size: " + numBytes + " bytes");

        AudioPlaybackCaptureConfiguration captureConfig = new AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                        .excludeUid(android.os.Process.myUid())
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build();

        AudioFormat format = new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .build();

        try {
            audioRecord = new AudioRecord.Builder()
                            .setAudioFormat(format)
                            .setBufferSizeInBytes(numBytes * 2)
                            .setAudioPlaybackCaptureConfig(captureConfig)
                            .build();

        } catch (Exception e) {
            Log.e(TAG, "Failed to create playback AudioRecord",e);
            audioRecord = null;
            return false;
        }

        if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize");
            audioRecord.release();
            audioRecord = null;
            return false;
        }

        Log.i(TAG, "AudioPlaybackCapture AudioRecord initialized");
        return true;
    }

    private void startAudioCaptureForeground() {
        NotificationManager notificationManager = (NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CAPTURE_CHANNEL_ID, "CB's Whispers 实时字幕", NotificationManager.IMPORTANCE_LOW);
        notificationManager.createNotificationChannel(channel);
        Notification notification = new Notification.Builder(this, CAPTURE_CHANNEL_ID)
                        .setContentTitle("CB's Whispers")
                        .setContentText("正在实时识别字幕")
                        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                        .setOngoing(true)
                        .build();

        startForeground(1001, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
    }

    private void preparePlaybackCapture(Intent intent) {
        if (mediaProjection != null) {
            Log.i(TAG, "MediaProjection already exists");
            return;
        }

        startAudioCaptureForeground();

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, -1);
        Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        Log.i(
                TAG,
                "MediaProjection prepare:"
                        + " resultCode="
                        + resultCode
                        + " resultData="
                        + resultData
                        + " hasResultCode="
                        + intent.hasExtra(EXTRA_RESULT_CODE)
                        + " hasResultData="
                        + intent.hasExtra(EXTRA_RESULT_DATA)
        );

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            Log.e(TAG, "Invalid MediaProjection permission data");
            stopSelf();
            return;
        }

        try {
            MediaProjectionManager projectionManager =(MediaProjectionManager)getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            mediaProjection = projectionManager.getMediaProjection(resultCode, resultData);

            if (mediaProjection == null) {
                Log.e(TAG, "MediaProjection is null");
                stopSelf();
                return;
            }

            mediaProjectionCallback = new MediaProjection.Callback() {
                        @Override
                        public void onStop() {
                            Log.i(TAG, "MediaProjection stopped");
                            serviceStopping = true;
                            RECOGNIZING_STATUS.IS_RECOGNIZING = false;
                            stopSelf();
                        }
                    };

            mediaProjection.registerCallback(mediaProjectionCallback, new Handler(Looper.getMainLooper()));

            /*
             * initializationExecutor already made in onCreate().
             * Because the executor is single-thread, This task automatically waits for initVadModel().
             * and initOfflineRecognizer() is complete.
             */
            initializationExecutor.execute(() -> {
                if (serviceStopping) {
                    return;
                }

                boolean ret = initPlaybackCapture();
                if (!ret) {
                    Log.e(TAG, "Failed to initialize AudioPlaybackCapture");
                    stopSelf();
                    return;
                }

                capturePrepared = true;
                Log.i(TAG, "AudioCaptureService READY");

                main.post(() -> {
                    if (startPending && !serviceStopping) {
                        startPending = false;
                        startAudioCapture();
                    }
                });
            });

        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize MediaProjection", e);
            stopSelf();
        }
    }

    private void restartRecognitionForLanguageChange() {
        boolean wasRecognizing = RECOGNIZING_STATUS.IS_RECOGNIZING;
        Log.i(TAG, "Language changed to " + LANGUAGE.SRC_DIALECT + " / " + LANGUAGE.SRC + ", restarting recognizer");
        stopAudioCapture();
        capturePrepared = false;

        // Decoding may still hold a native stream after shutdownNow().
        initializationExecutor.execute(() -> {
            if (serviceStopping) return;
            if (offlineRecognizer != null) {
                offlineRecognizer.release();
                offlineRecognizer = null;
            }
            if (vad != null) vad.release();
            initVadModel();
            Log.i(TAG, "Initializing OfflineRecognizer for " + LANGUAGE.SRC);
            initOfflineRecognizer();
            Log.i(TAG, "Finished initializing OfflineRecognizer for " + LANGUAGE.SRC);

            if (serviceStopping) {
                return;
            }

            // If the mic was ON, resume immediately once the new model is ready
            main.post(() -> {
                if (serviceStopping) return;
                capturePrepared = true;
                if (wasRecognizing || startPending) {
                    startPending = false;
                    startAudioCapture();
                }
            });
        });
    }

    private void startAudioCapture() {
        if (serviceStopping) {
            return;
        }
        if (!capturePrepared || retiringWorker) {
            Log.i(TAG, "Capture not ready yet; start pending");
            startPending = true;
            return;
        }

        if (audioRecord == null) {
            Log.e(TAG, "AudioRecord is null");
            return;
        }

        if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
            return;
        }

        RECOGNIZING_STATUS.IS_RECOGNIZING = true;
        vad.reset();

        try {
            audioRecord.startRecording();
        } catch (IllegalStateException e) {
            RECOGNIZING_STATUS.IS_RECOGNIZING = false;
            Log.e(TAG, "AudioRecord.startRecording() failed", e);
            return;
        }

        if (audioRecord.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
            RECOGNIZING_STATUS.IS_RECOGNIZING = false;
            return;
        }
        if (captureSession == 0) {
            captureSession = LiveSession.begin(this);
        }
        ReviewAudio.Range range = SubtitleReview.range();
        lastSpeechEnd = -1;
        previousEnd = -1;
        liveSpeech.reset();
        latestOnset = activeStart = -1;
        recognitionExecutor = new java.util.concurrent.ThreadPoolExecutor(1, 1, 0,
                java.util.concurrent.TimeUnit.MILLISECONDS, new java.util.concurrent.ArrayBlockingQueue<>(4),
                (task, pool) -> {
                    if (!pool.isShutdown()) {
                        pool.getQueue().poll();
                        Log.w(TAG, DROP + "asrBacklog");
                        if (!pool.getQueue().offer(task)) Log.w(TAG, DROP + "asrFull");
                    }
                });
        ExecutorService worker = recognitionExecutor;
        recordingThread = new Thread(() -> processSamples(worker, range), "AudioPlaybackCaptureThread");
        recordingThread.start();
        create_overlay_translation_text.refreshPauseState();
        new Handler(Looper.getMainLooper()).post(MainActivity::updateStatusSummary);
        Log.i(TAG, "Started AudioPlaybackCapture recording");
    }

    private void stopAudioCapture() {
        previewEpoch++;
        create_overlay_translation_text.clearPreview();
        main.removeCallbacks(flushPrefix);
        flushPrefix.run();
        startPending = false;
        RECOGNIZING_STATUS.IS_RECOGNIZING = false;
        if (audioRecord != null) {
            try {
                if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop();
                }

            } catch (IllegalStateException e) {
                Log.w(TAG, "AudioRecord.stop() failed", e);
            }
        }

        if (recordingThread != null) {
            recordingThread.interrupt();
            try {
                recordingThread.join(500);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            recordingThread = null;
        }

        if (recognitionExecutor != null) {
            ExecutorService retiring = recognitionExecutor;
            if (retiringWorker) return;
            retiringWorker = true;
            retiring.shutdown();
            initializationExecutor.execute(() -> {
                try { awaitShutdown(retiring); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                main.post(() -> {
                    recognitionExecutor = null;
                    retiringWorker = false;
                    main.removeCallbacks(flushPrefix);
                    flushPrefix.run();
                    if (startPending && capturePrepared && !serviceStopping) {
                        startPending = false;
                        startAudioCapture();
                    }
                });
            });
        }

        Log.i(TAG, "Stopped AudioPlaybackCapture recording");
    }

}
