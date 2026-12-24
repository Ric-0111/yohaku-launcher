package app.yohaku.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** インストール済みアプリの一覧・起動・アイコン。仕事用プロファイルにも対応。 */
final class Apps {
    static final class App {
        String key;
        String label;
        LauncherActivityInfo info;
    }

    private static Map<String, App> cache;

    static void invalidate() { cache = null; }

    static synchronized Map<String, App> all(Context c) {
        if (cache != null) return cache;
        LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
        Store s = Store.get(c);
        List<App> list = new ArrayList<>();
        for (UserHandle user : um.getUserProfiles()) {
            long serial = um.getSerialNumberForUser(user);
            for (LauncherActivityInfo info : la.getActivityList(null, user)) {
                if (info.getComponentName().getPackageName().equals(c.getPackageName())) continue;
                App a = new App();
                a.info = info;
                a.key = info.getComponentName().flattenToString() + "#" + serial;
                String custom = s.customLabel(a.key);
                a.label = custom != null ? custom : String.valueOf(info.getLabel());
                if (!user.equals(Process.myUserHandle())) a.label += custom != null ? "" : " (仕事)";
                list.add(a);
            }
        }
        final Collator col = Collator.getInstance(Locale.JAPANESE);
        Collections.sort(list, new Comparator<App>() {
            @Override public int compare(App a, App b) { return col.compare(a.label, b.label); }
        });
        cache = new LinkedHashMap<>();
        for (App a : list) cache.put(a.key, a);
        return cache;
    }

    static void launch(Activity act, String key) {
        App a = all(act).get(key);
        // 非表示アプリはどの経路からも起動しない
        if (a == null || Store.get(act).isHidden(key)) {
            Toast.makeText(act, "アプリが見つかりません", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            LauncherApps la = (LauncherApps) act.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            la.startMainActivity(a.info.getComponentName(), a.info.getUser(), null, null);
        } catch (RuntimeException e) {
            Toast.makeText(act, "起動できませんでした", Toast.LENGTH_SHORT).show();
        }
    }

    static void appInfo(Activity act, String key) {
        App a = all(act).get(key);
        if (a == null) return;
        LauncherApps la = (LauncherApps) act.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        la.startAppDetailsActivity(a.info.getComponentName(), a.info.getUser(), null, null);
    }

    static void uninstall(Activity act, String key) {
        App a = all(act).get(key);
        if (a == null) return;
        int flags = a.info.getApplicationInfo().flags;
        if ((flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                && (flags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) {
            Toast.makeText(act, "端末に最初から入っているアプリは削除できません", Toast.LENGTH_LONG).show();
            return;
        }
        ComponentName cn = a.info.getComponentName();
        act.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + cn.getPackageName()))
                .putExtra(Intent.EXTRA_USER, a.info.getUser()));
    }

    // ---- アイコン ----
    private static File iconFile(Context c, String iconKey) {
        return new File(c.getFilesDir(), "icon_" + iconKey.replaceAll("[^A-Za-z0-9._-]", "_") + ".png");
    }

    static boolean hasCustomIcon(Context c, String iconKey) { return iconFile(c, iconKey).exists(); }

    static void resetIcon(Context c, String iconKey) {
        iconFile(c, iconKey).delete();
        Store.get(c).revision++;
    }

    /** 選んだ画像を中央で正方形に切り抜き、角を丸めて保存する。 */
    static void saveIcon(Context c, String iconKey, Uri uri) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        }
        if (o.outWidth <= 0) throw new IOException("画像を読み込めません");
        o.inSampleSize = 1;
        while (Math.min(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 256) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap src;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            src = BitmapFactory.decodeStream(in, null, o);
        }
        if (src == null) throw new IOException("画像を読み込めません");
        int side = Math.min(src.getWidth(), src.getHeight());
        Bitmap out = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(0, 0, 256, 256, 56, 56, android.graphics.Path.Direction.CW);
        cv.clipPath(clip);
        android.graphics.Rect from = new android.graphics.Rect((src.getWidth() - side) / 2,
                (src.getHeight() - side) / 2, (src.getWidth() + side) / 2, (src.getHeight() + side) / 2);
        cv.drawBitmap(src, from, new android.graphics.Rect(0, 0, 256, 256),
                new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        saveIcon(c, iconKey, out);
    }

    static void saveIcon(Context c, String iconKey, Bitmap bitmap) throws IOException {
        try (OutputStream os = new FileOutputStream(iconFile(c, iconKey))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
        Store.get(c).revision++;
    }

    /** カスタム画像があればそれを、無ければアプリ本来のアイコン。どちらも無ければnull。 */
    static Drawable icon(Context c, String iconKey) {
        Drawable d = null;
        File f = iconFile(c, iconKey);
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getPath());
            if (b != null) d = new BitmapDrawable(c.getResources(), b);
        }
        if (d == null) {
            App a = all(c).get(iconKey);
            if (a != null) d = a.info.getBadgedIcon(0);
        }
        if (d != null && Store.get(c).flag("gray", false)) {
            d = d.mutate();
            ColorMatrix m = new ColorMatrix();
            m.setSaturation(0);
            d.setColorFilter(new ColorMatrixColorFilter(m));
        }
        return d;
    }

    static boolean isDefaultHome(Context c) {
        android.content.pm.ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        return r != null && r.activityInfo != null && c.getPackageName().equals(r.activityInfo.packageName);
    }

    static void requestDefaultHome(Activity act) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = act.getSystemService(android.app.role.RoleManager.class);
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)
                    && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                act.startActivityForResult(
                        rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 900);
                return;
            }
        }
        act.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
    }
}
