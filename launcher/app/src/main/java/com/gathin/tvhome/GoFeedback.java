package com.gathin.tvhome;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** A short blue pulse above the existing focus treatment, driven by Android's pressed state.
 * No key interception. No animator competing with the focus scale or app launch. */
final class GoFeedback {
    private GoFeedback() {}

    static void bind(View button) {
        bind(button, button instanceof TextView ? 21f : 14f);
    }

    static void bind(View button, float radiusDp) {
        if (button == null || button.getForeground() != null) return;
        float dp = button.getResources().getDisplayMetrics().density;
        GradientDrawable tint = new GradientDrawable();
        tint.setCornerRadius(radiusDp * dp);
        tint.setColor(0x493787FA);
        tint.setStroke(Math.round(2.5f * dp), 0xF374B9FF);
        StateListDrawable pulse = new StateListDrawable();
        pulse.setExitFadeDuration(260);
        pulse.addState(new int[]{android.R.attr.state_pressed}, tint);
        button.setForeground(pulse);
    }

    /** The launcher's own settings use the same 14dp shape on every text choice. */
    static void bindChoices(View view) {
        if (view instanceof TextView && view.hasOnClickListeners()) bind(view, 14f);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); ++i) bindChoices(group.getChildAt(i));
        }
    }
}
