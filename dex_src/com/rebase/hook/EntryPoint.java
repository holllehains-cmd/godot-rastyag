package com.rebase.hook;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

public final class EntryPoint {
    private static final String TAG = "REBASE_DEX";
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static volatile boolean initialized = false;

    private EntryPoint() {
    }

    public static void onActivityCreate(final Activity activity) {
        if (activity == null) {
            return;
        }
        if (initialized) {
            return;
        }
        initialized = true;
        Log.i(TAG, "EntryPoint attached to " + activity.getClass().getName());
        UI.post(new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    Toast.makeText(activity, "DEX loaded", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }
}
