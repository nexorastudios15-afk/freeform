package com.snowi.panel;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        list.setPadding(p, p * 2, p, p);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.BLACK);
        s.addView(list);
        setContentView(s);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override protected void onResume() { super.onResume(); render(); }

    private void button(String label, Runnable action) {
        TextView t = Ui.text(this, label, 16);
        t.setBackground(Ui.box(this, Ui.DARK, 16));
        t.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Ui.dp(this, 52));
        p.bottomMargin = Ui.dp(this, 10);
        list.addView(t, p);
    }

    private void slider(String name, String key, int min, int max, int def) {
        int value = getSharedPreferences("p", 0).getInt(key, def);
        TextView t = Ui.text(this, name + ": " + value, 14);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                t.setText(name + ": " + (v + min));
                getSharedPreferences("p", 0).edit().putInt(key, v + min).apply();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) {
                if (PanelService.running) startForegroundService(new Intent(MainActivity.this, PanelService.class));
            }
        });
        list.addView(t);
        list.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
    }

    private void render() {
        list.removeAllViews();
        list.addView(Ui.text(this, "SMART PANEL", 24), new LinearLayout.LayoutParams(-1, Ui.dp(this, 70)));
        Uri me = Uri.parse("package:" + getPackageName());
        boolean overlay = Settings.canDrawOverlays(this);
        button((overlay ? "✓ " : "") + "1. Izin tampil di atas", () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me)));
        button((Shell.granted() ? "✓ " : "") + "2. Izin Shizuku", () -> {
            if (!Shizuku.pingBinder()) { toast("Jalankan aplikasi Shizuku dulu"); return; }
            if (!Shell.granted()) Shizuku.requestPermission(1);
            else {
                toast(Shell.status());
            }
        });
        button("3. Anti-kill (baterai)", () ->
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me)));
        button(PanelService.running ? "MATIKAN PANEL" : "NYALAKAN PANEL", () -> {
            Intent i = new Intent(this, PanelService.class);
            if (PanelService.running) { stopService(i); PanelService.running = false; }
            else if (!Settings.canDrawOverlays(this) || !Shell.granted()) { toast("Selesaikan izin 1 dan 2"); return; }
            else { startForegroundService(i); PanelService.running = true; }
            render();
        });
        boolean system = getSharedPreferences("p", 0).getBoolean("system", false);
        button(system ? "Mode: Freeform sistem" : "Mode: Jendela monokrom", () -> {
            getSharedPreferences("p", 0).edit().putBoolean("system", !system).apply();
            render();
        });
        button("Segarkan status", this::render);
        slider("Lebar garis", "w", 5, 120, 6);
        slider("Tinggi garis", "h", 5, 120, 90);
        slider("Kolom", "col", 1, 3, 2);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
