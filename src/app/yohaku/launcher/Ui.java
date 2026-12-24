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

    /** 白い画面(設定まわり)で使う色。このしるしを持つContextなら白基調で描く。 */
    interface Light {}

    static final int L_FG = 0xFF161616, L_SUB = 0xFF8C8C87, L_FILL = 0xFFF5F5F3, L_CHIP = 0xFFECECE9;

    static final class LightContext extends android.view.ContextThemeWrapper implements Light {
        LightContext(Context base) { super(base, R.style.SettingsTheme); }
    }

    static boolean light(Context c) { return c instanceof Light; }
    static int fg(Context c) { return light(c) ? L_FG : FG; }
    static int sub(Context c) { return light(c) ? L_SUB : SUB; }

    /** 1色で塗った線のアイコン */
    static android.widget.ImageView icon(Context c, int res, int color) {
        ImageView v = new ImageView(c);
        android.graphics.drawable.Drawable d = c.getDrawable(res).mutate();
        d.setTint(color);
        v.setImageDrawable(d);
        return v;
    }

    /** ホームの項目が占めるマス数。アイコンが入る大きさにする。戻り値は {横, 縦}。 */
    static int[] iconSpan(Context c) {
        Store s = Store.get(c);
        int[] cell = cellSize(c);
        int needW = dp(c, s.iconSize() + 4);
        int needH = dp(c, s.iconSize() + (s.flag("labels", true) ? 20 : 4));
        return new int[]{Math.max(1, Math.min(s.cols(), (needW + cell[0] - 1) / cell[0])),
                Math.max(1, Math.min(s.rows(), (needH + cell[1] - 1) / cell[1]))};
    }

    /** ホームの1マスの大きさ(px) */
    static int[] cellSize(Context c) {
        Store s = Store.get(c);
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        int w = s.p.getInt("wsW", m.widthPixels), h = s.p.getInt("wsH", m.heightPixels - dp(c, 90));
        return new int[]{Math.max(1, w / s.cols()), Math.max(1, h / s.rows())};
    }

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
        boolean light = light(c);
        TextView t = text(c, s, 14, selected ? (light ? 0xFFFFFFFF : BG) : fg(c));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        t.setBackground(round(c, selected ? fg(c) : light ? L_CHIP : LINE, 20));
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
        return cell(c, icon, label, shadow, 0, 0);
    }

    /** maxW, maxH は枠の大きさ(px)。0なら制限なし。 */
    static LinearLayout cell(Context c, android.graphics.drawable.Drawable icon, String label, boolean shadow,
                             int maxW, int maxH) {
        Store s = Store.get(c);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        boolean textOnly = s.flag("textOnly", false);
        if (icon != null && !textOnly) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon);
            int size = dp(c, s.iconSize());
            if (maxW > 0) size = Math.min(size, maxW - dp(c, 4));
            if (maxH > 0) size = Math.min(size, maxH - dp(c, showLabel(c, s, maxH) ? 20 : 4));
            box.addView(iv, new LinearLayout.LayoutParams(size, size));
        }
        if (textOnly || icon == null || showLabel(c, s, maxH)) {
            TextView t = text(c, label, textOnly ? 15 : 11, shadow ? FG : fg(c));
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(textOnly ? 2 : 1);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(dp(c, 2), dp(c, 3), dp(c, 2), 0);
            if (shadow) t.setShadowLayer(6, 0, 1, Color.BLACK);
            box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        return box;
    }

    private static boolean showLabel(Context c, Store s, int maxH) {
        return s.flag("labels", true) && (maxH <= 0 || maxH >= dp(c, 46));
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

    static AlertDialog prompt(Activity a, String title, String initial, int inputType, final Text cb) {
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
        return d;
    }

    private static final int PIN_TYPE = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    private static int failures;
    private static long lockedUntil;
    private static AlertDialog pinDialog;

    /** ホームボタンを押したときは入力欄を残さない */
    static void closePin() {
        if (pinDialog != null && pinDialog.isShowing()) pinDialog.dismiss();
        pinDialog = null;
    }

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
        closePin();
        pinDialog = prompt(a, "PINを入力", "", PIN_TYPE, new Text() {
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
