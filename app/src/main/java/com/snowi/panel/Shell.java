package com.snowi.panel;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.SystemClock;
import rikka.shizuku.Shizuku;

final class Shell {
    static IShell service;
    private static boolean binding;

    static boolean granted() {
        try { return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Exception e) { return false; }
    }

    private static long startedAt;
    private static String error = "";
    private static ServiceConnection connection;

    static void bind(Context c) {
        if (service != null && service.asBinder().pingBinder()) return;
        service = null;
        if (!granted()) return;
        long now = SystemClock.elapsedRealtime();
        if (binding && now - startedAt < 8000) return;
        binding = true;
        startedAt = now;
        try {
            Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                    new ComponentName(c.getPackageName(), ShellService.class.getName()))
                    .daemon(false).processNameSuffix("shell").debuggable(true).version(2);
            if (connection != null) {
                try { Shizuku.unbindUserService(args, connection, true); } catch (Throwable ignored) { }
            }
            connection = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName n, IBinder b) {
                    service = IShell.Stub.asInterface(b); binding = false; error = "";
                }
                @Override public void onServiceDisconnected(ComponentName n) { service = null; binding = false; }
            };
            Shizuku.bindUserService(args, connection);
        } catch (Throwable e) {
            binding = false;
            error = e.toString();
        }
    }

    static String status() {
        try {
            if (!Shizuku.pingBinder()) return "Shizuku mati. Buka Shizuku lalu tekan Start";
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return "Izin Shizuku belum diberikan";
            if (service != null) return "Shizuku siap (tersambung)";
            return "Layanan belum tersambung. API " + Shizuku.getVersion() + ", uid " + Shizuku.getUid()
                    + (error.isEmpty() ? "" : ", " + error);
        } catch (Throwable e) { return "Error: " + e; }
    }
}
