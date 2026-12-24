package app.yohaku.launcher;

import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.AbsListView;
import android.widget.AdapterView;

/** アプリ一覧の長押し: 吹き出しを出し、そのまま指を動かすと並び替える(リストとアイコン表示の両方) */
final class ListDrag implements AdapterView.OnItemLongClickListener, View.OnTouchListener {
    interface Listener {
        /** 長押しされた。並び替えできない状況ならfalseを返す。 */
        boolean press(int position, View row);
        void start();
        void move(int from, int to);
        /** 指が離れた。動かしていればmovedがtrue。 */
        void end(boolean moved);
    }

    private final AbsListView list;
    private final Listener listener;
    private final int slop;
    private boolean armed, moved;
    /** 引いている行。-1なら引いていない */
    int dragging = -1;
    private float downX, downY, x, y;

    ListDrag(AbsListView list, Listener listener) {
        this.list = list;
        this.listener = listener;
        slop = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
        list.setOnItemLongClickListener(this);
        list.setOnTouchListener(this);
    }

    @Override
    public boolean onItemLongClick(AdapterView<?> parent, View row, int position, long id) {
        armed = listener.press(position, row);
        moved = false;
        dragging = armed ? position : -1;
        return true;
    }

    private final Runnable edge = new Runnable() {
        @Override public void run() {
            if (!moved) return;
            int zone = Ui.dp(list.getContext(), 64), step = Ui.dp(list.getContext(), 10);
            if (y < zone) list.scrollListBy(-step);
            else if (y > list.getHeight() - zone) list.scrollListBy(step);
            follow();
            list.postDelayed(this, 30);
        }
    };

    private void follow() {
        int at = list.pointToPosition((int) x, (int) Math.max(1, Math.min(list.getHeight() - 1, y)));
        if (at == AdapterView.INVALID_POSITION || at == dragging) return;
        int from = dragging;
        dragging = at;
        listener.move(from, at);
        list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    @Override
    public boolean onTouch(View v, MotionEvent e) {
        x = e.getX();
        y = e.getY();
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            downY = y;
            armed = false;
        }
        if (!armed) return false;
        if (action == MotionEvent.ACTION_MOVE) {
            if (!moved && (Math.abs(x - downX) > slop * 2 || Math.abs(y - downY) > slop * 2)) {
                moved = true;
                listener.start();
                list.post(edge);
            }
            if (moved) follow();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean was = moved;
            armed = false;
            moved = false;
            dragging = -1;
            list.removeCallbacks(edge);
            list.setPressed(false);
            // 押した色が残らないようにリスト本体にも終了を伝える
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            list.onTouchEvent(cancel);
            cancel.recycle();
            listener.end(was);
        }
        return true;
    }
}
