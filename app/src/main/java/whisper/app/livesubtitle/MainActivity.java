package whisper.app.livesubtitle;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Toast;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.content.SharedPreferences;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;


public class MainActivity extends AppCompatActivity {

    private CheckBox checkbox_debug_mode;
    private Spinner spinner_src_languages;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_src;
    private Spinner spinner_dst_languages;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_dst;
    @SuppressLint("StaticFieldLeak")
    public static EditText voice_text;
    @SuppressLint("StaticFieldLeak")
    public static EditText full_voice_text;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_recognizing;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_overlaying;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_debug;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_output_messages;
    @SuppressLint("StaticFieldLeak")
    public static TextView textview_status_summary;
    @SuppressLint("StaticFieldLeak")
    private static View view_status_dot;
    @SuppressLint("StaticFieldLeak")
    private static Button button_toggle_overlay;

    public static int savedResultCode = -1;
    public static Intent savedDataIntent = null;

    private String [] src_dialects;

    ArrayList<String> arraylist_src_languages = new ArrayList<>();
    ArrayList<String> temp_src_dialects = new ArrayList<>();
    ArrayList<String> arraylist_src_code = new ArrayList<>();
    Map<String, String> map_src_country = new HashMap<>();
    Map<String, String> src_countries_dialects;

    ArrayList<String> arraylist_dst_languages = new ArrayList<>();
    ArrayList<String> arraylist_dst_code = new ArrayList<>();
    Map<String, String> map_dst_country = new HashMap<>();

    private DisplayMetrics display;
    private static final int REQUEST_MEDIA_PROJECTION = 1001;
    @SuppressLint("StaticFieldLeak")
    public static AudioManager audio;

    public static void setNotifVolume(int index, int flags) {
        // No-op: local Sherpa-ONNX playback capture has no system beep;
        // modifying STREAM_NOTIFICATION triggers Silent Mode on MIUI/HyperOS.
    }
    public static int mStreamVolume;

    private ActivityResultLauncher<Intent> mediaProjectionLauncher;
    private boolean sourceLanguageSpinnerInitialized = false;

    //DON'T FORGET TO MODIFY AndroidManifest.xml
    //         <activity
    //            android:name=".MainActivity"
    //            android:configChanges="keyboardHidden|screenSize|orientation|screenLayout|navigation"

