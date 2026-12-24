package app.yohaku.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** 時計の見た目を、ホーム画面の実物を見ながら変えるパネル */
final class ClockPanel extends LinearLayout {
    interface Host {
        /** item.cfg が変わったので、ホームの時計に反映する */
        void preview();
        void done(boolean keep);
    }

    private static final int[] COLORS = {0xFFF1EDE3, 0xFFFFFFFF, 0xFF121212, 0xFF9A968D, 0xFFD9593F,
            0xFFE8A33D, 0xFFF2D55C, 0xFF8CBF6A, 0xFF4FB3A9, 0xFF5B9BE6, 0xFF9C85D6, 0xFFE48BB0};

    private static final String[] TABS = {"デザイン", "時刻", "日付"};

    private final Context c;
    private final Store.Item item;
    private final Host host;
    private final String original;
    private final ClockStyle style;
    private final LinearLayout tabs, options;
    private final ScrollView scroll;
    private final TextView move;
    private int tab;

    ClockPanel(Context context, Store.Item item, final Host host) {
        super(context);
        c = context;
        this.item = item;
        this.host = host;
        original = item.cfg;
        style = ClockStyle.parse(item.cfg);

        setOrientation(VERTICAL);
        setBackground(Ui.round(c, 0xFAFFFFFF, 24));
        setClipToOutline(true);
        setClickable(true);
        int pad = Ui.dp(c, 16);

        tabs = new LinearLayout(c);
        tabs.setPadding(pad, pad * 3 / 4, pad, pad / 4);
        addView(tabs);

        options = new LinearLayout(c);
        options.setOrientation(VERTICAL);
        options.setPadding(pad, 0, pad, pad);
        scroll = new ScrollView(c);
        scroll.addView(options);
        addView(scroll, new LayoutParams(-1, 0, 1));

        LinearLayout buttons = new LinearLayout(c);
        buttons.setGravity(android.view.Gravity.END);
        buttons.setPadding(pad, pad / 2, pad, pad * 3 / 4);
        move = button(buttons, "パネルを移動", false, null);
        buttons.addView(new View(c), new LayoutParams(0, 1, 1));
        button(buttons, "取り消し", false, new Runnable() {
            @Override public void run() { host.done(false); }
        });
        button(buttons, "保存", true, new Runnable() {
            @Override public void run() { host.done(true); }
        });
        addView(buttons);
        refresh();
    }

    void setOnMove(final Runnable run) {
        move.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run.run(); }
        });
    }

    void finish(boolean keep) {
        if (keep) {
            item.cfg = style.toJson();
            Store.get(c).save();
        } else {
            item.cfg = original;
        }
    }

    private TextView button(LinearLayout to, String name, boolean main, final Runnable run) {
        TextView t = Ui.chip(c, name, main);
        t.setContentDescription(name);
        if (run != null) {
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { run.run(); }
            });
        }
        LayoutParams lp = new LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(c, 8);
        to.addView(t, lp);
        return t;
    }

    private void apply() {
        item.cfg = style.toJson();
        host.preview();
    }

    private void changed() {
        apply();
        refresh();
    }

    private void refresh() {
        tabs.removeAllViews();
        tabs.addView(Ui.choices(c, TABS, tab, new Ui.Pick() {
            @Override public void picked(int i) {
                tab = i;
                scroll.scrollTo(0, 0);
                refresh();
            }
        }));
        options.removeAllViews();
        if (tab == 0) {
        choice("時刻の形", ClockStyle.STYLES, style.style, new Ui.Pick() {
            @Override public void picked(int i) { style.style = i; changed(); }
        });
        choice("フォント", ClockStyle.FONTS, style.font, new Ui.Pick() {
            @Override public void picked(int i) { style.font = i; changed(); }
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
        } else if (tab == 1) {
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
        size("時刻の大きさ", style.timeSize, 20, 140, new Ui.Pick() {
            @Override public void picked(int v) { style.timeSize = v; apply(); }
        });
        colors("時刻の色", style.timeColor, new Ui.Pick() {
            @Override public void picked(int v) { style.timeColor = v; changed(); }
        });
        } else {
        choice("日付の形", ClockStyle.DATES, style.date, new Ui.Pick() {
            @Override public void picked(int i) { style.date = i; changed(); }
        });
        size("日付の大きさ", style.dateSize, 8, 48, new Ui.Pick() {
            @Override public void picked(int v) { style.dateSize = v; apply(); }
        });
        colors("日付の色", style.dateColor, new Ui.Pick() {
            @Override public void picked(int v) { style.dateColor = v; changed(); }
        });
        choice("日付の位置", new String[]{"下", "上"}, style.datePos, new Ui.Pick() {
            @Override public void picked(int i) { style.datePos = i; changed(); }
        });
        }
    }

    private void heading(String s) {
        TextView t = Ui.text(c, s, 12, Ui.L_SUB);
        t.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 8));
        options.addView(t);
    }

    /** 選び直しても横スクロール位置が戻らないよう覚えておく */
    private final java.util.Map<String, Integer> scrolls = new java.util.HashMap<>();

    private void choice(final String name, String[] names, int selected, Ui.Pick cb) {
        heading(name);
        final View v = Ui.choices(c, names, selected, cb);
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
        final TextView t = Ui.text(c, name + ": " + value, 12, Ui.L_SUB);
        t.setPadding(0, Ui.dp(c, 16), 0, Ui.dp(c, 4));
        options.addView(t);
        SeekBar s = new SeekBar(c);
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
        View v = new View(c);
        GradientDrawable g = Ui.round(c, color, 18);
        g.setStroke(Ui.dp(c, selected ? 4 : 1), selected ? Ui.ACCENT : 0x30000000);
        v.setBackground(g);
        return v;
    }

    private void colors(final String name, final int current, final Ui.Pick cb) {
        heading(name);
        android.widget.GridLayout grid = new android.widget.GridLayout(c);
        grid.setColumnCount(6);
        for (int n = 0; n < COLORS.length; n++) {
            final int color = COLORS[n];
            View v = swatch(color, color == current);
            v.setContentDescription(name + " " + (n + 1));
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { cb.picked(color); }
            });
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = lp.height = Ui.dp(c, 36);
            lp.setMargins(0, 0, Ui.dp(c, 14), Ui.dp(c, 10));
            grid.addView(v, lp);
        }
        options.addView(grid);
        TextView free = Ui.chip(c, "自由な色を作る", false);
        free.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { mix(name, current, cb); }
        });
        options.addView(free, new LinearLayout.LayoutParams(-2, -2));
    }

    private void mix(String name, int current, final Ui.Pick cb) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        final View sample = new View(c);
        sample.setBackgroundColor(current);
        box.addView(sample, new LinearLayout.LayoutParams(-1, Ui.dp(c, 48)));
        final SeekBar[] bars = new SeekBar[3];
        String[] names = {"赤", "緑", "青"};
        for (int n = 0; n < 3; n++) {
            box.addView(Ui.text(c, names[n], 14, Ui.L_FG));
            bars[n] = new SeekBar(c);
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
        new AlertDialog.Builder(c).setTitle(name).setView(box)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        cb.picked(android.graphics.Color.rgb(
                                bars[0].getProgress(), bars[1].getProgress(), bars[2].getProgress()));
                    }
                })
                .setNegativeButton("キャンセル", null).show();
    }
}
