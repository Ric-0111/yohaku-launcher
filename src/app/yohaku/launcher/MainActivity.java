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
    private View gridPanel, resizeBar;
    private TextView removeZone;
    private boolean overRemove;
    private AppPopup popup;
    private ClockPanel clockPanel;
    private Store.Item resizing;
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
        Ui.closePin();
        closePopup();
        closeFolder();
        endResize();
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
            Ui.closePin();
            closePopup();
            closeFolder();
            endGridEdit(false);
            endClockEdit(false);
            endResize();
            workspace.showPage(0, true);
        }
    }

    @Override
    public void onBackPressed() {
        // ホームでは戻るを無効にする(編集中は取り消し・終了)
        endGridEdit(false);
        endClockEdit(false);
        endResize();
    }

    // ---- グリッド調整 ----
    private void startGridEdit() {
        if (gridPanel != null) return;
        closeFolder();
        endClockEdit(false);
        endResize();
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
        panel.addView(stepper("列", cols, 3, 12, 1, new Ui.Pick() {
            @Override public void picked(int v) { applyGrid(v, rows, icon); }
        }));
        panel.addView(stepper("行", rows, 3, 24, 1, new Ui.Pick() {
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

    private View stepper(String name, final int value, final int min, int max, final int step,
                         final Ui.Pick cb) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.text(this, name, 14, Ui.FG), new LinearLayout.LayoutParams(Ui.dp(this, 64), -2));
        final TextView now = Ui.text(this, String.valueOf(value), 16, Ui.FG);
        now.setGravity(Gravity.CENTER);
        final android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax((max - min) / step);
        bar.setProgress((value - min) / step);
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int p, boolean user) {
                now.setText(String.valueOf(min + p * step));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) { cb.picked(min + b.getProgress() * step); }
        });
        for (final int dir : new int[]{-1, 1}) {
            TextView b = Ui.chip(this, dir < 0 ? "−" : "+", false);
            b.setContentDescription(name + (dir < 0 ? "を減らす" : "を増やす"));
            final int limit = max;
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cb.picked(Math.max(min, Math.min(limit, value + dir * step)));
                }
            });
            if (dir > 0) r.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(b, new LinearLayout.LayoutParams(Ui.dp(this, 40), -2));
        }
        r.addView(now, new LinearLayout.LayoutParams(Ui.dp(this, 36), -2));
        r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        return r;
    }

    // ---- 描画 ----
    @Override
    void refresh() {
        built = store.revision;
        workspace.removeAllViews();
        for (Store.Item i : store.items) {
            View v = viewFor(i);
            if (v == null) continue;
            v.setTag(i.uid);
            workspace.addView(v, new Workspace.Slot(i));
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
            return cell(i, Apps.icon(this, i.key), a == null ? "(利用不可)" : a.label);
        }
        if (i.type.equals(Store.FOLDER)) return cell(i, folderIcon(i), i.label);
        if (i.key.equals("clock")) return new ClockView(this, ClockStyle.parse(i.cfg));
        Drawable d = Apps.hasCustomIcon(this, i.uid) ? Apps.icon(this, i.uid) : glyph(buttonGlyph(i.key));
        return cell(i, d, i.label);
    }

    private View cell(Store.Item i, Drawable icon, String label) {
        int[] size = Ui.cellSize(this);
        return Ui.cell(this, icon, label, true, size[0] * i.w, size[1] * i.h);
    }

    private static int buttonGlyph(String action) {
        switch (action) {
            case "drawer": return R.drawable.pi_menu;
            case "settings": return R.drawable.pi_gear;
            case "phone": return R.drawable.pi_phone;
            case "camera": return R.drawable.pi_camera;
            case "notifications": return R.drawable.pi_bell;
            default: return R.drawable.pi_clock;
        }
    }

    private Drawable glyph(int res) {
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x99505050);
        c.drawCircle(96, 96, 90, p);
        Drawable d = getDrawable(res).mutate();
        d.setTint(Ui.FG);
        d.setBounds(48, 48, 144, 144);
        d.draw(c);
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
            case "settings": openSettings(); break;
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
        int cx = x + item.w / 2, cy = y + item.h / 2;
        for (Store.Item i : store.items) {
            if (i != item && i.page == page && cx >= i.x && cx < i.x + i.w && cy >= i.y && cy < i.y + i.h) other = i;
        }
        if (other != null && item.type.equals(Store.APP) && other.type.equals(Store.FOLDER)) {
            if (!other.children.contains(item.key)) other.children.add(item.key);
            store.items.remove(item);
        } else if (other != null && item.type.equals(Store.APP) && other.type.equals(Store.APP)) {
            Store.Item f = newItem(Store.FOLDER, "", "フォルダ");
            f.page = page;
            f.x = other.x;
            f.y = other.y;
            f.w = other.w;
            f.h = other.h;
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
        // アイコンの項目は、細かいグリッドでもアイコンが入るマス数にする
        if (!i.type.equals(Store.WIDGET) && !i.key.equals("clock")) {
            int[] span = Ui.iconSpan(this);
            i.w = span[0];
            i.h = span[1];
        }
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
                        i.h = Math.max(1, store.rows() / 3);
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
    public void onItemMenu(Store.Item i) {
        // アプリは持ち上げた時に吹き出しを出してある
        if (i.type.equals(Store.APP)) {
            if (popup != null) popup.settle();
            return;
        }
        // ウィジェットと時計は、長押しするとそのまま大きさを変える枠を出す
        if (i.type.equals(Store.WIDGET) || isClock(i)) startResize(i);
        else showMenu(i);
    }

    private static boolean isClock(Store.Item i) {
        return i.type.equals(Store.BUTTON) && i.key.equals("clock");
    }

    private void showMenu(final Store.Item i) {
        String title = i.type.equals(Store.WIDGET) ? "ウィジェット" : i.label;
        Ui.Menu m = new Ui.Menu(this, title);
        if (i.type.equals(Store.FOLDER)) {
            m.add("中に入れるアプリを選ぶ", new Runnable() {
                @Override public void run() { editFolder(i); }
            });
        }
        boolean clock = isClock(i);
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
            @Override public void run() { startResize(i); }
        });
        m.add("ホームから外す", new Runnable() {
            @Override public void run() { onRemove(i); }
        });
        m.show();
    }

    @Override
    public void onRemove(Store.Item i) {
        endResize();
        if (i.widgetId >= 0) host.deleteAppWidgetId(i.widgetId);
        store.items.remove(i);
        store.save();
        refresh();
    }

    // ---- 長押しの吹き出しとドラッグ ----
    @Override
    public void onLift(Store.Item i, View view) {
        closePopup();
        if (i.type.equals(Store.APP) && Apps.all(this).containsKey(i.key)) popup = new AppPopup(this, view, i.key);
    }

    private void closePopup() {
        if (popup != null) popup.dismiss();
        popup = null;
    }

    @Override
    public void onDragStart(Store.Item i) {
        closePopup();
        showRemoveZone();
    }

    private void showRemoveZone() {
        hideRemoveZone();
        removeZone = Ui.text(this, "ホームから外す", 14, Ui.FG);
        removeZone.setGravity(Gravity.CENTER);
        removeZone.setPadding(Ui.dp(this, 28), Ui.dp(this, 14), Ui.dp(this, 28), Ui.dp(this, 14));
        removeZone.setBackground(Ui.round(this, 0xEE1E1E1D, 28));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Ui.dp(this, 4);
        frame.addView(removeZone, lp);
        overRemove = false;
    }

    private void hideRemoveZone() {
        if (removeZone != null) frame.removeView(removeZone);
        removeZone = null;
    }

    @Override
    public boolean onDragMove(float rawX, float rawY) {
        if (removeZone == null || removeZone.getWidth() == 0) return false;
        int[] at = new int[2];
        removeZone.getLocationOnScreen(at);
        // 下側は広げない(一番上の段に置く操作とぶつからないように)
        int slack = Ui.dp(this, 16);
        boolean over = rawX >= at[0] - slack && rawX <= at[0] + removeZone.getWidth() + slack
                && rawY <= at[1] + removeZone.getHeight();
        if (over != overRemove) {
            overRemove = over;
            removeZone.setBackground(Ui.round(this, over ? Ui.ACCENT : 0xEE1E1E1D, 28));
        }
        return over;
    }

    @Override
    public void onDragEnd() { hideRemoveZone(); }

    private void startResize(final Store.Item i) {
        endResize();
        resizing = i;
        workspace.setResizing(i);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        bar.setBackground(Ui.round(this, 0xEE1E1E1D, 28));
        if (isClock(i)) {
            button(bar, "カスタマイズ", false, new Runnable() {
                @Override public void run() { editClock(i); }
            });
        }
        button(bar, "メニュー", false, new Runnable() {
            @Override public void run() { showMenu(i); }
        });
        button(bar, "完了", true, new Runnable() {
            @Override public void run() { endResize(); }
        });
        // 枠が画面の下寄りにあるときは、操作バーを上に出す
        boolean top = i.y + i.h > store.rows() * 3 / 4;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2,
                (top ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(0, Ui.dp(this, 40), 0, Ui.dp(this, 48));
        resizeBar = bar;
        frame.addView(bar, lp);
    }

    private void endResize() {
        if (resizing == null) return;
        resizing = null;
        workspace.setResizing(null);
        frame.removeView(resizeBar);
        resizeBar = null;
    }

    @Override
    public void onResized(Store.Item i) {
        store.save();
        refresh();
        startResize(i);
    }

    @Override
    public void onResizeDone() { endResize(); }

    // ---- 時計の編集 ----
    private void editClock(final Store.Item i) {
        endResize();
        endClockEdit(false);
        workspace.setLocked(true);
        clockPanel = new ClockPanel(new Ui.LightContext(this), i, new ClockPanel.Host() {
            @Override public void preview() {
                View v = workspace.findViewWithTag(i.uid);
                if (v instanceof ClockView) ((ClockView) v).setStyle(ClockStyle.parse(i.cfg));
            }
            @Override public void done(boolean keep) { endClockEdit(keep); }
        });
        // 時計が隠れない側にパネルを出す
        placeClockPanel(i.y * 2 + i.h > store.rows());
    }

    private void placeClockPanel(boolean onTop) {
        frame.removeView(clockPanel);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1,
                getResources().getDisplayMetrics().heightPixels * 46 / 100, onTop ? Gravity.TOP : Gravity.BOTTOM);
        int m = Ui.dp(this, 8);
        lp.setMargins(m, Ui.dp(this, 32), m, Ui.dp(this, 40));
        final boolean next = !onTop;
        clockPanel.setOnMove(new Runnable() {
            @Override public void run() { placeClockPanel(next); }
        });
        frame.addView(clockPanel, lp);
    }

    private void endClockEdit(boolean keep) {
        if (clockPanel == null) return;
        clockPanel.finish(keep);
        frame.removeView(clockPanel);
        clockPanel = null;
        workspace.setLocked(false);
        refresh();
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
        final FolderGrid grid = new FolderGrid(this, new FolderGrid.Listener() {
            @Override public void press(View cell) {
                closePopup();
                popup = new AppPopup(MainActivity.this, cell, (String) cell.getTag());
            }
            @Override public void start() { closePopup(); }
            @Override public void end(View cell, boolean moved, float rawX, float rawY) {
                if (!moved) {
                    if (popup != null) popup.settle();
                    return;
                }
                FolderGrid g = (FolderGrid) cell.getParent();
                if (outsideFolder(rawX, rawY)) takeOut(f, (String) cell.getTag(), rawX, rawY);
                else reorder(f, g);
            }
        });
        grid.setColumnCount(4);
        int cellW = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 64)) / 4;
        for (final String key : f.children) {
            final Apps.App a = Apps.all(this).get(key);
            if (a == null || store.isHidden(key)) continue;
            LinearLayout cell = Ui.cell(this, Apps.icon(this, key), a.label, false);
            cell.setTag(key);
            cell.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    closeFolder();
                    Apps.launch(MainActivity.this, key);
                }
            });
            grid.add(cell, new GridLayout.LayoutParams(new FrameLayout.LayoutParams(cellW, -2)));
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

    private boolean outsideFolder(float rawX, float rawY) {
        if (folderDialog == null) return false;
        View box = folderDialog.getWindow().getDecorView();
        int[] at = new int[2];
        box.getLocationOnScreen(at);
        int edge = Ui.dp(this, 16);
        return rawX < at[0] + edge || rawX > at[0] + box.getWidth() - edge
                || rawY < at[1] + edge || rawY > at[1] + box.getHeight() - edge;
    }

    /** フォルダの外へ引き出したアプリは、指を離した場所に置く */
    private void takeOut(Store.Item f, String key, float rawX, float rawY) {
        closeFolder();
        f.children.remove(key);
        int[] cell = workspace.cellAt(rawX, rawY);
        // アイコンが指の位置を中心にして置かれるようにする
        int[] span = Ui.iconSpan(this);
        place(newItem(Store.APP, key, ""), cell[0] - span[0] / 2, cell[1] - span[1] / 2);
    }

    /** 表示していないアプリの位置は変えずに、見えている順番を保存する */
    private void reorder(Store.Item f, FolderGrid grid) {
        List<String> shown = new ArrayList<>();
        for (int n = 0; n < grid.getChildCount(); n++) shown.add((String) grid.getChildAt(n).getTag());
        int next = 0;
        for (int n = 0; n < f.children.size(); n++) {
            if (shown.contains(f.children.get(n))) f.children.set(n, shown.get(next++));
        }
        store.save();
        refresh();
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
        int[] size = Ui.cellSize(this);
        int cw = size[0], ch = size[1];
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
