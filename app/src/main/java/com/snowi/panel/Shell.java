package com.snowi.panel;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import rikka.shizuku.Shizuku;

final class Shell {
    static IShell service;
    private static boolean binding;

    static boolean granted() {
        try { return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Exception e) { return false; }
    }

    static void bind(Context c) {
        if (service != null || binding || !granted()) return;
        binding = true;
        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(c.getPackageName(), ShellService.class.getName()))
                .daemon(false).processNameSuffix("shell").version(1);
        Shizuku.bindUserService(args, new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName n, IBinder b) {
                service = IShell.Stub.asInterface(b); binding = false;
            }
            @Override public void onServiceDisconnected(ComponentName n) { service = null; binding = false; }
        });
    }
}
