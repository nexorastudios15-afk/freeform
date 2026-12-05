package com.snowi.panel;

import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import org.lsposed.hiddenapibypass.HiddenApiBypass;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/** Memakai Shizuku langsung, tanpa UserService. */
final class Shell {
    private static Object input;
    private static Method inject, setDisplay;

    static boolean granted() {
        try { return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Exception e) { return false; }
    }

    static String run(String cmd) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", cmd + " 2>&1"}, null, null);
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) out.append(line).append('\n');
            }
            p.waitFor();
            return out.toString();
        } catch (Throwable e) { return "Error: " + (e.getCause() != null ? e.getCause() : e); }
    }

    private static synchronized void prepare() throws Exception {
        if (inject != null) return;
        HiddenApiBypass.addHiddenApiExemptions("");
        IBinder binder = new ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"));
        input = Class.forName("android.hardware.input.IInputManager$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
        try { setDisplay = InputEvent.class.getMethod("setDisplayId", int.class); }
        catch (NoSuchMethodException ignored) { }
        inject = input.getClass().getMethod("injectInputEvent", InputEvent.class, int.class);
    }

    static boolean send(InputEvent e, int displayId) {
        try {
            prepare();
            Method set = setDisplay != null ? setDisplay : e.getClass().getMethod("setDisplayId", int.class);
            set.invoke(e, displayId);
            inject.invoke(input, e, 0);
            return true;
        } catch (Throwable t) {
            inject = null;
            android.util.Log.e("SmartPanel", "inject", t);
            return false;
        }
    }

    static void back(int displayId) {
        long now = SystemClock.uptimeMillis();
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            send(new KeyEvent(now, now, action, KeyEvent.KEYCODE_BACK, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), displayId);
        }
    }

    static String status() {
        if (!granted()) return "Shizuku mati atau izin belum diberikan";
        String out = run("id").trim();
        return out.startsWith("uid=") ? "Shizuku siap (tersambung)" : out;
    }
}
