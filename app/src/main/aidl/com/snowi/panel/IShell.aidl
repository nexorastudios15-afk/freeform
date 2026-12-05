package com.snowi.panel;
import android.view.MotionEvent;

interface IShell {
    void destroy() = 16777114;
    String run(String cmd) = 1;
    oneway void touch(in MotionEvent event, int displayId) = 2;
    oneway void back(int displayId) = 3;
}
