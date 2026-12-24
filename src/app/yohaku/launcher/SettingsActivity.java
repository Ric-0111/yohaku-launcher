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

/** 設定画面。白地に、線のアイコンと今の状態を並べる。 */
public class SettingsActivity extends Base implements Ui.Light {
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
        TextView title = Ui.text(this, "設定", 32, Ui.L_FG);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        title.setPadding(Ui.dp(this, 8), Ui.dp(this, 36), 0, Ui.dp(this, 4));
        list.addView(title);

        section("アプリを隠す");
        link(R.drawable.ui_eye, "アプリの表示・非表示",
                "ホームのみ " + store.homeOnly().size() + "件 ・ 非表示 " + store.hidden().size() + "件",
                new Runnable() {
                    @Override public void run() { guarded(new Runnable() {
                        @Override public void run() { select("visibility"); }
                    }); }
                });
        link(R.drawable.pi_lock, "PINロック", store.hasPin() ? "設定済み: 表示の設定を守っています"
                : "未設定: 誰でも非表示を解除できます", new Runnable() {
            @Override public void run() { pinMenu(); }
        });

        section("ホーム画面");
        link(R.drawable.pi_grid, "グリッドとアイコンの大きさ",
                "列 " + store.cols() + " × 行 " + store.rows() + " ・ 画面を見ながら調整", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, MainActivity.class)
                        .putExtra("editGrid", true)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                finish();
            }
        });
        link(R.drawable.pi_image, "壁紙を変更", null, new Runnable() {
            @Override public void run() {
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "壁紙を変更"));
            }
        });
        slider(R.drawable.pi_moon, "壁紙を暗くする", store.p.getInt("dim", 0), 0, 100, "%", new Value() {
            @Override public void set(int v) { store.put("dim", v); }
        });
        toggle(R.drawable.ui_tag, "アイコンの下に名前", null, "labels", true, false);
        toggle(R.drawable.ui_type, "文字だけ表示", "アイコンを出さない", "textOnly", false, false);
        toggle(R.drawable.ui_contrast, "アイコンを白黒に", "目を引く色をなくす", "gray", false, false);
        toggle(R.drawable.ui_screen, "ステータスバーを隠す", null, "hideStatus", false, false);
        toggle(R.drawable.pi_bell, "下スワイプで通知を開く", null, "swipeNotify", true, false);

        section("アプリ一覧");
        toggle(R.drawable.pi_list, "アプリ一覧を使う", "オフ: ホームに置いたアプリだけ使える", "drawer", true, true);
        if (store.flag("drawer", true)) {
            toggle(R.drawable.pi_check, "選んだアプリだけ表示", "新しく入れたアプリは出ない", "allowMode", false, true);
            if (store.allowMode()) {
                link(R.drawable.pi_pencil, "表示するアプリを選ぶ", store.allowed().size() + "件を選択中", new Runnable() {
                    @Override public void run() { guarded(new Runnable() {
                        @Override public void run() { select("allowed"); }
                    }); }
                });
            }
            row(R.drawable.pi_menu, "表示の形", null, Ui.choices(this, new String[]{"リスト", "アイコン"},
                    store.flag("drawerGrid", false) ? 1 : 0, new Ui.Pick() {
                        @Override public void picked(int i) {
                            store.put("drawerGrid", i == 1);
                            refresh();
                        }
                    }));
            link(R.drawable.ui_sort, "並び順を変える", store.order().isEmpty() ? "名前順" : "自分で並べた順", new Runnable() {
                @Override public void run() {
                    startActivity(new Intent(SettingsActivity.this, DrawerActivity.class).putExtra("sort", true));
                }
            });
            toggle(R.drawable.ui_keyboard, "開いたらキーボードを出す", null, "keyboard", false, false);
            toggle(R.drawable.pi_bolt, "検索結果が1件なら起動", null, "autoOpen", false, false);
        }

        section("その他");
        link(R.drawable.pi_home, "標準のホームアプリ", Apps.isDefaultHome(this) ? "このアプリに設定済み" : "未設定: 押して設定",
                new Runnable() {
                    @Override public void run() { Apps.requestDefaultHome(SettingsActivity.this); }
                });

        section("使い方");
        TextView help = Ui.text(this, "・ホームの空いた場所を長押し: 追加\n"
                + "・アプリを長押しして離す: メニュー\n"
                + "・ウィジェットや時計を長押しして離す: 枠の角を引いて大きさを変更\n"
                + "・項目を長押しして動かす: 移動(アプリ同士を重ねるとフォルダ)\n"
                + "・上にスワイプ: アプリ一覧\n\n"
                + "非表示はこのランチャー内の機能です。Androidの設定画面、通知、最近使ったアプリ、"
                + "ストアからは引き続き見えます。", 13, Ui.L_SUB);
        help.setLineSpacing(0, 1.25f);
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
    private void section(String name) {
        TextView t = Ui.text(this, name, 12, Ui.L_SUB);
        t.setLetterSpacing(0.12f);
        t.setPadding(Ui.dp(this, 8), Ui.dp(this, 28), 0, Ui.dp(this, 10));
        list.addView(t);
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(this, Ui.L_FILL, 20));
        card.setClipToOutline(true);
        card.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        list.addView(card);
    }

    private void add(View v, int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 18), Ui.dp(this, top), Ui.dp(this, 18), Ui.dp(this, bottom));
        card.addView(v, lp);
    }

    /** 左に線のアイコン、中央に名前と説明、右に部品を置いた1行 */
    private LinearLayout row(int icon, String title, String sub, View end) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 60));
        r.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
        ip.rightMargin = Ui.dp(this, 16);
        r.addView(Ui.icon(this, icon, Ui.L_FG), ip);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, title, 15, Ui.L_FG));
        if (sub != null) texts.addView(Ui.text(this, sub, 12, Ui.L_SUB));
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(end, new LinearLayout.LayoutParams(-2, -2));
        android.util.TypedValue ripple = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        r.setBackgroundResource(ripple.resourceId);
        card.addView(r);
        return r;
    }

    private void link(int icon, String title, String sub, final Runnable run) {
        View arrow = Ui.icon(this, R.drawable.ui_chevron, 0xFFB5B5B0);
        row(icon, title, sub, arrow).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run.run(); }
        });
    }

    private void toggle(int icon, String title, String sub, final String name, final boolean def, final boolean locked) {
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
        row(icon, title, sub, s).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (locked) guarded(flip);
                else flip.run();
            }
        });
    }

    interface Value { void set(int v); }

    private void slider(int icon, final String title, int value, final int min, int max, final String unit,
                        final Value cb) {
        final TextView now = Ui.text(this, value + unit, 13, Ui.L_SUB);
        row(icon, title, null, now);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(value - min);
        s.setContentDescription(title);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                now.setText((p + min) + unit);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { cb.set(bar.getProgress() + min); }
        });
        add(s, 0, 8);
    }
}
