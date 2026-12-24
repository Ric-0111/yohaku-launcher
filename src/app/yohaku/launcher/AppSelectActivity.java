package app.yohaku.launcher;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** チェックボックスでアプリを選ぶ画面: 非表示 / 一覧に表示 / フォルダの中身 */
public class AppSelectActivity extends Base {
    private final List<Apps.App> all = new ArrayList<>(), shown = new ArrayList<>();
    private final Set<String> checked = new HashSet<>();
    private String mode;
    private Store.Item folder;
    private BaseAdapter adapter;
    private EditText search;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getStringExtra("mode");
        // 非表示の一覧はスクリーンショットや履歴の画面に残さない
        if (!"folder".equals(mode)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);

        String title;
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
            title = "非表示にするアプリ";
            checked.addAll(store.hidden());
        }
        for (Apps.App a : Apps.all(this).values()) {
            if ("hidden".equals(mode) || !store.isHidden(a.key)) all.add(a);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        int pad = Ui.dp(this, 16);
        android.widget.TextView head = Ui.text(this, title, 20, Ui.FG);
        head.setPadding(pad, pad, pad, 0);
        root.addView(head);
        search = new EditText(this);
        search.setHint("検索");
        search.setSingleLine(true);
        root.addView(search);

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int n) { return shown.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                Apps.App a = shown.get(n);
                LinearLayout r = new LinearLayout(AppSelectActivity.this);
                r.setGravity(android.view.Gravity.CENTER_VERTICAL);
                r.addView(row(a.label, Apps.icon(AppSelectActivity.this, a.key)),
                        new LinearLayout.LayoutParams(0, -2, 1));
                CheckBox box = new CheckBox(AppSelectActivity.this);
                box.setChecked(checked.contains(id(a)));
                box.setClickable(false);
                box.setFocusable(false);
                r.addView(box);
                r.setPadding(0, 0, Ui.dp(AppSelectActivity.this, 16), 0);
                return r;
            }
        };
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> p, View v, int n, long rowId) {
                String id = id(shown.get(n));
                if (!checked.remove(id)) checked.add(id);
                adapter.notifyDataSetChanged();
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        Button save = new Button(this);
        save.setText("保存");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                finish();
            }
        });
        root.addView(save);
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { refresh(); }
        });
        refresh();
    }

    /** フォルダはアプリ(起動Activity)単位、表示設定はパッケージ単位 */
    private String id(Apps.App a) {
        return "folder".equals(mode) ? a.key : Store.pkgKey(a.key);
    }

    @Override
    void refresh() {
        shown.clear();
        String q = search.getText().toString().toLowerCase(Locale.ROOT).trim();
        for (Apps.App a : all) if (a.label.toLowerCase(Locale.ROOT).contains(q)) shown.add(a);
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
            store.setHidden(checked);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 画面を離れたら閉じる(次に開くときは再びPINが必要)
        if (!"folder".equals(mode)) finish();
    }
}
