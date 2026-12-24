package app.yohaku.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** 時計の見た目を、上のプレビューを見ながら変える画面 */
public class ClockEditActivity extends Base {
    private static final int[] COLORS = {0xFFF1EDE3, 0xFFFFFFFF, 0xFF121212, 0xFF9A968D, 0xFFD9593F,
            0xFFE8A33D, 0xFFF2D55C, 0xFF8CBF6A, 0xFF4FB3A9, 0xFF5B9BE6, 0xFF9C85D6, 0xFFE48BB0};

    private Store.Item item;
    private ClockStyle style;
    private ClockView preview;
    private LinearLayout options;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        for (Store.Item i : store.items) if (i.uid.equals(getIntent().getStringExtra("uid"))) item = i;
        if (item == null) {
            finish();
            return;
        }
        style = ClockStyle.parse(state != null ? state.getString("cfg") : item.cfg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        preview = new ClockView(this, style);
        // 明るい色も暗い色も確認できるよう、中間の濃さの背景にする
        preview.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF6B7A8F, 0xFF2B2B33}));
        root.addView(preview, new LinearLayout.LayoutParams(-1, Ui.dp(this, 230)));

        options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16);
        options.setPadding(pad, 0, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(options);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView save = Ui.chip(this, "保存", true);
        save.setTextSize(16);
        save.setContentDescription("保存");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                item.cfg = style.toJson();
                store.save();
                finish();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(pad, pad / 2, pad, pad / 2);
        root.addView(save, lp);
        setContentView(root);
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (style != null) out.putString("cfg", style.toJson());
    }

    private void changed() {
        preview.setStyle(style);
        refresh();
    }

    @Override
    void refresh() {
        options.removeAllViews();
        choice("時刻の形", ClockStyle.STYLES, style.style, new Ui.Pick() {
            @Override public void picked(int i) { style.style = i; changed(); }
        });
        if (style.style != 2) {
            choice("時間の数え方", new String[]{"24時間", "12時間"}, style.h24 ? 0 : 1, new Ui.Pick() {
                @Override public void picked(int i) { style.h24 = i == 0; changed(); }
            });
            if (!style.h24) {
                choice("午前・午後", new String[]{"表示する", "表示しない"}, style.ampm ? 0 : 1, new Ui.Pick() {
                    @Override public void picked(int i) { style.ampm = i == 0; changed(); }
                });
            }
        }
        choice("秒", new String[]{"表示しない", "表示する"}, style.seconds ? 1 : 0, new Ui.Pick() {
            @Override public void picked(int i) { style.seconds = i == 1; changed(); }
        });
        choice("フォント", ClockStyle.FONTS, style.font, new Ui.Pick() {
            @Override public void picked(int i) { style.font = i; changed(); }
        });
        size("時刻の大きさ", style.timeSize, 20, 140, new Ui.Pick() {
            @Override public void picked(int v) { style.timeSize = v; preview.setStyle(style); }
        });
        colors("時刻の色", style.timeColor, new Ui.Pick() {
            @Override public void picked(int v) { style.timeColor = v; changed(); }
        });
        choice("日付の形", ClockStyle.DATES, style.date, new Ui.Pick() {
            @Override public void picked(int i) { style.date = i; changed(); }
        });
        size("日付の大きさ", style.dateSize, 8, 48, new Ui.Pick() {
            @Override public void picked(int v) { style.dateSize = v; preview.setStyle(style); }
        });
        colors("日付の色", style.dateColor, new Ui.Pick() {
            @Override public void picked(int v) { style.dateColor = v; changed(); }
        });
        choice("日付の位置", new String[]{"下", "上"}, style.datePos, new Ui.Pick() {
            @Override public void picked(int i) { style.datePos = i; changed(); }
        });
        choice("そろえ方", new String[]{"左", "中央", "右"}, style.align, new Ui.Pick() {
            @Override public void picked(int i) { style.align = i; changed(); }
        });
        choice("背景", new String[]{"なし", "暗い板", "明るい板"}, style.back, new Ui.Pick() {
            @Override public void picked(int i) { style.back = i; changed(); }
        });
        choice("文字の影", new String[]{"あり", "なし"}, style.shadow ? 0 : 1, new Ui.Pick() {
            @Override public void picked(int i) { style.shadow = i == 0; changed(); }
        });
    }

    private void heading(String s) {
        TextView t = Ui.text(this, s, 13, Ui.ACCENT);
        t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 8));
        options.addView(t);
    }

    /** 選び直しても横スクロール位置が戻らないよう覚えておく */
    private final java.util.Map<String, Integer> scrolls = new java.util.HashMap<>();

    private void choice(final String name, String[] names, int selected, Ui.Pick cb) {
        heading(name);
        final View v = Ui.choices(this, names, selected, cb);
        options.addView(v);
        v.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View view, int x, int y, int ox, int oy) { scrolls.put(name, x); }
        });
        final Integer x = scrolls.get(name);
        if (x != null) v.post(new Runnable() {
            @Override public void run() { v.scrollTo(x, 0); }
        });
    }

    private void size(final String name, int value, final int min, int max, final Ui.Pick cb) {
        final TextView t = Ui.text(this, name + ": " + value, 13, Ui.ACCENT);
        t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
        options.addView(t);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(value - min);
        s.setContentDescription(name);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                t.setText(name + ": " + (p + min));
                if (user) cb.picked(p + min);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        options.addView(s);
    }

    private View swatch(int color, boolean selected) {
        View v = new View(this);
        GradientDrawable g = Ui.round(this, color, 18);
        g.setStroke(Ui.dp(this, selected ? 4 : 1), selected ? Ui.ACCENT : 0x80FFFFFF);
        v.setBackground(g);
        return v;
    }

    private void colors(final String name, final int current, final Ui.Pick cb) {
        heading(name);
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(6);
        for (int n = 0; n < COLORS.length; n++) {
            final int color = COLORS[n];
            View v = swatch(color, color == current);
            v.setContentDescription(name + " " + (n + 1));
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { cb.picked(color); }
            });
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = lp.height = Ui.dp(this, 36);
            lp.setMargins(0, 0, Ui.dp(this, 14), Ui.dp(this, 10));
            grid.addView(v, lp);
        }
        options.addView(grid);
        TextView free = Ui.chip(this, "自由な色を作る", false);
        free.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { mix(name, current, cb); }
        });
        options.addView(free, new LinearLayout.LayoutParams(-2, -2));
    }

    private void mix(String name, int current, final Ui.Pick cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        final View sample = new View(this);
        sample.setBackgroundColor(current);
        box.addView(sample, new LinearLayout.LayoutParams(-1, Ui.dp(this, 48)));
        final SeekBar[] bars = new SeekBar[3];
        String[] names = {"赤", "緑", "青"};
        for (int n = 0; n < 3; n++) {
            box.addView(Ui.text(this, names[n], 14, Ui.FG));
            bars[n] = new SeekBar(this);
            bars[n].setMax(255);
            bars[n].setProgress(current >> (16 - n * 8) & 0xff);
            box.addView(bars[n]);
        }
        for (SeekBar b : bars) {
            b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                    sample.setBackgroundColor(android.graphics.Color.rgb(
                            bars[0].getProgress(), bars[1].getProgress(), bars[2].getProgress()));
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }
        new AlertDialog.Builder(this).setTitle(name).setView(box)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        cb.picked(android.graphics.Color.rgb(
                                bars[0].getProgress(), bars[1].getProgress(), bars[2].getProgress()));
                    }
                })
                .setNegativeButton("キャンセル", null).show();
    }
}
