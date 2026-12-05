package com.snowi.panel;

import android.os.IBinder;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

/** Jalan di proses Shizuku (uid shell). */
public class ShellService extends IShell.Stub {
    private Object input;
    private Method inject;

    @Override public void destroy() { System.exit(0); }

    @Override public String run(String cmd) {
        try {
            Process p = new ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) out.append(line).append('\n');
            }
            p.waitFor();
            return out.toString();
        } catch (Exception e) { return "Error: " + e; }
    }

    private synchronized void send(InputEvent e, int displayId) {
        try {
            if (inject == null) {
                IBinder b = (IBinder) Class.forName("android.os.ServiceManager")
                        .getMethod("getService", String.class).invoke(null, "input");
                input = Class.forName("android.hardware.input.IInputManager$Stub")
                        .getMethod("asInterface", IBinder.class).invoke(null, b);
                inject = input.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
            }
            InputEvent.class.getMethod("setDisplayId", int.class).invoke(e, displayId);
        } catch (NoSuchMethodException ex) {
            try { e.getClass().getMethod("setDisplayId", int.class).invoke(e, displayId); }
            catch (Exception other) { return; }
        } catch (Exception ex) { return; }
        try { inject.invoke(input, e, 0); } catch (Exception ignored) { }
    }

    @Override public void touch(MotionEvent event, int displayId) { send(event, displayId); }

    @Override public void back(int displayId) {
        long now = SystemClock.uptimeMillis();
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            send(new KeyEvent(now, now, action, KeyEvent.KEYCODE_BACK, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), displayId);
        }
    }
}
