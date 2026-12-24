package app.yohaku.launcher;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.widget.ListView;

/** 右端のつまみを引いて行を並び替えられるリスト */
final class SortList extends ListView {
    interface Listener {
        void move(int from, int to);
        void drop();
    }

    private final Listener listener;
    /** 引いている行。-1なら引いていない */
    int dragging = -1;
    private float lastY;

    SortList(Context c, Listener l) {
        super(c);
        listener = l;
    }

    private final Runnable edge = new Runnable() {
        @Override public void run() {
            if (dragging < 0) return;
            int zone = Ui.dp(getContext(), 64), step = Ui.dp(getContext(), 10);
            if (lastY < zone) scrollListBy(-step);
            else if (lastY > getHeight() - zone) scrollListBy(step);
            follow();
            postDelayed(this, 30);
        }
    };

    private void follow() {
        int y = (int) Math.max(1, Math.min(getHeight() - 1, lastY));
        int at = pointToPosition(getWidth() / 2, y);
        if (at == INVALID_POSITION || at == dragging) return;
        listener.move(dragging, at);
        dragging = at;
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private boolean onHandle(MotionEvent e) {
        return e.getX() > getWidth() - Ui.dp(getContext(), 64);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && onHandle(e)) return true;
        return super.onInterceptTouchEvent(e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        lastY = e.getY();
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && onHandle(e)) {
            dragging = pointToPosition((int) e.getX(), (int) e.getY());
            if (dragging >= 0) {
                listener.move(dragging, dragging);
                post(edge);
                return true;
            }
        }
        if (dragging < 0) return super.onTouchEvent(e);
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) follow();
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            dragging = -1;
            removeCallbacks(edge);
            listener.drop();
        }
        return true;
    }
}
