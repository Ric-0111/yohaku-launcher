package app.yohaku.launcher;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.GridLayout;

/** フォルダの中身。長押しで吹き出し、そのまま動かすと並び替え。外へ出すとホームへ移せる。 */
final class FolderGrid extends GridLayout {
    interface Listener {
        void press(View cell);
        void start();
        /** 指が離れた。cellsの並びが新しい順番。 */
        void end(View cell, boolean moved, float rawX, float rawY);
    }

    private final Listener listener;
    private final int slop;
    private View held;
    private boolean moved;
    private float downX, downY;

    FolderGrid(Context c, Listener l) {
        super(c);
        listener = l;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    void add(View cell, LayoutParams params) {
        cell.setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                held = v;
                moved = false;
                v.setAlpha(0.6f);
                getParent().requestDisallowInterceptTouchEvent(true);
                listener.press(v);
                return true;
            }
        });
        addView(cell, params);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = e.getRawX();
            downY = e.getRawY();
            held = null;
        }
        if (held == null) return super.dispatchTouchEvent(e);
        float x = e.getRawX(), y = e.getRawY();
        if (action == MotionEvent.ACTION_MOVE) {
            if (!moved && (Math.abs(x - downX) > slop * 2 || Math.abs(y - downY) > slop * 2)) {
                moved = true;
                // 押している子の操作を打ち切ってから並べ替える
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                listener.start();
            }
            if (moved) follow(x, y);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            View cell = held;
            held = null;
            cell.setAlpha(1);
            if (!moved) {
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            listener.end(cell, moved && action == MotionEvent.ACTION_UP, x, y);
        }
        return true;
    }

    private void follow(float rawX, float rawY) {
        int[] at = new int[2];
        for (int n = 0; n < getChildCount(); n++) {
            View c = getChildAt(n);
            if (c == held) continue;
            c.getLocationOnScreen(at);
            if (rawX >= at[0] && rawX < at[0] + c.getWidth() && rawY >= at[1] && rawY < at[1] + c.getHeight()) {
                removeView(held);
                addView(held, n);
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                return;
            }
        }
    }
}
