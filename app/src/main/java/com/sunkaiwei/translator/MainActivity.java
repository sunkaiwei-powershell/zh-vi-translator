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
    private final Map<String, Integer> prio = new HashMap<>();
    private int maxKeyLen = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 保持屏幕常亮，方便长时间对屏展示和传输文件
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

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
        translateBtn.setMinHeight(160);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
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
                String[] parts = line.split("\t", -1);
                if (parts.length < 2) {
                    continue;
                }
                String k = parts[0].trim();
                String v = parts[1].trim();
                int p = 1;
                if (parts.length >= 3) {
                    try {
                        p = Integer.parseInt(parts[2].trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (k.length() > 0) {
                    dict.put(k, v);
                    prio.put(k, p);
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

    private static boolean better(int c, int p, int tk, int bc, int bp, int bt) {
        if (c != bc) {
            return c > bc;
        }
        if (tk != bt) {
            return tk < bt;
        }
        return p > bp;
    }

    private String translateOffline(String raw) {
        return translateOffline(raw, 0);
    }

    private String translateOffline(String raw, int depth) {
        String t = raw.trim();
        String[] punct = {"？", "?", "！", "!", "。", ".", "，", ",", "、", " "};
        for (String p : punct) {
            t = t.replace(p, "");
        }
        if (t.length() == 0) {
            return "";
        }
        String exact = dict.get(t);
        if (exact != null && exact.length() > 0) {
            return exact;
        }
        // 分句：另外/顺便/然后… 各自成句，避免整句语序错乱
        if (depth < 2) {
            String[] seps = {"另外", "顺便", "然后", "还有", "而且", "并且"};
            for (String sep : seps) {
                int idx = t.indexOf(sep);
                if (idx > 0 && idx + sep.length() < t.length()) {
                    String a = translateOffline(t.substring(0, idx), depth + 1);
                    String b = translateOffline(t.substring(idx + sep.length()), depth + 1);
                    if (a.length() > 0 && b.length() > 0
                            && !a.startsWith("（") && !b.startsWith("（")) {
                        return a + " " + b;
                    }
                }
            }
        }
        int n = t.length();
        // 动态规划分词：优先覆盖字数，其次词数少，再次词典优先级高
        int[] cov = new int[n + 1];
        int[] pr = new int[n + 1];
        int[] tk = new int[n + 1];
        String[] pickVi = new String[n + 1];
        int[] pickLen = new int[n + 1];
        boolean[] pickUnknown = new boolean[n + 1];

        for (int i = n - 1; i >= 0; i--) {
            int bc = cov[i + 1];
            int bp = pr[i + 1];
            int bt = tk[i + 1] + 1;
            pickVi[i] = null;
            pickLen[i] = 1;
            pickUnknown[i] = true;
            int maxLen = Math.min(maxKeyLen, n - i);
            for (int len = maxLen; len >= 1; len--) {
                String sub2 = t.substring(i, i + len);
                String v = dict.get(sub2);
                if (v == null) {
                    continue;
                }
                Integer pObj = prio.get(sub2);
                int c = len + cov[i + len];
                int q = (pObj == null ? 1 : pObj) + pr[i + len];
                int k = tk[i + len] + 1;
                if (better(c, q, k, bc, bp, bt)) {
                    bc = c;
                    bp = q;
                    bt = k;
                    pickVi[i] = v;
                    pickLen[i] = len;
                    pickUnknown[i] = false;
                }
            }
            cov[i] = bc;
            pr[i] = bp;
            tk[i] = bt;
        }

        StringBuilder sb = new StringBuilder();
        int i = 0;
        int unknown = 0;
        while (i < n) {
            String v = pickVi[i];
            if (pickUnknown[i] || v == null) {
                sb.append(t.charAt(i));
                unknown++;
                i += pickLen[i];
                continue;
            }
            if (v.length() > 0) {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ' ') {
                    sb.append(" ");
                }
                sb.append(v);
            }
            i += pickLen[i];
        }
        String out = sb.toString().trim();
        // 越南语形容词后置：gần nhất khách sạn -> khách sạn gần nhất
        String[] mods = {"gần nhất", "tốt nhất", "rẻ nhất", "nhanh nhất", "đẹp nhất"};
        for (String m : mods) {
            if (out.startsWith(m + " ")) {
                out = out.substring(m.length() + 1) + " " + m;
                break;
            }
        }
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
