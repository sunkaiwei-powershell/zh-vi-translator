package com.sunkaiwei.translator;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_AUDIO_PERM = 1002;

    private TextView zhText;
    private TextView viText;
    private TextView sub;
    private EditText manualInput;
    private Button talk;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String lastVi = "";

    private final Map<String, String> dict = new HashMap<>();
    private int maxKeyLen = 1;

    private OfflineRecognizer recognizer = null;
    private volatile boolean recording = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        loadDict();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 72, 48, 48);

        TextView title = new TextView(this);
        title.setText("中越随身翻译（离线）");
        title.setTextSize(24);
        root.addView(title);

        sub = new TextView(this);
        sub.setText("词库 " + dict.size() + " 条 · 加载模型中…");
        sub.setTextSize(12);
        sub.setTextColor(0xFF888888);
        root.addView(sub);

        talk = new Button(this);
        talk.setText("加载语音模型…");
        talk.setTextSize(20);
        talk.setEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 180);
        lp.topMargin = 36;
        root.addView(talk, lp);

        Button importBtn = new Button(this);
        importBtn.setText("下载语音模型（239MB，需 WiFi）");
        root.addView(importBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                downloadModel();
            }
        });
        talk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (recording) {
                    stopRec();
                } else if (recognizer == null) {
                    manualInput.requestFocus();
                    android.view.inputmethod.InputMethodManager imm =
                            (android.view.inputmethod.InputMethodManager)
                                    getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.showSoftInput(manualInput,
                                android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    }
                    Toast.makeText(MainActivity.this,
                            "点输入框，用键盘上的麦克风说话，或直接打字，然后点翻译",
                            Toast.LENGTH_LONG).show();
                } else {
                    startRec();
                }
            }
        });

        TextView zhLabel = new TextView(this);
        zhLabel.setText("中文");
        zhLabel.setTextSize(12);
        zhLabel.setTextColor(0xFF888888);
        root.addView(zhLabel);

        zhText = new TextView(this);
        zhText.setText("—");
        zhText.setTextSize(20);
        root.addView(zhText);

        TextView viLabel = new TextView(this);
        viLabel.setText("Tiếng Việt");
        viLabel.setTextSize(12);
        viLabel.setTextColor(0xFF888888);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = 28;
        root.addView(viLabel, lp2);

        viText = new TextView(this);
        viText.setText("—");
        viText.setTextSize(26);
        viText.setTextColor(0xFF0A6B3D);
        root.addView(viText);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = 28;
        root.addView(btnRow, lp3);

        Button speak = new Button(this);
        speak.setText("朗读越南语");
        speak.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speakVi();
            }
        });
        btnRow.addView(speak, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button clear = new Button(this);
        clear.setText("清空");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                zhText.setText("—");
                viText.setText("—");
                lastVi = "";
            }
        });
        btnRow.addView(clear, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView manualLabel = new TextView(this);
        manualLabel.setText("识别结果在这里，可修改；改完点翻译");
        manualLabel.setTextSize(12);
        manualLabel.setTextColor(0xFF888888);
        LinearLayout.LayoutParams lp4 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp4.topMargin = 36;
        root.addView(manualLabel, lp4);

        manualInput = new EditText(this);
        manualInput.setHint("输入中文");
        root.addView(manualInput);

        Button translateBtn = new Button(this);
        translateBtn.setText("翻译");
        translateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = manualInput.getText().toString().trim();
                if (t.length() > 0) {
                    zhText.setText(t);
                    translate(t);
                }
            }
        });
        root.addView(translateBtn);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    tts.setLanguage(new Locale("vi", "VN"));
                    Locale cur = tts.getLanguage();
                    ttsReady = cur != null && "vi".equals(cur.getLanguage());
                    if (!ttsReady) {
                        Toast.makeText(MainActivity.this,
                                "没有越南语语音包，朗读已关闭（避免读成拼音）",
                                Toast.LENGTH_LONG).show();
                    }
                }
            }
        });

        loadModel();
    }

    private File modelDir() {
        return new File(getExternalFilesDir(null), "sensevoice");
    }

    private void loadModel() {
        final File ext = modelDir();
        final File em = new File(ext, "model.int8.onnx");
        final File et = new File(ext, "tokens.txt");
        if (em.exists() && et.exists()) {
            initRecognizer(em, et);
            return;
        }
        final File inner = new File(getFilesDir(), "sensevoice");
        final File im = new File(inner, "model.int8.onnx");
        final File it = new File(inner, "tokens.txt");
        if (im.exists() && it.exists()) {
            initRecognizer(im, it);
            return;
        }
        sub.setText("首次启动，正在释放内置模型…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    copyAssetDir("sensevoice", inner);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            sub.setText("内置模型已释放，加载中…");
                            initRecognizer(im, it);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            talk.setText("点这里用输入法说话");
                            talk.setEnabled(true);
                            sub.setText("词库 " + dict.size()
                                    + " 条 · 网络翻译 · 语音用输入法麦克风");
                        }
                    });
                }
            }
        }).start();
    }

    private void initRecognizer(final File model, final File tokens) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    OfflineRecognizerConfig config = new OfflineRecognizerConfig();
                    config.setFeatConfig(new FeatureConfig(16000, 80, 0f));
                    OfflineModelConfig mc = new OfflineModelConfig();
                    OfflineSenseVoiceModelConfig sv = new OfflineSenseVoiceModelConfig();
                    sv.setModel(model.getAbsolutePath());
                    sv.setLanguage("zh");
                    sv.setUseInverseTextNormalization(true);
                    mc.setSenseVoice(sv);
                    mc.setTokens(tokens.getAbsolutePath());
                    mc.setNumThreads(2);
                    mc.setProvider("cpu");
                    config.setModelConfig(mc);
                    config.setDecodingMethod("greedy_search");
                    recognizer = new OfflineRecognizer(getAssets(), config);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            talk.setText("点击说话（中文）");
                            talk.setEnabled(true);
                            sub.setText("词库 " + dict.size()
                                    + " 条 · SenseVoice · 无需网络");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            talk.setText("模型加载失败");
                            sub.setText("模型加载失败: " + e.getMessage());
                            Toast.makeText(MainActivity.this,
                                    "模型加载失败: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void copyAssetDir(String assetPath, File dest) throws java.io.IOException {
        String[] list = getAssets().list(assetPath);
        if (list == null || list.length == 0) {
            dest.getParentFile().mkdirs();
            InputStream in = getAssets().open(assetPath);
            FileOutputStream out = new FileOutputStream(dest);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            out.close();
            return;
        }
        dest.mkdirs();
        for (String name : list) {
            copyAssetDir(assetPath + "/" + name, new File(dest, name));
        }
    }

    private void startRec() {
        if (recognizer == null) {
            Toast.makeText(this, "模型还没就绪", Toast.LENGTH_SHORT).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                    REQ_AUDIO_PERM);
            return;
        }
        recording = true;
        talk.setText("正在听… 说完点这里");
        new Thread(new Runnable() {
            @Override
            public void run() {
                AudioRecord ar = null;
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                String text = "";
                try {
                    int rate = 16000;
                    int bufSize = AudioRecord.getMinBufferSize(rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT);
                    if (bufSize <= 0) {
                        bufSize = 8192;
                    }
                    ar = new AudioRecord(MediaRecorder.AudioSource.MIC, rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, bufSize * 2);
                    ar.startRecording();
                    byte[] buf = new byte[4096];
                    while (recording) {
                        int n = ar.read(buf, 0, buf.length);
                        if (n > 0) {
                            baos.write(buf, 0, n);
                        }
                    }
                    byte[] raw = baos.toByteArray();
                    float[] samples = new float[raw.length / 2];
                    for (int i = 0; i < samples.length; i++) {
                        short s = (short) ((raw[2 * i] & 0xFF)
                                | (raw[2 * i + 1] << 8));
                        samples[i] = s / 32768.0f;
                    }
                    OfflineStream stream = recognizer.createStream();
                    stream.acceptWaveform(samples, 16000);
                    recognizer.decode(stream);
                    text = recognizer.getResult(stream).getText();
                    stream.release();
                    text = text.replaceAll("<\\|[^|]*\\|>", "").trim();
                } catch (Exception e) {
                    android.util.Log.e("TRANS", "rec err", e);
                } finally {
                    if (ar != null) {
                        try {
                            ar.stop();
                        } catch (Exception ignored) {
                        }
                        ar.release();
                    }
                }
                final String result = text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        talk.setText("点击说话（中文）");
                        if (result.length() > 0) {
                            zhText.setText(result);
                            manualInput.setText(result);
                            translate(result);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "没听清，再试一次", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void stopRec() {
        recording = false;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_AUDIO_PERM && results.length > 0
                && results[0] == PackageManager.PERMISSION_GRANTED) {
            startRec();
        }
    }

    private static final int REQ_PICK_MODEL = 3001;
    private static final int REQ_PICK_TOKENS = 3002;
    private static final String MIRROR =
            "https://hf-mirror.com/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/main/";

    private void downloadModel() {
        final File dir = modelDir();
        dir.mkdirs();
        sub.setText("连接下载源…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    downloadFile(MIRROR + "tokens.txt", new File(dir, "tokens.txt"));
                    downloadFile(MIRROR + "model.int8.onnx", new File(dir, "model.int8.onnx"));
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            sub.setText("下载完成，加载模型中…");
                            loadModel();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            sub.setText("下载失败: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void downloadFile(String urlStr, File dest) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        c.connect();
        int total = c.getContentLength();
        InputStream in = c.getInputStream();
        FileOutputStream out = new FileOutputStream(dest);
        byte[] buf = new byte[65536];
        int n;
        long done = 0;
        int lastPct = -1;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            done += n;
            if (total > 0) {
                final int pct = (int) (done * 100 / total);
                if (pct != lastPct && pct % 2 == 0) {
                    lastPct = pct;
                    final String name = dest.getName();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            sub.setText(name + " 下载中 " + pct + "%");
                        }
                    });
                }
            }
        }
        in.close();
        out.close();
        c.disconnect();
    }

    private void pickModelFile() {
        sub.setText("请选择 model.int8.onnx");
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(i, REQ_PICK_MODEL);
        } catch (Exception e) {
            Toast.makeText(this, "没有文件选择器", Toast.LENGTH_LONG).show();
        }
    }

    private void copyUriToFile(final Uri uri, final File dest, final Runnable onDone) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    dest.getParentFile().mkdirs();
                    InputStream in = getContentResolver().openInputStream(uri);
                    FileOutputStream out = new FileOutputStream(dest);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                    in.close();
                    out.close();
                } catch (Exception e) {
                    android.util.Log.e("TRANS", "copy err", e);
                }
                runOnUiThread(onDone);
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (req == REQ_PICK_MODEL) {
            sub.setText("正在复制模型…");
            copyUriToFile(uri, new File(modelDir(), "model.int8.onnx"), new Runnable() {
                @Override
                public void run() {
                    sub.setText("模型已复制，请选择 tokens.txt");
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.setType("*/*");
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i, REQ_PICK_TOKENS);
                }
            });
        } else if (req == REQ_PICK_TOKENS) {
            copyUriToFile(uri, new File(modelDir(), "tokens.txt"), new Runnable() {
                @Override
                public void run() {
                    sub.setText("tokens 已复制，加载模型中…");
                    loadModel();
                }
            });
        }
    }

    private void loadDict() {
        try {
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(getAssets().open("dict.tsv"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) {
                    continue;
                }
                String k = line.substring(0, tab).trim();
                String v = line.substring(tab + 1).trim();
                if (k.length() > 0 && v.length() > 0) {
                    dict.put(k, v);
                    if (k.length() > maxKeyLen) {
                        maxKeyLen = k.length();
                    }
                }
            }
            r.close();
        } catch (Exception e) {
            Toast.makeText(this, "词典加载失败: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private String translateOffline(String raw) {
        String t = raw.trim();
        String[] punct = {"？", "?", "！", "!", "。", ".", "，", ",", "、", " "};
        for (String p : punct) {
            t = t.replace(p, "");
        }
        if (t.length() == 0) {
            return "";
        }
        String exact = dict.get(t);
        if (exact != null) {
            return exact;
        }

        StringBuilder sb = new StringBuilder();
        int i = 0;
        int unknown = 0;
        while (i < t.length()) {
            String best = null;
            int bl = 0;
            int maxLen = Math.min(maxKeyLen, t.length() - i);
            for (int len = maxLen; len >= 1; len--) {
                String sub2 = t.substring(i, i + len);
                String v = dict.get(sub2);
                if (v != null) {
                    best = v;
                    bl = len;
                    break;
                }
            }
            if (best != null) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(best);
                i += bl;
            } else {
                sb.append(t.charAt(i));
                i++;
                unknown++;
            }
        }
        String out = sb.toString().trim();
        if (out.length() == 0) {
            return "（词库中没有这句）";
        }
        if (unknown * 2 > t.length()) {
            return out + "\n\n（离线词典直译，仅供参考）";
        }
        return out;
    }

    private void translate(final String text) {
        String local = translateOffline(text);
        viText.setText(local);
        if (local.length() > 0 && !local.startsWith("（词库中没有")) {
            lastVi = local.replace("\n\n（离线词典直译，仅供参考）", "");
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String remote = null;
                try {
                    String url = "https://api.mymemory.translated.net/get?q="
                            + java.net.URLEncoder.encode(text, "UTF-8")
                            + "&langpair=zh-CN|vi";
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    InputStream in = c.getInputStream();
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                    }
                    in.close();
                    String json = bo.toString("UTF-8");
                    int i = json.indexOf("\"translatedText\":\"");
                    if (i >= 0) {
                        int s = i + "\"translatedText\":\"".length();
                        int e = json.indexOf("\"", s);
                        if (e > s) {
                            remote = json.substring(s, e)
                                    .replace("&quot;", "\"")
                                    .replace("&#39;", "'")
                                    .replace("&amp;", "&");
                        }
                    }
                } catch (Exception e) {
                    android.util.Log.e("TRANS", "net err", e);
                }
                if (remote != null && remote.length() > 0) {
                    final String r = remote;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            viText.setText(r);
                            lastVi = r;
                        }
                    });
                }
            }
        }).start();
    }

    private void speakVi() {
        if (lastVi.length() == 0) {
            Toast.makeText(this, "先翻译一句", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ttsReady) {
            Toast.makeText(this, "系统缺少越南语语音包，无法朗读",
                    Toast.LENGTH_LONG).show();
            return;
        }
        tts.speak(lastVi, TextToSpeech.QUEUE_FLUSH, null);
    }

    @Override
    protected void onDestroy() {
        recording = false;
        if (recognizer != null) {
            recognizer.release();
        }
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
