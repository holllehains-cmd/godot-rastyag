package com.stretchmod;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

public class StretchModMenu {

    static final String TAG = "StretchMod";
    static final String PREFS = "godot_stretch_mod";
    static final String KEY_SCALE_X = "scale_x";
    static final String KEY_SCALE_Y = "scale_y";
    static final String KEY_OFFSET_X = "offset_x";
    static final String KEY_OFFSET_Y = "offset_y";
    static final String KEY_ENABLED = "enabled";

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private Activity mActivity;
    private FrameLayout mOverlay;
    private LinearLayout mPanel;
    private Button mToggleBtn;
    private boolean mMenuVisible = false;

    private boolean mEnabled = true;
    private float mScaleX = 1.0f;
    private float mScaleY = 1.0f;
    private float mOffsetX = 0.0f;
    private float mOffsetY = 0.0f;

    private TextView mValScaleX;
    private TextView mValScaleY;
    private TextView mValOffsetX;
    private TextView mValOffsetY;
    private TextView mStatusLabel;
    private SeekBar mSeekScaleX;
    private SeekBar mSeekScaleY;
    private SeekBar mSeekOffsetX;
    private SeekBar mSeekOffsetY;

    public static class Installer implements Application.ActivityLifecycleCallbacks {
        private final WeakHashMap<Activity, StretchModMenu> mMenus = new WeakHashMap<>();

        private void attachIfNeeded(Activity a) {
            if (a == null || a.isFinishing()) {
                return;
            }
            StretchProvider.notifyActivity(a);
            StretchModMenu menu = mMenus.get(a);
            if (menu == null) {
                menu = new StretchModMenu();
                mMenus.put(a, menu);
            }
            menu.scheduleInstall(a);
        }

        @Override public void onActivityCreated(Activity a, Bundle b) { attachIfNeeded(a); }
        @Override public void onActivityStarted(Activity a) { attachIfNeeded(a); }
        @Override public void onActivityResumed(Activity a) { attachIfNeeded(a); }
        @Override public void onActivityPaused(Activity a) {}
        @Override public void onActivityStopped(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
        @Override public void onActivityDestroyed(Activity a) { mMenus.remove(a); }
    }

