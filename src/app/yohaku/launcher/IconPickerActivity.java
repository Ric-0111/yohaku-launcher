package app.yohaku.launcher;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** アイコンを選ぶ画面: プリセット(絵柄 × 色 × 形) か、端末の画像 */
public class IconPickerActivity extends Base implements Ui.Light {
    private static final int REQ_IMAGE = 100;
    /** 背景色, 線の色 */
    private static final int[][] THEMES = {
            {0xFF121212, 0xFFF1EDE3}, {0xFFF1EDE3, 0xFF121212}, {0xFF3A3A38, 0xFFF1EDE3},
            {0xFFD9D5CB, 0xFF3A3A38}, {0xFFD9593F, 0xFFFFF6EE}, {0xFF2F4A6D, 0xFFE9F0FA},
            {0xFF3F5E4A, 0xFFEAF4EA}, {0xFF6B4E71, 0xFFF6ECF8}, {0xFFE8C9B8, 0xFF5A2E20},
            {0xFFBFD3C6, 0xFF1F3D2C}, {0xFFBCCBE0, 0xFF1D2E4A}, {0xFFEBD48A, 0xFF4A3A05}};
    /** 「線だけ」の形で選ぶ線の色。丸に出ている色がそのまま線になる。 */
    private static final int[] LINES = {0xFFF1EDE3, 0xFF121212, 0xFF9A968D, 0xFFD9593F, 0xFFE8A33D,
            0xFFF2D55C, 0xFF8CBF6A, 0xFF4FB3A9, 0xFF5B9BE6, 0xFF2F4A6D, 0xFF9C85D6, 0xFFE48BB0};
    private static final String[] SHAPES = {"角丸", "丸", "四角", "線だけ"};

    private String key;
    private int theme, shape;
    private LinearLayout shapes, themes;
    private BaseAdapter adapter;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        key = getIntent().getStringExtra("key");
        theme = Math.min(store.p.getInt("presetTheme", 0), THEMES.length - 1);
        shape = Math.min(store.p.getInt("presetShape", 0), SHAPES.length - 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        int pad = Ui.dp(this, 16);
        TextView head = Ui.text(this, "アイコンを選ぶ", 22, Ui.L_FG);
        head.setPadding(pad, pad, pad, pad / 2);
        root.addView(head);

        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(pad, 0, pad, pad / 2);
        action(actions, "画像から選ぶ", new Runnable() {
            @Override public void run() { pickImage(); }
        });
        if (Apps.hasCustomIcon(this, key)) {
            action(actions, "元に戻す", new Runnable() {
                @Override public void run() {
                    Apps.resetIcon(IconPickerActivity.this, key);
                    finish();
                }
            });
        }
        final Apps.App app = Apps.all(this).get(key);
        if (app != null) {
            action(actions, "名前を変更", new Runnable() {
                @Override public void run() { rename(app); }
            });
        }
        root.addView(actions);
        if (store.flag("gray", false)) {
            TextView note = Ui.text(this, "「アイコンを白黒に」がオンなので、ホームでは色が付きません(設定でオフにできます)", 12, Ui.ACCENT);
            note.setPadding(pad, 0, pad, pad / 2);
            root.addView(note);
        }

        shapes = new LinearLayout(this);
        shapes.setPadding(pad, pad / 2, pad, pad / 2);
        root.addView(shapes);
        themes = new LinearLayout(this);
        themes.setPadding(pad, 0, pad, pad / 2);
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(themes);
        root.addView(scroll);

        adapter = new BaseAdapter() {
            @Override public int getCount() { return PresetIcons.ALL.length; }
            @Override public Object getItem(int n) { return PresetIcons.ALL[n]; }
            @Override public long getItemId(int n) { return n; }
            @Override public View getView(int n, View old, ViewGroup parent) {
                LinearLayout cell = new LinearLayout(IconPickerActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(0, Ui.dp(IconPickerActivity.this, 8), 0, Ui.dp(IconPickerActivity.this, 8));
                ImageView image = new ImageView(IconPickerActivity.this);
                image.setImageDrawable(new BitmapDrawable(getResources(), render(n, 128)));
                int size = Ui.dp(IconPickerActivity.this, 52);
                if (shape == 3) image.setBackground(Ui.round(IconPickerActivity.this, 0xFF85857F, 14));
                cell.addView(image, new LinearLayout.LayoutParams(size, size));
                TextView name = Ui.text(IconPickerActivity.this, (String) PresetIcons.ALL[n][1], 11, Ui.L_SUB);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                cell.addView(name);
                return cell;
            }
        };
        GridView grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int n, long id) {
                try {
                    Apps.saveIcon(IconPickerActivity.this, key, render(n, 256));
                    finish();
                } catch (java.io.IOException e) {
                    Toast.makeText(IconPickerActivity.this, "保存できませんでした", Toast.LENGTH_SHORT).show();
                }
            }
        });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        refresh();
    }

    private void rename(Apps.App app) {
        Ui.prompt(this, "名前(空にすると元に戻す)", app.label, android.text.InputType.TYPE_CLASS_TEXT, new Ui.Text() {
            @Override public void done(String v) {
                store.setCustomLabel(key, v);
                Apps.invalidate();
                finish();
            }
        });
    }

    private Bitmap render(int index, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean plain = shape == 3;
        p.setColor(THEMES[theme][0]);
        if (shape == 0) c.drawRoundRect(0, 0, size, size, size * 0.24f, size * 0.24f, p);
        else if (shape == 1) c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        else if (shape == 2) c.drawRect(0, 0, size, size, p);
        Drawable d = getDrawable((Integer) PresetIcons.ALL[index][0]).mutate();
        d.setTint(plain ? LINES[theme] : THEMES[theme][1]);
        int inset = plain ? size / 12 : size / 5;
        d.setBounds(inset, inset, size - inset, size - inset);
        d.draw(c);
        return b;
    }

    private void action(LinearLayout to, String name, final Runnable run) {
        TextView t = Ui.chip(this, name, false);
        t.setContentDescription(name);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run.run(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        to.addView(t, lp);
    }

    @Override
    void refresh() {
        shapes.removeAllViews();
        shapes.addView(Ui.choices(this, SHAPES, shape, new Ui.Pick() {
            @Override public void picked(int i) {
                shape = i;
                store.p.edit().putInt("presetShape", i).apply();
                refresh();
            }
        }));
        themes.removeAllViews();
        for (int n = 0; n < THEMES.length; n++) {
            final int index = n;
            View t = new View(this);
            android.graphics.drawable.GradientDrawable g = Ui.round(this, shape == 3 ? LINES[n] : THEMES[n][0], 20);
            g.setStroke(Ui.dp(this, n == theme ? 4 : 1), n == theme ? Ui.ACCENT : 0x30000000);
            t.setBackground(g);
            t.setContentDescription("色 " + (n + 1));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    theme = index;
                    store.p.edit().putInt("presetTheme", index).apply();
                    refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
            lp.rightMargin = Ui.dp(this, 10);
            themes.addView(t, lp);
        }
        adapter.notifyDataSetChanged();
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(i, REQ_IMAGE);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "画像を選べるアプリがありません", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_IMAGE || result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Apps.saveIcon(this, key, data.getData());
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "画像を読み込めませんでした", Toast.LENGTH_SHORT).show();
        }
    }
}
