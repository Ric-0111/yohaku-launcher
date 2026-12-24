package app.yohaku.launcher;

import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/**
 * アプリを長押しすると出る小さな吹き出し(アイコン変更・アンインストール)。
 * 指を置いたまま出すので、出た直後はフォーカスを取らず、指を離したら settle() する。
 */
final class AppPopup {
    private final PopupWindow window;

    AppPopup(final Base a, View anchor, final String key) {
        LinearLayout bar = new LinearLayout(a);
        bar.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6));
        bar.setBackground(Ui.round(a, 0xF2262624, 24));
        button(a, bar, "アイコン変更", new Runnable() {
            @Override public void run() { a.pickIcon(key); }
        });
        button(a, bar, "アンインストール", new Runnable() {
            @Override public void run() { Apps.uninstall(a, key); }
        });
        window = new PopupWindow(bar, -2, -2, false);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setOutsideTouchable(true);
        window.setElevation(Ui.dp(a, 8));

        int unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        bar.measure(unspecified, unspecified);
        int w = bar.getMeasuredWidth(), h = bar.getMeasuredHeight();
        int[] at = new int[2];
        anchor.getLocationOnScreen(at);
        // 上に入りきらないときは下に出す
        boolean above = at[1] > h + Ui.dp(a, 48);
        window.showAsDropDown(anchor, (anchor.getWidth() - w) / 2, above ? -anchor.getHeight() - h : 0);
    }

    private void button(Base a, LinearLayout to, String name, final Runnable run) {
        TextView t = Ui.text(a, name, 14, Ui.FG);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dismiss();
                run.run();
            }
        });
        to.addView(t);
    }

    /** 指が離れた後は、外を押したら閉じるだけにする */
    void settle() {
        if (!window.isShowing()) return;
        window.setFocusable(true);
        window.update();
    }

    void dismiss() {
        if (window.isShowing()) window.dismiss();
    }
}