    @SuppressLint({"ClickableViewAccessibility", "QueryPermissionsNeeded", "SetTextI18n"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_main);
        checkbox_debug_mode = findViewById(R.id.checkbox_debug_mode);
        spinner_src_languages = findViewById(R.id.spinner_src_languages);
        spinner_dst_languages = findViewById(R.id.spinner_dst_languages);
        button_toggle_overlay = findViewById(R.id.button_toggle_overlay);
        Button button_translation_settings = findViewById(R.id.button_translation_settings);
        findViewById(R.id.button_subtitle_history).setOnClickListener(v -> showSubtitleExport());
        button_translation_settings.setOnClickListener(v -> showTranslationSettingsDialog());
        textview_src = findViewById(R.id.textview_src);
        textview_dst = findViewById(R.id.textview_dst);
        voice_text = findViewById(R.id.voice_text);
        full_voice_text = findViewById(R.id.full_voice_text);
        textview_recognizing = findViewById(R.id.textview_recognizing);
        textview_overlaying = findViewById(R.id.textview_overlaying);
        textview_debug = findViewById(R.id.textview_debug);
        textview_output_messages = findViewById(R.id.textview_output_messages);
        textview_status_summary = findViewById(R.id.textview_status_summary);
        view_status_dot = findViewById(R.id.view_status_dot);
        updateStatusSummary();

        String[][] rawLanguageData = {
                {"Afrikaans", "af"},
                {"Amharic", "am"},
                {"Arabic", "ar"},
                {"Armenian", "hy"},
                {"Azerbaijani", "az"},
                {"Bangla", "bn"},
                {"Basque", "eu"},
                {"Bulgarian", "bg"},
                {"Catalan", "ca"},
                {"Chinese (Mandarin)", "zh"},
                {"Croatian", "hr"},
                {"Czech", "cs"},
                {"Dansk", "da"},
                {"Deutsch", "de"},
                {"Dutch", "nl"},
                {"English", "en"},
                {"Finnish", "fi"},
                {"French", "fr"},
                {"Galician", "gl"},
                {"Georgian", "ka"},
                {"Greek", "el"},
                {"Gujarati", "gu"},
                {"Hindi", "hi"},
                {"Hungarian", "hu"},
                {"Icelandic", "is"},
                {"Indonesian", "id"},
                {"Italian", "it"},
                {"Japanese", "ja"},
                {"Javanese", "jw"},
                {"Kannada", "kn"},
                {"Khmer", "km"},
                {"Kiswahili", "sw"},
                {"Korean", "ko"},
                {"Lao", "lo"},
                {"Latvian", "lv"},
                {"Lithuanian", "lt"},
                {"Malay", "ms"},
                {"Malayalam", "ml"},
                {"Marathi", "mr"},
                {"Myanmar", "my"},
                {"Nepali", "ne"},
                {"Norwegian", "no"},
                {"Polish", "pl"},
                {"Portuguese", "pt"},
                {"Romanian", "ro"},
                {"Russian", "ru"},
                {"Serbian", "sr"},
                {"Sinhala", "si"},
                {"Slovene", "sl"},
                {"Slovak", "sk"},
                {"Spanish", "es"},
                {"Sundanese", "su"},
                {"Swedish", "sv"},
                {"Tamil", "ta"},
                {"Telugu", "te"},
                {"Thai", "th"},
                {"Turkish", "tr"},
                {"Urdu", "ur"},
                {"Vietnamese", "vi"},
                {"Ukrainian", "uk"}
        };

        for (String[] rawLanguageDatum : rawLanguageData) {
            arraylist_src_languages.add(rawLanguageDatum[0]);
            temp_src_dialects.add(rawLanguageDatum[1]);
        }

        src_dialects = temp_src_dialects.toArray(new String[0]);

        for (String dialect : src_dialects) {
            if (dialect != null && dialect.length() >= 2) {
                String baseCode = dialect.split("-")[0];
                arraylist_src_code.add(baseCode.toLowerCase());
            } else {
                arraylist_src_code.add("id");
            }
        }

        for (int i = 0; i < src_dialects.length; i++) {
            src_dialects[i] = src_dialects[i].trim();
        }

        for (int i = 0; i < arraylist_src_languages.size(); i++) {
            map_src_country.put(arraylist_src_languages.get(i), arraylist_src_code.get(i));
        }

        setup_src_spinner(arraylist_src_languages);

        arraylist_dst_code.add("af");
        arraylist_dst_code.add("sq");
        arraylist_dst_code.add("am");
        arraylist_dst_code.add("ar");
        arraylist_dst_code.add("hy");
        arraylist_dst_code.add("as");
        arraylist_dst_code.add("ay");
        arraylist_dst_code.add("az");
        arraylist_dst_code.add("bm");
        arraylist_dst_code.add("eu");
        arraylist_dst_code.add("be");
        arraylist_dst_code.add("bn");
        arraylist_dst_code.add("bho");
        arraylist_dst_code.add("bs");
        arraylist_dst_code.add("bg");
        arraylist_dst_code.add("ca");
        arraylist_dst_code.add("ceb");
        arraylist_dst_code.add("ny");
        arraylist_dst_code.add("zh");
        arraylist_dst_code.add("zh-CN");
        arraylist_dst_code.add("zh-TW");
        arraylist_dst_code.add("co");
        arraylist_dst_code.add("hr");
        arraylist_dst_code.add("cs");
        arraylist_dst_code.add("da");
        arraylist_dst_code.add("dv");
        arraylist_dst_code.add("doi");
        arraylist_dst_code.add("nl");
        arraylist_dst_code.add("en");
        arraylist_dst_code.add("eo");
        arraylist_dst_code.add("et");
        arraylist_dst_code.add("ee");
        arraylist_dst_code.add("fil");
        arraylist_dst_code.add("fi");
        arraylist_dst_code.add("fr");
        arraylist_dst_code.add("fy");
        arraylist_dst_code.add("gl");
        arraylist_dst_code.add("ka");
        arraylist_dst_code.add("de");
        arraylist_dst_code.add("el");
        arraylist_dst_code.add("gn");
        arraylist_dst_code.add("gu");
        arraylist_dst_code.add("ht");
        arraylist_dst_code.add("ha");
        arraylist_dst_code.add("haw");
        arraylist_dst_code.add("he");
        arraylist_dst_code.add("hi");
        arraylist_dst_code.add("hmn");
        arraylist_dst_code.add("hu");
        arraylist_dst_code.add("is");
        arraylist_dst_code.add("ig");
        arraylist_dst_code.add("ilo");
        arraylist_dst_code.add("id");
        arraylist_dst_code.add("ga");
        arraylist_dst_code.add("it");
        arraylist_dst_code.add("ja");
        arraylist_dst_code.add("jv");
        arraylist_dst_code.add("kn");
        arraylist_dst_code.add("kk");
        arraylist_dst_code.add("km");
        arraylist_dst_code.add("rw");
        arraylist_dst_code.add("gom");
        arraylist_dst_code.add("ko");
        arraylist_dst_code.add("kri");
        arraylist_dst_code.add("kmr");
        arraylist_dst_code.add("ckb");
        arraylist_dst_code.add("ky");
        arraylist_dst_code.add("lo");
        arraylist_dst_code.add("la");
        arraylist_dst_code.add("lv");
        arraylist_dst_code.add("ln");
        arraylist_dst_code.add("lt");
        arraylist_dst_code.add("lg");
        arraylist_dst_code.add("lb");
        arraylist_dst_code.add("mk");
        arraylist_dst_code.add("mg");
        arraylist_dst_code.add("ms");
        arraylist_dst_code.add("ml");
        arraylist_dst_code.add("mt");
        arraylist_dst_code.add("mi");
        arraylist_dst_code.add("mr");
        arraylist_dst_code.add("mni-Mtei");
        arraylist_dst_code.add("lus");
        arraylist_dst_code.add("mn");
        arraylist_dst_code.add("my");
        arraylist_dst_code.add("ne");
        arraylist_dst_code.add("no");
        arraylist_dst_code.add("or");
        arraylist_dst_code.add("om");
        arraylist_dst_code.add("ps");
        arraylist_dst_code.add("fa");
        arraylist_dst_code.add("pl");
        arraylist_dst_code.add("pt");
        arraylist_dst_code.add("pa");
        arraylist_dst_code.add("qu");
        arraylist_dst_code.add("ro");
        arraylist_dst_code.add("ru");
        arraylist_dst_code.add("sm");
        arraylist_dst_code.add("sa");
        arraylist_dst_code.add("gd");
        arraylist_dst_code.add("nso");
        arraylist_dst_code.add("sr");
        arraylist_dst_code.add("st");
        arraylist_dst_code.add("sn");
        arraylist_dst_code.add("sd");
        arraylist_dst_code.add("si");
        arraylist_dst_code.add("sk");
        arraylist_dst_code.add("sl");
        arraylist_dst_code.add("so");
        arraylist_dst_code.add("es");
        arraylist_dst_code.add("su");
        arraylist_dst_code.add("sw");
        arraylist_dst_code.add("sv");
        arraylist_dst_code.add("tg");
        arraylist_dst_code.add("ta");
        arraylist_dst_code.add("tt");
        arraylist_dst_code.add("te");
        arraylist_dst_code.add("th");
        arraylist_dst_code.add("ti");
        arraylist_dst_code.add("ts");
        arraylist_dst_code.add("tr");
        arraylist_dst_code.add("tk");
        arraylist_dst_code.add("tw");
        arraylist_dst_code.add("uk");
        arraylist_dst_code.add("ur");
        arraylist_dst_code.add("ug");
        arraylist_dst_code.add("uz");
        arraylist_dst_code.add("vi");
        arraylist_dst_code.add("cy");
        arraylist_dst_code.add("xh");
        arraylist_dst_code.add("yi");
        arraylist_dst_code.add("yo");
        arraylist_dst_code.add("zu");

        arraylist_dst_languages.add("Afrikaans");
        arraylist_dst_languages.add("Albanian");
        arraylist_dst_languages.add("Amharic");
        arraylist_dst_languages.add("Arabic");
        arraylist_dst_languages.add("Armenian");
        arraylist_dst_languages.add("Assamese");
        arraylist_dst_languages.add("Aymara");
        arraylist_dst_languages.add("Azerbaijani");
        arraylist_dst_languages.add("Bambara");
        arraylist_dst_languages.add("Basque");
        arraylist_dst_languages.add("Belarusian");
        arraylist_dst_languages.add("Bengali");
        arraylist_dst_languages.add("Bhojpuri");
        arraylist_dst_languages.add("Bosnian");
        arraylist_dst_languages.add("Bulgarian");
        arraylist_dst_languages.add("Catalan");
        arraylist_dst_languages.add("Cebuano");
        arraylist_dst_languages.add("Chichewa");
        arraylist_dst_languages.add("Chinese");
        arraylist_dst_languages.add("Chinese (Simplified)");
        arraylist_dst_languages.add("Chinese (Traditional)");
        arraylist_dst_languages.add("Corsican");
        arraylist_dst_languages.add("Croatian");
        arraylist_dst_languages.add("Czech");
        arraylist_dst_languages.add("Danish");
        arraylist_dst_languages.add("Dhivehi");
        arraylist_dst_languages.add("Dogri");
        arraylist_dst_languages.add("Dutch");
        arraylist_dst_languages.add("English");
        arraylist_dst_languages.add("Esperanto");
        arraylist_dst_languages.add("Estonian");
        arraylist_dst_languages.add("Ewe");
        arraylist_dst_languages.add("Filipino");
        arraylist_dst_languages.add("Finnish");
        arraylist_dst_languages.add("French");
        arraylist_dst_languages.add("Frisian");
        arraylist_dst_languages.add("Galician");
        arraylist_dst_languages.add("Georgian");
        arraylist_dst_languages.add("German");
        arraylist_dst_languages.add("Greek");
        arraylist_dst_languages.add("Guarani");
        arraylist_dst_languages.add("Gujarati");
        arraylist_dst_languages.add("Haitian Creole");
        arraylist_dst_languages.add("Hausa");
        arraylist_dst_languages.add("Hawaiian");
        arraylist_dst_languages.add("Hebrew");
        arraylist_dst_languages.add("Hindi");
        arraylist_dst_languages.add("Hmong");
        arraylist_dst_languages.add("Hungarian");
        arraylist_dst_languages.add("Icelandic");
        arraylist_dst_languages.add("Igbo");
        arraylist_dst_languages.add("Ilocano");
        arraylist_dst_languages.add("Indonesian");
        arraylist_dst_languages.add("Irish");
        arraylist_dst_languages.add("Italian");
        arraylist_dst_languages.add("Japanese");
        arraylist_dst_languages.add("Javanese");
        arraylist_dst_languages.add("Kannada");
        arraylist_dst_languages.add("Kazakh");
        arraylist_dst_languages.add("Khmer");
        arraylist_dst_languages.add("Kinyarwanda");
        arraylist_dst_languages.add("Konkani");
        arraylist_dst_languages.add("Korean");
        arraylist_dst_languages.add("Krio");
        arraylist_dst_languages.add("Kurdish (Kurmanji)");
        arraylist_dst_languages.add("Kurdish (Sorani)");
        arraylist_dst_languages.add("Kyrgyz");
        arraylist_dst_languages.add("Lao");
        arraylist_dst_languages.add("Latin");
        arraylist_dst_languages.add("Latvian");
        arraylist_dst_languages.add("Lingala");
        arraylist_dst_languages.add("Lithuanian");
        arraylist_dst_languages.add("Luganda");
        arraylist_dst_languages.add("Luxembourgish");
        arraylist_dst_languages.add("Macedonian");
        arraylist_dst_languages.add("Malagasy");
        arraylist_dst_languages.add("Malay");
        arraylist_dst_languages.add("Malayalam");
        arraylist_dst_languages.add("Maltese");
        arraylist_dst_languages.add("Maori");
        arraylist_dst_languages.add("Marathi");
        arraylist_dst_languages.add("Meiteilon (Manipuri)");
        arraylist_dst_languages.add("Mizo");
        arraylist_dst_languages.add("Mongolian");
        arraylist_dst_languages.add("Myanmar (Burmese)");
        arraylist_dst_languages.add("Nepali");
        arraylist_dst_languages.add("Norwegian");
        arraylist_dst_languages.add("Odiya (Oriya)");
        arraylist_dst_languages.add("Oromo");
        arraylist_dst_languages.add("Pashto");
        arraylist_dst_languages.add("Persian");
        arraylist_dst_languages.add("Polish");
        arraylist_dst_languages.add("Portuguese");
        arraylist_dst_languages.add("Punjabi");
        arraylist_dst_languages.add("Quechua");
        arraylist_dst_languages.add("Romanian");
        arraylist_dst_languages.add("Russian");
        arraylist_dst_languages.add("Samoan");
        arraylist_dst_languages.add("Sanskrit");
        arraylist_dst_languages.add("Scots Gaelic");
        arraylist_dst_languages.add("Sepedi");
        arraylist_dst_languages.add("Serbian");
        arraylist_dst_languages.add("Sesotho");
        arraylist_dst_languages.add("Shona");
        arraylist_dst_languages.add("Sindhi");
        arraylist_dst_languages.add("Sinhala");
        arraylist_dst_languages.add("Slovak");
        arraylist_dst_languages.add("Slovenian");
        arraylist_dst_languages.add("Somali");
        arraylist_dst_languages.add("Spanish");
        arraylist_dst_languages.add("Sundanese");
        arraylist_dst_languages.add("Swahili");
        arraylist_dst_languages.add("Swedish");
        arraylist_dst_languages.add("Tajik");
        arraylist_dst_languages.add("Tamil");
        arraylist_dst_languages.add("Tatar");
        arraylist_dst_languages.add("Telugu");
        arraylist_dst_languages.add("Thai");
        arraylist_dst_languages.add("Tigrinya");
        arraylist_dst_languages.add("Tsonga");
        arraylist_dst_languages.add("Turkish");
        arraylist_dst_languages.add("Turkmen");
        arraylist_dst_languages.add("Twi (Akan)");
        arraylist_dst_languages.add("Ukrainian");
        arraylist_dst_languages.add("Urdu");
        arraylist_dst_languages.add("Uyghur");
        arraylist_dst_languages.add("Uzbek");
        arraylist_dst_languages.add("Vietnamese");
        arraylist_dst_languages.add("Welsh");
        arraylist_dst_languages.add("Xhosa");
        arraylist_dst_languages.add("Yiddish");
        arraylist_dst_languages.add("Yoruba");
        arraylist_dst_languages.add("Zulu");

        for (int i = 0; i < arraylist_dst_languages.size(); i++) {
            map_dst_country.put(arraylist_dst_languages.get(i), arraylist_dst_code.get(i));
        }

        setup_dst_spinner(arraylist_dst_languages);

        VOICE_TEXT.STRING = "";
        TRANSLATION_TEXT.STRING = "";

        audio = (AudioManager) getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        mStreamVolume = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION);
        setNotifVolume(0, 0);
        try {
            audio.setSpeakerphoneOn(true);
        } catch (Exception e) {
            android.util.Log.w("WhisperLS", "setSpeakerphoneOn failed: " + e);
        }

