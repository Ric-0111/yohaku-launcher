package app.yohaku.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** アイコン変更・名前変更・非表示など、複数の画面で使う操作 */
abstract class Base extends Activity {
    Store store;

    abstract void refresh();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = Store.get(this);
    }

    void pickIcon(String iconKey) {
        startActivity(new Intent(this, IconPickerActivity.class).putExtra("key", iconKey));
    }

    /** 設定はどこから開くときもPINで守る */
    void openSettings() {
        Ui.withPin(this, new Runnable() {
            @Override public void run() { startActivity(new Intent(Base.this, SettingsActivity.class)); }
        });
    }

    Ui.Menu addIconActions(Ui.Menu m, final String iconKey) {
        m.add("アイコンを変更", new Runnable() {
            @Override public void run() { pickIcon(iconKey); }
        });
        if (Apps.hasCustomIcon(this, iconKey)) {
            m.add("元のアイコンに戻す", new Runnable() {
                @Override public void run() {
                    Apps.resetIcon(Base.this, iconKey);
                    refresh();
                }
            });
        }
        return m;
    }

    interface AppPicked { void picked(String key); }

    /** 非表示ではないアプリから1つ選ぶ */
    void pickApp(String title, final AppPicked cb) {
        final List<Apps.App> list = new ArrayList<>();
        for (Apps.App a : Apps.all(this).values()) if (!store.isHidden(a.key)) list.add(a);
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return list.size(); }
            @Override public Object getItem(int n) { return list.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                return row(list.get(n).label, Apps.icon(Base.this, list.get(n).key));
            }
        };
        new AlertDialog.Builder(this).setTitle(title)
                .setAdapter(adapter, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int n) { cb.picked(list.get(n).key); }
                }).show();
    }

    /** 左にアイコン、右に名前の1行 */
    View row(String label, Drawable icon) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
        if (icon != null && !store.flag("textOnly", false)) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
            lp.rightMargin = Ui.dp(this, 16);
            r.addView(iv, lp);
        }
        TextView t = Ui.text(this, label, 17, Ui.fg(this));
        t.setMinHeight(Ui.dp(this, 36));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.addView(t);
        return r;
    }
}
