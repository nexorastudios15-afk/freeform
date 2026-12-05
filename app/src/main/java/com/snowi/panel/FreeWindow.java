package com.snowi.panel;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.util.DisplayMetrics;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Jendela freeform: aplikasi dirender ke VirtualDisplay di dalam overlay kita. */
class FreeWindow implements TextureView.SurfaceTextureListener {
    private final Context c;
    private final WindowManager wm;
    private final String component;
    private final Runnable onClosed;
    private final LinearLayout root;
    private final TextureView screen;
    private final WindowManager.LayoutParams lp;
    private VirtualDisplay display;
    private Surface surface;
    private View bubble;
    private ValueAnimator anim;
    private boolean framePending, closed;

    FreeWindow(Context c, String component, String label, Runnable onClosed) {
        this.c = c; this.component = component; this.onClosed = onClosed;
        wm = c.getSystemService(WindowManager.class);
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        int w = (int) (m.widthPixels * 0.72f), h = (int) (m.heightPixels * 0.55f);

        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.box(c, Ui.BLACK, 22));
        root.setClipToOutline(true);
        root.setPadding(Ui.dp(c, 1), Ui.dp(c, 1), Ui.dp(c, 1), Ui.dp(c, 1));

        LinearLayout bar = new LinearLayout(c);
        TextView min = Ui.text(c, "−", 22), close = Ui.text(c, "×", 22), grip = Ui.text(c, "━━━", 14);
        bar.addView(min, new LinearLayout.LayoutParams(Ui.dp(c, 52), -1));
        bar.addView(grip, new LinearLayout.LayoutParams(0, -1, 1));
        bar.addView(close, new LinearLayout.LayoutParams(Ui.dp(c, 52), -1));
        root.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(c, 38)));

        screen = new TextureView(c);
        screen.setSurfaceTextureListener(this);
        root.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = new LinearLayout(c);
        TextView back = Ui.text(c, "‹", 20), resize = Ui.text(c, "◢", 14);
        bottom.addView(back, new LinearLayout.LayoutParams(Ui.dp(c, 52), -1));
        bottom.addView(new View(c), new LinearLayout.LayoutParams(0, -1, 1));
        bottom.addView(resize, new LinearLayout.LayoutParams(Ui.dp(c, 52), -1));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, Ui.dp(c, 30)));

        lp = Ui.overlay(w, h, (m.widthPixels - w) / 2, (m.heightPixels - h) / 2);
        wm.addView(root, lp);

        drag(grip, root, lp, true);
        min.setOnClickListener(v -> minimize(label));
        close.setOnClickListener(v -> close());
        back.setOnClickListener(v -> {
            try { if (Shell.service != null && display != null) Shell.service.back(display.getDisplay().getDisplayId()); }
            catch (Exception ignored) { }
        });
        resizeHandle(resize);
        screen.setOnTouchListener((v, e) -> { forward(e); return true; });
    }

    /** Update posisi maksimal sekali per frame supaya geser mulus. */
    private void schedule(View view, WindowManager.LayoutParams p) {
        if (framePending) return;
        framePending = true;
        Choreographer.getInstance().postFrameCallback(t -> {
            framePending = false;
            if (view.isAttachedToWindow()) wm.updateViewLayout(view, p);
        });
    }

    private void drag(View handle, View target, WindowManager.LayoutParams p, boolean keepVisible) {
        final float[] s = new float[4];
        final boolean[] moved = new boolean[1];
        int slop = ViewConfiguration.get(c).getScaledTouchSlop();
        handle.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (anim != null) anim.cancel();
                    s[0] = e.getRawX(); s[1] = e.getRawY(); s[2] = p.x; s[3] = p.y; moved[0] = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - s[0], dy = e.getRawY() - s[1];
                    if (Math.hypot(dx, dy) > slop) moved[0] = true;
                    p.x = Math.round(s[2] + dx); p.y = Math.round(s[3] + dy);
                    schedule(target, p);
                    break;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) v.performClick();
                    // fallthrough
                case MotionEvent.ACTION_CANCEL:
                    if (keepVisible) settle(target, p);
                    break;
            }
            return true;
        });
    }

    private void settle(View view, WindowManager.LayoutParams p) {
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        int fromX = p.x, fromY = p.y, edge = Ui.dp(c, 80);
        int toX = Math.max(edge - p.width, Math.min(p.x, m.widthPixels - edge));
        int toY = Math.max(0, Math.min(p.y, m.heightPixels - edge));
        if (toX == fromX && toY == fromY) return;
        anim = ValueAnimator.ofFloat(0, 1).setDuration(220);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            p.x = Math.round(fromX + (toX - fromX) * f); p.y = Math.round(fromY + (toY - fromY) * f);
            if (view.isAttachedToWindow()) wm.updateViewLayout(view, p);
        });
        anim.start();
    }

    private void resizeHandle(View handle) {
        final float[] s = new float[4];
        handle.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                s[0] = e.getRawX(); s[1] = e.getRawY(); s[2] = lp.width; s[3] = lp.height;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                lp.width = Math.max(Ui.dp(c, 200), Math.round(s[2] + e.getRawX() - s[0]));
                lp.height = Math.max(Ui.dp(c, 280), Math.round(s[3] + e.getRawY() - s[1]));
                schedule(root, lp);
            }
            return true;
        });
    }

    private void minimize(String label) {
        if (bubble != null) return;
        lp.alpha = 0f;
        lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        wm.updateViewLayout(root, lp);
        TextView b = Ui.text(c, label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase(), 20);
        b.setBackground(Ui.box(c, Ui.DARK, 28));
        WindowManager.LayoutParams p = Ui.overlay(Ui.dp(c, 52), Ui.dp(c, 52), Ui.dp(c, 12), Ui.dp(c, 160));
        bubble = b;
        wm.addView(b, p);
        drag(b, b, p, false);
        b.setOnClickListener(v -> restore());
    }

    private void restore() {
        if (bubble == null) return;
        wm.removeView(bubble); bubble = null;
        lp.alpha = 1f;
        lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        wm.updateViewLayout(root, lp);
    }

    void close() {
        if (closed) return;
        closed = true;
        if (anim != null) anim.cancel();
        if (display != null) { display.release(); display = null; }
        if (bubble != null) { wm.removeView(bubble); bubble = null; }
        wm.removeView(root);
        onClosed.run();
    }

    private void forward(MotionEvent e) {
        if (Shell.service == null || display == null) return;
        int n = e.getPointerCount();
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            props[i] = new MotionEvent.PointerProperties();
            coords[i] = new MotionEvent.PointerCoords();
            e.getPointerProperties(i, props[i]);
            e.getPointerCoords(i, coords[i]);
            coords[i].x = e.getX(i); coords[i].y = e.getY(i);
        }
        MotionEvent out = MotionEvent.obtain(e.getDownTime(), e.getEventTime(), e.getAction(), n, props, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        try { Shell.service.touch(out, display.getDisplay().getDisplayId()); } catch (Exception ignored) { }
        out.recycle();
    }

    private int dpi() { return (int) (c.getResources().getDisplayMetrics().densityDpi * 0.72f); }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        if (closed) return;
        st.setDefaultBufferSize(w, h);
        surface = new Surface(st);
        if (display != null) { display.setSurface(surface); return; }
        display = c.getSystemService(DisplayManager.class).createVirtualDisplay("snowi-free", w, h, dpi(), surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
        int id = display.getDisplay().getDisplayId();
        IShell shell = Shell.service;
        new Thread(() -> {
            String result;
            try { result = shell.run("am start --display " + id + " -f 0x18000000 -n '" + component + "'"); }
            catch (Exception e) { result = "Error: " + e; }
            if (result.contains("Error") || result.contains("Exception")) {
                String msg = result;
                root.post(() -> { Toast.makeText(c, msg, Toast.LENGTH_LONG).show(); close(); });
            }
        }).start();
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        st.setDefaultBufferSize(w, h);
        if (display != null) display.resize(w, h, dpi());
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        if (display != null) display.setSurface(null);
        if (surface != null) { surface.release(); surface = null; }
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
}