        display = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(display);
        float d = display.density;
        DISPLAY_METRIC.DISPLAY_WIDTH = display.widthPixels;
        DISPLAY_METRIC.DISPLAY_HEIGHT = display.heightPixels;
        DISPLAY_METRIC.DISPLAY_DENSITY = d;

        RECOGNIZING_STATUS.IS_RECOGNIZING = false;
        MIC_BUTTON_STATUS.IS_OVERLAYING = false;
        RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
        setText(textview_recognizing, RECOGNIZING_STATUS.STRING);
        MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
        textview_overlaying.setText(MIC_BUTTON_STATUS.STRING);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayOptions(ActionBar.DISPLAY_SHOW_CUSTOM);
            getSupportActionBar().setCustomView(R.layout.actionbar_layout);
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }

        mediaProjectionLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != Activity.RESULT_OK) {
                        Log.e("MediaProjection", "User denied MediaProjection");
                        MIC_BUTTON_STATUS.IS_OVERLAYING = false;
                        RECOGNIZING_STATUS.IS_RECOGNIZING = false;
                        stop_create_overlay_mic_button();
                        stop_create_overlay_translation_text();
                        updateStatusSummary();
                        return;
                    }
                    Intent data = result.getData();
                    if (data == null) {
                        Log.e("MediaProjection", "MediaProjection data is null");
                        MIC_BUTTON_STATUS.IS_OVERLAYING = false;
                        RECOGNIZING_STATUS.IS_RECOGNIZING = false;
                        stop_create_overlay_mic_button();
                        stop_create_overlay_translation_text();
                        updateStatusSummary();
                        return;
                    }
                    RECOGNIZING_STATUS.IS_RECOGNIZING = true;
                    setNotifVolume(0, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
                    startAudioCaptureServiceReady(result.getResultCode(), data);
                    create_overlay_translation_text.refreshPauseState();
                    updateStatusSummary();
                }
        );

        checkbox_debug_mode.setOnClickListener(view -> {
            if(((CompoundButton) view).isChecked()){
                textview_src.setVisibility(View.VISIBLE);
                textview_dst.setVisibility(View.VISIBLE);
                textview_recognizing.setVisibility(View.VISIBLE);
                textview_overlaying.setVisibility(View.VISIBLE);
                textview_debug.setVisibility(View.VISIBLE);

                if (LANGUAGE.SRC != null) {
                    String ls = "LANGUAGE.SRC = " + LANGUAGE.SRC;
                    textview_src.setText(ls);
                }
                else {
                    textview_src.setHint("LANGUAGE.SRC");
                }

                if (LANGUAGE.DST != null) {
                    String ld = "LANGUAGE.DST = " + LANGUAGE.DST;
                    textview_dst.setText(ld);
                }
                else {
                    textview_src.setHint("LANGUAGE.SRC");
                }
            }
            else {
                textview_src.setVisibility(View.GONE);
                textview_dst.setVisibility(View.GONE);
                textview_recognizing.setVisibility(View.GONE);
                textview_overlaying.setVisibility(View.GONE);
                textview_debug.setVisibility(View.GONE);
            }
        });

        if(checkbox_debug_mode.isChecked()){
            textview_src.setVisibility(View.VISIBLE);
            textview_dst.setVisibility(View.VISIBLE);
            textview_recognizing.setVisibility(View.VISIBLE);
            textview_overlaying.setVisibility(View.VISIBLE);
            textview_debug.setVisibility(View.VISIBLE);

            if (LANGUAGE.SRC != null) {
                String ls  = "LANGUAGE.SRC = " + LANGUAGE.SRC;
                textview_src.setText(ls);
            }
            else {
                textview_src.setHint("LANGUAGE.SRC");
            }

            if (LANGUAGE.DST != null) {
                String ld = "LANGUAGE.DST = " + LANGUAGE.DST;
                textview_dst.setText(ld);
            }
            else {
                textview_src.setHint("LANGUAGE.SRC");
            }
        }

        else {
            textview_src.setVisibility(View.GONE);
            textview_dst.setVisibility(View.GONE);
            textview_recognizing.setVisibility(View.GONE);
            textview_overlaying.setVisibility(View.GONE);
            textview_debug.setVisibility(View.GONE);
        }

        spinner_src_languages.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> adapterView,View view, int i, long l) {
                        // Save the source language before changing.
                        String oldSrcDialect = LANGUAGE.SRC_DIALECT;

                        // Save the mic status before the language change.
                        // true  = mic_button is ON / ASR is running
                        // false = mic_button is OFF
                        boolean wasRecognizing = RECOGNIZING_STATUS.IS_RECOGNIZING;

                        if (spinner_src_languages != null && spinner_src_languages.getSelectedItem() != null) {
                            LANGUAGE.SRC_COUNTRY = spinner_src_languages.getSelectedItem().toString();
                            LANGUAGE.SRC_DIALECT = src_countries_dialects.get(LANGUAGE.SRC_COUNTRY);
                            if (LANGUAGE.SRC_DIALECT != null) {
                                LANGUAGE.SRC = LANGUAGE.SRC_DIALECT.split("-")[0];
                            }
                            setText(textview_src, LANGUAGE.SRC);
                        }

                        if (spinner_dst_languages != null && spinner_dst_languages.getSelectedItem() != null) {
                            LANGUAGE.DST_COUNTRY = spinner_dst_languages.getSelectedItem().toString();
                            LANGUAGE.DST = map_dst_country.get(LANGUAGE.DST_COUNTRY);
                            setText(textview_dst, LANGUAGE.DST);
                        }

                        // The Spinner calls onItemSelected() for the first time
                        // Do not restart AudioCaptureService during this initial call when the Activity is first created
                        if (!sourceLanguageSpinnerInitialized) {
                            sourceLanguageSpinnerInitialized = true;
                            return;
                        }

                        // CHECK WHETHER THE SOURCE LANGUAGE HAS ACTUALLY CHANGED
                        boolean languageChanged = !Objects.equals(oldSrcDialect, LANGUAGE.SRC_DIALECT);

                        /*
                         * =========================================================
                         * IF THE OVERLAY IS ACTIVE AND THE LANGUAGE CHANGES
                         *
                         * DO NOT:
                         * - stop the overlay
                         * - recreate the overlay
                         * - request MediaProjection again
                         * - call startActivity()
                         *
                         * Simply notify the AudioCaptureService that the language has changed.
                         *
                         * The AudioCaptureService itself will determine whether
                         * RECOGNIZING_STATUS.IS_RECOGNIZING was previously true or false.
                         * =========================================================
                         */
                        if (languageChanged && MIC_BUTTON_STATUS.IS_OVERLAYING) {
                            Intent serviceIntent = new Intent(MainActivity.this, AudioCaptureService.class);
                            serviceIntent.setAction(AudioCaptureService.ACTION_LANGUAGE_CHANGED);
                            startService(serviceIntent);
                        }

                        /*
                         * =========================================================
                         * UPDATE DEBUG STATUS
                         * =========================================================
                         */
                        RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
                        setText(textview_recognizing, RECOGNIZING_STATUS.STRING);
                        MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
                        textview_overlaying.setText(MIC_BUTTON_STATUS.STRING);
                    }


                    @Override
                    public void onNothingSelected(AdapterView<?> adapterView) {
                        //
                    }
                });

        spinner_dst_languages.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> adapterView, View view, int i, long l) {
                if (spinner_src_languages != null && spinner_src_languages.getSelectedItem() != null) {
                    LANGUAGE.SRC_COUNTRY = spinner_src_languages.getSelectedItem().toString();
                    LANGUAGE.SRC_DIALECT = src_countries_dialects.get(LANGUAGE.SRC_COUNTRY);
                    if (LANGUAGE.SRC_DIALECT != null) {
                        LANGUAGE.SRC = LANGUAGE.SRC_DIALECT.split("-")[0];
                    }
                    setText(textview_src, LANGUAGE.SRC);
                }
                if (spinner_dst_languages != null && spinner_dst_languages.getSelectedItem() != null) {
                    LANGUAGE.DST_COUNTRY = spinner_dst_languages.getSelectedItem().toString();
                    LANGUAGE.DST = map_dst_country.get(LANGUAGE.DST_COUNTRY);
                    setText(textview_dst, LANGUAGE.DST);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> adapterView) {
                if (spinner_src_languages != null && spinner_src_languages.getSelectedItem() != null) {
                    LANGUAGE.SRC_COUNTRY = spinner_src_languages.getSelectedItem().toString();
                    LANGUAGE.SRC_DIALECT = src_countries_dialects.get(LANGUAGE.SRC_COUNTRY);
                    if (LANGUAGE.SRC_DIALECT != null) {
                        LANGUAGE.SRC = LANGUAGE.SRC_DIALECT.split("-")[0];
                    }
                    setText(textview_src, LANGUAGE.SRC);
                }
                if (spinner_dst_languages != null && spinner_dst_languages.getSelectedItem() != null) {
                    LANGUAGE.DST_COUNTRY = spinner_dst_languages.getSelectedItem().toString();
                    LANGUAGE.DST = map_dst_country.get(LANGUAGE.DST_COUNTRY);
                    setText(textview_dst, LANGUAGE.DST);
                }
            }
        });

        button_toggle_overlay.setOnClickListener(v -> {
            MIC_BUTTON_STATUS.IS_OVERLAYING = !MIC_BUTTON_STATUS.IS_OVERLAYING;
            MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
            setText(textview_overlaying, MIC_BUTTON_STATUS.STRING);

            if (MIC_BUTTON_STATUS.IS_OVERLAYING) {
                if (Settings.canDrawOverlays(getApplicationContext())) {
                    start_create_overlay_translation_text();
                    requestMediaProjectionForOverlay();
                } else {
                    Handler handler = new Handler(Looper.getMainLooper());
                    ExecutorService executorService = Executors.newSingleThreadExecutor();
                    Runnable runnable = () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
                    executorService.execute(runnable);
                    handler.postDelayed(() -> {
                        if (Settings.canDrawOverlays(getApplicationContext())) {
                            start_create_overlay_translation_text();
                            MIC_BUTTON_STATUS.IS_OVERLAYING = true;
                            setText(textview_output_messages, "悬浮窗权限已授权");
                            requestMediaProjectionForOverlay();
                        } else {
                            MIC_BUTTON_STATUS.IS_OVERLAYING = false;
                            setText(textview_output_messages, "请开启悬浮窗权限后重试");
                        }
                        MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
                        setText(textview_overlaying, MIC_BUTTON_STATUS.STRING);
                        updateStatusSummary();
                    }, 15000);
                }
            } else {
                stopAudioCaptureService();
                stop_create_overlay_translation_text();
                stop_create_overlay_mic_button();
                RECOGNIZING_STATUS.IS_RECOGNIZING = false;
                RECOGNIZING_STATUS.STRING = "RECOGNIZING_STATUS.IS_RECOGNIZING = " + RECOGNIZING_STATUS.IS_RECOGNIZING;
                setText(textview_recognizing, RECOGNIZING_STATUS.STRING);
                MIC_BUTTON_STATUS.STRING = "MIC_BUTTON_STATUS.IS_OVERLAYING = " + MIC_BUTTON_STATUS.IS_OVERLAYING;
                setText(textview_overlaying, MIC_BUTTON_STATUS.STRING);
                setText(textview_output_messages, "");
                VOICE_TEXT.STRING = "";
                TRANSLATION_TEXT.STRING = "";
                setText(voice_text, "");
                setText(full_voice_text, "");
                voice_text.setHint(R.string.recognized_words);
                full_voice_text.setHint(R.string.recognized_sentences);
                setNotifVolume(mStreamVolume, 0);
            }
            updateStatusSummary();
        });

    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        stop_create_overlay_translation_text();
        stop_create_overlay_mic_button();
        stop_voice_recognizer();
        //audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, mStreamVolume, AudioManager.ADJUST_SAME);
        setNotifVolume(mStreamVolume, 0);
        finish();
    }


    public static void updateStatusSummary() {
        if (textview_status_summary == null) return;
        Context ctx = textview_status_summary.getContext();
        boolean recognizing = RECOGNIZING_STATUS.IS_RECOGNIZING;
        boolean overlaying = MIC_BUTTON_STATUS.IS_OVERLAYING;
        int labelRes = recognizing
                ? R.string.status_recognizing
                : overlaying ? R.string.status_overlay_ready : R.string.status_idle;
        textview_status_summary.setText(labelRes);
        if (view_status_dot != null) {
            int color = ctx.getColor(recognizing
                    ? R.color.status_active
                    : overlaying ? R.color.status_paused : R.color.status_idle);
            if (view_status_dot.getBackground() != null) {
                view_status_dot.getBackground().setTint(color);
            }
        }
        if (button_toggle_overlay != null) {
            button_toggle_overlay.setText(overlaying ? R.string.toggle_overlay_stop : R.string.toggle_overlay);
            button_toggle_overlay.setBackgroundResource(
                    overlaying ? R.drawable.bg_primary_button_stop : R.drawable.bg_primary_button);
        }
    }

    private void showSubtitleExport() {
        String text = create_overlay_translation_text.exportSubtitleHistory();
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.subtitle_export)
                .setItems(new CharSequence[]{"逐句精听", getText(R.string.subtitle_save),
                        getText(R.string.subtitle_copy), "原声缓存设置"}, (dialog, which) -> {
                            if (which == 3) { SubtitleReview.settings(this); return; }
                            if (text.isEmpty()) {
                                android.widget.Toast.makeText(this, R.string.subtitle_empty, android.widget.Toast.LENGTH_SHORT).show();
                                return;
                            }
                            if (which == 0) { SubtitleReview.history(this); return; }
                            if (which == 1) saveSubtitleText(text);
                            else {
                                android.content.ClipboardManager clipboard =
                                        getSystemService(android.content.ClipboardManager.class);
                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(
                                        getText(R.string.subtitle_export), text));
                                if (android.os.Build.VERSION.SDK_INT < 33) {
                                    android.widget.Toast.makeText(this, R.string.subtitle_copied,
                                            android.widget.Toast.LENGTH_SHORT).show();
                                }
                            }
                        })
                .show();
    }

    private void saveSubtitleText(String text) {
        String name = "Subtitles-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS",
                java.util.Locale.ROOT).format(new java.util.Date()) + ".txt";
        new Thread(() -> {
            android.content.ContentResolver resolver = getContentResolver();
            android.net.Uri output = null;
            boolean saved = false;
            try {
                android.content.ContentValues values = new android.content.ContentValues();
                values.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name);
                values.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                values.put(android.provider.MediaStore.Downloads.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_DOWNLOADS);
                values.put(android.provider.MediaStore.Downloads.IS_PENDING, 1);
                output = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (output == null) throw new java.io.IOException("No download URI");
                try (java.io.OutputStream stream = resolver.openOutputStream(output)) {
                    if (stream == null) throw new java.io.IOException("No download stream");
                    stream.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                values.clear();
                values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0);
                saved = resolver.update(output, values, null, null) > 0;
            } catch (java.io.IOException | RuntimeException ignored) {
                // Do not log subtitle data or exported content.
            } finally {
                if (!saved && output != null) {
                    try { resolver.delete(output, null, null); } catch (RuntimeException ignored) {}
                }
            }
            int message = saved ? R.string.subtitle_saved : R.string.subtitle_save_failed;
            runOnUiThread(() -> android.widget.Toast.makeText(this, getString(message, name),
                    android.widget.Toast.LENGTH_LONG).show());
        }, "subtitle-export").start();
    }

    @Override
    protected void onDestroy() {
        SubtitleReview.dismiss(this);
        super.onDestroy();
        if (voice_text == findViewById(R.id.voice_text)) {
            voice_text = full_voice_text = null;
            textview_recognizing = textview_overlaying = textview_status_summary = null;
            view_status_dot = null;
        }
        if (!isFinishing()) return;
        stop_create_overlay_translation_text();
        stop_create_overlay_mic_button();
        stop_voice_recognizer();
        //audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, mStreamVolume, AudioManager.ADJUST_SAME);
        setNotifVolume(mStreamVolume, 0);
    }

    public void setup_src_spinner(ArrayList<String> supported_languages) {
        src_countries_dialects = new HashMap<>();
        for (int i = 0; i < supported_languages.size(); i++) {
            src_countries_dialects.put(supported_languages.get(i), src_dialects[i]);
        }
        Collections.sort(supported_languages);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, R.layout.spinner_textview_align, supported_languages) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setText(displayLanguage(getItem(position)));
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getDropDownView(position, convertView, parent);
                view.setText(displayLanguage(getItem(position)));
                view.setOnTouchListener((v, event) -> {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        AlphaAnimation blink = new AlphaAnimation(1.0f, 0.2f);
                        blink.setDuration(100);
                        blink.setRepeatMode(Animation.REVERSE);
                        blink.setRepeatCount(2);
                        v.startAnimation(blink);
                    }
                    return false;
                });
                return view;
            }
        };
        adapter.setDropDownViewResource(R.layout.spinner_textview_align);
        spinner_src_languages.setAdapter(adapter);
        spinner_src_languages.setSelection(supported_languages.indexOf("Thai"));
    }

    public void setup_dst_spinner(ArrayList<String> supported_languages) {
        Collections.sort(supported_languages);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, R.layout.spinner_textview_align, supported_languages) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setText(displayLanguage(getItem(position)));
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getDropDownView(position, convertView, parent);
                view.setText(displayLanguage(getItem(position)));
                view.setOnTouchListener((v, event) -> {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        AlphaAnimation blink = new AlphaAnimation(1.0f, 0.2f);
                        blink.setDuration(100);
                        blink.setRepeatMode(Animation.REVERSE);
                        blink.setRepeatCount(2);
                        v.startAnimation(blink);
                    }
                    return false;
                });
                return view;
            }
        };

        adapter.setDropDownViewResource(R.layout.spinner_textview_align);
        spinner_dst_languages.setAdapter(adapter);
        spinner_dst_languages.setSelection(supported_languages.indexOf("Chinese (Simplified)"));
    }

    // UI 只翻译显示名，底层值仍保持英文，避免影响识别/翻译逻辑。
    private String displayLanguage(String name) {
        if (name == null) {
            return "";
        }
        switch (name) {
            case "Thai": return "泰语";
            case "Chinese (Simplified)": return "简体中文";
            case "Chinese (Traditional)": return "繁体中文";
            case "English": return "英语";
            case "Japanese": return "日语";
            case "Korean": return "韩语";
            case "Vietnamese": return "越南语";
            case "Indonesian": return "印尼语";
            case "Malay": return "马来语";
            case "Burmese": return "缅甸语";
            case "Khmer": return "高棉语";
            case "Lao": return "老挝语";
            case "Filipino": return "菲律宾语";
            case "Hindi": return "印地语";
            case "Arabic": return "阿拉伯语";
            case "Russian": return "俄语";
            case "French": return "法语";
            case "German": return "德语";
            case "Spanish": return "西班牙语";
            case "Portuguese": return "葡萄牙语";
            default: return name;
        }
    }

    private void start_create_overlay_mic_button() {
        Intent i = new Intent(this, create_overlay_mic_button.class);
        startService(i);
    }

    private void stop_create_overlay_mic_button() {
        stopService(new Intent(this, create_overlay_mic_button.class));
    }

    private void start_create_overlay_translation_text() {
        Intent i = new Intent(this, create_overlay_translation_text.class);
        startService(i);
    }

    private void stop_create_overlay_translation_text() {
        stopService(new Intent(this, create_overlay_translation_text.class));
    }

    private void stop_voice_recognizer() {
        stopService(new Intent(this, AudioCaptureService.class));
    }

    public void setText(final TextView tv, final String text){
        new Handler(Looper.getMainLooper()).post(() -> tv.setText(text));
        //runOnUiThread(() -> tv.setText(text));
    }

    private void requestMediaProjectionForOverlay() {
        MediaProjectionManager projectionManager = (MediaProjectionManager)getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        Intent captureIntent = projectionManager.createScreenCaptureIntent();
        mediaProjectionLauncher.launch(captureIntent);
    }

    private void startAudioCaptureServiceReady(int resultCode, Intent data) {
        Intent prepareIntent = new Intent(this, AudioCaptureService.class);
        prepareIntent.setAction(AudioCaptureService.ACTION_PREPARE_CAPTURE);
        prepareIntent.putExtra(AudioCaptureService.EXTRA_RESULT_CODE, resultCode);
        prepareIntent.putExtra(AudioCaptureService.EXTRA_RESULT_DATA, data);
        startForegroundService(prepareIntent);

        Intent startIntent = new Intent(this, AudioCaptureService.class);
        startIntent.setAction(AudioCaptureService.ACTION_START_CAPTURE);
        startService(startIntent);
    }

    private void stopAudioCaptureService() {
        stopService(new Intent(this, AudioCaptureService.class));
        RECOGNIZING_STATUS.IS_RECOGNIZING = false;
    }

    private int getSpinnerIndexByDialectCode(ArrayList<String> supportedLanguages, String targetDialectCode) {
        if (targetDialectCode == null || targetDialectCode.isEmpty()) return 0;

        if (targetDialectCode.equalsIgnoreCase("zh-CN")) {
            targetDialectCode = "cmn-Hans-CN";
        }

        for (int i = 0; i < supportedLanguages.size(); i++) {
            String displayName = supportedLanguages.get(i);
            String dialectCode = src_countries_dialects.get(displayName); // Returns "id-ID", "id", or "en-US"

            if (dialectCode != null) {
                if (dialectCode.equalsIgnoreCase(targetDialectCode)) {
                    return i;
                }
            }
        }
        return 0;
    }


    private static final class ProfileDraft {
        LLMTranslate.Profile profile;
        boolean expanded;
        String testSummary = "";
        int testColor = 0;

        ProfileDraft(LLMTranslate.Profile p, boolean expanded) {
            this.profile = new LLMTranslate.Profile(p.provider, p.baseUrl, p.model, p.apiKey);
            this.expanded = expanded;
        }
    }

    private void showTranslationSettingsDialog() {
        SharedPreferences p = LLMTranslate.prefs(this);

        View view = getLayoutInflater().inflate(R.layout.dialog_translation_settings, null, false);
        SwitchCompat swEnabled = view.findViewById(R.id.switch_llm_enabled);
        SwitchCompat swCloudAsr = view.findViewById(R.id.switch_cloud_asr_enabled);
        View cloudAsrConfig = view.findViewById(R.id.container_cloud_asr_config);
        Spinner spCloudAsrProvider = view.findViewById(R.id.spinner_cloud_asr_provider);
        View rowCloudAsrBaseUrl = view.findViewById(R.id.row_cloud_asr_base_url);
        EditText etCloudAsrBaseUrl = view.findViewById(R.id.input_cloud_asr_base_url);
        EditText etCloudAsrKey = view.findViewById(R.id.input_cloud_asr_api_key);
        TextView btnCloudAsrToggleKey = view.findViewById(R.id.btn_cloud_asr_toggle_key);
        EditText etCloudAsrModel = view.findViewById(R.id.input_cloud_asr_model);
        bindPasswordToggle(etCloudAsrKey, btnCloudAsrToggleKey);
        TextView btnFontSmall = view.findViewById(R.id.btn_font_small);
        view.findViewById(R.id.btn_caption_apps).setOnClickListener(v -> ForegroundFilter.choose(this));
        TextView btnFontMedium = view.findViewById(R.id.btn_font_medium);
        TextView btnFontLarge = view.findViewById(R.id.btn_font_large);
        LinearLayout profilesContainer = view.findViewById(R.id.container_llm_profiles);
        View btnAddProfile = view.findViewById(R.id.btn_add_profile);
        EditText etGlossary = view.findViewById(R.id.input_llm_glossary);
        EditText etNames = view.findViewById(R.id.input_name_lexicon);
        View advancedRow = view.findViewById(R.id.row_advanced_toggle);
        View advancedContainer = view.findViewById(R.id.container_advanced_settings);
        ImageView advancedArrow = view.findViewById(R.id.icon_advanced_arrow);

        final int[] selectedFontSize = {p.getInt(create_overlay_translation_text.KEY_FONT_SIZE, 1)};
        TextView[] fontButtons = {btnFontSmall, btnFontMedium, btnFontLarge};
        Runnable updateFontSegments = () -> {
            for (int i = 0; i < fontButtons.length; i++) {
                boolean active = (i == selectedFontSize[0]);
                fontButtons[i].setBackgroundResource(active ? R.drawable.bg_segment_active : 0);
                fontButtons[i].setTextColor(getColor(active ? R.color.text_on_accent : R.color.text_secondary));
            }
        };
        updateFontSegments.run();
        for (int i = 0; i < fontButtons.length; i++) {
            final int mode = i;
            fontButtons[i].setOnClickListener(v -> {
                selectedFontSize[0] = mode;
                updateFontSegments.run();
            });
        }

        Spinner scene = view.findViewById(R.id.spinner_thai_scene);
        scene.setAdapter(new ArrayAdapter<>(this, R.layout.spinner_textview_align,
                getResources().getStringArray(R.array.thai_scenes)));
        scene.setSelection(p.getInt(ThaiScene.MODE, ThaiScene.AUTO));
        SwitchCompat preview = view.findViewById(R.id.switch_thai_preview);
        preview.setChecked(p.getBoolean(LiveSpeech.PREVIEW, false));
        SwitchCompat dual = view.findViewById(R.id.switch_thai_dual);
        dual.setChecked(p.getBoolean(ThaiScene.DUAL, false));
        SwitchCompat correction = view.findViewById(R.id.switch_translation_correction);
        correction.setChecked(p.getBoolean(LLMTranslate.KEY_CORRECTION, true));
        swEnabled.setChecked(p.getBoolean("llm_enabled", false));
        boolean cloudAsrOn = p.getBoolean(CloudAsr.KEY_ENABLED, false);
        swCloudAsr.setChecked(cloudAsrOn);
        cloudAsrConfig.setVisibility(cloudAsrOn ? View.VISIBLE : View.GONE);
        swCloudAsr.setOnCheckedChangeListener((btn, checked) ->
                cloudAsrConfig.setVisibility(checked ? View.VISIBLE : View.GONE));

        List<String> asrProviderLabels = new ArrayList<>();
        for (CloudAsr.AsrPreset ap : CloudAsr.PRESETS) {
            asrProviderLabels.add(ap.label);
        }
        ArrayAdapter<String> asrProviderAdapter = new ArrayAdapter<>(
                this, R.layout.spinner_textview_align, asrProviderLabels);
        asrProviderAdapter.setDropDownViewResource(R.layout.spinner_textview_align);
        spCloudAsrProvider.setAdapter(asrProviderAdapter);

        final String[] selectedAsrProvider = {p.getString(CloudAsr.KEY_PROVIDER, "groq")};
        spCloudAsrProvider.setSelection(CloudAsr.findPresetIndex(selectedAsrProvider[0]), false);
        rowCloudAsrBaseUrl.setVisibility("custom".equals(selectedAsrProvider[0]) ? View.VISIBLE : View.GONE);
        etCloudAsrBaseUrl.setText(p.getString(CloudAsr.KEY_BASE_URL, ""));
        etCloudAsrKey.setText(p.getString(CloudAsr.KEY_API_KEY, ""));
        String savedAsrModel = p.getString(CloudAsr.KEY_MODEL, "");
        etCloudAsrModel.setText(savedAsrModel.isEmpty()
                ? CloudAsr.findPreset(selectedAsrProvider[0]).defaultModel
                : savedAsrModel);

        spCloudAsrProvider.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                CloudAsr.AsrPreset chosen = CloudAsr.PRESETS.get(pos);
                if (chosen.id.equals(selectedAsrProvider[0])) return;
                CloudAsr.AsrPreset old = CloudAsr.findPreset(selectedAsrProvider[0]);
                selectedAsrProvider[0] = chosen.id;
                boolean custom = "custom".equals(chosen.id);
                rowCloudAsrBaseUrl.setVisibility(custom ? View.VISIBLE : View.GONE);
                String curModel = etCloudAsrModel.getText().toString().trim();
                if (!custom && (curModel.isEmpty() || curModel.equals(old.defaultModel))) {
                    etCloudAsrModel.setText(chosen.defaultModel);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        etGlossary.setText(p.getString("llm_glossary", LLMTranslate.DEFAULT_GLOSSARY));
        etNames.setText(p.getString(NameLexicon.KEY, NameLexicon.DEFAULT));

        List<LLMTranslate.Profile> saved = LLMTranslate.loadProfiles(this);
        List<ProfileDraft> drafts = new ArrayList<>();
        for (int i = 0; i < saved.size(); i++) {
            boolean expand = (saved.size() == 1) || (i == 0 && saved.get(i).apiKey.isEmpty());
            drafts.add(new ProfileDraft(saved.get(i), expand));
        }

        List<String> providerLabels = new ArrayList<>();
        for (LLMTranslate.ProviderPreset preset : LLMTranslate.PRESETS) {
            providerLabels.add(preset.label);
        }

        Runnable[] renderHolder = new Runnable[1];
        renderHolder[0] = () -> {
            profilesContainer.removeAllViews();
            for (int idx = 0; idx < drafts.size(); idx++) {
                final int position = idx;
                final ProfileDraft draft = drafts.get(idx);
                View card = getLayoutInflater().inflate(R.layout.item_llm_profile, profilesContainer, false);

                View headerRow = card.findViewById(R.id.row_profile_header);
                TextView tvRank = card.findViewById(R.id.text_profile_rank);
                TextView tvTitle = card.findViewById(R.id.text_profile_title);
                TextView tvSubtitle = card.findViewById(R.id.text_profile_subtitle);
                View btnUp = card.findViewById(R.id.btn_profile_up);
                View btnDown = card.findViewById(R.id.btn_profile_down);
                ImageView ivArrow = card.findViewById(R.id.icon_profile_arrow);
                View body = card.findViewById(R.id.container_profile_body);

                Spinner spProvider = card.findViewById(R.id.spinner_profile_provider);
                View rowBaseUrl = card.findViewById(R.id.row_profile_base_url);
                EditText etBaseUrl = card.findViewById(R.id.input_profile_base_url);
                EditText etApiKey = card.findViewById(R.id.input_profile_api_key);
                TextView btnToggleKey = card.findViewById(R.id.btn_profile_toggle_key);
                bindPasswordToggle(etApiKey, btnToggleKey);
                EditText etModel = card.findViewById(R.id.input_profile_model);
                TextView btnFetch = card.findViewById(R.id.btn_profile_fetch_models);
                TextView btnTest = card.findViewById(R.id.btn_profile_test);
                TextView tvTestResult = card.findViewById(R.id.text_profile_test_result);
                View btnDelete = card.findViewById(R.id.btn_profile_delete);

                tvRank.setText(String.valueOf(position + 1));
                tvRank.setBackgroundResource(position == 0 ? R.drawable.bg_badge_primary : R.drawable.bg_badge_secondary);

                Runnable updateHeaderSummary = () -> {
                    LLMTranslate.ProviderPreset preset = LLMTranslate.findPreset(draft.profile.provider);
                    String roleTag = (position == 0) ? " · 首选" : (" · 备选 " + position);
                    tvTitle.setText(preset.label + roleTag);
                    String modelText = draft.profile.model.isEmpty() ? "未选模型" : draft.profile.model;
                    if (draft.profile.apiKey.isEmpty()) {
                        tvSubtitle.setText(modelText + " · 未填 Key");
                    } else if (!draft.testSummary.isEmpty()) {
                        tvSubtitle.setText(modelText + " · " + draft.testSummary);
                    } else {
                        tvSubtitle.setText(modelText);
                    }
                };
                updateHeaderSummary.run();

                btnUp.setVisibility(position > 0 ? View.VISIBLE : View.INVISIBLE);
                btnDown.setVisibility(position < drafts.size() - 1 ? View.VISIBLE : View.INVISIBLE);
                btnUp.setOnClickListener(v -> {
                    if (position > 0) {
                        Collections.swap(drafts, position, position - 1);
                        renderHolder[0].run();
                    }
                });
                btnDown.setOnClickListener(v -> {
                    if (position < drafts.size() - 1) {
                        Collections.swap(drafts, position, position + 1);
                        renderHolder[0].run();
                    }
                });

                body.setVisibility(draft.expanded ? View.VISIBLE : View.GONE);
                ivArrow.setRotation(draft.expanded ? 180f : 0f);
                headerRow.setOnClickListener(v -> {
                    draft.expanded = !draft.expanded;
                    body.setVisibility(draft.expanded ? View.VISIBLE : View.GONE);
                    ivArrow.animate().rotation(draft.expanded ? 180f : 0f).setDuration(150).start();
                });

                ArrayAdapter<String> providerAdapter = new ArrayAdapter<>(
                        this, R.layout.spinner_textview_align, providerLabels);
                providerAdapter.setDropDownViewResource(R.layout.spinner_textview_align);
                spProvider.setAdapter(providerAdapter);
                int presetIdx = LLMTranslate.findPresetIndex(draft.profile.provider);
                spProvider.setSelection(presetIdx, false);

                boolean isCustom = "custom".equals(draft.profile.provider);
                rowBaseUrl.setVisibility(isCustom ? View.VISIBLE : View.GONE);
                etBaseUrl.setText(draft.profile.baseUrl);
                etApiKey.setText(draft.profile.apiKey);
                etModel.setText(draft.profile.model);

                if (!draft.testSummary.isEmpty()) {
                    tvTestResult.setText(draft.testSummary);
                    if (draft.testColor != 0) tvTestResult.setTextColor(draft.testColor);
                }

                spProvider.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                        LLMTranslate.ProviderPreset selected = LLMTranslate.PRESETS.get(pos);
                        if (selected.id.equals(draft.profile.provider)) return;
                        LLMTranslate.ProviderPreset oldPreset = LLMTranslate.findPreset(draft.profile.provider);
                        draft.profile.provider = selected.id;
                        boolean custom = "custom".equals(selected.id);
                        rowBaseUrl.setVisibility(custom ? View.VISIBLE : View.GONE);
                        if (!custom) {
                            draft.profile.baseUrl = selected.baseUrl;
                            etBaseUrl.setText(selected.baseUrl);
                            if (draft.profile.model.isEmpty() || draft.profile.model.equals(oldPreset.defaultModel)) {
                                draft.profile.model = selected.defaultModel;
                                etModel.setText(selected.defaultModel);
                            }
                        }
                        draft.testSummary = "";
                        tvTestResult.setText("");
                        updateHeaderSummary.run();
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {}
                });

                etBaseUrl.addTextChangedListener(new SimpleTextWatcher(s -> draft.profile.baseUrl = s.trim()));
                etApiKey.addTextChangedListener(new SimpleTextWatcher(s -> {
                    draft.profile.apiKey = s.trim();
                    updateHeaderSummary.run();
                }));
                etModel.addTextChangedListener(new SimpleTextWatcher(s -> {
                    draft.profile.model = s.trim();
                    updateHeaderSummary.run();
                }));

                btnFetch.setOnClickListener(v -> {
                    LLMTranslate.ProviderPreset preset = LLMTranslate.findPreset(draft.profile.provider);
                    if (draft.profile.apiKey.isEmpty() || draft.profile.baseUrl.isEmpty()) {
                        if (!preset.recommendedModels.isEmpty()) {
                            showModelPickerDialog(preset.label + " 推荐模型", preset.recommendedModels, chosen -> {
                                draft.profile.model = chosen;
                                etModel.setText(chosen);
                                updateHeaderSummary.run();
                            });
                        } else {
                            Toast.makeText(this, "请先填写接口地址和 API Key", Toast.LENGTH_SHORT).show();
                        }
                        return;
                    }
                    btnFetch.setEnabled(false);
                    btnFetch.setText("拉取中…");
                    LLMTranslate.fetchModelsAsync(draft.profile.baseUrl, draft.profile.apiKey, (ok, models, err) -> {
                        btnFetch.setEnabled(true);
                        btnFetch.setText(R.string.settings_fetch_models);
                        Set<String> merged = new LinkedHashSet<>();
                        if (ok && models != null) {
                            merged.addAll(models);
                        }
                        merged.addAll(preset.recommendedModels);
                        if (merged.isEmpty()) {
                            Toast.makeText(this, "拉取失败：" + (err == null ? "无可用模型" : err), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String title = ok
                                ? ("选择轻量模型（共 " + merged.size() + " 个）")
                                : ("拉取失败(" + err + ")，显示推荐模型");
                        showModelPickerDialog(title, new ArrayList<>(merged), chosen -> {
                            draft.profile.model = chosen;
                            etModel.setText(chosen);
                            updateHeaderSummary.run();
                        });
                    });
                });

                btnTest.setOnClickListener(v -> {
                    btnTest.setEnabled(false);
                    tvTestResult.setTextColor(getColor(R.color.text_secondary));
                    tvTestResult.setText("测速中…");
                    LLMTranslate.testProfileAsync(draft.profile, (ok, elapsedMs, detail) -> {
                        btnTest.setEnabled(true);
                        if (ok) {
                            draft.testSummary = elapsedMs + "ms · " + detail;
                            draft.testColor = getColor(R.color.status_active);
                            tvTestResult.setTextColor(draft.testColor);
                            tvTestResult.setText("● " + draft.testSummary);
                        } else {
                            draft.testSummary = "失败: " + detail;
                            draft.testColor = getColor(R.color.status_danger);
                            tvTestResult.setTextColor(draft.testColor);
                            tvTestResult.setText("● " + draft.testSummary);
                        }
                        updateHeaderSummary.run();
                    });
                });

                btnDelete.setVisibility(drafts.size() > 1 ? View.VISIBLE : View.GONE);
                btnDelete.setOnClickListener(v -> {
                    if (drafts.size() > 1) {
                        drafts.remove(position);
                        renderHolder[0].run();
                    }
                });

                profilesContainer.addView(card);
            }
        };
        renderHolder[0].run();

        btnAddProfile.setOnClickListener(v -> {
            // Pick the first preset not already in the list for convenience.
            Set<String> used = new LinkedHashSet<>();
            for (ProfileDraft d : drafts) used.add(d.profile.provider);
            LLMTranslate.ProviderPreset nextPreset = LLMTranslate.PRESETS.get(0);
            for (LLMTranslate.ProviderPreset preset : LLMTranslate.PRESETS) {
                if (!used.contains(preset.id)) {
                    nextPreset = preset;
                    break;
                }
            }
            for (ProfileDraft d : drafts) d.expanded = false;
            drafts.add(new ProfileDraft(
                    new LLMTranslate.Profile(nextPreset.id, nextPreset.baseUrl, nextPreset.defaultModel, ""),
                    true
            ));
            renderHolder[0].run();
        });

        advancedRow.setOnClickListener(v -> {
            boolean expand = advancedContainer.getVisibility() != View.VISIBLE;
            advancedContainer.setVisibility(expand ? View.VISIBLE : View.GONE);
            advancedArrow.animate().rotation(expand ? 180f : 0f).setDuration(150).start();
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.settings_title)
                .setView(view)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    List<LLMTranslate.Profile> toSave = new ArrayList<>();
                    for (ProfileDraft draft : drafts) {
                        toSave.add(draft.profile);
                    }
                    LLMTranslate.saveProfiles(this, toSave);
                    CloudAsr.resetCooldown();
                    p.edit()
                            .putBoolean("llm_enabled", swEnabled.isChecked())
                            .putInt(ThaiScene.MODE, scene.getSelectedItemPosition())
                            .putBoolean(LiveSpeech.PREVIEW, preview.isChecked())
                            .putBoolean(ThaiScene.DUAL, dual.isChecked())
                            .putBoolean(LLMTranslate.KEY_CORRECTION, correction.isChecked())
                            .putBoolean(CloudAsr.KEY_ENABLED, swCloudAsr.isChecked())
                            .putString(CloudAsr.KEY_PROVIDER, selectedAsrProvider[0])
                            .putString(CloudAsr.KEY_BASE_URL, etCloudAsrBaseUrl.getText().toString().trim())
                            .putString(CloudAsr.KEY_API_KEY, etCloudAsrKey.getText().toString().trim())
                            .putString(CloudAsr.KEY_MODEL, etCloudAsrModel.getText().toString().trim())
                            .putInt(create_overlay_translation_text.KEY_FONT_SIZE, selectedFontSize[0])
                            .putString("llm_glossary", etGlossary.getText().toString().trim())
                            .putString(NameLexicon.KEY, etNames.getText().toString().trim())
                            .apply();
                    create_overlay_translation_text.refreshFontSizes();
                    if (swCloudAsr.isChecked() && CloudAsr.resolveApiKey(this).isEmpty()) {
                        Toast.makeText(this, "已保存（请填写云端识别 Key，否则自动用本地离线识别）", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, R.string.toast_settings_saved, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.94);
                dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
    }

    private interface OnModelPicked {
        void onPicked(String model);
    }

    private void bindPasswordToggle(EditText editText, TextView toggleBtn) {
        if (editText == null || toggleBtn == null) return;
        final boolean[] visible = {false};
        toggleBtn.setOnClickListener(v -> {
            visible[0] = !visible[0];
            int sel = editText.getSelectionEnd();
            editText.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | (visible[0] ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            if (sel >= 0) editText.setSelection(Math.min(sel, editText.getText().length()));
            toggleBtn.setText(visible[0] ? "隐藏" : "显示");
        });
    }

    private void showModelPickerDialog(String title, List<String> models, OnModelPicked cb) {
        String[] items = models.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, (d, which) -> cb.onPicked(items[which]))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private static final class SimpleTextWatcher implements TextWatcher {
        private final java.util.function.Consumer<String> onChanged;

        SimpleTextWatcher(java.util.function.Consumer<String> onChanged) {
            this.onChanged = onChanged;
        }

        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(Editable s) {
            onChanged.accept(s == null ? "" : s.toString());
        }
    }
}
