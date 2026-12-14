package whisper.app.livesubtitle;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;


public class create_overlay_mic_button extends Service {
    public create_overlay_mic_button() {}

    private GlobalOverlay mGlobalOverlay_mic_button;
    @SuppressLint("StaticFieldLeak")
    public static ImageView mic_button;
    public static boolean IS_MIC_BUTTON_REMOVED = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public void onCreate() {
        super.onCreate();
        create_mic_button();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mGlobalOverlay_mic_button != null) {
            mGlobalOverlay_mic_button.removeOverlayView(mic_button);
        }
        if (IS_MIC_BUTTON_REMOVED) {
            stop_voice_recognizer();
            stop_create_overlay_translation_text();
            RECOGNIZING_STATUS.IS_RECOGNIZING = false;
            RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
            if (MainActivity.textview_recognizing != null) MainActivity.textview_recognizing.setText(RECOGNIZING_STATUS.STRING);
            MIC_BUTTON_STATUS.IS_OVERLAYING = false;
            MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
            if (MainActivity.textview_overlaying != null) MainActivity.textview_overlaying.setText(MIC_BUTTON_STATUS.STRING);
            if (MainActivity.textview_debug != null) MainActivity.textview_debug.setText("");
            VOICE_TEXT.STRING = "";
            TRANSLATION_TEXT.STRING = "";
            if (MainActivity.voice_text != null) MainActivity.voice_text.setText("");
            if (MainActivity.voice_text != null) MainActivity.voice_text.setHint("Recognized words");
            if (MainActivity.full_voice_text != null) MainActivity.full_voice_text.setText("");
            if (MainActivity.full_voice_text != null) MainActivity.full_voice_text.setHint("Recognized sentences");
            MainActivity.setNotifVolume(MainActivity.mStreamVolume, 0);
            create_overlay_translation_text.clearSubtitles();
            if (create_overlay_mic_button.mic_button != null) {
                create_overlay_mic_button.mic_button.setVisibility(View.INVISIBLE);
            }
        }
        if (MainActivity.textview_debug != null) MainActivity.textview_debug.setText("");
        VOICE_TEXT.STRING = "";
        TRANSLATION_TEXT.STRING = "";
        if (MainActivity.voice_text != null) MainActivity.voice_text.setText("");
        RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
        if (MainActivity.textview_recognizing != null) MainActivity.textview_recognizing.setText(RECOGNIZING_STATUS.STRING);
        MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
        if (MainActivity.textview_overlaying != null) MainActivity.textview_overlaying.setText(MIC_BUTTON_STATUS.STRING);
        String hints = "Recognized words";
        if (MainActivity.voice_text != null) MainActivity.voice_text.setHint(hints);
    }

    private void create_mic_button() {
        mGlobalOverlay_mic_button = new GlobalOverlay(this);
        mic_button = new ImageView(this);
        IS_MIC_BUTTON_REMOVED = false;
        if (!RECOGNIZING_STATUS.IS_RECOGNIZING) {
            mic_button.setImageResource(R.drawable.ic_mic_black_off);
            mic_button.setBackgroundResource(R.drawable.bg_overlay_mic_off);
        } else {
            mic_button.setImageResource(R.drawable.ic_mic_black_on);
            mic_button.setBackgroundResource(R.drawable.bg_overlay_mic_on);
        }
        int micPadding = (int) (14 * getResources().getDisplayMetrics().density);
        mic_button.setPadding(micPadding, micPadding, micPadding, micPadding);
        int micSize = (int) (64 * getResources().getDisplayMetrics().density);
        int micStartX = (int) (12 * getResources().getDisplayMetrics().density);
        int micStartY = (int) (100 * getResources().getDisplayMetrics().density);
        mGlobalOverlay_mic_button.addOverlayView(mic_button,
                micSize,
                micSize,
                micStartX,
                micStartY,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        RECOGNIZING_STATUS.IS_RECOGNIZING = !RECOGNIZING_STATUS.IS_RECOGNIZING;
                        RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
                        if (MainActivity.textview_recognizing != null) MainActivity.textview_recognizing.setText(RECOGNIZING_STATUS.STRING);
                        MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
                        if (MainActivity.textview_overlaying != null) MainActivity.textview_overlaying.setText(MIC_BUTTON_STATUS.STRING);
                        if (MainActivity.textview_debug != null) MainActivity.textview_debug.setText("");
                        if (MainActivity.textview_output_messages != null) MainActivity.textview_output_messages.setText("");
                        if (!RECOGNIZING_STATUS.IS_RECOGNIZING) {
                            stop_voice_recognizer();
                            mic_button.setImageResource(R.drawable.ic_mic_black_off);
                            mic_button.setBackgroundResource(R.drawable.bg_overlay_mic_off);
                            VOICE_TEXT.STRING = "";
                            TRANSLATION_TEXT.STRING = "";
                            create_overlay_translation_text.clearSubtitles();
                            if (MainActivity.voice_text != null) MainActivity.voice_text.setText("");
                            if (MainActivity.full_voice_text != null) MainActivity.full_voice_text.setText("");
                            //MainActivity.setNotifVolume(MainActivity.mStreamVolume, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
                            MainActivity.setNotifVolume(MainActivity.mStreamVolume, 0);
                        } else {
                            MainActivity.setNotifVolume(0, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
                            start_voice_recognizer();
                            mic_button.setImageResource(R.drawable.ic_mic_black_on);
                            mic_button.setBackgroundResource(R.drawable.bg_overlay_mic_on);
                            create_overlay_translation_text.setSubtitlesVisible(
                                    !TRANSLATION_TEXT.STRING.isEmpty());
                        }
                        MainActivity.updateStatusSummary();
                    }
                },
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        return false;
                    }
                },
                new GlobalOverlay.OnRemoveOverlayListener() {
                    @Override
                    public void onRemoveOverlay(View view, boolean isRemovedByUser) {
                        if (view == mic_button && isRemovedByUser) {
                            IS_MIC_BUTTON_REMOVED = true;
                            RECOGNIZING_STATUS.IS_RECOGNIZING = false;
                            Intent intent = new Intent(create_overlay_mic_button.this, AudioCaptureService.class);
                            stopService(intent);
                            stop_create_overlay_translation_text();
                            stopSelf();
                        }
                    }
                });
    }

    private void start_voice_recognizer() {
        Intent intent = new Intent( this, AudioCaptureService.class);
        intent.setAction(AudioCaptureService.ACTION_START_CAPTURE);
        startService(intent);
    }

    private void stop_voice_recognizer() {
        Intent intent = new Intent(this, AudioCaptureService.class);
        intent.setAction(AudioCaptureService.ACTION_STOP_CAPTURE);
        startService(intent);
    }

    private void stop_create_overlay_translation_text() {
        stopService(new Intent(this, create_overlay_translation_text.class));
    }

    public void setText(final TextView tv, final String text){
        new Handler(Looper.getMainLooper()).post(() -> tv.setText(text));
    }

    /*private void toast(String message) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show());
    }*/

}
