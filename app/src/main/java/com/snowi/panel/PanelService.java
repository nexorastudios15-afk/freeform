package com.snowi.panel;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.view.*;
import android.widget.*;
import java.util.*;

public class PanelService extends Service {
    static boolean running;
    private WindowManager wm;
    private View edge, panel;
    private final Map<String, FreeWindow> windows = new HashMap<>();

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        running = true;
        wm = getSystemService(WindowManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("panel", "Smart Panel", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "panel")
                .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Smart Panel aktif")
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { addEdge(); return START_STICKY; }

    private void addEdge() {
        if (edge != null) wm.removeView(edge);
        SharedPreferences s = getSharedPreferences("p", 0);
        edge = new View(this);
        edge.setBackground(Ui.box(this, 0xCCDDDDDD, 8));
        WindowManager.LayoutParams p = Ui.overlay(Ui.dp(this, s.getInt("w", 6)), Ui.dp(this, s.getInt("h", 90)), 0, Ui.dp(this, 220));
        final float[] start = new float[1];
        edge.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) start[0] = e.getRawX();
            else if (e.getActionMasked() == MotionEvent.ACTION_UP && e.getRawX() - start[0] > -5) toggle();
            return true;
        });
        wm.addView(edge, p);
    }

    private void hidePanel() { if (panel != null) { wm.removeView(panel); panel = null; } }

    private void toggle() {
        if (panel != null) { hidePanel(); return; }
        int columns = getSharedPreferences("p", 0).getInt("col", 2);
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        apps.sort(Comparator.comparing(a -> a.loadLabel(pm).toString().toLowerCase()));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.box(this, Ui.DARK, 24));
        int pad = Ui.dp(this, 8);
        box.setPadding(pad, pad, pad, pad);
        TextView x = Ui.text(this, "×", 22);
        x.setOnClickListener(v -> hidePanel());
        box.addView(x, new LinearLayout.LayoutParams(-1, Ui.dp(this, 36)));

        GridView grid = new GridView(this);
        grid.setNumColumns(columns);
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return apps.size(); }
            public Object getItem(int i) { return apps.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                TextView t = Ui.text(PanelService.this, apps.get(i).loadLabel(pm).toString(), 10);
                android.graphics.drawable.Drawable icon = apps.get(i).loadIcon(pm).mutate();
                android.graphics.ColorMatrix gray = new android.graphics.ColorMatrix();
                gray.setSaturation(0);
                icon.setColorFilter(new android.graphics.ColorMatrixColorFilter(gray));
                int size = Ui.dp(PanelService.this, 42);
                icon.setBounds(0, 0, size, size);
                t.setCompoundDrawables(null, icon, null, null);
                t.setSingleLine(true);
                t.setPadding(4, Ui.dp(PanelService.this, 8), 4, Ui.dp(PanelService.this, 8));
                return t;
            }
        });
        grid.setOnItemClickListener((a, v, i, id) -> open(apps.get(i), apps.get(i).loadLabel(pm).toString()));
        box.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        panel = box;
        wm.addView(box, Ui.overlay(Ui.dp(this, 76 * columns + 16), Ui.dp(this, 440), Ui.dp(this, 12), Ui.dp(this, 120)));
    }

    private void open(ResolveInfo app, String label) {
        if (!Shell.granted()) {
            Toast.makeText(this, "Shizuku mati atau izin belum diberikan", Toast.LENGTH_LONG).show();
            return;
        }
        hidePanel();
        String component = app.activityInfo.packageName + "/" + app.activityInfo.name;
        if (app.activityInfo.packageName.equals(getPackageName())) return;
        if (getSharedPreferences("p", 0).getBoolean("system", false)) {
            new Thread(() -> {
                String out = Shell.run("settings put global enable_freeform_support 1; "
                        + "settings put global force_resizable_activities 1; "
                        + "am start -S --windowingMode 5 -f 0x18000000 -n '" + component + "'");
                if (out.contains("Error") || out.contains("Exception"))
                    new android.os.Handler(getMainLooper()).post(() -> Toast.makeText(this, out, Toast.LENGTH_LONG).show());
            }).start();
            return;
        }
        if (windows.containsKey(component)) windows.get(component).close();
        windows.put(component, new FreeWindow(this, component, label, () -> windows.remove(component)));
    }

    @Override public void onDestroy() {
        running = false;
        for (FreeWindow w : new ArrayList<>(windows.values())) w.close();
        hidePanel();
        if (edge != null) wm.removeView(edge);
        super.onDestroy();
    }
}
