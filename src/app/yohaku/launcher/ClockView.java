package app.yohaku.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.icu.text.SimpleDateFormat;
import android.icu.util.TimeZone;
import android.icu.util.ULocale;
import android.view.View;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** 独自の時計。文字も針も自分で描き、枠に入りきらないときは全体を縮める。 */
final class ClockView extends View {
    private ClockStyle style;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            long unit = style.seconds ? 1000 : 60000;
            postDelayed(this, unit - System.currentTimeMillis() % unit + 10);
        }
    };

    ClockView(Context c, ClockStyle s) {
        super(c);
        style = s;
        setContentDescription("時計");
    }

    void setStyle(ClockStyle s) {
        style = s;
        restart(getWindowVisibility() == VISIBLE);
    }

    private void restart(boolean visible) {
        removeCallbacks(tick);
        if (visible) post(tick);
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        restart(visibility == VISIBLE);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    static Typeface typeface(int font) {
        switch (font) {
            case 0: return Typeface.create("sans-serif-thin", Typeface.NORMAL);
            case 1: return Typeface.create("sans-serif-light", Typeface.NORMAL);
            case 3: return Typeface.create("sans-serif-black", Typeface.NORMAL);
            case 4: return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
            case 5: return Typeface.create("serif", Typeface.NORMAL);
            case 6: return Typeface.create("monospace", Typeface.NORMAL);
            case 7: return Typeface.create("serif-monospace", Typeface.NORMAL);
            case 8: return Typeface.create("casual", Typeface.NORMAL);
            case 9: return Typeface.create("cursive", Typeface.NORMAL);
            case 10: return Typeface.create("cursive", Typeface.BOLD);
            case 11: return Typeface.create("sans-serif-smallcaps", Typeface.NORMAL);
            default: return Typeface.create("sans-serif", Typeface.NORMAL);
        }
    }

    static String dateText(int kind, Date now) {
        String[][] f = {{"M月d日(E)", "ja_JP"}, {"M月d日 EEEE", "ja_JP"}, {"y年M月d日(E)", "ja_JP"},
                {"Gy年M月d日(E)", "ja_JP@calendar=japanese"}, {"yyyy/MM/dd", "ja_JP"}, {"MM.dd EEE", "en_US"},
                {"EEE, MMM d", "en_US"}, {"EEEE, MMMM d", "en_US"}, {"d MMMM yyyy", "en_US"}};
        if (kind < 0 || kind >= f.length) return "";
        SimpleDateFormat format = new SimpleDateFormat(f[kind][0], new ULocale(f[kind][1]));
        format.setTimeZone(TimeZone.getTimeZone(java.util.TimeZone.getDefault().getID()));
        String s = format.format(now);
        return kind == 5 ? s.toUpperCase(java.util.Locale.ROOT) : s;
    }

    private static String kanji(int n) {
        String[] d = {"", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
        if (n == 0) return "零";
        return (n >= 20 ? d[n / 10] : "") + (n >= 10 ? "十" : "") + d[n % 10];
    }

    /** 1行ぶん。clockがtrueなら針の時計。 */
    private static final class Row {
        String text = "";
        float size, width, height;
        int color;
        boolean clock;
    }

    private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }

    private Row textRow(String text, float size, int color) {
        Row r = new Row();
        r.text = text;
        r.size = size;
        r.color = color;
        paint.setTextSize(size);
        Paint.FontMetrics m = paint.getFontMetrics();
        r.width = paint.measureText(text);
        r.height = m.descent - m.ascent;
        return r;
    }

    @Override
    protected void onDraw(Canvas c) {
        Date now = new Date();
        Calendar cal = Calendar.getInstance();
        cal.setTime(now);
        int hour24 = cal.get(Calendar.HOUR_OF_DAY), min = cal.get(Calendar.MINUTE), sec = cal.get(Calendar.SECOND);
        int hour = style.h24 ? hour24 : (hour24 % 12 == 0 ? 12 : hour24 % 12);
        String half = !style.h24 && style.ampm ? (hour24 < 12 ? "午前" : "午後") : "";

        paint.setTypeface(typeface(style.font));
        paint.setStyle(Paint.Style.FILL);
        float big = sp(style.timeSize);
        List<Row> rows = new ArrayList<>();
        if (style.style == 2) {
            Row r = new Row();
            r.clock = true;
            r.color = style.timeColor;
            r.size = r.width = r.height = big * 2;
            rows.add(r);
        } else if (style.style == 1) {
            if (!half.isEmpty()) rows.add(textRow(half, big * 0.25f, style.timeColor));
            rows.add(textRow(String.format("%02d", hour), big, style.timeColor));
            rows.add(textRow(String.format("%02d", min), big, style.timeColor));
            if (style.seconds) rows.add(textRow(String.format("%02d", sec), big * 0.4f, style.timeColor));
        } else if (style.style == 3) {
            if (!half.isEmpty()) rows.add(textRow(half, big * 0.3f, style.timeColor));
            rows.add(textRow(kanji(hour) + "時" + kanji(min) + "分" + (style.seconds ? kanji(sec) + "秒" : ""),
                    big * 0.6f, style.timeColor));
        } else {
            String t = String.format("%d:%02d", hour, min) + (style.seconds ? String.format(":%02d", sec) : "");
            if (!half.isEmpty()) rows.add(textRow(half, big * 0.25f, style.timeColor));
            rows.add(textRow(t, big, style.timeColor));
        }
        String date = dateText(style.date, now);
        if (!date.isEmpty()) {
            Row d = textRow(date, sp(style.dateSize), style.dateColor);
            if (style.datePos == 1) rows.add(0, d);
            else rows.add(d);
        }

        float w = 0, h = 0;
        for (Row r : rows) {
            w = Math.max(w, r.width);
            h += r.height;
        }
        float pad = Ui.dp(getContext(), 12);
        float scale = Math.min(1, Math.min((getWidth() - pad * 2) / Math.max(1, w),
                (getHeight() - pad * 2) / Math.max(1, h)));
        float boxW = w * scale, boxH = h * scale;
        float left = style.align == 0 ? pad : style.align == 2 ? getWidth() - pad - boxW : (getWidth() - boxW) / 2;
        float top = (getHeight() - boxH) / 2;

        if (style.back != 0) {
            paint.setColor(style.back == 1 ? 0xB0121212 : 0xD0F4F1EA);
            float r = Ui.dp(getContext(), 20);
            c.drawRoundRect(left - pad, top - pad / 2, left + boxW + pad, top + boxH + pad / 2, r, r, paint);
        }
        if (style.shadow) paint.setShadowLayer(Ui.dp(getContext(), 4), 0, 1, 0xC0000000);

        c.save();
        c.translate(left, top);
        c.scale(scale, scale);
        float y = 0;
        for (Row r : rows) {
            float x = style.align == 0 ? 0 : style.align == 2 ? w - r.width : (w - r.width) / 2;
            paint.setColor(r.color);
            if (r.clock) {
                analog(c, x + r.size / 2, y + r.size / 2, r.size / 2, hour24, min, sec);
            } else {
                paint.setTextSize(r.size);
                c.drawText(r.text, x, y - paint.getFontMetrics().ascent, paint);
            }
            y += r.height;
        }
        c.restore();
        paint.clearShadowLayer();
    }

    private void analog(Canvas c, float cx, float cy, float radius, int hour, int min, int sec) {
        float r = radius * 0.92f, unit = radius / 24;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(unit);
        c.drawCircle(cx, cy, r, paint);
        for (int n = 0; n < 12; n++) hand(c, cx, cy, r * (n % 3 == 0 ? 0.8f : 0.88f), r * 0.93f, n * 30);
        paint.setStrokeWidth(unit * 2.4f);
        hand(c, cx, cy, 0, r * 0.5f, (hour % 12) * 30 + min / 2f);
        paint.setStrokeWidth(unit * 1.6f);
        hand(c, cx, cy, 0, r * 0.74f, min * 6);
        if (style.seconds) {
            paint.setColor(Ui.ACCENT);
            paint.setStrokeWidth(unit * 0.7f);
            hand(c, cx, cy, 0, r * 0.8f, sec * 6);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void hand(Canvas c, float cx, float cy, float from, float to, float degrees) {
        double a = Math.toRadians(degrees - 90);
        float x = (float) Math.cos(a), y = (float) Math.sin(a);
        c.drawLine(cx + x * from, cy + y * from, cx + x * to, cy + y * to, paint);
    }
}
