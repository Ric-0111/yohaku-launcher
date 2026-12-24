package app.yohaku.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** アイコン変更・名前変更・非表示など、複数の画面で使う操作 */
abstract class Base extends Activity {
    static final int REQ_ICON = 100;
    Store store;

    abstract void refresh();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = Store.get(this);
    }

    void pickIcon(String iconKey) {
        store.p.edit().putString("pendingIcon", iconKey).apply();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(i, REQ_ICON);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "画像を選べるアプリがありません", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_ICON || result != RESULT_OK || data == null || data.getData() == null) return;
        String key = store.p.getString("pendingIcon", null);
        if (key == null) return;
        try {
            Apps.saveIcon(this, key, data.getData());
            refresh();
        } catch (Exception e) {
            Toast.makeText(this, "画像を読み込めませんでした", Toast.LENGTH_SHORT).show();
        }
    }

    Ui.Menu addIconActions(Ui.Menu m, final String iconKey) {
        m.add("アイコン画像を変更", new Runnable() {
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

    void addAppActions(Ui.Menu m, final String key, final String label) {
        addIconActions(m, key);
        m.add("名前を変更", new Runnable() {
            @Override public void run() {
                Ui.prompt(Base.this, "名前(空にすると元に戻す)", label, InputType.TYPE_CLASS_TEXT, new Ui.Text() {
                    @Override public void done(String v) {
                        store.setCustomLabel(key, v);
                        Apps.invalidate();
                        refresh();
                    }
                });
            }
        });
        m.add("このアプリを非表示にする", new Runnable() {
            @Override public void run() { confirmHide(key, label); }
        });
        m.add("アプリ情報", new Runnable() {
            @Override public void run() { Apps.appInfo(Base.this, key); }
        });
        m.add("アンインストール", new Runnable() {
            @Override public void run() { Apps.uninstall(Base.this, key); }
        });
    }

    void confirmHide(final String key, String label) {
        new AlertDialog.Builder(this)
                .setTitle("「" + label + "」を非表示にしますか?")
                .setMessage("ホーム、フォルダ、アプリ一覧、検索に出なくなります。\n戻すには 設定 → 非表示アプリ から。"
                        + (store.hasPin() ? "" : "\n\n設定でPINを登録すると、他の人は戻せなくなります。"))
                .setPositiveButton("非表示にする", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        store.hide(key);
                        refresh();
                    }
                })
                .setNegativeButton("キャンセル", null).show();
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
        TextView t = Ui.text(this, label, 17, Ui.FG);
        t.setMinHeight(Ui.dp(this, 36));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.addView(t);
        return r;
    }
}
