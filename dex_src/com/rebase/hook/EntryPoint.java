package com.rebase.hook;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public final class EntryPoint {
    private static final String TAG = "REBASE_STRETCH_UI";
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static final float MIN_STRETCH = 1.0f;
    private static final float MAX_STRETCH = 2.0f;
    private static final int SEEK_MAX = 100;

    public static volatile float stretchFactor = 1.0f;
    private static volatile boolean started = false;

    private static WindowManager windowManager;
    private static FrameLayout panelContainer;
    private static WindowManager.LayoutParams panelParams;
    private static LinearLayout panelCard;
    private static TextView titleLabel;
    private static TextView valueLabel;
    private static SeekBar seekBar;
    private static Button toggleButton;
    private static boolean panelVisible = true;

    private EntryPoint() {
    }

    public static void onActivityCreate(final Activity activity) {
        if (activity == null || started) {
            return;
        }
        started = true;
        UI.post(new Runnable() {
            @Override
            public void run() {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    attach(activity);
                }
            }
        });
    }

    public static void setHorizontalStretch(final Activity activity, final float factor) {
        if (activity == null) {
            return;
        }
        final float clamped = clamp(factor, MIN_STRETCH, MAX_STRETCH);
        UI.post(new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                stretchFactor = clamped;
                applyStretchToScreen(activity, clamped);
                applyMenuScale(activity, clamped);
                if (valueLabel != null) {
                    valueLabel.setText(String.format("%.2fx", clamped));
                }
                if (seekBar != null) {
                    int progress = Math.round(((clamped - MIN_STRETCH) / (MAX_STRETCH - MIN_STRETCH)) * SEEK_MAX);
                    if (seekBar.getProgress() != progress) {
                        seekBar.setProgress(progress);
                    }
                }
            }
        });
    }

    private static void attach(final Activity activity) {
        try {
            windowManager = (WindowManager) activity.getSystemService(Activity.WINDOW_SERVICE);
            if (windowManager == null) {
                Log.e(TAG, "WindowManager is null");
                return;
            }

            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int baseMenuWidthPx = Math.min((int) (dm.widthPixels * 0.42f), dp(activity, 320));
            baseMenuWidthPx = Math.max(baseMenuWidthPx, dp(activity, 210));

            panelContainer = new FrameLayout(activity);
            panelCard = new LinearLayout(activity);
            panelCard.setOrientation(LinearLayout.VERTICAL);
            panelCard.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#D9141820"));
            bg.setCornerRadius(dp(activity, 10));
            bg.setStroke(dp(activity, 1), Color.parseColor("#44FFFFFF"));
            panelCard.setBackground(bg);

            LinearLayout headerRow = new LinearLayout(activity);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);

            titleLabel = new TextView(activity);
            titleLabel.setText("Растяг по X");
            titleLabel.setTextColor(Color.WHITE);
            titleLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);

            valueLabel = new TextView(activity);
            valueLabel.setText(String.format("%.2fx", stretchFactor));
            valueLabel.setTextColor(Color.parseColor("#6EE7B7"));
            valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            valueLabel.setPadding(dp(activity, 8), 0, dp(activity, 8), 0);

            toggleButton = new Button(activity);
            toggleButton.setText("Скрыть");
            toggleButton.setTextColor(Color.WHITE);
            toggleButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            toggleButton.setBackgroundColor(Color.parseColor("#2B3340"));
            toggleButton.setMinimumWidth(0);
            toggleButton.setMinimumHeight(0);
            toggleButton.setPadding(dp(activity, 8), dp(activity, 4), dp(activity, 8), dp(activity, 4));
            toggleButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    panelVisible = !panelVisible;
                    for (int i = 0; i < panelCard.getChildCount(); i++) {
                        View child = panelCard.getChildAt(i);
                        if (child != headerRow) {
                            child.setVisibility(panelVisible ? View.VISIBLE : View.GONE);
                        }
                    }
                    toggleButton.setText(panelVisible ? "Скрыть" : "Меню");
                }
            });

            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            headerRow.addView(titleLabel, titleLp);
            headerRow.addView(valueLabel);
            headerRow.addView(toggleButton);

            seekBar = new SeekBar(activity);
            seekBar.setMax(SEEK_MAX);
            seekBar.setProgress(0);
            LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            seekLp.topMargin = dp(activity, 8);
            seekBar.setLayoutParams(seekLp);

            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    float factor = MIN_STRETCH + ((float) progress / SEEK_MAX) * (MAX_STRETCH - MIN_STRETCH);
                    stretchFactor = factor;
                    valueLabel.setText(String.format("%.2fx", factor));
                    applyStretchToScreen(activity, factor);
                    applyMenuScale(activity, factor);
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                }
            });

            panelCard.addView(headerRow);
            panelCard.addView(seekBar);

            FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                    baseMenuWidthPx,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            panelCard.setLayoutParams(cardLp);
            panelContainer.addView(panelCard);

            int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            panelParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            panelParams.gravity = Gravity.TOP | Gravity.START;
            panelParams.x = dp(activity, 16);
            panelParams.y = dp(activity, 24);

            enableDrag(panelCard);
            windowManager.addView(panelContainer, panelParams);
            applyStretchToScreen(activity, stretchFactor);
            applyMenuScale(activity, stretchFactor);
            Log.i(TAG, "Stretch menu attached");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to attach stretch menu", t);
        }
    }

    private static void applyStretchToScreen(Activity activity, float factor) {
        View content = activity.findViewById(android.R.id.content);
        if (content == null) {
            return;
        }
        int width = content.getWidth();
        if (width <= 0) {
            width = activity.getResources().getDisplayMetrics().widthPixels;
        }
        content.setPivotX(0f);
        content.setPivotY(0f);
        content.setScaleX(factor);
        content.setTranslationX(0f);
        if (width > 0 && content.getLayoutParams() != null) {
            // Компенсация смещения не требуется при pivotX=0, но держим ширину корректной
            content.requestLayout();
        }
    }

    private static void applyMenuScale(Activity activity, float factor) {
        if (panelCard == null) {
            return;
        }
        float safeFactor = Math.max(0.5f, factor);
        float uiScale = 1.0f + (safeFactor - 1.0f) * 0.35f;
        panelCard.setPivotX(0f);
        panelCard.setPivotY(0f);
        // Компенсируем горизонтальный растяг экрана и плавно масштабируем меню
        panelCard.setScaleX(uiScale / safeFactor);
        panelCard.setScaleY(uiScale);
        panelCard.requestLayout();
        if (windowManager != null && panelParams != null && panelContainer.isAttachedToWindow()) {
            panelParams.x = Math.max(dp(activity, 8), panelParams.x);
            panelParams.y = Math.max(dp(activity, 8), panelParams.y);
            windowManager.updateViewLayout(panelContainer, panelParams);
        }
    }

    private static void enableDrag(View target) {
        target.setOnTouchListener(new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float downRawX;
            private float downRawY;
            private boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (panelParams == null || windowManager == null) {
                    return false;
                }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = panelParams.x;
                        startY = panelParams.y;
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        dragging = false;
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downRawX;
                        float dy = event.getRawY() - downRawY;
                        if (Math.abs(dx) > 6f || Math.abs(dy) > 6f) {
                            dragging = true;
                        }
                        if (dragging) {
                            panelParams.x = Math.round(startX + dx);
                            panelParams.y = Math.round(startY + dy);
                            if (panelContainer != null && panelContainer.isAttachedToWindow()) {
                                windowManager.updateViewLayout(panelContainer, panelParams);
                            }
                            return true;
                        }
                        return false;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        boolean wasDragging = dragging;
                        dragging = false;
                        return wasDragging;
                    default:
                        return false;
                }
            }
        });
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                activity.getResources().getDisplayMetrics()
        ));
    }
}
