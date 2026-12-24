package app.yohaku.launcher;

import org.json.JSONException;
import org.json.JSONObject;

/** 時計ウィジェット1個ぶんの見た目の設定 */
final class ClockStyle {
    static final String[] STYLES = {"デジタル", "2段", "アナログ", "漢字"};
    static final String[] FONTS = {"極細", "細い", "標準", "太い", "縦長", "明朝", "等幅", "タイプ風", "丸め", "手書き", "筆記体", "小型英字"};
    static final String[] DATES = {"12月24日(木)", "12月24日 木曜日", "2026年12月24日(木)", "令和8年12月24日(木)",
            "2026/12/24", "12.24 THU", "Thu, Dec 24", "Thursday, December 24", "24 December 2026", "表示しない"};

    int style, font = 0, date = 0, timeSize = 64, dateSize = 16, align = 1, datePos, back;
    int timeColor = 0xFFF1EDE3, dateColor = 0xFFF1EDE3;
    boolean h24 = true, seconds, ampm = true, shadow = true;

    static ClockStyle parse(String json) {
        ClockStyle c = new ClockStyle();
        if (json == null || json.isEmpty()) return c;
        try {
            JSONObject o = new JSONObject(json);
            c.style = o.optInt("style", c.style);
            c.font = o.optInt("font", c.font);
            c.date = o.optInt("date", c.date);
            c.timeSize = o.optInt("timeSize", c.timeSize);
            c.dateSize = o.optInt("dateSize", c.dateSize);
            c.align = o.optInt("align", c.align);
            c.datePos = o.optInt("datePos", c.datePos);
            c.back = o.optInt("back", c.back);
            c.timeColor = o.optInt("timeColor", c.timeColor);
            c.dateColor = o.optInt("dateColor", c.dateColor);
            c.h24 = o.optBoolean("h24", c.h24);
            c.seconds = o.optBoolean("seconds", c.seconds);
            c.ampm = o.optBoolean("ampm", c.ampm);
            c.shadow = o.optBoolean("shadow", c.shadow);
        } catch (JSONException e) {
            // 読めない設定は初期値で表示する
        }
        return c;
    }

    String toJson() {
        try {
            return new JSONObject().put("style", style).put("font", font).put("date", date)
                    .put("timeSize", timeSize).put("dateSize", dateSize).put("align", align)
                    .put("datePos", datePos).put("back", back).put("timeColor", timeColor)
                    .put("dateColor", dateColor).put("h24", h24).put("seconds", seconds)
                    .put("ampm", ampm).put("shadow", shadow).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
