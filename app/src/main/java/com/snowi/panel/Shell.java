package com.snowi.panel;

import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.IBinder;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.lsposed.hiddenapibypass.HiddenApiBypass;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/** Akses Shizuku. Teknik resizeTask via binder terinspirasi FreeformShell (Apache 2.0). */
final class Shell {
    private static Object atm;

    static final class Task {
        int id;
        boolean visible;
        Rect bounds;
    }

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

    static String status() {
        if (!granted()) return "Shizuku mati atau izin belum diberikan";
        String out = run("id").trim();
        return out.startsWith("uid=") ? "Shizuku siap (tersambung)" : out;
    }

    private static synchronized Object atm() throws Exception {
        if (atm == null) {
            HiddenApiBypass.addHiddenApiExemptions("L");
            IBinder binder = new ShizukuBinderWrapper(SystemServiceHelper.getSystemService("activity_task"));
            atm = Class.forName("android.app.IActivityTaskManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder);
        }
        return atm;
    }

    private static boolean call(String name, Class<?>[] types, Object... args) {
        try {
            Object manager = atm();
            manager.getClass().getMethod(name, types).invoke(manager, args);
            return true;
        } catch (Throwable e) {
            android.util.Log.w("SmartPanel", name, e);
            return false;
        }
    }

    static void resize(int id, Rect r, int mode) {
        if (!call("resizeTask", new Class<?>[]{int.class, Rect.class, int.class}, id, r, mode))
            run("am task resize " + id + " " + r.left + " " + r.top + " " + r.right + " " + r.bottom);
    }

    static void remove(int id) {
        if (!call("removeTask", new Class<?>[]{int.class}, id)) run("am stack remove " + id);
    }

    static boolean toBack(int id) {
        return call("moveTaskToBack", new Class<?>[]{int.class, boolean.class}, id, true)
                || call("moveTaskToBack", new Class<?>[]{int.class}, id);
    }

    private static final Pattern TASK = Pattern.compile("taskId=(\\d+): ([^/\\s]+)/");
    private static final Pattern BOUNDS = Pattern.compile("bounds=\\[(-?\\d+),(-?\\d+)\\]\\[(-?\\d+),(-?\\d+)\\]");

    /** null = perintah gagal; Task dengan id 0 = tidak ditemukan. */
    static Task find(String pkg) {
        String out = run("am stack list");
        if (!out.contains("taskId=")) return null;
        Task best = new Task();
        for (String line : out.split("\n")) {
            Matcher m = TASK.matcher(line);
            if (!m.find() || !m.group(2).equals(pkg)) continue;
            int id = Integer.parseInt(m.group(1));
            if (id < best.id) continue;
            best.id = id;
            best.visible = !line.contains("visible=false");
            Matcher r = BOUNDS.matcher(line);
            best.bounds = r.find() ? new Rect(Integer.parseInt(r.group(1)), Integer.parseInt(r.group(2)),
                    Integer.parseInt(r.group(3)), Integer.parseInt(r.group(4))) : null;
        }
        return best;
    }
}
