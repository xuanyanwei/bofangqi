package com.xuanlong.filmsearch;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private EditText searchBox;

    private static class Platform {
        final String name;
        final String desc;
        final String urlPrefix;
        final int color;

        Platform(String name, String desc, String urlPrefix, int color) {
            this.name = name;
            this.desc = desc;
            this.urlPrefix = urlPrefix;
            this.color = color;
        }
    }

    private static final Platform[] PLATFORMS = new Platform[] {
        new Platform("腾讯视频", "电视剧 · 电影 · 综艺",
                "https://v.qq.com/x/search/?q=", Color.rgb(0, 110, 255)),
        new Platform("爱奇艺", "《我是刑警》独播平台",
                "https://so.iqiyi.com/so/q_", Color.rgb(0, 170, 60)),
        new Platform("优酷", "电视剧 · 电影 · 动漫",
                "https://so.youku.com/search_video/q_", Color.rgb(20, 160, 220)),
        new Platform("B站", "番剧 · 影视 · 纪录片",
                "https://search.bilibili.com/all?keyword=", Color.rgb(251, 114, 153)),
        new Platform("芒果TV", "综艺 · 电视剧",
                "https://so.mgtv.com/so/k-", Color.rgb(255, 140, 0)),
        new Platform("央视网", "CCTV 节目 · 经典剧集",
                "https://search.cctv.com/search.php?qtext=", Color.rgb(200, 40, 40)),
    };

    private static final String[] EXAMPLES = new String[] {
        "我是刑警", "神探狄仁杰", "大唐狄公案"
    };

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int fill, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams matchWrap(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(16, 24, 40));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(36), dp(22), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        TextView title = text("片名搜索", 32, Color.WHITE, true);
        root.addView(title);

        TextView subtitle = text("输入片名，一键跳转到正版平台站内搜索", 15,
                Color.rgb(180, 195, 220), false);
        root.addView(subtitle, matchWrap(6));

        searchBox = new EditText(this);
        searchBox.setHint("输入片名，如：我是刑警");
        searchBox.setHintTextColor(Color.rgb(140, 155, 180));
        searchBox.setTextColor(Color.WHITE);
        searchBox.setTextSize(18);
        searchBox.setSingleLine(true);
        searchBox.setInputType(InputType.TYPE_CLASS_TEXT);
        searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable boxBg = rounded(Color.rgb(30, 41, 64), 14);
        boxBg.setStroke(dp(1), Color.rgb(70, 90, 130));
        searchBox.setBackground(boxBg);
        searchBox.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                if (currentTitle() != null) {
                    Toast.makeText(this, "请选择下面一个平台搜索", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
            return false;
        });
        root.addView(searchBox, matchWrap(26));

        // 示例 chips
        TextView exLabel = text("试试这些：", 13, Color.rgb(150, 165, 195), false);
        root.addView(exLabel, matchWrap(16));

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (String ex : EXAMPLES) {
            Button chip = new Button(this);
            chip.setText(ex);
            chip.setTextSize(14);
            chip.setTextColor(Color.WHITE);
            chip.setAllCaps(false);
            chip.setBackground(rounded(Color.rgb(45, 60, 95), 20));
            chip.setPadding(dp(14), dp(6), dp(14), dp(6));
            chip.setOnClickListener(v -> {
                searchBox.setText(ex);
                searchBox.setSelection(ex.length());
                searchBox.setError(null);
                Toast.makeText(this, "已填入《" + ex + "》，点下面平台搜索",
                        Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cp.rightMargin = dp(8);
            chips.addView(chip, cp);
        }
        root.addView(chips, matchWrap(8));

        TextView platLabel = text("选择平台搜索", 16, Color.WHITE, true);
        root.addView(platLabel, matchWrap(26));

        for (Platform p : PLATFORMS) {
            Button b = new Button(this);
            b.setText(p.name + "    ›\n" + p.desc);
            b.setTextSize(17);
            b.setTextColor(Color.WHITE);
            b.setAllCaps(false);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            b.setPadding(dp(18), dp(12), dp(18), dp(12));
            b.setBackground(rounded(p.color, 14));
            b.setOnClickListener(v -> openSearch(p));
            root.addView(b, matchWrap(10));
        }

        Button clear = new Button(this);
        clear.setText("清空输入");
        clear.setTextSize(15);
        clear.setTextColor(Color.rgb(180, 195, 220));
        clear.setAllCaps(false);
        clear.setBackground(rounded(Color.rgb(30, 41, 64), 14));
        clear.setOnClickListener(v -> {
            searchBox.setText("");
            searchBox.setError(null);
            searchBox.requestFocus();
        });
        root.addView(clear, matchWrap(18));

        TextView footer = text(
                "说明：本应用只把片名带到各平台的站内搜索页，不提供播放或解析；"
                        + "能否观看、是否需要会员，以平台页面为准。",
                12, Color.rgb(130, 145, 175), false);
        footer.setLineSpacing(0, 1.25f);
        root.addView(footer, matchWrap(22));

        setContentView(scroll);
    }

    private String currentTitle() {
        String title = searchBox.getText() == null
                ? "" : searchBox.getText().toString().trim();
        if (title.isEmpty()) {
            searchBox.setError("先输入片名");
            searchBox.requestFocus();
            Toast.makeText(this, "先输入片名，比如：我是刑警", Toast.LENGTH_SHORT).show();
            return null;
        }
        searchBox.setError(null);
        return title;
    }

    private void openSearch(Platform platform) {
        String title = currentTitle();
        if (title == null) return;
        String url = platform.urlPrefix + Uri.encode(title);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "没有找到能打开链接的浏览器或应用",
                    Toast.LENGTH_LONG).show();
        }
    }
}
