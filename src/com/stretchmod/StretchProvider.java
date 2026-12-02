package com.stretchmod;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

public class StretchProvider extends ContentProvider {
    static final String TAG = "StretchMod";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean sRegistered = false;

    @Override
    public boolean onCreate() {
        Log.d(TAG, "StretchProvider.onCreate");
        tryRegister(getContext());
        return true;
    }

    static synchronized void tryRegister(Context ctx) {
        if (sRegistered || ctx == null) {
            return;
        }
        Context appCtx = ctx.getApplicationContext();
        Application app = null;
        if (appCtx instanceof Application) {
            app = (Application) appCtx;
        } else if (ctx instanceof Application) {
            app = (Application) ctx;
        }

        if (app != null) {
            app.registerActivityLifecycleCallbacks(new StretchModMenu.Installer());
            sRegistered = true;
            Log.d(TAG, "Lifecycle callbacks registered on " + app.getClass().getName());
        } else {
            MAIN_HANDLER.postDelayed(() -> {
                if (!sRegistered) {
                    tryRegister(ctx);
                }
            }, 400L);
        }
    }

    static void notifyActivity(Activity a) {
        if (a != null) {
            tryRegister(a);
        }
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] sa, String so) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] sa) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] sa) { return 0; }
}
