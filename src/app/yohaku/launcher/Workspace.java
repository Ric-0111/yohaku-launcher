package app.yohaku.launcher;

import android.content.Context;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

/**
 * ホーム画面。ページを横に並べたグリッドで、タップ・長押し・ドラッグ・スワイプを扱う。
 * ウィジェット内の操作はそのまま通し、長押しやページ送りになった時点で取り上げる。
 */
final class Workspace extends ViewGroup {
    interface Listener {
        void onTap(Store.Item item);
        void onItemMenu(Store.Item item);
        void onHomeMenu(int x, int y);
        void onDrop(Store.Item item, int x, int y);
        void onSwipe(boolean up);
        void onPageChanged(int page);
    }

    private static final int IDLE = 0, PRESSED = 1, PAGING = 2, LIFTED = 3, DRAGGING = 4, DONE = 5;

    private final Store store;
    private final Listener listener;
    private final int slop;
    private int state = IDLE;
    int page;
    private float downX, downY;
    private View target;
    private long lastEdgeTurn;
    private boolean editing;
    private final android.graphics.Paint line = new android.graphics.Paint();

    /** グリッド調整中はマス目を描き、項目の操作を止める(左右のページ送りだけ可能)。 */
    void setEditing(boolean on) {
        editing = on;
        removeCallbacks(longPress);
        state = IDLE;
        invalidate();
    }

    @Override
    protected void dispatchDraw(android.graphics.Canvas c) {
        super.dispatchDraw(c);
        if (!editing) return;
        line.setStyle(android.graphics.Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(getContext(), 1));
        int gap = Ui.dp(getContext(), 2), left = getScrollX();
        for (int y = 0; y < store.rows(); y++) {
            for (int x = 0; x < store.cols(); x++) {
                float l = left + x * cellW() + gap, t = y * cellH() + gap;
                float r = left + (x + 1) * cellW() - gap, b = (y + 1) * cellH() - gap;
                line.setColor(0x80000000);
                c.drawRoundRect(l + 2, t + 2, r + 2, b + 2, gap * 4, gap * 4, line);
                line.setColor(0xD0FFFFFF);
                c.drawRoundRect(l, t, r, b, gap * 4, gap * 4, line);
            }
        }
    }

    Workspace(Context c, Listener l) {
        super(c);
        store = Store.get(c);
        listener = l;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setClipChildren(false);
    }

    private int cellW() { return Math.max(1, getWidth() / store.cols()); }
    private int cellH() { return Math.max(1, getHeight() / store.rows()); }

