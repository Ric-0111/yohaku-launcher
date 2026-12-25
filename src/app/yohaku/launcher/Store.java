package app.yohaku.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** 設定とホーム画面の配置を端末内にだけ保存する。 */
final class Store {
    static final String APP = "app", FOLDER = "folder", WIDGET = "widget", BUTTON = "button";

    /** ホーム画面の1項目 */
    static final class Item {
        String type = APP;
        int page, x, y, w = 1, h = 1;
        String key = "";        // app: コンポーネントキー / button: 動作名
        String label = "";      // folder, button の表示名
        String uid = "";        // folder, button のカスタム画像用ID
        int widgetId = -1;
        List<String> children = new ArrayList<>();
        String cfg = "";        // 時計の見た目(JSON)

        String iconKey() { return type.equals(APP) ? key : uid; }

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("type", type).put("page", page).put("x", x).put("y", y)
                    .put("w", w).put("h", h).put("key", key).put("label", label).put("uid", uid)
                    .put("widgetId", widgetId).put("cfg", cfg).put("children", new JSONArray(children));
        }

        static Item fromJson(JSONObject o) {
            Item i = new Item();
            i.type = o.optString("type", APP);
            i.page = o.optInt("page");
            i.x = o.optInt("x");
            i.y = o.optInt("y");
            i.w = o.optInt("w", 1);
            i.h = o.optInt("h", 1);
            i.key = o.optString("key");
            i.label = o.optString("label");
            i.uid = o.optString("uid");
            i.widgetId = o.optInt("widgetId", -1);
            i.cfg = o.optString("cfg");
            JSONArray c = o.optJSONArray("children");
            if (c != null) for (int n = 0; n < c.length(); n++) i.children.add(c.optString(n));
            return i;
        }
    }

    private static Store instance;

    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    final SharedPreferences p;
    final List<Item> items = new ArrayList<>();
    /** 画面の作り直しが必要かを各Activityが判断するための番号 */
    int revision = 1;

    private Store(Context c) {
        p = c.getSharedPreferences("yohaku", Context.MODE_PRIVATE);
        String json = p.getString("items", null);
        if (json == null) {
            addDefault(BUTTON, "clock", "時計", 0, 1, 4, 2);
            addDefault(BUTTON, "drawer", "アプリ", 0, 5, 1, 1);
            addDefault(BUTTON, "settings", "設定", 3, 5, 1, 1);
            save();
            p.edit().putBoolean("oneCellIcons", true).apply();
        } else {
            try {
                JSONArray a = new JSONArray(json);
                for (int n = 0; n < a.length(); n++) items.add(Item.fromJson(a.getJSONObject(n)));
            } catch (JSONException e) {
                // 壊れた配置は空として扱う(非表示の設定は別キーなので残る)
                items.clear();
            }
            fitIconsToCell();
        }
    }

    /** アプリ・フォルダ・ボタン(時計を除く)。 */
    static boolean isIcon(Item i) {
        return !i.type.equals(WIDGET) && !(i.type.equals(BUTTON) && i.key.equals("clock"));
    }

    /**
     * 1.5.0までは細かいグリッドでアイコンが2マスになり、マスの線の上に表示されたので、一度だけ1マスに直す。
     * フォルダとボタンは、手で3マス以上に広げたものは残す。
     */
    private void fitIconsToCell() {
        if (p.getBoolean("oneCellIcons", false)) return;
        for (Item i : items) {
            if (isIcon(i) && (i.type.equals(APP) || (i.w <= 2 && i.h <= 2))) i.w = i.h = 1;
        }
        save();
        p.edit().putBoolean("oneCellIcons", true).apply();
    }

    private void addDefault(String type, String key, String label, int x, int y, int w, int h) {
        Item i = new Item();
        i.type = type;
        i.key = key;
        i.label = label;
        i.uid = newUid();
        i.x = x;
        i.y = y;
        i.w = w;
        i.h = h;
        items.add(i);
    }

    static String newUid() {
        return "u" + Long.toHexString(new SecureRandom().nextLong());
    }

    void save() {
        JSONArray a = new JSONArray();
        try {
            for (Item i : items) a.put(i.toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        p.edit().putString("items", a.toString()).apply();
        revision++;
    }

    // ---- 表示設定 ----
    int cols() { return p.getInt("cols", 4); }
    int rows() { return p.getInt("rows", 6); }
    int iconSize() { return p.getInt("iconSize", 52); }
    int pages() { return p.getInt("pages", 1); }
    boolean flag(String name, boolean def) { return p.getBoolean(name, def); }

    void put(String name, int v) { p.edit().putInt(name, v).apply(); revision++; }
    void put(String name, boolean v) { p.edit().putBoolean(name, v).apply(); revision++; }
    void put(String name, String v) { p.edit().putString(name, v).apply(); revision++; }

    // ---- 非表示 / 一覧に表示するアプリ ----
    Set<String> hidden() { return new HashSet<>(p.getStringSet("hidden", new HashSet<String>())); }
    Set<String> allowed() { return new HashSet<>(p.getStringSet("allowed", new HashSet<String>())); }
    boolean allowMode() { return flag("allowMode", false); }

    static String pkgKey(String key) {
        int slash = key.indexOf('/'), hash = key.lastIndexOf('#');
        return slash < 0 || hash < 0 ? key : key.substring(0, slash) + key.substring(hash);
    }

    boolean isHidden(String key) { return hidden().contains(pkgKey(key)); }

    /** 非表示にしたアプリはホームとフォルダからも取り除く。引数はpkgKeyの集合。 */
    void setHidden(Set<String> pkgKeys) {
        // 非表示は確実に残すためcommitで書き込む
        p.edit().putStringSet("hidden", new HashSet<>(pkgKeys)).commit();
        for (Iterator<Item> it = items.iterator(); it.hasNext(); ) {
            Item i = it.next();
            if (i.type.equals(APP) && pkgKeys.contains(pkgKey(i.key))) it.remove();
            else if (i.type.equals(FOLDER)) {
                for (Iterator<String> c = i.children.iterator(); c.hasNext(); ) {
                    if (pkgKeys.contains(pkgKey(c.next()))) c.remove();
                }
            }
        }
        save();
    }

    void hide(String key) {
        Set<String> h = hidden();
        h.add(pkgKey(key));
        setHidden(h);
    }

    void setAllowed(Set<String> pkgKeys) {
        p.edit().putStringSet("allowed", new HashSet<>(pkgKeys)).apply();
        revision++;
    }

    static final int SHOW = 0, HOME_ONLY = 1, HIDDEN = 2;

    Set<String> homeOnly() { return new HashSet<>(p.getStringSet("homeOnly", new HashSet<String>())); }

    int visibility(String key) {
        if (isHidden(key)) return HIDDEN;
        return homeOnly().contains(pkgKey(key)) ? HOME_ONLY : SHOW;
    }

    void setVisibility(String key, int v) {
        String k = pkgKey(key);
        Set<String> only = homeOnly(), hidden = hidden();
        only.remove(k);
        hidden.remove(k);
        if (v == HOME_ONLY) only.add(k);
        if (v == HIDDEN) hidden.add(k);
        p.edit().putStringSet("homeOnly", only).commit();
        setHidden(hidden);
    }

    /** まとめて変更する。引数はpkgKeyの集合。 */
    void setVisibilities(Set<String> only, Set<String> hidden) {
        p.edit().putStringSet("homeOnly", new HashSet<>(only)).commit();
        setHidden(hidden);
    }

    // ---- グリッド調整のやり直し用 ----
    static final class Snapshot {
        String items;
        int cols, rows, iconSize, pages;
    }

    Snapshot snapshot() {
        save();
        Snapshot s = new Snapshot();
        s.items = p.getString("items", "[]");
        s.cols = cols();
        s.rows = rows();
        s.iconSize = iconSize();
        s.pages = pages();
        return s;
    }

    void restore(Snapshot s) {
        items.clear();
        try {
            JSONArray a = new JSONArray(s.items);
            for (int n = 0; n < a.length(); n++) items.add(Item.fromJson(a.getJSONObject(n)));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        put("cols", s.cols);
        put("rows", s.rows);
        put("iconSize", s.iconSize);
        put("pages", s.pages);
        save();
    }

    boolean visibleInDrawer(String key) {
        return visibility(key) == SHOW && (!allowMode() || allowed().contains(pkgKey(key)));
    }

    // ---- アプリ一覧の並び順(空なら名前順) ----
    List<String> order() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("order", "[]"));
            for (int n = 0; n < a.length(); n++) out.add(a.optString(n));
        } catch (JSONException e) {
            // 読めなければ名前順
        }
        return out;
    }

    void setOrder(List<String> keys) {
        if (keys.isEmpty()) p.edit().remove("order").apply();
        else p.edit().putString("order", new JSONArray(keys).toString()).apply();
        revision++;
    }

    // ---- 名前の変更 ----
    String customLabel(String key) { return p.getString("label:" + key, null); }
    void setCustomLabel(String key, String v) {
        if (v == null || v.trim().isEmpty()) p.edit().remove("label:" + key).apply();
        else p.edit().putString("label:" + key, v.trim()).apply();
        revision++;
    }

    // ---- PIN ----
    boolean hasPin() { return p.contains("pinHash"); }

    void setPin(String pin) {
        if (pin == null) {
            p.edit().remove("pinHash").remove("pinSalt").apply();
        } else {
            String salt = newUid();
            p.edit().putString("pinSalt", salt).putString("pinHash", hash(salt, pin)).apply();
        }
        revision++;
    }

    boolean checkPin(String pin) {
        return hash(p.getString("pinSalt", ""), pin).equals(p.getString("pinHash", null));
    }

    private static String hash(String salt, String pin) {
        try {
            byte[] d = (salt + pin).getBytes("UTF-8");
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (int n = 0; n < 5000; n++) d = md.digest(d);
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x & 0xff));
            return b.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- 配置の計算 ----
    boolean isFree(int page, int x, int y, int w, int h, Item ignore) {
        if (x < 0 || y < 0 || x + w > cols() || y + h > rows()) return false;
        for (Item i : items) {
            if (i != ignore && i.page == page
                    && x < i.x + i.w && i.x < x + w && y < i.y + i.h && i.y < y + h) return false;
        }
        return true;
    }

    /** 指定ページから空きを探して置く。無ければページを増やす。 */
    void placeFree(Item item, int fromPage) {
        item.w = Math.min(item.w, cols());
        item.h = Math.min(item.h, rows());
        for (int page = fromPage; ; page++) {
            for (int y = 0; y + item.h <= rows(); y++) {
                for (int x = 0; x + item.w <= cols(); x++) {
                    if (isFree(page, x, y, item.w, item.h, item)) {
                        item.page = page;
                        item.x = x;
                        item.y = y;
                        if (page >= pages()) put("pages", page + 1);
                        return;
                    }
                }
            }
        }
    }

    /** グリッド数の変更。はみ出した項目や重なる項目は空きへ移す。 */
    void setGrid(int cols, int rows) {
        // 見た目の位置がなるべく変わらないよう、マスの境界を新しいグリッドへ換算する
        int oldCols = cols(), oldRows = rows();
        for (Item i : items) {
            if (isIcon(i) && i.w == 1 && i.h == 1) {
                // 1マスのアイコンは1マスのまま、中心の位置を合わせる
                i.x = (2 * i.x + 1) * cols / (2 * oldCols);
                i.y = (2 * i.y + 1) * rows / (2 * oldRows);
                continue;
            }
            int right = (i.x + i.w) * cols / oldCols, bottom = (i.y + i.h) * rows / oldRows;
            i.x = i.x * cols / oldCols;
            i.y = i.y * rows / oldRows;
            i.w = Math.max(1, right - i.x);
            i.h = Math.max(1, bottom - i.y);
        }
        put("cols", cols);
        put("rows", rows);
        List<Item> all = new ArrayList<>(items);
        items.clear();
        List<Item> moved = new ArrayList<>();
        for (Item i : all) {
            i.w = Math.min(i.w, cols);
            i.h = Math.min(i.h, rows);
            if (isFree(i.page, i.x, i.y, i.w, i.h, i)) items.add(i);
            else moved.add(i);
        }
        for (Item i : moved) {
            placeFree(i, i.page);
            items.add(i);
        }
        save();
    }
}
