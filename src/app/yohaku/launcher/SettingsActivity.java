package app.yohaku.launcher;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** 設定画面 */
public class SettingsActivity extends Base {
    private LinearLayout list;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, Ui.dp(this, 32));
        scroll = new ScrollView(this);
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

        header("非表示アプリ(いちばん大事な設定)");
        item("非表示にするアプリを選ぶ", "ホーム・フォルダ・一覧・検索から消えます", new Runnable() {
            @Override public void run() { guarded(new Runnable() {
                @Override public void run() { select("hidden"); }
            }); }
        });
        item(store.hasPin() ? "PINを変更・解除" : "PINを設定",
                store.hasPin() ? "非表示と一覧の設定はPINで保護されています"
                        : "未設定: 誰でも非表示を解除できます", new Runnable() {
            @Override public void run() { pinMenu(); }
        });

        header("アプリ一覧");
        toggle("アプリ一覧を使う", "オフ: ホームに置いたアプリだけ使えます", "drawer", true, true);
        toggle("選んだアプリだけ一覧に表示", "新しく入れたアプリは自動では出ません", "allowMode", false, true);
        if (store.allowMode()) {
            item("一覧に表示するアプリを選ぶ", store.allowed().size() + "件を選択中", new Runnable() {
                @Override public void run() { guarded(new Runnable() {
                    @Override public void run() { select("allowed"); }
                }); }
            });
        }
        toggle("一覧をアイコン並びにする", "オフ: 縦のリスト", "drawerGrid", false, false);
        toggle("開いたらキーボードを出す", null, "keyboard", false, false);
        toggle("検索結果が1件なら自動で起動", null, "autoOpen", false, false);

        header("見た目");
        slider("列の数", store.cols(), 3, 8, "", new Value() {
            @Override public void set(int v) { store.setGrid(v, store.rows()); }
        });
        slider("行の数", store.rows(), 3, 10, "", new Value() {
            @Override public void set(int v) { store.setGrid(store.cols(), v); }
        });
        slider("アイコンの大きさ", store.iconSize(), 28, 88, "", new Value() {
            @Override public void set(int v) { store.put("iconSize", v); }
        });
        slider("壁紙を暗くする", store.p.getInt("dim", 0), 0, 100, "%", new Value() {
            @Override public void set(int v) { store.put("dim", v); }
        });
        toggle("アイコンの下に名前を表示", null, "labels", true, false);
        toggle("文字だけ表示(アイコンなし)", null, "textOnly", false, false);
        toggle("アイコンを白黒にする", "目を引く色をなくします", "gray", false, false);
        toggle("ステータスバーを隠す", null, "hideStatus", false, false);

        header("操作");
        toggle("下スワイプで通知を開く", null, "swipeNotify", true, false);
        item("標準のホームアプリに設定", Apps.isDefaultHome(this) ? "設定済み" : "未設定", new Runnable() {
            @Override public void run() { Apps.requestDefaultHome(SettingsActivity.this); }
        });

        header("使い方");
        note("・ホームの空いた場所を長押し: アプリ・フォルダ・ウィジェット・ボタンを追加\n"
                + "・項目を長押しして離す: アイコン画像・名前・大きさの変更\n"
                + "・項目を長押しして動かす: 移動(アプリ同士を重ねるとフォルダ)\n"
                + "・上にスワイプ: アプリ一覧\n\n"
                + "非表示はこのランチャー内の機能です。Androidの設定画面、通知、最近使ったアプリ、"
                + "ストアからは引き続き見えます。");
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

    private void header(String s) {
        TextView t = Ui.text(this, s, 13, 0xFFD9593F);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 4));
        list.addView(t);
    }

    private void note(String s) {
        TextView t = Ui.text(this, s, 14, Ui.SUB);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        list.addView(t);
    }

    private LinearLayout item(String title, String sub, final Runnable r) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
        box.addView(Ui.text(this, title, 16, Ui.FG));
        if (sub != null) box.addView(Ui.text(this, sub, 13, Ui.SUB));
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        list.addView(box);
        return box;
    }

    private void toggle(String title, String sub, final String name, final boolean def, final boolean locked) {
        final boolean on = store.flag(name, def);
        final Runnable flip = new Runnable() {
            @Override public void run() {
                store.put(name, !on);
                refresh();
            }
        };
        item((on ? "● " : "○ ") + title, sub, new Runnable() {
            @Override public void run() {
                if (locked) guarded(flip);
                else flip.run();
            }
        }).setContentDescription(title + (on ? " オン" : " オフ"));
    }

    interface Value { void set(int v); }

    private void slider(final String title, int value, final int min, int max, final String unit, final Value cb) {
        final TextView t = Ui.text(this, title + ": " + value + unit, 16, Ui.FG);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), 0);
        list.addView(t);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(value - min);
        s.setPadding(Ui.dp(this, 28), Ui.dp(this, 8), Ui.dp(this, 28), Ui.dp(this, 8));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int p, boolean user) {
                t.setText(title + ": " + (p + min) + unit);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { cb.set(bar.getProgress() + min); }
        });
        list.addView(s);
    }
}