    static final class Slot extends LayoutParams {
        final Store.Item item;
        Slot(Store.Item item) { super(0, 0); this.item = item; }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        int cw = w / store.cols(), ch = h / store.rows();
        for (int n = 0; n < getChildCount(); n++) {
            View v = getChildAt(n);
            Store.Item i = ((Slot) v.getLayoutParams()).item;
            v.measure(MeasureSpec.makeMeasureSpec(cw * i.w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(ch * i.h, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, cw = w / store.cols(), ch = (b - t) / store.rows();
        for (int n = 0; n < getChildCount(); n++) {
            View v = getChildAt(n);
            Store.Item i = ((Slot) v.getLayoutParams()).item;
            int x = i.page * w + i.x * cw, y = i.y * ch;
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
        if (state == IDLE) scrollTo(page * w, 0);
    }

    void showPage(int p, boolean smooth) {
        page = Math.max(0, Math.min(p, store.pages() - 1));
        int to = page * getWidth();
        if (smooth) {
            android.animation.ObjectAnimator.ofInt(this, "scrollX", getScrollX(), to).setDuration(180).start();
        } else {
            scrollTo(to, 0);
        }
        listener.onPageChanged(page);
    }

    private View childAt(float x, float y) {
        float px = x + getScrollX();
        for (int n = getChildCount() - 1; n >= 0; n--) {
            View v = getChildAt(n);
            if (px >= v.getLeft() && px < v.getRight() && y >= v.getTop() && y < v.getBottom()) return v;
        }
        return null;
    }

    private Store.Item itemOf(View v) { return ((Slot) v.getLayoutParams()).item; }

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            if (state != PRESSED) return;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            cancelChildren();
            if (target == null) {
                state = DONE;
                listener.onHomeMenu(Math.min(store.cols() - 1, (int) downX / cellW()),
                        Math.min(store.rows() - 1, (int) downY / cellH()));
            } else {
                state = LIFTED;
                target.bringToFront();
                target.setScaleX(1.1f);
                target.setScaleY(1.1f);
                target.setAlpha(0.85f);
            }
        }
    };

    private void cancelChildren() {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0);
        super.dispatchTouchEvent(e);
        e.recycle();
    }

    private void release(View v) {
        v.setScaleX(1);
        v.setScaleY(1);
        v.setAlpha(1);
        v.setTranslationX(0);
        v.setTranslationY(0);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        if (editing) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) downX = x;
            if (e.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(x - downX) > getWidth() / 5f) {
                showPage(page + (x < downX ? 1 : -1), true);
            }
            return true;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                state = PRESSED;
                downX = x;
                downY = y;
                target = childAt(x, y);
                super.dispatchTouchEvent(e);
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = x - downX, dy = y - downY;
                boolean moved = Math.abs(dx) > slop || Math.abs(dy) > slop;
                if (state == PRESSED && moved) {
                    removeCallbacks(longPress);
                    if (Math.abs(dx) > Math.abs(dy)) {
                        cancelChildren();
                        state = PAGING;
                    } else if (target == null || !itemOf(target).type.equals(Store.WIDGET)) {
                        // ウィジェット上の縦スワイプはウィジェットのスクロールに使う
                        cancelChildren();
                        state = DONE;
                        if (Math.abs(dy) > slop * 2) listener.onSwipe(dy < 0);
                        else state = PRESSED;
                    }
                }
                if (state == PAGING) {
                    scrollTo((int) (page * getWidth() - dx), 0);
                } else if (state == LIFTED && moved) {
                    state = DRAGGING;
                }
                if (state == DRAGGING) {
                    target.setTranslationX(dx + getScrollX() - itemOf(target).page * getWidth());
                    target.setTranslationY(dy);
                    turnAtEdge(x);
                }
                if (state == PRESSED) super.dispatchTouchEvent(e);
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                removeCallbacks(longPress);
                boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                int was = state;
                state = IDLE;
                if (was == PRESSED) {
                    super.dispatchTouchEvent(e);
                    if (up && target != null && !itemOf(target).type.equals(Store.WIDGET)) {
                        playSoundEffect(android.view.SoundEffectConstants.CLICK);
                        listener.onTap(itemOf(target));
                    }
                } else if (was == PAGING) {
                    float dx = x - downX;
                    int next = page;
                    if (up && Math.abs(dx) > getWidth() / 5f) next += dx < 0 ? 1 : -1;
                    showPage(next, true);
                } else if (was == LIFTED) {
                    release(target);
                    if (up) listener.onItemMenu(itemOf(target));
                } else if (was == DRAGGING) {
                    Store.Item item = itemOf(target);
                    release(target);
                    if (up) {
                        // 項目の左上があるマスを落下先にする
                        float left = item.x * cellW() + (x - downX);
                        float top = item.y * cellH() + (y - downY);
                        int cx = Math.round(left / cellW()), cy = Math.round(top / cellH());
                        listener.onDrop(item, Math.max(0, Math.min(cx, store.cols() - item.w)),
                                Math.max(0, Math.min(cy, store.rows() - item.h)));
                    }
                    requestLayout();
                }
                return true;
            }
            default:
                return true;
        }
    }

    private void turnAtEdge(float x) {
        long now = SystemClock.uptimeMillis();
        if (now - lastEdgeTurn < 700) return;
        int edge = Ui.dp(getContext(), 24);
        int next = x < edge ? page - 1 : x > getWidth() - edge ? page + 1 : page;
        if (next == page || next < 0 || next >= store.pages()) return;
        lastEdgeTurn = now;
        page = next;
        scrollTo(page * getWidth(), 0);
        listener.onPageChanged(page);
        Store.Item i = itemOf(target);
        target.setTranslationX(x - downX + (page - i.page) * getWidth());
    }
}