    void scheduleInstall(Activity a) {
        mActivity = a;
        a.runOnUiThread(() -> {
            if (a.isFinishing() || a.getWindow() == null) {
                return;
            }
            if (installNow(a)) {
                applyStretchToGameViews();
                return;
            }
            View decor = a.getWindow().getDecorView();
            if (decor != null && decor.getViewTreeObserver() != null) {
                decor.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                    private boolean done = false;

                    @Override
                    public void onGlobalLayout() {
                        if (done) return;
                        if (installNow(a)) {
                            done = true;
                            applyStretchToGameViews();
                            if (decor.getViewTreeObserver().isAlive()) {
                                decor.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                            }
                        }
                    }
                });
            }
            mHandler.postDelayed(() -> {
                if (!a.isFinishing()) {
                    installNow(a);
                    applyStretchToGameViews();
                }
            }, 700L);
        });
    }

    boolean installNow(Activity a) {
        if (a == null || a.isFinishing() || a.getWindow() == null) {
            return false;
        }
        View decor = a.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) {
            return false;
        }
        ViewGroup root = (ViewGroup) decor;

        if (mOverlay != null) {
            if (mOverlay.getParent() != root) {
                ViewGroup old = (ViewGroup) mOverlay.getParent();
                if (old != null) old.removeView(mOverlay);
                root.addView(mOverlay);
            }
            mOverlay.bringToFront();
            return true;
        }

        loadPrefs(a);
        buildUi(a, root);
        mOverlay.bringToFront();
        Log.d(TAG, "Godot StretchMod overlay installed");
        return true;
    }

    private List<View> findGodotRenderViews(ViewGroup root) {
        List<View> found = new ArrayList<>();
        collectRenderViews(root, found);
        return found;
    }

    private void collectRenderViews(ViewGroup vg, List<View> out) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child == mOverlay) {
                continue;
            }
            String cls = child.getClass().getName();
            if (child instanceof SurfaceView
                    || child instanceof TextureView
                    || cls.contains("Godot")
                    || cls.contains("GLSurfaceView")
                    || cls.contains("Vulkan")) {
                out.add(child);
            }
            if (child instanceof ViewGroup) {
                collectRenderViews((ViewGroup) child, out);
            }
        }
    }

    void applyStretchToGameViews() {
        if (mActivity == null || mActivity.getWindow() == null) {
            return;
        }
        View decor = mActivity.getWindow().getDecorView();
        if (!(decor instanceof ViewGroup)) {
            return;
        }
        List<View> targets = findGodotRenderViews((ViewGroup) decor);
        float sx = mEnabled ? mScaleX : 1.0f;
        float sy = mEnabled ? mScaleY : 1.0f;
        float tx = mEnabled ? mOffsetX : 0.0f;
        float ty = mEnabled ? mOffsetY : 0.0f;

        for (View v : targets) {
            float w = v.getWidth();
            float h = v.getHeight();
            if (w > 0f && h > 0f) {
                v.setPivotX(w * 0.5f);
                v.setPivotY(h * 0.5f);
            }
            v.setScaleX(sx);
            v.setScaleY(sy);
            v.setTranslationX(tx);
            v.setTranslationY(ty);

            if (v instanceof TextureView && w > 0f && h > 0f) {
                Matrix m = new Matrix();
                m.setScale(sx, sy, w * 0.5f, h * 0.5f);
                m.postTranslate(tx, ty);
                ((TextureView) v).setTransform(m);
            }
            v.requestLayout();
            v.invalidate();
        }

        if (mStatusLabel != null) {
            mStatusLabel.setText("Render Views: " + targets.size()
                    + " | X:" + fmt(sx) + " Y:" + fmt(sy));
        }
    }

    private void buildUi(Activity a, ViewGroup root) {
        DisplayMetrics dm = new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getMetrics(dm);
        float dp = dm.density > 0f ? dm.density : 1.0f;
        int screenW = dm.widthPixels;

        mToggleBtn = new Button(a);
        mToggleBtn.setText("↔");
        mToggleBtn.setTextSize(18);
        mToggleBtn.setAllCaps(false);
        styleButton(mToggleBtn, 0xCC121826, 0xFF00D4FF);

        FrameLayout.LayoutParams btnLP = new FrameLayout.LayoutParams((int) (48 * dp), (int) (48 * dp));
        btnLP.gravity = Gravity.TOP | Gravity.START;
        btnLP.topMargin = (int) (72 * dp);
        btnLP.leftMargin = (int) (16 * dp);
        mToggleBtn.setLayoutParams(btnLP);
        mToggleBtn.setOnTouchListener(createDragListener(mToggleBtn, true));

        mPanel = new LinearLayout(a);
        mPanel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEE0B101B);
        bg.setCornerRadius(14 * dp);
        bg.setStroke((int) (1.5f * dp), 0xFF00D4FF);
        mPanel.setBackground(bg);
        mPanel.setPadding((int) (12 * dp), (int) (12 * dp), (int) (12 * dp), (int) (12 * dp));

        int panelW = Math.min((int) (260 * dp), Math.max((int) (210 * dp), screenW - (int) (32 * dp)));
        FrameLayout.LayoutParams panelLP = new FrameLayout.LayoutParams(panelW, ViewGroup.LayoutParams.WRAP_CONTENT);
        panelLP.gravity = Gravity.TOP | Gravity.START;
        panelLP.topMargin = (int) (130 * dp);
        panelLP.leftMargin = (int) (16 * dp);
        mPanel.setLayoutParams(panelLP);

        TextView title = makeLabel(a, "↔ Godot Stretch Mod", 14, 0xFF00D4FF);
        title.setPadding(0, (int) (4 * dp), 0, (int) (6 * dp));
        title.setOnTouchListener(createDragListener(mPanel, false));
        mPanel.addView(title);

        mStatusLabel = makeLabel(a, "Поиск Godot View...", 11, 0xFF94A3B8);
        mPanel.addView(mStatusLabel);
        mPanel.addView(makeDivider(a, dp));

        // Пресеты растяга (4:3, iPad, Вытянуть Y, Сброс)
        LinearLayout presetsRow = new LinearLayout(a);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        presetsRow.addView(makePresetBtn(a, dp, "4:3 Шир.", 1.25f, 1.0f));
        presetsRow.addView(makePresetBtn(a, dp, "Ультра X", 1.45f, 1.0f));
        presetsRow.addView(makePresetBtn(a, dp, "Вытяг Y", 1.0f, 1.35f));
        mPanel.addView(presetsRow);
        mPanel.addView(makeDivider(a, dp));

        // Ползунки Scale X / Scale Y (от 0.40 до 2.50, шаг 0.01 -> progress 0..210, 60 = 1.00)
        mValScaleX = makeLabel(a, "Растяг X: " + fmt(mScaleX) + "x", 11, 0xFFE2E8F0);
        mPanel.addView(mValScaleX);
        mSeekScaleX = makeSeekBar(a, 210, Math.round((mScaleX - 0.40f) * 100f), p -> {
            mScaleX = 0.40f + (p / 100f);
            mValScaleX.setText("Растяг X: " + fmt(mScaleX) + "x");
            savePrefs(a);
            applyStretchToGameViews();
        });
        mPanel.addView(mSeekScaleX);

        mValScaleY = makeLabel(a, "Растяг Y: " + fmt(mScaleY) + "x", 11, 0xFFE2E8F0);
        mPanel.addView(mValScaleY);
        mSeekScaleY = makeSeekBar(a, 210, Math.round((mScaleY - 0.40f) * 100f), p -> {
            mScaleY = 0.40f + (p / 100f);
            mValScaleY.setText("Растяг Y: " + fmt(mScaleY) + "x");
            savePrefs(a);
            applyStretchToGameViews();
        });
        mPanel.addView(mSeekScaleY);

        // Ползунки смещения X / Y (-300..+300 px -> progress 0..600, 300 = 0)
        mValOffsetX = makeLabel(a, "Сдвиг X: " + (int) mOffsetX + " px", 11, 0xFFE2E8F0);
        mPanel.addView(mValOffsetX);
        mSeekOffsetX = makeSeekBar(a, 600, Math.round(mOffsetX + 300f), p -> {
            mOffsetX = p - 300f;
            mValOffsetX.setText("Сдвиг X: " + (int) mOffsetX + " px");
            savePrefs(a);
            applyStretchToGameViews();
        });
        mPanel.addView(mSeekOffsetX);

        mValOffsetY = makeLabel(a, "Сдвиг Y: " + (int) mOffsetY + " px", 11, 0xFFE2E8F0);
        mPanel.addView(mValOffsetY);
        mSeekOffsetY = makeSeekBar(a, 600, Math.round(mOffsetY + 300f), p -> {
            mOffsetY = p - 300f;
            mValOffsetY.setText("Сдвиг Y: " + (int) mOffsetY + " px");
            savePrefs(a);
            applyStretchToGameViews();
        });
        mPanel.addView(mSeekOffsetY);

        mPanel.addView(makeDivider(a, dp));

        // Нижние кнопки: Вкл/Выкл и Сброс
        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button toggleActive = new Button(a);
        toggleActive.setText(mEnabled ? "ВКЛ" : "ВЫКЛ");
        toggleActive.setTextSize(11);
        toggleActive.setAllCaps(false);
        styleButton(toggleActive, mEnabled ? 0xFF065F46 : 0xFF7F1D1D, 0xFF00D4FF);
        LinearLayout.LayoutParams actLP = new LinearLayout.LayoutParams(0, (int) (36 * dp), 1f);
        actLP.rightMargin = (int) (4 * dp);
        toggleActive.setLayoutParams(actLP);
        toggleActive.setOnClickListener(v -> {
            mEnabled = !mEnabled;
            toggleActive.setText(mEnabled ? "ВКЛ" : "ВЫКЛ");
            styleButton(toggleActive, mEnabled ? 0xFF065F46 : 0xFF7F1D1D, 0xFF00D4FF);
            savePrefs(a);
            applyStretchToGameViews();
        });

        Button resetBtn = new Button(a);
        resetBtn.setText("Сброс 1:1");
        resetBtn.setTextSize(11);
        resetBtn.setAllCaps(false);
        styleButton(resetBtn, 0xFF1E293B, 0xFF38BDF8);
        LinearLayout.LayoutParams rstLP = new LinearLayout.LayoutParams(0, (int) (36 * dp), 1f);
        rstLP.leftMargin = (int) (4 * dp);
        resetBtn.setLayoutParams(rstLP);
        resetBtn.setOnClickListener(v -> {
            setPreset(1.0f, 1.0f, 0.0f, 0.0f);
        });

        actions.addView(toggleActive);
        actions.addView(resetBtn);
        mPanel.addView(actions);
        mPanel.setVisibility(View.GONE);

        mOverlay = new FrameLayout(a);
        mOverlay.setTag("godot_stretch_overlay");
        mOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mOverlay.addView(mToggleBtn);
        mOverlay.addView(mPanel);

        root.addView(mOverlay);
    }

    private Button makePresetBtn(Activity a, float dp, String label, float sx, float sy) {
        Button b = new Button(a);
        b.setText(label);
        b.setTextSize(10);
        b.setAllCaps(false);
        styleButton(b, 0xFF162033, 0xFF0284C7);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (32 * dp), 1f);
        lp.leftMargin = (int) (2 * dp);
        lp.rightMargin = (int) (2 * dp);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> setPreset(sx, sy, mOffsetX, mOffsetY));
        return b;
    }

    private void setPreset(float sx, float sy, float ox, float oy) {
        mScaleX = sx;
        mScaleY = sy;
        mOffsetX = ox;
        mOffsetY = oy;
        if (mSeekScaleX != null) mSeekScaleX.setProgress(Math.round((mScaleX - 0.40f) * 100f));
        if (mSeekScaleY != null) mSeekScaleY.setProgress(Math.round((mScaleY - 0.40f) * 100f));
        if (mSeekOffsetX != null) mSeekOffsetX.setProgress(Math.round(mOffsetX + 300f));
        if (mSeekOffsetY != null) mSeekOffsetY.setProgress(Math.round(mOffsetY + 300f));
        if (mActivity != null) savePrefs(mActivity);
        applyStretchToGameViews();
    }

    private interface OnProgress {
        void onChanged(int progress);
    }

    private SeekBar makeSeekBar(Activity a, int max, int cur, OnProgress cb) {
        SeekBar sb = new SeekBar(a);
        sb.setMax(max);
        sb.setProgress(Math.max(0, Math.min(max, cur)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                cb.onChanged(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        return sb;
    }

    private View.OnTouchListener createDragListener(View target, boolean isToggleBtn) {
        return new View.OnTouchListener() {
            private float initX, initY;
            private int initLeft, initTop;
            private boolean dragging = false;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (!(target.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
                    return false;
                }
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) target.getLayoutParams();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = e.getRawX();
                        initY = e.getRawY();
                        initLeft = lp.leftMargin;
                        initTop = lp.topMargin;
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - initX;
                        float dy = e.getRawY() - initY;
                        if (!dragging && (Math.abs(dx) > 15f || Math.abs(dy) > 15f)) {
                            dragging = true;
                        }
                        if (dragging) {
                            lp.leftMargin = initLeft + (int) dx;
                            lp.topMargin = initTop + (int) dy;
                            target.setLayoutParams(lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!dragging && isToggleBtn && mPanel != null) {
                            mMenuVisible = !mMenuVisible;
                            mPanel.setVisibility(mMenuVisible ? View.VISIBLE : View.GONE);
                            mOverlay.bringToFront();
                            applyStretchToGameViews();
                        }
                        return true;
                }
                return false;
            }
        };
    }

    private void loadPrefs(Activity a) {
        SharedPreferences sp = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        mEnabled = sp.getBoolean(KEY_ENABLED, true);
        mScaleX = sp.getFloat(KEY_SCALE_X, 1.0f);
        mScaleY = sp.getFloat(KEY_SCALE_Y, 1.0f);
        mOffsetX = sp.getFloat(KEY_OFFSET_X, 0.0f);
        mOffsetY = sp.getFloat(KEY_OFFSET_Y, 0.0f);
    }

    private void savePrefs(Activity a) {
        a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ENABLED, mEnabled)
                .putFloat(KEY_SCALE_X, mScaleX)
                .putFloat(KEY_SCALE_Y, mScaleY)
                .putFloat(KEY_OFFSET_X, mOffsetX)
                .putFloat(KEY_OFFSET_Y, mOffsetY)
                .apply();
    }

    private void styleButton(Button b, int bgColor, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bgColor);
        d.setStroke(2, strokeColor);
        d.setCornerRadius(10);
        b.setBackground(d);
        b.setTextColor(0xFFFFFFFF);
    }

    private TextView makeLabel(Activity a, String text, int sp, int color) {
        TextView tv = new TextView(a);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(sp);
        return tv;
    }

    private View makeDivider(Activity a, float dp) {
        View v = new View(a);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = lp.bottomMargin = (int) (6 * dp);
        v.setLayoutParams(lp);
        v.setBackgroundColor(0x4400D4FF);
        return v;
    }

    private static String fmt(float v) {
        return String.format(java.util.Locale.US, "%.2f", v);
    }
  }
