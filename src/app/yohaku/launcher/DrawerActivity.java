package app.yohaku.launcher;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** アプリ一覧と検索 */
public class DrawerActivity extends Base {
    private final List<Apps.App> shown = new ArrayList<>();
    private EditText search;
    private BaseAdapter adapter;
    private boolean grid;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Ui.BG);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        search = new EditText(this);
        search.setHint("検索");
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        top.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageView gear = Ui.icon(this, R.drawable.pi_gear, Ui.SUB);
        gear.setContentDescription("設定");
        gear.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(DrawerActivity.this, SettingsActivity.class));
            }
        });
        top.addView(gear);
        root.addView(top);

        grid = store.flag("drawerGrid", false);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int n) { return shown.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                Apps.App a = shown.get(n);
                if (!grid) return row(a.label, Apps.icon(DrawerActivity.this, a.key));
                LinearLayout cell = Ui.cell(DrawerActivity.this, Apps.icon(DrawerActivity.this, a.key), a.label, false);
                cell.setPadding(0, Ui.dp(DrawerActivity.this, 12), 0, Ui.dp(DrawerActivity.this, 12));
                return cell;
            }
        };
        AbsListView list;
        if (grid) {
            GridView g = new GridView(this);
            g.setNumColumns(store.cols() > 5 ? 4 : store.cols());
            g.setAdapter(adapter);
            list = g;
        } else {
            ListView l = new ListView(this);
            l.setDivider(null);
            l.setAdapter(adapter);
            list = l;
        }
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int n, long id) { open(n); }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, int n, long id) {
                menu(shown.get(n));
                return true;
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                refresh();
                if (store.flag("autoOpen", false) && s.length() > 0 && shown.size() == 1) open(0);
            }
        });
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                if (search.length() > 0 && !shown.isEmpty()) open(0);
                return true;
            }
        });
        if (store.flag("keyboard", false)) {
            search.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        } else {
            root.setFocusableInTouchMode(true);
            root.requestFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!store.flag("drawer", true)) finish();
        else if (grid != store.flag("drawerGrid", false)) recreate();
        else refresh();
    }

    @Override
    void refresh() {
        shown.clear();
        String q = normalize(search.getText().toString());
        for (Apps.App a : Apps.all(this).values()) {
            if (store.visibleInDrawer(a.key) && normalize(a.label).contains(q)) shown.add(a);
        }
        adapter.notifyDataSetChanged();
    }

    /** 大文字小文字と、ひらがな・カタカナの違いを無視する */
    private static String normalize(String s) {
        char[] c = s.toLowerCase(Locale.ROOT).trim().toCharArray();
        for (int n = 0; n < c.length; n++) if (c[n] >= 'ぁ' && c[n] <= 'ゖ') c[n] += 0x60;
        return new String(c);
    }

    private void open(int n) {
        if (n >= shown.size()) return;
        Apps.launch(this, shown.get(n).key);
        finish();
    }

    private void menu(final Apps.App a) {
        Ui.Menu m = new Ui.Menu(this, a.label);
        m.add("ホームに置く", new Runnable() {
            @Override public void run() {
                Store.Item i = new Store.Item();
                i.key = a.key;
                i.uid = Store.newUid();
                int[] span = Ui.iconSpan(DrawerActivity.this);
                i.w = span[0];
                i.h = span[1];
                store.placeFree(i, 0);
                store.items.add(i);
                store.save();
                finish();
            }
        });
        addAppActions(m, a.key, a.label);
        m.show();
    }
}
