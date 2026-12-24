package app.yohaku.launcher;

import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** ホーム画面 */
public class MainActivity extends Base implements Workspace.Listener {
    private static final int REQ_BIND = 101, REQ_CONFIG = 102, WIDGET_HOST = 1;

    private AppWidgetHost host;
    private AppWidgetManager widgets;
    private Workspace workspace;
    private TextView dots;
    private FrameLayout frame;
    private View gridPanel;
    private Store.Snapshot before;
    private boolean panelOnTop;
    private int built;
    private AlertDialog folderDialog;
    private LauncherApps.Callback packageCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        widgets = AppWidgetManager.getInstance(this);
        host = new AppWidgetHost(getApplicationContext(), WIDGET_HOST);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        workspace = new Workspace(this, this);
        root.addView(workspace, new LinearLayout.LayoutParams(-1, 0, 1));
        dots = Ui.text(this, "", 10, Ui.FG);
        dots.setGravity(Gravity.CENTER);
        dots.setShadowLayer(4, 0, 1, 0xFF000000);
        root.addView(dots, new LinearLayout.LayoutParams(-1, Ui.dp(this, 18)));
        frame = new FrameLayout(this);
        frame.addView(root);
        setContentView(frame);
        watchPackages();
        if (getIntent().getBooleanExtra("editGrid", false)) {
            getIntent().removeExtra("editGrid");
            workspace.post(new Runnable() {
                @Override public void run() { startGridEdit(); }
            });
        }
    }

    private void watchPackages() {
        packageCallback = new LauncherApps.Callback() {
            @Override public void onPackageRemoved(String pkg, UserHandle user) {
                long serial = ((UserManager) getSystemService(USER_SERVICE)).getSerialNumberForUser(user);
                String head = pkg + "/", tail = "#" + serial;
                for (Iterator<Store.Item> it = store.items.iterator(); it.hasNext(); ) {
                    Store.Item i = it.next();
                    if (i.type.equals(Store.APP) && i.key.startsWith(head) && i.key.endsWith(tail)) it.remove();
                    for (Iterator<String> c = i.children.iterator(); c.hasNext(); ) {
                        String k = c.next();
                        if (k.startsWith(head) && k.endsWith(tail)) c.remove();
                    }
                }
                store.save();
                changed();
            }
            @Override public void onPackageAdded(String pkg, UserHandle user) { changed(); }
            @Override public void onPackageChanged(String pkg, UserHandle user) { changed(); }
            @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { changed(); }
            @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { changed(); }
            private void changed() {
                Apps.invalidate();
                refresh();
            }
        };
        ((LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE)).registerCallback(packageCallback);
    }

    @Override
    protected void onDestroy() {
        ((LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE)).unregisterCallback(packageCallback);
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            host.startListening();
        } catch (RuntimeException e) {
            // 端末によってはウィジェット更新の受信に失敗することがある
        }
    }

    @Override
    protected void onStop() {
        host.stopListening();
        closeFolder();
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store.flag("hideStatus", false)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        getWindow().getDecorView().setBackgroundColor(store.p.getInt("dim", 0) * 255 / 100 << 24);
        if (built != store.revision) refresh();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("editGrid", false)) {
            startGridEdit();
            return;
        }
        // ホーム画面でホームボタンを押したら最初のページへ
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0
                && Intent.ACTION_MAIN.equals(intent.getAction())) {
            closeFolder();
            endGridEdit(false);
            workspace.showPage(0, true);
        }
    }

    @Override
    public void onBackPressed() {
        // ホームでは戻るを無効にする(グリッド調整中は取り消し)
        endGridEdit(false);
    }

    // ---- グリッド調整 ----
    private void startGridEdit() {
        if (gridPanel != null) return;
        closeFolder();
        before = store.snapshot();
        workspace.setEditing(true);
        showGridPanel();
    }

    private void endGridEdit(boolean keep) {
        if (gridPanel == null) return;
        frame.removeView(gridPanel);
        gridPanel = null;
        workspace.setEditing(false);
        if (!keep) store.restore(before);
        refresh();
    }

    /** 毎回調整前の配置からやり直すので、行ったり来たりしても並びが崩れない */
    private void applyGrid(int cols, int rows, int icon) {
        store.restore(before);
        if (cols != before.cols || rows != before.rows) store.setGrid(cols, rows);
        store.put("iconSize", icon);
        refresh();
        showGridPanel();
    }

    private void showGridPanel() {
        if (gridPanel != null) frame.removeView(gridPanel);
        final int cols = store.cols(), rows = store.rows(), icon = store.iconSize();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.round(this, 0xEE1E1E1D, 20));
        panel.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 12));
        panel.setClickable(true);
        panel.addView(stepper("列", cols, 3, 8, 1, new Ui.Pick() {
            @Override public void picked(int v) { applyGrid(v, rows, icon); }
        }));
        panel.addView(stepper("行", rows, 3, 10, 1, new Ui.Pick() {
            @Override public void picked(int v) { applyGrid(cols, v, icon); }
        }));
        panel.addView(stepper("アイコン", icon, 28, 88, 4, new Ui.Pick() {
            @Override public void picked(int v) { applyGrid(cols, rows, v); }
        }));
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(0, Ui.dp(this, 8), 0, 0);
        button(buttons, "パネルを移動", false, new Runnable() {
            @Override public void run() {
                panelOnTop = !panelOnTop;
                showGridPanel();
            }
        });
        button(buttons, "取り消し", false, new Runnable() {
            @Override public void run() { endGridEdit(false); }
        });
        button(buttons, "決定", true, new Runnable() {
            @Override public void run() { endGridEdit(true); }
        });
        panel.addView(buttons);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2,
                panelOnTop ? Gravity.TOP : Gravity.BOTTOM);
        int m = Ui.dp(this, 10);
        lp.setMargins(m, Ui.dp(this, 36), m, Ui.dp(this, 56));
        gridPanel = panel;
        frame.addView(panel, lp);
    }

    private void button(LinearLayout to, String name, boolean main, final Runnable run) {
        TextView t = Ui.chip(this, name, main);
        t.setContentDescription(name);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run.run(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(this, 8);
        to.addView(t, lp);
    }

    private View stepper(String name, final int value, final int min, final int max, final int step,
                         final Ui.Pick cb) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        r.addView(Ui.text(this, name, 16, Ui.FG), new LinearLayout.LayoutParams(0, -2, 1));
        for (final int dir : new int[]{-1, 1}) {
            TextView b = Ui.chip(this, dir < 0 ? "−" : "+", false);
            b.setContentDescription(name + (dir < 0 ? "を減らす" : "を増やす"));
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cb.picked(Math.max(min, Math.min(max, value + dir * step)));
                }
            });
            if (dir > 0) {
                TextView now = Ui.text(this, String.valueOf(value), 18, Ui.FG);
                now.setGravity(Gravity.CENTER);
                r.addView(now, new LinearLayout.LayoutParams(Ui.dp(this, 52), -2));
            }
            r.addView(b, new LinearLayout.LayoutParams(Ui.dp(this, 52), -2));
        }
        return r;
    }

    // ---- 描画 ----
    @Override
    void refresh() {
        built = store.revision;
        workspace.removeAllViews();
        for (Store.Item i : store.items) {
            View v = viewFor(i);
            if (v != null) workspace.addView(v, new Workspace.Slot(i));
        }
        workspace.page = Math.min(workspace.page, store.pages() - 1);
        workspace.requestLayout();
        onPageChanged(workspace.page);
    }

    private View viewFor(Store.Item i) {
        if (i.type.equals(Store.WIDGET)) return widgetView(i);
        if (i.type.equals(Store.APP)) {
            Apps.App a = Apps.all(this).get(i.key);
            if (store.isHidden(i.key)) return null;
            return Ui.cell(this, Apps.icon(this, i.key), a == null ? "(利用不可)" : a.label, true);
        }
        if (i.type.equals(Store.FOLDER)) return Ui.cell(this, folderIcon(i), i.label, true);
        if (i.key.equals("clock")) return new ClockView(this, ClockStyle.parse(i.cfg));
        Drawable d = Apps.hasCustomIcon(this, i.uid) ? Apps.icon(this, i.uid) : glyph(buttonGlyph(i.key));
        return Ui.cell(this, d, i.label, true);
    }

    private static String buttonGlyph(String action) {
        switch (action) {
            case "drawer": return "≡";
            case "settings": return "⚙︎";
            case "phone": return "✆";
            case "camera": return "◉";
            case "notifications": return "▽";
            default: return "◷";
        }
    }

    private Drawable glyph(String s) {
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x99505050);
        c.drawCircle(96, 96, 90, p);
        p.setColor(Ui.FG);
        p.setTextSize(96);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, 96, 96 - (p.ascent() + p.descent()) / 2, p);
        return new BitmapDrawable(getResources(), b);
    }

    private Drawable folderIcon(Store.Item i) {
        if (Apps.hasCustomIcon(this, i.uid)) return Apps.icon(this, i.uid);
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x99505050);
        c.drawRoundRect(0, 0, 192, 192, 48, 48, p);
        int n = 0;
        for (String key : i.children) {
            if (store.isHidden(key)) continue;
            Drawable d = Apps.icon(this, key);
            if (d == null) continue;
            int x = 22 + (n % 2) * 80, y = 22 + (n / 2) * 80;
            d = d.getConstantState() != null ? d.getConstantState().newDrawable().mutate() : d;
            if (store.flag("gray", false)) {
                android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
                m.setSaturation(0);
                d.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
            }
            d.setBounds(x, y, x + 68, y + 68);
            d.draw(c);
            if (++n == 4) break;
        }
        return new BitmapDrawable(getResources(), b);
    }

    private View widgetView(final Store.Item i) {
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(i.widgetId);
        if (info == null || store.hidden().contains(widgetPkgKey(info))) {
            TextView t = Ui.text(this, "ウィジェットを表示できません\n長押しで削除", 12, Ui.SUB);
            t.setGravity(Gravity.CENTER);
            t.setBackgroundColor(0x80121212);
            return t;
        }
        final AppWidgetHostView v = host.createView(this, i.widgetId, info);
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            private int lastW, lastH;
            @Override public void onLayoutChange(View view, int l, int t, int r, int b,
                                                 int ol, int ot, int or, int ob) {
                float density = getResources().getDisplayMetrics().density;
                final int w = (int) ((r - l) / density), h = (int) ((b - t) / density);
                if (w == lastW && h == lastH) return;
                lastW = w;
                lastH = h;
                view.post(new Runnable() {
                    @Override public void run() { v.updateAppWidgetSize(null, w, h, w, h); }
                });
            }
        });
        return v;
    }

    private String widgetPkgKey(AppWidgetProviderInfo info) {
        long serial = ((UserManager) getSystemService(USER_SERVICE)).getSerialNumberForUser(info.getProfile());
        return info.provider.getPackageName() + "#" + serial;
    }

    @Override
    public void onPageChanged(int page) {
        int n = store.pages();
        StringBuilder s = new StringBuilder();
        for (int p = 0; n > 1 && p < n; p++) s.append(p == page ? "● " : "○ ");
        dots.setText(s.toString().trim());
    }

    // ---- 操作 ----
    @Override
    public void onTap(Store.Item i) {
        if (i.type.equals(Store.APP)) Apps.launch(this, i.key);
        else if (i.type.equals(Store.FOLDER)) openFolder(i);
        else if (i.type.equals(Store.BUTTON)) press(i.key);
    }

    private void press(String action) {
        switch (action) {
            case "drawer": openDrawer(); break;
            case "settings": startActivity(new Intent(this, SettingsActivity.class)); break;
            case "clock": start(new Intent(AlarmClock.ACTION_SHOW_ALARMS)); break;
            case "phone": start(new Intent(Intent.ACTION_DIAL)); break;
            case "camera": start(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)); break;
            case "notifications": expandNotifications(); break;
            default: break;
        }
    }

    private void start(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            Toast.makeText(this, "開けるアプリがありません", Toast.LENGTH_SHORT).show();
        }
    }

    private void openDrawer() {
        if (!store.flag("drawer", true)) {
            Toast.makeText(this, "アプリ一覧はオフです", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(new Intent(this, DrawerActivity.class));
    }

    @SuppressWarnings("WrongConstant")
    private void expandNotifications() {
        try {
            Object bar = getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar);
        } catch (Exception e) {
            Toast.makeText(this, "この端末では開けません", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSwipe(boolean up) {
        if (up) {
            if (store.flag("drawer", true)) openDrawer();
        } else if (store.flag("swipeNotify", true)) {
            expandNotifications();
        }
    }

    @Override
    public void onDrop(Store.Item item, int x, int y) {
        int page = workspace.page;
        Store.Item other = null;
        for (Store.Item i : store.items) {
            if (i != item && i.page == page && x >= i.x && x < i.x + i.w && y >= i.y && y < i.y + i.h) other = i;
        }
        if (other != null && item.type.equals(Store.APP) && other.type.equals(Store.FOLDER)) {
            if (!other.children.contains(item.key)) other.children.add(item.key);
            store.items.remove(item);
        } else if (other != null && item.type.equals(Store.APP) && other.type.equals(Store.APP)) {
            Store.Item f = newItem(Store.FOLDER, "", "フォルダ");
            f.page = page;
            f.x = other.x;
            f.y = other.y;
            f.children.add(other.key);
            if (!other.key.equals(item.key)) f.children.add(item.key);
            store.items.remove(item);
            store.items.remove(other);
            store.items.add(f);
        } else if (store.isFree(page, x, y, item.w, item.h, item)) {
            item.page = page;
            item.x = x;
            item.y = y;
        } else if (other != null && other.w == item.w && other.h == item.h) {
            int p = item.page, ox = item.x, oy = item.y;
            item.page = other.page;
            item.x = other.x;
            item.y = other.y;
            other.page = p;
            other.x = ox;
            other.y = oy;
        }
        store.save();
        refresh();
    }

    private static Store.Item newItem(String type, String key, String label) {
        Store.Item i = new Store.Item();
        i.type = type;
        i.key = key;
        i.label = label;
        i.uid = Store.newUid();
        return i;
    }

    /** 長押しした場所が空いていればそこへ、だめなら空きを探して置く */
    private void place(Store.Item i, int x, int y) {
        int page = workspace.page;
        x = Math.max(0, Math.min(x, store.cols() - i.w));
        y = Math.max(0, Math.min(y, store.rows() - i.h));
        if (store.isFree(page, x, y, i.w, i.h, i)) {
            i.page = page;
            i.x = x;
            i.y = y;
        } else {
            store.placeFree(i, page);
        }
        store.items.add(i);
        store.save();
        refresh();
        if (i.page != workspace.page) workspace.showPage(i.page, true);
    }

    @Override
    public void onHomeMenu(final int x, final int y) {
        Ui.Menu m = new Ui.Menu(this, "ホーム画面")
                .add("アプリを置く", new Runnable() {
                    @Override public void run() {
                        pickApp("置くアプリ", new AppPicked() {
                            @Override public void picked(String key) { place(newItem(Store.APP, key, ""), x, y); }
                        });
                    }
                })
                .add("フォルダを作る", new Runnable() {
                    @Override public void run() {
                        Store.Item f = newItem(Store.FOLDER, "", "フォルダ");
                        place(f, x, y);
                        editFolder(f);
                    }
                })
                .add("他のアプリのウィジェットを置く", new Runnable() {
                    @Override public void run() { pickWidget(x, y); }
                })
                .add("時計ウィジェットを置く", new Runnable() {
                    @Override public void run() {
                        Store.Item i = newItem(Store.BUTTON, "clock", "時計");
                        i.w = store.cols();
                        i.h = Math.min(2, store.rows());
                        place(i, x, y);
                        editClock(i);
                    }
                })
                .add("ボタンを置く", new Runnable() {
                    @Override public void run() { pickButton(x, y); }
                })
                .add("ページを追加", new Runnable() {
                    @Override public void run() {
                        store.put("pages", store.pages() + 1);
                        refresh();
                        workspace.showPage(store.pages() - 1, true);
                    }
                });
        if (store.pages() > 1 && pageEmpty(workspace.page)) {
            m.add("このページを削除", new Runnable() {
                @Override public void run() {
                    for (Store.Item i : store.items) if (i.page > workspace.page) i.page--;
                    store.put("pages", store.pages() - 1);
                    store.save();
                    refresh();
                }
            });
        }
        m.add("壁紙を変更", new Runnable() {
            @Override public void run() {
                start(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "壁紙を変更"));
            }
        }).add("グリッドとアイコンの大きさを調整", new Runnable() {
            @Override public void run() { startGridEdit(); }
        }).add("設定", new Runnable() {
            @Override public void run() { press("settings"); }
        }).show();
    }

    private boolean pageEmpty(int page) {
        for (Store.Item i : store.items) if (i.page == page) return false;
        return true;
    }

    private void pickButton(final int x, final int y) {
        String[][] kinds = {{"drawer", "アプリ"}, {"settings", "設定"},
                {"phone", "電話"}, {"camera", "カメラ"}, {"notifications", "通知"}};
        Ui.Menu m = new Ui.Menu(this, "ボタンの種類");
        for (final String[] k : kinds) {
            m.add(k[1], new Runnable() {
                @Override public void run() {
                    place(newItem(Store.BUTTON, k[0], k[1]), x, y);
                }
            });
        }
        m.show();
    }

    @Override
    public void onItemMenu(final Store.Item i) {
        Apps.App a = i.type.equals(Store.APP) ? Apps.all(this).get(i.key) : null;
        String title = a != null ? a.label : i.type.equals(Store.WIDGET) ? "ウィジェット" : i.label;
        Ui.Menu m = new Ui.Menu(this, title);
        if (i.type.equals(Store.FOLDER)) {
            m.add("中に入れるアプリを選ぶ", new Runnable() {
                @Override public void run() { editFolder(i); }
            });
        }
        boolean clock = i.type.equals(Store.BUTTON) && i.key.equals("clock");
        if (clock) {
            m.add("時計をカスタマイズ", new Runnable() {
                @Override public void run() { editClock(i); }
            });
        }
        if (i.type.equals(Store.FOLDER) || i.type.equals(Store.BUTTON) && !clock) {
            addIconActions(m, i.uid);
            m.add("名前を変更", new Runnable() {
                @Override public void run() {
                    Ui.prompt(MainActivity.this, "名前", i.label, InputType.TYPE_CLASS_TEXT, new Ui.Text() {
                        @Override public void done(String v) {
                            i.label = v.trim();
                            store.save();
                            refresh();
                        }
                    });
                }
            });
        }
        m.add("大きさを変更", new Runnable() {
            @Override public void run() { resize(i); }
        });
        m.add("ホームから外す", new Runnable() {
            @Override public void run() {
                if (i.widgetId >= 0) host.deleteAppWidgetId(i.widgetId);
                store.items.remove(i);
                store.save();
                refresh();
            }
        });
        if (a != null) addAppActions(m, i.key, a.label);
        m.show();
    }

    private void resize(final Store.Item i) {
        Ui.Menu m = new Ui.Menu(this, "大きさ (今: 横" + i.w + " × 縦" + i.h + ")");
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        String[] names = {"横に広げる", "横を縮める", "縦に広げる", "縦を縮める"};
        for (int n = 0; n < steps.length; n++) {
            final int w = i.w + steps[n][0], h = i.h + steps[n][1];
            if (w < 1 || h < 1 || w > store.cols() || h > store.rows()) continue;
            m.add(names[n], new Runnable() {
                @Override public void run() {
                    // 右端・下端にある場合は左や上へずらして広げる
                    int x = Math.min(i.x, store.cols() - w), y = Math.min(i.y, store.rows() - h);
                    if (store.isFree(i.page, x, y, w, h, i)) {
                        i.x = x;
                        i.y = y;
                        i.w = w;
                        i.h = h;
                        store.save();
                        refresh();
                        resize(i);
                    } else {
                        Toast.makeText(MainActivity.this, "隣が空いていません", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
        m.show();
    }

    private void editClock(Store.Item i) {
        startActivity(new Intent(this, ClockEditActivity.class).putExtra("uid", i.uid));
    }

    // ---- フォルダ ----
    private void editFolder(Store.Item f) {
        startActivity(new Intent(this, AppSelectActivity.class)
                .putExtra("mode", "folder").putExtra("folder", f.uid));
    }

    private void closeFolder() {
        if (folderDialog != null) folderDialog.dismiss();
        folderDialog = null;
    }

    private void openFolder(final Store.Item f) {
        closeFolder();
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        int cellW = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 64)) / 4;
        for (final String key : f.children) {
            final Apps.App a = Apps.all(this).get(key);
            if (a == null || store.isHidden(key)) continue;
            LinearLayout cell = Ui.cell(this, Apps.icon(this, key), a.label, false);
            cell.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    closeFolder();
                    Apps.launch(MainActivity.this, key);
                }
            });
            cell.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    closeFolder();
                    folderItemMenu(f, key, a.label);
                    return true;
                }
            });
            grid.addView(cell, new FrameLayout.LayoutParams(cellW, -2));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        scroll.addView(grid);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(f.label).setView(scroll)
                .setNeutralButton("編集", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { editFolder(f); }
                });
        folderDialog = b.show();
    }

    private void folderItemMenu(final Store.Item f, final String key, String label) {
        final int at = f.children.indexOf(key);
        Ui.Menu m = new Ui.Menu(this, label);
        m.add("前へ移動", new Runnable() {
            @Override public void run() { move(f, at, at - 1); }
        });
        m.add("後ろへ移動", new Runnable() {
            @Override public void run() { move(f, at, at + 1); }
        });
        m.add("フォルダから出してホームに置く", new Runnable() {
            @Override public void run() {
                f.children.remove(key);
                place(newItem(Store.APP, key, ""), f.x, f.y);
            }
        });
        m.add("フォルダから外す", new Runnable() {
            @Override public void run() {
                f.children.remove(key);
                store.save();
                refresh();
            }
        });
        addAppActions(m, key, label);
        m.show();
    }

    private void move(Store.Item f, int from, int to) {
        if (from >= 0 && to >= 0 && to < f.children.size()) {
            Collections.swap(f.children, from, to);
            store.save();
            refresh();
        }
        openFolder(f);
    }

    // ---- ウィジェット ----
    private void pickWidget(final int x, final int y) {
        final List<AppWidgetProviderInfo> list = new ArrayList<>();
        List<String> names = new ArrayList<>();
        UserManager um = (UserManager) getSystemService(USER_SERVICE);
        for (UserHandle user : um.getUserProfiles()) {
            for (AppWidgetProviderInfo info : widgets.getInstalledProvidersForProfile(user)) {
                if (store.hidden().contains(widgetPkgKey(info))) continue;
                String app;
                try {
                    app = String.valueOf(getPackageManager().getApplicationLabel(
                            getPackageManager().getApplicationInfo(info.provider.getPackageName(), 0)));
                } catch (android.content.pm.PackageManager.NameNotFoundException e) {
                    app = info.provider.getPackageName();
                }
                list.add(info);
                names.add(app + " — " + info.loadLabel(getPackageManager()));
            }
        }
        Ui.Menu m = new Ui.Menu(this, "ウィジェット");
        for (int n = 0; n < list.size(); n++) {
            final AppWidgetProviderInfo info = list.get(n);
            m.add(names.get(n), new Runnable() {
                @Override public void run() { addWidget(info, x, y); }
            });
        }
        m.show();
    }

    private void addWidget(AppWidgetProviderInfo info, int x, int y) {
        int id = host.allocateAppWidgetId();
        store.p.edit().putInt("wId", id).putInt("wX", x).putInt("wY", y).putInt("wPage", workspace.page).apply();
        if (widgets.bindAppWidgetIdIfAllowed(id, info.getProfile(), info.provider, null)) {
            configureWidget(id);
        } else {
            startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile()), REQ_BIND);
        }
    }

    private void configureWidget(int id) {
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(id);
        boolean optional = info != null && android.os.Build.VERSION.SDK_INT >= 28
                && (info.widgetFeatures & 4 /* CONFIGURATION_OPTIONAL */) != 0;
        if (info != null && info.configure != null && !optional) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null);
                return;
            } catch (RuntimeException e) {
                // 設定画面を開けないウィジェットはそのまま置く
            }
        }
        finishWidget(id);
    }

    private void finishWidget(int id) {
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(id);
        if (info == null) {
            host.deleteAppWidgetId(id);
            return;
        }
        int cw = Math.max(1, getResources().getDisplayMetrics().widthPixels / store.cols());
        int ch = Math.max(1, (workspace.getHeight() > 0 ? workspace.getHeight()
                : getResources().getDisplayMetrics().heightPixels) / store.rows());
        Store.Item i = newItem(Store.WIDGET, "", "");
        i.widgetId = id;
        i.w = Math.max(1, Math.min(store.cols(), (info.minWidth + cw - 1) / cw));
        i.h = Math.max(1, Math.min(store.rows(), (info.minHeight + ch - 1) / ch));
        workspace.page = Math.min(store.p.getInt("wPage", 0), store.pages() - 1);
        place(i, store.p.getInt("wX", 0), store.p.getInt("wY", 0));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_BIND && request != REQ_CONFIG) return;
        int id = store.p.getInt("wId", -1);
        if (id < 0) return;
        if (result != RESULT_OK) host.deleteAppWidgetId(id);
        else if (request == REQ_BIND) configureWidget(id);
        else finishWidget(id);
    }
}
