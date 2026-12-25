package com.sunkaiwei.translator;

import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private TextView zhText;
    private TextView viText;
    private TextView netText;
    private TextView sub;
    private EditText input;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String lastVi = "";

    private final Map<String, String> dict = new HashMap<>();
    private int maxKeyLen = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        loadDict();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 72, 48, 48);

        TextView title = new TextView(this);
        title.setText("中越随身翻译");
        title.setTextSize(24);
        root.addView(title);

        sub = new TextView(this);
        sub.setText("词库 " + dict.size() + " 条 · 输入中文点翻译");
        sub.setTextSize(12);
        sub.setTextColor(0xFF888888);
        root.addView(sub);

        input = new EditText(this);
        input.setHint("输入中文，或点这里用键盘麦克风说话");
        input.setTextSize(20);
        LinearLayout.LayoutParams lp0 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp0.topMargin = 20;
        root.addView(input, lp0);

        Button translateBtn = new Button(this);
        translateBtn.setText("翻译成越南语");
        translateBtn.setTextSize(20);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 160);
        root.addView(translateBtn, lp1);
        translateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = input.getText().toString().trim();
                if (t.length() == 0) {
                    Toast.makeText(MainActivity.this, "先输入中文",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                zhText.setText(t);
                translate(t);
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
        viText.setTextSize(28);
        viText.setTextColor(0xFF0A6B3D);
        root.addView(viText);

        TextView netLabel = new TextView(this);
        netLabel.setText("网络参考（跳过不看也行）");
        netLabel.setTextSize(12);
        netLabel.setTextColor(0xFF999999);
        LinearLayout.LayoutParams lpNet = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpNet.topMargin = 18;
        root.addView(netLabel, lpNet);

        netText = new TextView(this);
        netText.setText("");
        netText.setTextSize(16);
        netText.setTextColor(0xFF777777);
        root.addView(netText);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = 24;
        root.addView(btnRow, lp3);

        Button speak = new Button(this);
        speak.setText("朗读");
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
                input.setText("");
                zhText.setText("—");
                viText.setText("—");
                lastVi = "";
            }
        });
        btnRow.addView(clear, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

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
                }
            }
        });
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
            sub.setText("词库加载失败");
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

    private boolean looksVietnamese(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim();
        if (t.length() == 0 || t.length() > 200) {
            return false;
        }
        boolean hasLatin = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 0x4E00 && c <= 0x9FFF) {
                return false;
            }
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= 0x00C0 && c <= 0x1EF9)) {
                hasLatin = true;
            }
            if (c == '\uFFFD') {
                return false;
            }
        }
        return hasLatin;
    }

    private void translate(final String text) {
        String local = translateOffline(text);
        boolean localBad = local.startsWith("（词库中没有");
        viText.setText(local);
        netText.setText("");
        if (!localBad) {
            lastVi = local.replace("\n\n（离线词典直译，仅供参考）", "");
        }
        sub.setText("翻译中…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String remote = null;
                try {
                    String url = "https://api.mymemory.translated.net/get?q="
                            + URLEncoder.encode(text, "UTF-8")
                            + "&langpair=zh-CN|vi";
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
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
                final String r = remote;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (r != null && looksVietnamese(r) && !r.equals(lastVi)) {
                            netText.setText(r);
                            sub.setText("词库 " + dict.size() + " 条 · 网络参考已更新");
                        } else {
                            netText.setText("");
                            sub.setText("词库 " + dict.size() + " 条 · 只用离线结果");
                        }
                    }
                });
            }
        }).start();
    }

    private void speakVi() {
        if (lastVi.length() == 0) {
            Toast.makeText(this, "先翻译一句", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ttsReady) {
            Toast.makeText(this, "系统没有越南语语音包，只能看文字",
                    Toast.LENGTH_LONG).show();
            return;
        }
        tts.speak(lastVi, TextToSpeech.QUEUE_FLUSH, null);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
