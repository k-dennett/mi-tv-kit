package com.gathin.tvhome;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** A transient label inside the clock window. It never takes focus or wakes the display. */
final class ClockNotice {
    private final TextView label;
    private final View clock;
    private final Runnable dismiss = this::hide;

    ClockNotice(TextView label, View clock, boolean dim) {
        this.label = label;
        this.clock = clock;
        if (dim) label.setTextColor(0xFF999999);
    }

    boolean show(String message) {
        if (!clock.isShown() || clock.getWindowVisibility() != View.VISIBLE) return false;
        label.removeCallbacks(dismiss);
        label.setText(message);
        label.setVisibility(View.VISIBLE);
        place();
        label.postDelayed(dismiss, 3_000);
        return true;
    }

    void hide() {
        label.removeCallbacks(dismiss);
        if (label.getVisibility() != View.GONE) {
            label.setVisibility(View.GONE);
            label.setText(null);
        }
    }

    // Use the larger free area, even if the clock moves during the three seconds.
    static int edge(int height, float top, int clockHeight) {
        return top > height - top - clockHeight ? Gravity.TOP : Gravity.BOTTOM;
    }

    void place() {
        if (label.getVisibility() != View.VISIBLE) return;
        View parent = (View) clock.getParent();
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) label.getLayoutParams();
        int gravity = Gravity.CENTER_HORIZONTAL | edge(parent.getHeight(), clock.getY(), clock.getHeight());
        if (params.gravity == gravity) return;
        params.gravity = gravity;
        label.setLayoutParams(params);
    }
}
