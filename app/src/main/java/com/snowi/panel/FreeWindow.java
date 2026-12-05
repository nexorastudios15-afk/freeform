package com.snowi.panel;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/** Jendela freeform bawaan + bar monokrom kita yang menempel di atasnya. */
class FreeWindow {
    private final Context c;
    private final WindowManager wm;
    private final String component, pkg, label;
    private final Runnable onClosed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicReference<Rect> pending = new AtomicReference<>();
    private final Rect bounds = new Rect();
    private final LinearLayout bar;
    private final TextView corner;
    private final WindowManager.LayoutParams barLp, cornerLp;
    private final int barH, cornerSize;
    private View bubble;
    private volatile int taskId;
    private volatile boolean closed;
    private boolean dragging, framePending;
    private int missing;
    private long quietUntil;

    FreeWindow(Context c, String component, String label, Runnable onClosed) {
        this.c = c; this.component = component; this.label = label; this.onClosed = onClosed;
        pkg = component.substring(0, component.indexOf('/'));
        wm = c.getSystemService(WindowManager.class);
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        int w = (int) (m.widthPixels * 0.72f), h = (int) (m.heightPixels * 0.55f);
        int left = (m.widthPixels - w) / 2, top = (m.heightPixels - h) / 2;
        bounds.set(left, top, left + w, top + h);
        barH = Ui.dp(c, 38);
        cornerSize = Ui.dp(c, 36);

        bar = new LinearLayout(c);
        bar.setBackground(Ui.box(c, Ui.BLACK, 18));
        TextView min = Ui.text(c, "−", 22), grip = Ui.text(c, "━━━", 14), close = Ui.text(c, "×", 22);
        bar.addView(min, new LinearLayout.LayoutParams(Ui.dp(c, 52), -1));
        bar.addView(grip, new LinearLayout.LayoutParams(0, -1, 1));
        bar.addView(close, new LinearLayout.LayoutParams(Ui.dp(c, 52), -1));
        corner = Ui.text(c, "◢", 14);
        corner.setBackground(Ui.box(c, Ui.DARK, 12));

        barLp = place(w, barH);
        cornerLp = place(cornerSize, cornerSize);
        position();
        wm.addView(bar, barLp);
        wm.addView(corner, cornerLp);
        handle(grip, false);
        handle(corner, true);
        min.setOnClickListener(v -> minimize());
        close.setOnClickListener(v -> close());
        launch(true);
    }

