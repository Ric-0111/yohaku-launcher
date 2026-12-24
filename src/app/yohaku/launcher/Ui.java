package app.yohaku.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 画面部品とダイアログの共通処理 */
final class Ui {
    static final int FG = 0xFFF1EDE3, SUB = 0xFF9A968D, BG = 0xFF121212;

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static final int ACCENT = 0xFFD9593F, CARD = 0xFF1E1E1D, LINE = 0xFF33322F;

    static android.graphics.drawable.GradientDrawable round(Context c, int color, int radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return g;
    }

    /** 押すと選べる丸い札 */
    static TextView chip(Context c, String s, boolean selected) {
        TextView t = text(c, s, 14, selected ? BG : FG);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        t.setBackground(round(c, selected ? FG : LINE, 20));
        t.setContentDescription(selected ? s + " 選択中" : s);
        return t;
    }

    interface Pick { void picked(int index); }

    /** 横に並んだ選択肢。幅が足りなければ横スクロール。 */
    static android.view.View choices(Context c, String[] names, final int selected, final Pick cb) {
        LinearLayout row = new LinearLayout(c);
        for (int n = 0; n < names.length; n++) {
            final int index = n;
            TextView t = chip(c, names[n], n == selected);
            t.setOnClickListener(new android.view.View.OnClickListener() {
                @Override public void onClick(android.view.View v) { cb.picked(index); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(c, 8);
            row.addView(t, lp);
        }
        android.widget.HorizontalScrollView h = new android.widget.HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(row);
        return h;
    }

    /** アイコン + 名前 の1マス */
    static LinearLayout cell(Context c, android.graphics.drawable.Drawable icon, String label, boolean shadow) {
        Store s = Store.get(c);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        boolean textOnly = s.flag("textOnly", false);
        if (icon != null && !textOnly) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon);
            int size = dp(c, s.iconSize());
            box.addView(iv, new LinearLayout.LayoutParams(size, size));
        }
        if (textOnly || icon == null || s.flag("labels", true)) {
            TextView t = text(c, label, textOnly ? 15 : 11, FG);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(textOnly ? 2 : 1);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(dp(c, 2), dp(c, 3), dp(c, 2), 0);
            if (shadow) t.setShadowLayer(6, 0, 1, Color.BLACK);
            box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        return box;
    }

    /** 見出し付きの選択メニュー */
    static final class Menu {
        private final Context c;
        private final String title;
        private final List<String> names = new ArrayList<>();
        private final List<Runnable> actions = new ArrayList<>();

        Menu(Context c, String title) { this.c = c; this.title = title; }

        Menu add(String name, Runnable r) {
            names.add(name);
            actions.add(r);
            return this;
        }

        AlertDialog show() {
            return new AlertDialog.Builder(c).setTitle(title)
                    .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            actions.get(which).run();
                        }
                    }).show();
        }
    }

    interface Text { void done(String value); }

    static void prompt(Activity a, String title, String initial, int inputType, final Text cb) {
        final EditText e = new EditText(a);
        e.setInputType(inputType);
        e.setText(initial);
        e.setSelectAllOnFocus(true);
        FrameLayout f = new FrameLayout(a);
        f.setPadding(dp(a, 20), 0, dp(a, 20), 0);
        f.addView(e);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(f)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        cb.done(e.getText().toString());
                    }
                })
                .setNegativeButton("キャンセル", null).create();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        e.requestFocus();
    }

    private static final int PIN_TYPE = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    private static int failures;
    private static long lockedUntil;

    /** PIN設定済みなら確認してから実行する。 */
    static void withPin(final Activity a, final Runnable r) {
        final Store s = Store.get(a);
        if (!s.hasPin()) {
            r.run();
            return;
        }
        if (SystemClock.elapsedRealtime() < lockedUntil) {
            Toast.makeText(a, "しばらく待ってから入力してください", Toast.LENGTH_SHORT).show();
            return;
        }
        prompt(a, "PINを入力", "", PIN_TYPE, new Text() {
            @Override public void done(String v) {
                if (s.checkPin(v)) {
                    failures = 0;
                    r.run();
                } else {
                    if (++failures >= 5) {
                        failures = 0;
                        lockedUntil = SystemClock.elapsedRealtime() + 30000;
                    }
                    Toast.makeText(a, "PINが違います", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    static void newPin(final Activity a, final Runnable after) {
        prompt(a, "新しいPIN (4桁以上の数字)", "", PIN_TYPE, new Text() {
            @Override public void done(final String first) {
                if (first.length() < 4) {
                    Toast.makeText(a, "4桁以上にしてください", Toast.LENGTH_SHORT).show();
                    return;
                }
                prompt(a, "もう一度入力", "", PIN_TYPE, new Text() {
                    @Override public void done(String second) {
                        if (!first.equals(second)) {
                            Toast.makeText(a, "一致しません", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Store.get(a).setPin(first);
                        Toast.makeText(a, "PINを設定しました", Toast.LENGTH_SHORT).show();
                        after.run();
                    }
                });
            }
        });
    }
}
