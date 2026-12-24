package app.yohaku.launcher;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** アプリを選ぶ画面: 表示の3段階(visibility) / 一覧に表示(allowed) / フォルダの中身(folder) */
public class AppSelectActivity extends Base implements Ui.Light {
    private static final String[] STATES = {"表示", "ホームのみ", "非表示"};

    private final List<Apps.App> all = new ArrayList<>(), shown = new ArrayList<>();
    private final Set<String> checked = new HashSet<>(), only = new HashSet<>(), hidden = new HashSet<>();
    private String mode;
    private Store.Item folder;
    private BaseAdapter adapter;
    private EditText search;
    private FrameLayout filterBar;
    private int filter; // 0:すべて 1:ホームのみ 2:非表示

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = "visibility";
        // 非表示の一覧はスクリーンショットや履歴の画面に残さない
        if (!"folder".equals(mode)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);

        String title, help = null;
        if ("folder".equals(mode)) {
            for (Store.Item i : store.items) if (i.uid.equals(getIntent().getStringExtra("folder"))) folder = i;
            if (folder == null) {
                finish();
                return;
            }
            title = "フォルダに入れるアプリ";
            checked.addAll(folder.children);
        } else if ("allowed".equals(mode)) {
            title = "アプリ一覧に表示するアプリ";
            checked.addAll(store.allowed());
        } else {
            title = "アプリの表示";
            help = "ホームのみ: ホームに置いて使えます。一覧と検索には出ません。\n非表示: どこにも出ません。";
            only.addAll(store.homeOnly());
            hidden.addAll(store.hidden());
        }
        for (Apps.App a : Apps.all(this).values()) {
            if ("visibility".equals(mode) || !store.isHidden(a.key)) all.add(a);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        int pad = Ui.dp(this, 16);
        TextView head = Ui.text(this, title, 22, Ui.L_FG);
        head.setPadding(pad, pad, pad, 0);
        root.addView(head);
        if (help != null) {
            TextView h = Ui.text(this, help, 13, Ui.L_SUB);
            h.setPadding(pad, Ui.dp(this, 4), pad, 0);
            root.addView(h);
        }
        search = new EditText(this);
        search.setHint("検索");
        search.setSingleLine(true);
        root.addView(search);
        filterBar = new FrameLayout(this);
        filterBar.setPadding(pad, 0, pad, Ui.dp(this, 6));
        if ("visibility".equals(mode)) root.addView(filterBar);

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int n) { return shown.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                return "visibility".equals(mode) ? stateRow(shown.get(n)) : checkRow(shown.get(n));
            }
        };
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(adapter);
        if (!"visibility".equals(mode)) {
            list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
                @Override public void onItemClick(android.widget.AdapterView<?> p, View v, int n, long rowId) {
                    String id = id(shown.get(n));
                    if (!checked.remove(id)) checked.add(id);
                    adapter.notifyDataSetChanged();
                }
            });
        }
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView save = Ui.chip(this, "保存", true);
        save.setTextSize(16);
        save.setContentDescription("保存");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                finish();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(pad, Ui.dp(this, 8), pad, Ui.dp(this, 8));
        root.addView(save, lp);
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { refresh(); }
        });
        refresh();
    }

    private View checkRow(Apps.App a) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(row(a.label, Apps.icon(this, a.key)), new LinearLayout.LayoutParams(0, -2, 1));
        CheckBox box = new CheckBox(this);
        box.setChecked(checked.contains(id(a)));
        box.setClickable(false);
        box.setFocusable(false);
        r.addView(box);
        r.setPadding(0, 0, Ui.dp(this, 16), 0);
        return r;
    }

    private int stateOf(Apps.App a) {
        String k = Store.pkgKey(a.key);
        return hidden.contains(k) ? Store.HIDDEN : only.contains(k) ? Store.HOME_ONLY : Store.SHOW;
    }

    private View stateRow(final Apps.App a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(row(a.label, Apps.icon(this, a.key)));
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), Ui.dp(this, 10));
        int now = stateOf(a);
        for (int n = 0; n < STATES.length; n++) {
            final int state = n;
            TextView t = Ui.chip(this, STATES[n], n == now);
            if (n == now && n != Store.SHOW) {
                t.setBackground(Ui.round(this, Ui.ACCENT, 20));
                t.setTextColor(0xFFFFFFFF);
            }
            t.setContentDescription(a.label + " " + STATES[n]);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String k = Store.pkgKey(a.key);
                    only.remove(k);
                    hidden.remove(k);
                    if (state == Store.HOME_ONLY) only.add(k);
                    if (state == Store.HIDDEN) hidden.add(k);
                    buildFilter();
                    adapter.notifyDataSetChanged();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.rightMargin = Ui.dp(this, 6);
            seg.addView(t, lp);
        }
        box.addView(seg);
        return box;
    }

    private void buildFilter() {
        if (!"visibility".equals(mode)) return;
        String[] names = {"すべて", "ホームのみ " + only.size(), "非表示 " + hidden.size()};
        filterBar.removeAllViews();
        filterBar.addView(Ui.choices(this, names, filter, new Ui.Pick() {
            @Override public void picked(int index) {
                filter = index;
                refresh();
            }
        }));
    }

    /** フォルダはアプリ(起動Activity)単位、表示設定はパッケージ単位 */
    private String id(Apps.App a) {
        return "folder".equals(mode) ? a.key : Store.pkgKey(a.key);
    }

    @Override
    void refresh() {
        shown.clear();
        String q = search.getText().toString().toLowerCase(Locale.ROOT).trim();
        for (Apps.App a : all) {
            if (filter != 0 && stateOf(a) != filter) continue;
            if (a.label.toLowerCase(Locale.ROOT).contains(q)) shown.add(a);
        }
        buildFilter();
        adapter.notifyDataSetChanged();
    }

    private void save() {
        if ("folder".equals(mode)) {
            // 並び順を保ったまま、外したものを除いて追加分を末尾へ
            List<String> next = new ArrayList<>();
            for (String key : folder.children) if (checked.contains(key)) next.add(key);
            for (Apps.App a : all) if (checked.contains(a.key) && !next.contains(a.key)) next.add(a.key);
            folder.children = next;
            store.save();
        } else if ("allowed".equals(mode)) {
            store.setAllowed(checked);
        } else {
            store.setVisibilities(only, hidden);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 画面を離れたら閉じる(次に開くときは再びPINが必要)
        if (!"folder".equals(mode)) finish();
    }
}
