package app.yohaku.launcher;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 設定画面。まとまりごとのカードに、今の状態が一目でわかる形で並べる。 */
public class SettingsActivity extends Base {
    private LinearLayout list, card;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 40));
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(list);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    void refresh() {
        list.removeAllViews();
        TextView title = Ui.text(this, "設定", 30, Ui.FG);
        title.setPadding(Ui.dp(this, 4), Ui.dp(this, 24), 0, 0);
        list.addView(title);

        section("アプリを隠す", "いちばん大事な設定");
        link("🙈", "アプリの表示・非表示",
                "ホームのみ " + store.homeOnly().size() + "件 ・ 非表示 " + store.hidden().size() + "件",
                new Runnable() {
                    @Override public void run() { guarded(new Runnable() {
                        @Override public void run() { select("visibility"); }
                    }); }
                });
        link("🔒", "PINロック", store.hasPin() ? "設定済み: 表示の設定を守っています"
                : "未設定: 誰でも非表示を解除できます", new Runnable() {
            @Override public void run() { pinMenu(); }
        });

        section("ホーム画面", null);
        link("▦", "グリッドとアイコンの大きさ",
                "列 " + store.cols() + " × 行 " + store.rows() + " ・ 画面を見ながら調整", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, MainActivity.class)
                        .putExtra("editGrid", true)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                finish();
            }
        });
        link("🖼", "壁紙を変更", null, new Runnable() {
            @Override public void run() {
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "壁紙を変更"));
            }
        });
        slider("壁紙を暗くする", store.p.getInt("dim", 0), 0, 100, "%", new Value() {
            @Override public void set(int v) { store.put("dim", v); }
        });
        toggle("アイコンの下に名前", null, "labels", true, false);
        toggle("文字だけ表示", "アイコンを出さない", "textOnly", false, false);
        toggle("アイコンを白黒に", "目を引く色をなくす", "gray", false, false);
        toggle("ステータスバーを隠す", null, "hideStatus", false, false);
        toggle("下スワイプで通知を開く", null, "swipeNotify", true, false);

        section("アプリ一覧", "上にスワイプすると開く画面");
        toggle("アプリ一覧を使う", "オフ: ホームに置いたアプリだけ使える", "drawer", true, true);
        if (store.flag("drawer", true)) {
            toggle("選んだアプリだけ表示", "新しく入れたアプリは出ない", "allowMode", false, true);
            if (store.allowMode()) {
                link("☑", "表示するアプリを選ぶ", store.allowed().size() + "件を選択中", new Runnable() {
                    @Override public void run() { guarded(new Runnable() {
                        @Override public void run() { select("allowed"); }
                    }); }
                });
            }
            label("並べ方");
            add(Ui.choices(this, new String[]{"リスト", "アイコン"}, store.flag("drawerGrid", false) ? 1 : 0,
                    new Ui.Pick() {
                        @Override public void picked(int i) {
                            store.put("drawerGrid", i == 1);
                            refresh();
                        }
                    }), 4, 10);
            toggle("開いたらキーボードを出す", null, "keyboard", false, false);
            toggle("検索結果が1件なら起動", null, "autoOpen", false, false);
        }

        section("その他", null);
        link("⌂", "標準のホームアプリ", Apps.isDefaultHome(this) ? "このアプリに設定済み" : "未設定: 押して設定",
                new Runnable() {
                    @Override public void run() { Apps.requestDefaultHome(SettingsActivity.this); }
                });

        section("使い方", null);
        TextView help = Ui.text(this, "・ホームの空いた場所を長押し: 追加\n"
                + "・項目を長押しして離す: 見た目や大きさの変更\n"
                + "・項目を長押しして動かす: 移動(アプリ同士を重ねるとフォルダ)\n"
                + "・上にスワイプ: アプリ一覧\n\n"
                + "非表示はこのランチャー内の機能です。Androidの設定画面、通知、最近使ったアプリ、"
                + "ストアからは引き続き見えます。", 14, Ui.SUB);
        add(help, 14, 14);
    }

    private void guarded(Runnable r) { Ui.withPin(this, r); }

    private void select(String mode) {
        startActivity(new Intent(this, AppSelectActivity.class).putExtra("mode", mode));
    }

    private void pinMenu() {
        final Runnable again = new Runnable() {
            @Override public void run() { refresh(); }
        };
        if (!store.hasPin()) {
            new AlertDialog.Builder(this).setTitle("PINについて")
                    .setMessage("PINを忘れた場合は、このアプリのデータを消去するしかありません"
                            + "(ホームの配置と非表示の設定も消えます)。")
                    .setPositiveButton("設定する", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            Ui.newPin(SettingsActivity.this, again);
                        }
                    })
                    .setNegativeButton("キャンセル", null).show();
            return;
        }
        guarded(new Runnable() {
            @Override public void run() {
                new Ui.Menu(SettingsActivity.this, "PIN")
                        .add("変更する", new Runnable() {
                            @Override public void run() { Ui.newPin(SettingsActivity.this, again); }
                        })
                        .add("解除する", new Runnable() {
                            @Override public void run() {
                                store.setPin(null);
                                refresh();
                            }
                        }).show();
            }
        });
    }

    // ---- 部品 ----
    private void section(String name, String note) {
        TextView t = Ui.text(this, note == null ? name : name + "  —  " + note, 13, Ui.ACCENT);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 24), 0, Ui.dp(this, 8));
        list.addView(t);
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(this, Ui.CARD, 18));
        card.setClipToOutline(true);
        card.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        list.addView(card);
    }

    private void add(View v, int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), Ui.dp(this, top), Ui.dp(this, 16), Ui.dp(this, bottom));
        card.addView(v, lp);
    }

    private void label(String s) {
        add(Ui.text(this, s, 16, Ui.FG), 10, 4);
    }

    /** 左に記号、中央に名前と説明、右に部品を置いた1行 */
    private LinearLayout row(String icon, String title, String sub, View end) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 60));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        if (icon != null) {
            TextView i = Ui.text(this, icon, 20, Ui.FG);
            r.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 40), -2));
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, title, 16, Ui.FG));
        if (sub != null) texts.addView(Ui.text(this, sub, 13, Ui.SUB));
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(end);
        android.util.TypedValue ripple = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        r.setBackgroundResource(ripple.resourceId);
        card.addView(r);
        return r;
    }

    private void link(String icon, String title, String sub, final Runnable run) {
        row(icon, title, sub, Ui.text(this, "›", 24, Ui.SUB)).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run.run(); }
        });
    }

    private void toggle(String title, String sub, final String name, final boolean def, final boolean locked) {
        final boolean on = store.flag(name, def);
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setClickable(false);
        s.setFocusable(false);
        final Runnable flip = new Runnable() {
            @Override public void run() {
                store.put(name, !on);
                refresh();
            }
        };
        row(null, title, sub, s).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (locked) guarded(flip);
                else flip.run();
            }
        });
    }

    interface Value { void set(int v); }

    private void slider(final String title, int value, final int min, int max, final String unit, final Value cb) {
        final TextView t = Ui.text(this, title + ": " + value + unit, 16, Ui.FG);
        add(t, 10, 0);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(value - min);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                t.setText(title + ": " + (p + min) + unit);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { cb.set(bar.getProgress() + min); }
        });
        add(s, 4, 8);
    }
}
