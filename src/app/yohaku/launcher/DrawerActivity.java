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
    private boolean grid, sorting;
    private LinearLayout searchBar, sortBar;
    private AbsListView list;
    private SortList sortList;
    private BaseAdapter sortAdapter;
    private ListDrag drag;
    private AppPopup popup;
    private boolean dragMoved;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Ui.BG);

        LinearLayout top = searchBar = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        search = new EditText(this);
        search.setHint("検索");
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        top.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.ImageView sort = Ui.icon(this, R.drawable.ui_sort, Ui.SUB);
        sort.setContentDescription("並び替え");
        sort.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        sort.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setSorting(true); }
        });
        top.addView(sort);
        android.widget.ImageView gear = Ui.icon(this, R.drawable.pi_gear, Ui.SUB);
        gear.setContentDescription("設定");
        gear.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openSettings();
            }
        });
        top.addView(gear);
        root.addView(top);

        sortBar = new LinearLayout(this);
        sortBar.setGravity(Gravity.CENTER_VERTICAL);
        sortBar.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        TextView heading = Ui.text(this, "並び替え", 20, Ui.FG);
        sortBar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView byName = Ui.chip(this, "名前順に戻す", false);
        byName.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { resetOrder(); }
        });
        sortBar.addView(byName);
        TextView done = Ui.chip(this, "完了", true);
        done.setContentDescription("完了");
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setSorting(false); }
        });
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.leftMargin = Ui.dp(this, 8);
        sortBar.addView(done, dp);
        root.addView(sortBar);

        grid = store.flag("drawerGrid", false);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int n) { return shown.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                Apps.App a = shown.get(n);
                View v;
                if (!grid) {
                    v = row(a.label, Apps.icon(DrawerActivity.this, a.key));
                } else {
                    v = Ui.cell(DrawerActivity.this, Apps.icon(DrawerActivity.this, a.key), a.label, false);
                    v.setPadding(0, Ui.dp(DrawerActivity.this, 12), 0, Ui.dp(DrawerActivity.this, 12));
                }
                if (dragMoved && drag != null && n == drag.dragging) v.setBackgroundColor(Ui.LINE);
                return v;
            }
        };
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
        drag = new ListDrag(list, new ListDrag.Listener() {
            @Override public boolean press(int n, View row) {
                closePopup();
                popup = new AppPopup(DrawerActivity.this, row, shown.get(n).key);
                // 検索中は一部しか出ていないので並び替えない
                if (search.length() > 0) {
                    popup.settle();
                    return false;
                }
                return true;
            }
            @Override public void start() {
                closePopup();
                dragMoved = true;
                adapter.notifyDataSetChanged();
            }
            @Override public void move(int from, int to) {
                shown.add(to, shown.remove(from));
                adapter.notifyDataSetChanged();
            }
            @Override public void end(boolean moved) {
                dragMoved = false;
                if (moved) saveOrder();
                else if (popup != null) popup.settle();
                adapter.notifyDataSetChanged();
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        sortAdapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int n) { return shown.get(n); }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                Apps.App a = shown.get(n);
                LinearLayout r = new LinearLayout(DrawerActivity.this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(row(a.label, Apps.icon(DrawerActivity.this, a.key)),
                        new LinearLayout.LayoutParams(0, -2, 1));
                android.widget.ImageView handle = Ui.icon(DrawerActivity.this, R.drawable.pi_menu, Ui.SUB);
                handle.setContentDescription(a.label + " を移動");
                int s = Ui.dp(DrawerActivity.this, 24);
                LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(s, s);
                hp.rightMargin = Ui.dp(DrawerActivity.this, 20);
                r.addView(handle, hp);
                if (n == sortList.dragging) r.setBackgroundColor(Ui.LINE);
                return r;
            }
        };
        sortList = new SortList(this, new SortList.Listener() {
            @Override public void move(int from, int to) {
                shown.add(to, shown.remove(from));
                sortList.dragging = to;
                sortAdapter.notifyDataSetChanged();
            }
            @Override public void drop() {
                saveOrder();
                sortAdapter.notifyDataSetChanged();
            }
        });
        sortList.setDivider(null);
        sortList.setAdapter(sortAdapter);
        sortList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int n, long id) { jump(n); }
        });
        root.addView(sortList, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        setSorting(getIntent().getBooleanExtra("sort", false) || state != null && state.getBoolean("sorting"));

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
        if (store.flag("keyboard", false) && !sorting) {
            search.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        } else {
            root.setFocusableInTouchMode(true);
            root.requestFocus();
        }
    }

    private void setSorting(boolean on) {
        sorting = on;
        if (on) {
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(search.getWindowToken(), 0);
            if (search.length() > 0) search.setText("");
        }
        searchBar.setVisibility(on ? View.GONE : View.VISIBLE);
        list.setVisibility(on ? View.GONE : View.VISIBLE);
        sortBar.setVisibility(on ? View.VISIBLE : View.GONE);
        sortList.setVisibility(on ? View.VISIBLE : View.GONE);
        refresh();
    }

    /** 表示していないアプリの位置は変えずに、表示中のものだけを新しい順に差し替える */
    private void saveOrder() {
        List<Apps.App> all = ordered();
        java.util.Set<String> visible = new java.util.HashSet<>();
        for (Apps.App a : shown) visible.add(a.key);
        List<String> keys = new ArrayList<>();
        int next = 0;
        for (Apps.App a : all) keys.add(visible.contains(a.key) ? shown.get(next++).key : a.key);
        store.setOrder(keys);
    }

    private List<Apps.App> ordered() {
        java.util.Map<String, Apps.App> rest = new java.util.LinkedHashMap<>(Apps.all(this));
        List<Apps.App> out = new ArrayList<>();
        for (String key : store.order()) {
            Apps.App a = rest.remove(key);
            if (a != null) out.add(a);
        }
        out.addAll(rest.values());
        return out;
    }

    private void jump(final int n) {
        new Ui.Menu(this, shown.get(n).label)
                .add("一番上へ", new Runnable() {
                    @Override public void run() {
                        shown.add(0, shown.remove(n));
                        saveOrder();
                        sortAdapter.notifyDataSetChanged();
                    }
                })
                .add("一番下へ", new Runnable() {
                    @Override public void run() {
                        shown.add(shown.remove(n));
                        saveOrder();
                        sortAdapter.notifyDataSetChanged();
                    }
                }).show();
    }

    private void resetOrder() {
        new android.app.AlertDialog.Builder(this).setMessage("並び順を名前順に戻しますか?")
                .setPositiveButton("戻す", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface dialog, int which) {
                        store.setOrder(new ArrayList<String>());
                        refresh();
                    }
                })
                .setNegativeButton("キャンセル", null).show();
    }

    @Override
    public void onBackPressed() {
        if (sorting && !getIntent().getBooleanExtra("sort", false)) setSorting(false);
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("sorting", sorting);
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
        for (Apps.App a : ordered()) {
            if (store.visibleInDrawer(a.key) && normalize(a.label).contains(q)) shown.add(a);
        }
        adapter.notifyDataSetChanged();
        if (sortAdapter != null) sortAdapter.notifyDataSetChanged();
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

    private void closePopup() {
        if (popup != null) popup.dismiss();
        popup = null;
    }

    @Override
    protected void onStop() {
        closePopup();
        super.onStop();
    }
}
