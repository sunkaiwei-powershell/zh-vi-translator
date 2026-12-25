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
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private TextView zhText;
    private TextView viText;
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
        title.setText("中越随身翻译（离线）");
        title.setTextSize(24);
        root.addView(title);

        sub = new TextView(this);
        sub.setText("词库 " + dict.size() + " 条 · 完全离线");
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

        TextView hint = new TextView(this);
        hint.setText("词条级翻译：单词和常用短句最准；长句会逐词拼接，供对方意会。");
        hint.setTextSize(12);
        hint.setTextColor(0xFF999999);
        LinearLayout.LayoutParams lp4 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp4.topMargin = 20;
        root.addView(hint, lp4);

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
            return out + "\n\n（逐词拼接，仅供参考）";
        }
        return out;
    }

    private void translate(String text) {
        String out = translateOffline(text);
        viText.setText(out);
        if (!out.startsWith("（词库中没有")) {
            lastVi = out.replace("\n\n（逐词拼接，仅供参考）", "");
        }
        sub.setText("词库 " + dict.size() + " 条 · 完全离线");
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
