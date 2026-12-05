package com.snowi.panel;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

final class Ui {
    static final int BLACK = 0xFF0E0E0E, DARK = 0xF21C1C1C, LINE = 0xFF3A3A3A, WHITE = 0xFFF2F2F2;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable box(Context c, int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        d.setStroke(dp(c, 1), LINE);
        return d;
    }

    static TextView text(Context c, String s, int size) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(size); t.setTextColor(WHITE); t.setGravity(Gravity.CENTER);
        return t;
    }

    static WindowManager.LayoutParams overlay(int w, int h, int x, int y) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, -3);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = x; p.y = y;
        return p;
    }
}