    private WindowManager.LayoutParams place(int w, int h) {
        WindowManager.LayoutParams p = Ui.overlay(w, h, 0, 0);
        p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (Build.VERSION.SDK_INT >= 30) {
            p.setFitInsetsTypes(0);
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
        return p;
    }

    private void position() {
        barLp.x = bounds.left; barLp.y = bounds.top - barH; barLp.width = bounds.width();
        cornerLp.x = bounds.right - cornerSize / 2; cornerLp.y = bounds.bottom - cornerSize / 2;
    }

    private void update() {
        position();
        if (bar.isAttachedToWindow()) wm.updateViewLayout(bar, barLp);
        if (corner.isAttachedToWindow()) wm.updateViewLayout(corner, cornerLp);
    }

    private void show(boolean visible) {
        int v = visible ? View.VISIBLE : View.GONE;
        bar.setVisibility(v); corner.setVisibility(v);
    }

    /** Hanya posisi terbaru yang dikirim, supaya tidak antre dan patah-patah. */
    private void push(int mode) {
        if (taskId == 0 || closed) return;
        if (pending.getAndSet(new Rect(bounds)) != null && mode != 2) return;
        worker.execute(() -> {
            Rect r = pending.getAndSet(null);
            if (r != null && !closed) Shell.resize(taskId, r, mode);
        });
    }

    private void launch(boolean fresh) {
        quietUntil = Long.MAX_VALUE;
        worker.execute(() -> {
            String out = Shell.run("settings put global enable_freeform_support 1; "
                    + "settings put global force_resizable_activities 1; "
                    + "am start " + (fresh ? "-S " : "") + "--windowingMode 5 -f 0x10000000 -n '" + component + "'");
            Shell.Task found = null;
            for (int i = 0; i < 20 && !closed; i++) {
                Shell.Task t = Shell.find(pkg);
                if (t != null && t.id != 0) { found = t; break; }
                try { Thread.sleep(250); } catch (InterruptedException e) { return; }
            }
            if (closed) return;
            if (found == null) {
                main.post(() -> { Toast.makeText(c, "Jendela tidak ditemukan\n" + out, Toast.LENGTH_LONG).show(); close(); });
                return;
            }
            taskId = found.id;
            Rect target = new Rect(bounds);
            Shell.resize(taskId, target, 2);
            main.post(() -> {
                missing = 0;
                quietUntil = System.currentTimeMillis() + 1500;
                main.removeCallbacks(watch);
                main.postDelayed(watch, 1500);
            });
        });
    }

    /** Samakan bar dengan jendela asli (digeser sistem, ditutup, atau tertutup aplikasi lain). */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (closed || bubble != null) return;
            worker.execute(() -> {
                Shell.Task t = Shell.find(pkg);
                main.post(() -> {
                    if (closed || bubble != null || t == null || dragging || System.currentTimeMillis() < quietUntil) return;
                    if (t.id == 0) { if (++missing >= 2) dispose(); return; }
                    missing = 0;
                    taskId = t.id;
                    show(t.visible);
                    if (t.visible && t.bounds != null && !t.bounds.isEmpty() && !t.bounds.equals(bounds)) {
                        bounds.set(t.bounds);
                        update();
                    }
                });
            });
            main.postDelayed(this, 1000);
        }
    };

    private void handle(View v, boolean resize) {
        final float[] s = new float[2];
        final Rect start = new Rect();
        v.setOnTouchListener((view, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dragging = true;
                s[0] = e.getRawX(); s[1] = e.getRawY(); start.set(bounds);
                return true;
            }
            DisplayMetrics m = c.getResources().getDisplayMetrics();
            int dx = Math.round(e.getRawX() - s[0]), dy = Math.round(e.getRawY() - s[1]);
            if (resize) {
                bounds.right = start.left + Math.max(Ui.dp(c, 220), start.width() + dx);
                bounds.bottom = start.top + Math.max(Ui.dp(c, 300), start.height() + dy);
            } else {
                int edge = Ui.dp(c, 80), w = start.width(), h = start.height();
                int left = Math.max(edge - w, Math.min(start.left + dx, m.widthPixels - edge));
                int top = Math.max(barH, Math.min(start.top + dy, m.heightPixels - edge));
                bounds.set(left, top, left + w, top + h);
            }
            boolean end = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
            if (end) {
                dragging = false;
                quietUntil = System.currentTimeMillis() + 1200;
                update(); push(2);
            } else if (!framePending) {
                framePending = true;
                Choreographer.getInstance().postFrameCallback(t -> {
                    framePending = false;
                    if (closed || !dragging) return;
                    update(); push(1);
                });
            }
            return true;
        });
    }

    private void minimize() {
        if (bubble != null || taskId == 0) return;
        int id = taskId;
        TextView b = Ui.text(c, label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase(), 20);
        b.setBackground(Ui.box(c, Ui.DARK, 28));
        bubble = b;
        show(false);
        main.removeCallbacks(watch);
        worker.execute(() -> {
            if (!Shell.toBack(id)) main.post(() -> Toast.makeText(c, "Minimize ditolak sistem", Toast.LENGTH_SHORT).show());
        });
        WindowManager.LayoutParams p = Ui.overlay(Ui.dp(c, 52), Ui.dp(c, 52), Ui.dp(c, 12), Ui.dp(c, 160));
        wm.addView(b, p);
        final float[] s = new float[4];
        final boolean[] moved = new boolean[1];
        b.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                s[0] = e.getRawX(); s[1] = e.getRawY(); s[2] = p.x; s[3] = p.y; moved[0] = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - s[0], dy = e.getRawY() - s[1];
                if (Math.hypot(dx, dy) > ViewConfiguration.get(c).getScaledTouchSlop()) moved[0] = true;
                if (moved[0]) { p.x = Math.round(s[2] + dx); p.y = Math.round(s[3] + dy); wm.updateViewLayout(v, p); }
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP && !moved[0]) {
                wm.removeView(v);
                bubble = null;
                show(true);
                launch(false);
            }
            return true;
        });
    }

    void close() {
        int id = taskId;
        if (closed) return;
        if (id != 0) worker.execute(() -> Shell.remove(id));
        dispose();
    }

    /** Hapus overlay saja. */
    void dispose() {
        if (closed) return;
        closed = true;
        main.removeCallbacks(watch);
        if (bubble != null) { wm.removeView(bubble); bubble = null; }
        wm.removeView(bar);
        wm.removeView(corner);
        worker.shutdown();
        onClosed.run();
    }
}
